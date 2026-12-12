package com.lyldz.ab.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lyldz.ab.AbApp
import com.lyldz.ab.core.DayStat
import com.lyldz.ab.core.calendarMonthRange
import com.lyldz.ab.core.isValidIntakeMl
import com.lyldz.ab.core.msUntilNextMidnight
import com.lyldz.ab.core.streakDays
import com.lyldz.ab.core.withMinuteOfDay
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.ADD_OVER_CAP
import com.lyldz.ab.data.WriteResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import com.lyldz.ab.data.Intake
import com.lyldz.ab.data.Settings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class MainViewModel(private val app: AbApp) : ViewModel() {
    private val manualDate = MutableStateFlow(LocalDate.now())

    /**
     * Bugünün tarihi: bir sonraki gece yarısına kalan süreyi hesaplayarak en fazla 30 sn bekler,
     * böylece gece yarısı geçişinde beklemeden yeni güne döner. [refreshDate] ile de anında tetiklenebilir.
     */
    private val tickerDate = flow {
        while (true) {
            val now = ZonedDateTime.now()
            emit(now.toLocalDate())
            val waitMs = minOf(30_000L, msUntilNextMidnight(now) + 50L)
            delay(waitMs)
        }
    }

    private val date = merge(manualDate, tickerDate).distinctUntilChanged()

    /** Günü anında yeniden denetler (ör. ekran öne gelince veya gece yarısı geçişinde). */
    fun refreshDate() {
        manualDate.value = LocalDate.now()
    }

    /** null: veri henüz okunmadı. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val today: StateFlow<AbRepository.Today?> =
        date.flatMapLatest { d ->
            viewModelScope.launch { app.repo.ensureGoalRecorded(d) }
            app.repo.today(d)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val periodOverride = MutableStateFlow<Int?>(null)
    val periodDays: StateFlow<Int> = combine(periodOverride, app.repo.settings) { ov, s ->
        ov ?: s.defaultStatsDays
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 7)

    @OptIn(ExperimentalCoroutinesApi::class)
    val stats: StateFlow<List<DayStat>> =
        combine(periodDays, date) { p, d -> p to d }.flatMapLatest { (p, d) -> app.repo.stats(p, d) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val streak: StateFlow<Int> =
        combine(date, app.repo.settings.map { it.streakWindowDays }.distinctUntilChanged()) { d, win -> d to win }
            .flatMapLatest { (d, win) -> app.repo.stats(win, d) }.map(::streakDays)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Geçmiş sekmesi: kullanıcının seçtiği gün sayısı kadar günlük toplam. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<List<DayStat>> =
        combine(date, app.repo.settings.map { it.historyDays }.distinctUntilChanged()) { d, days -> d to days }
            .flatMapLatest { (d, days) -> app.repo.stats(days, d) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val historyMonthOverride = MutableStateFlow<YearMonth?>(null)
    val historyMonth: StateFlow<YearMonth> =
        combine(date, historyMonthOverride) { d, month -> month ?: YearMonth.from(d) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YearMonth.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyMonthStats: StateFlow<List<DayStat>> =
        combine(historyMonth, date) { month, today -> month to today }
            .flatMapLatest { (month, today) ->
                val range = calendarMonthRange(month, today)
                if (range == null) {
                    flowOf(emptyList<DayStat>())
                } else {
                    val days = ChronoUnit.DAYS.between(range.first, range.second).toInt() + 1
                    app.repo.stats(days, range.second)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedCalendarDay = MutableStateFlow<LocalDate?>(null)
    val calendarSelectedDate: StateFlow<LocalDate> =
        combine(date, selectedCalendarDay) { today, selected -> selected ?: today }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val calendarSelectedEntries: StateFlow<List<Intake>> =
        calendarSelectedDate.flatMapLatest { day -> app.repo.today(day).map { it.entries } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setHistoryMonth(month: YearMonth) {
        historyMonthOverride.value = month
    }

    fun selectCalendarDay(day: LocalDate) {
        if (!day.isAfter(LocalDate.now(app.repo.zoneNow()))) selectedCalendarDay.value = day
    }

    fun setHintCount(n: Int) {
        viewModelScope.launch { app.repo.setHintCount(n) }
    }

    fun setPeriod(days: Int) {
        periodOverride.value = days
    }

    fun finishOnboarding(s: Settings) {
        viewModelScope.launch {
            app.repo.saveSettings(s.copy(onboarded = true))
            app.reminders.refreshWeather()
            app.reminders.reschedule()
            app.reminders.refreshNotification(force = true)
        }
    }

    fun saveSettings(s: Settings) {
        viewModelScope.launch {
            app.repo.saveSettings(s)
            app.reminders.refreshWeather()
            app.reminders.reschedule()
            app.reminders.refreshNotification()
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            periodOverride.value = null
            app.repo.resetSettings()
            app.reminders.reschedule()
            app.reminders.refreshNotification(force = true)
        }
    }

    private val _capReached = MutableSharedFlow<Int>(extraBufferCapacity = 1)

    /** Günlük üst sınır nedeniyle reddedilen ekleme/düzenleme: o günün sınırı (ml). Arayüz Snackbar gösterir. */
    val capReached: SharedFlow<Int> = _capReached

    private suspend fun emitCap(day: LocalDate) {
        _capReached.emit(app.repo.capMlForDay(day))
    }

    fun add(ml: Int, beverage: Int = 0) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            if (app.addWater(ml, beverage = beverage) == ADD_OVER_CAP) emitCap(LocalDate.now())
        }
    }

    fun addForDay(day: LocalDate, ml: Int, minuteOfDay: Int = 12 * 60) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            if (app.addWaterForDay(day, ml, minuteOfDay) == ADD_OVER_CAP) emitCap(day)
        }
    }

    fun delete(e: Intake) {
        viewModelScope.launch { app.deleteEntry(e) }
    }

    fun restore(e: Intake) {
        viewModelScope.launch { app.restoreEntry(e) }
    }

    fun edit(e: Intake, ml: Int, minute: Int, beverage: Int = 0) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            val atMs = withMinuteOfDay(e.atMs, minute, ZoneId.systemDefault())
            if (app.editEntry(e, ml, atMs, beverage) == WriteResult.OVER_CAP) {
                emitCap(java.time.Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()).toLocalDate())
            }
        }
    }

    fun undo() {
        viewModelScope.launch { app.undoWater() }
    }
}
