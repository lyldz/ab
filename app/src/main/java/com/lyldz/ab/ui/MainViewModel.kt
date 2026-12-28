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
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class MainViewModel(private val app: AbApp) : ViewModel() {
    private val manualClockRefresh = MutableStateFlow(0)

    /**
     * Bugünün tarihi: bir sonraki gece yarısına kalan süreyi hesaplayarak en fazla 30 sn bekler,
     * böylece gece yarısı geçişinde beklemeden yeni güne döner. [refreshDate] ile de anında tetiklenebilir.
     */
    private val ticker = flow {
        while (true) {
            val now = ZonedDateTime.now(app.repo.zoneNow())
            emit(Unit)
            val waitMs = minOf(30_000L, msUntilNextMidnight(now) + 50L)
            delay(waitMs)
        }
    }

    private val dayAndZone = merge(manualClockRefresh.map { Unit }, ticker).map {
        val zone = app.repo.zoneNow()
        LocalDate.now(zone) to zone
    }.distinctUntilChanged()

    private val date = dayAndZone.map { it.first }.distinctUntilChanged()

    /** Günü anında yeniden denetler (ör. ekran öne gelince veya gece yarısı geçişinde). */
    fun refreshDate() {
        manualClockRefresh.value++
    }

    /** null: veri henüz okunmadı. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val today: StateFlow<AbRepository.Today?> =
        dayAndZone.flatMapLatest { (d, zone) ->
            viewModelScope.launch { app.repo.ensureGoalRecorded(d) }
            app.repo.today(d, zone)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val periodOverride = MutableStateFlow<Int?>(null)
    val periodDays: StateFlow<Int> = combine(periodOverride, app.repo.settings) { ov, s ->
        ov ?: s.defaultStatsDays
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 7)

    @OptIn(ExperimentalCoroutinesApi::class)
    val stats: StateFlow<List<DayStat>> =
        combine(periodDays, dayAndZone) { p, day -> p to day }.flatMapLatest { (p, day) -> app.repo.stats(p, day.first, day.second) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val streak: StateFlow<Int> =
        combine(dayAndZone, app.repo.settings.map { it.streakWindowDays }.distinctUntilChanged()) { day, win -> day to win }
            .flatMapLatest { (day, win) -> app.repo.stats(win, day.first, day.second) }.map(::streakDays)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Geçmiş sekmesi: kullanıcının seçtiği gün sayısı kadar günlük toplam. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val history: StateFlow<List<DayStat>> =
        combine(dayAndZone, app.repo.settings.map { it.historyDays }.distinctUntilChanged()) { day, days -> day to days }
            .flatMapLatest { (day, days) -> app.repo.stats(days, day.first, day.second) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val historyMonthOverride = MutableStateFlow<YearMonth?>(null)
    val historyMonth: StateFlow<YearMonth> =
        combine(date, historyMonthOverride) { d, month -> month ?: YearMonth.from(d) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YearMonth.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val historyMonthStats: StateFlow<List<DayStat>> =
        combine(historyMonth, dayAndZone) { month, day -> month to day }
            .flatMapLatest { (month, day) ->
                val (today, zone) = day
                val range = calendarMonthRange(month, today)
                if (range == null) {
                    flowOf(emptyList<DayStat>())
                } else {
                    val days = ChronoUnit.DAYS.between(range.first, range.second).toInt() + 1
                    app.repo.stats(days, range.second, zone)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedCalendarDay = MutableStateFlow<LocalDate?>(null)
    val calendarSelectedDate: StateFlow<LocalDate> =
        combine(date, selectedCalendarDay) { today, selected -> selected ?: today }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val calendarSelectedEntries: StateFlow<List<Intake>> =
        combine(dayAndZone, selectedCalendarDay) { (today, zone), selected -> (selected ?: today) to zone }
            .flatMapLatest { (day, zone) -> app.repo.today(day, zone).map { it.entries } }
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
            val prev = app.repo.settingsNow()
            val showStatus = s.statusNotificationEnabled && s.remindersEnabled &&
                (!prev.statusNotificationEnabled || !prev.remindersEnabled)
            app.repo.saveSettings(s)
            app.reminders.refreshWeather()
            app.reminders.reschedule()
            app.reminders.refreshNotification(force = showStatus)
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

    fun add(ml: Int, beverage: Int, onAdded: (Long) -> Unit) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            val id = app.addWater(ml, beverage = beverage)
            if (id > 0) onAdded(id)
            if (id == ADD_OVER_CAP) emitCap(LocalDate.now())
        }
    }

    fun addForDay(day: LocalDate, ml: Int, minuteOfDay: Int = 12 * 60) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            if (app.addWaterForDay(day, ml, minuteOfDay) == ADD_OVER_CAP) emitCap(day)
        }
    }

    fun delete(e: Intake) {
        viewModelScope.launch { app.deleteEntry(e.id) }
    }

    fun restore(e: Intake) {
        viewModelScope.launch {
            if (app.restoreEntry(e) == WriteResult.OVER_CAP) {
                emitCap(Instant.ofEpochMilli(e.atMs).atZone(app.repo.zoneNow()).toLocalDate())
            }
        }
    }

    fun edit(e: Intake, ml: Int, minute: Int, beverage: Int = 0) {
        if (!isValidIntakeMl(ml)) return
        viewModelScope.launch {
            val zone = app.repo.zoneNow()
            val now = ZonedDateTime.now(zone)
            val day = Instant.ofEpochMilli(e.atMs).atZone(zone).toLocalDate()
            val editedMs = withMinuteOfDay(e.atMs, minute, zone)
            val atMs = if (day == now.toLocalDate()) minOf(editedMs, now.toInstant().toEpochMilli()) else editedMs
            if (app.editEntry(e, ml, atMs, beverage) == WriteResult.OVER_CAP) {
                emitCap(day)
            }
        }
    }

    fun undo(id: Long) {
        viewModelScope.launch { app.deleteEntry(id) }
    }
}
