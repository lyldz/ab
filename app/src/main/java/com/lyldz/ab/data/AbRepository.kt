package com.lyldz.ab.data

import com.lyldz.ab.core.DayStat
import com.lyldz.ab.core.AppZone
import com.lyldz.ab.core.buildDayStats
import com.lyldz.ab.core.canAdd
import com.lyldz.ab.core.dailyCapMl
import com.lyldz.ab.core.dayBoundsMs
import com.lyldz.ab.core.isValidIntakeMl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** [AbRepository.addIntake] geçersiz miktar. */
const val ADD_INVALID = -1L

/** [AbRepository.addIntake] günlük üst sınırı aşacağı için reddedildi. */
const val ADD_OVER_CAP = -2L

enum class WriteResult { OK, INVALID, OVER_CAP }

/** Uygulama, widget ve bildirim aksiyonlarının ortak tek veri kapısı. */
class AbRepository(
    private val dao: IntakeDao,
    private val store: SettingsStore,
    private val zoneProvider: () -> ZoneId = { AppZone.current() },
) {
    constructor(dao: IntakeDao, store: SettingsStore, zone: ZoneId) : this(dao, store, { zone })

    data class Today(
        val goalMl: Int,
        val drankMl: Int,
        /** Planın çıpası: son içiş veya bugün gösterilen son hatırlatma, hangisi geçse. */
        val anchorMin: Int?,
        val settings: Settings,
        /** Bugünün kayıtları, en yeniden eskiye. */
        val entries: List<Intake>,
    ) {
        /** Bugünün günlük üst sınırı. */
        val capMl: Int get() = dailyCapMl(goalMl)
    }

    private val writeLock = Mutex()

    val settings: Flow<Settings> = store.flow

    /** [day] için üst sınır: o günün hedefi (geçmiş günde kayıtlı anlık görüntü, yoksa güncel ayar) × 2, en çok 8000 ml. */
    suspend fun capMlForDay(day: LocalDate): Int {
        val goal = dao.goalFor(day.toString())?.takeIf { it > 0 && day != LocalDate.now(zone()) }
            ?: store.flow.first().goalMl(day)
        return dailyCapMl(goal)
    }

    fun zoneNow(): ZoneId = zoneProvider()

    private fun zone(): ZoneId = zoneProvider()

    suspend fun saveSettings(s: Settings) {
        store.save(s)
        if (s.onboarded) {
            val today = LocalDate.now(zone())
            recordGoal(today, s.sanitized().goalMl(today))
        }
    }

    suspend fun resetSettings() {
        store.resetToDefaults(keepOnboarded = true)
        val s = store.flow.first()
        val today = LocalDate.now(zone())
        recordGoal(today, s.goalMl(today))
    }

    /** Gün sınırı verilen güne (varsayılan: abone olunduğu an) sabittir; gün dönünce arayüz yeniden abone olmalı. */
    fun today(day: LocalDate = LocalDate.now(zone())): Flow<Today> {
        val currentZone = zone()
        val (from, to) = dayBoundsMs(day, currentZone)
        return combine(store.flow, dao.observeRange(from, to)) { s, list ->
            Today(
                goalMl = s.goalMl(day),
                drankMl = list.sumOf { it.ml },
                anchorMin = listOfNotNull(
                    list.firstOrNull()?.let { minuteOfDay(it.atMs, currentZone) },
                    s.lastNotifiedMs?.takeIf { Instant.ofEpochMilli(it).atZone(currentZone).toLocalDate() == day }
                        ?.let { minuteOfDay(it, currentZone) },
                ).maxOrNull(),
                settings = s,
                entries = list,
            )
        }
    }

    /** Widget ve bildirim aksiyonları için tek seferlik güncel durum. */
    suspend fun todayNow(): Today = today().first()

    /**
     * Geçersiz (1..5000 ml dışı) miktarlar [ADD_INVALID], günün üst sınırını aşacak eklemeler [ADD_OVER_CAP]
     * ile reddedilir (kısmi ekleme yok); geçerli kayıtta günün hedef anlık görüntüsü de güncellenir.
     * Üst sınır kontrolü yalnızca burada yapılır; uygulama, widget, Tile ve bildirim hep bu yoldan geçer.
     */
    suspend fun addIntake(
        ml: Int,
        source: Int = SOURCE_APP,
        atMs: Long = System.currentTimeMillis(),
        beverage: Int = BEVERAGE_WATER,
    ): Long = writeLock.withLock {
        if (!isValidIntakeMl(ml)) return@withLock ADD_INVALID
        val safeBeverage = beverage.takeIf { it in BEVERAGE_WATER..BEVERAGE_SPARKLING } ?: BEVERAGE_WATER
        val currentZone = zone()
        val entryDay = Instant.ofEpochMilli(atMs).atZone(currentZone).toLocalDate()
        val (from, to) = dayBoundsMs(entryDay, currentZone)
        if (!canAdd(dao.sumInRange(from, to), ml, capMlForDay(entryDay))) return@withLock ADD_OVER_CAP
        val id = dao.insert(Intake(atMs = atMs, ml = ml, source = source, beverage = safeBeverage))
        val today = LocalDate.now(currentZone)
        val goal = store.flow.first().goalMl(entryDay)
        if (entryDay == today) {
            recordGoal(entryDay, goal)
        } else if (goal > 0) {
            dao.insertGoalIfAbsent(DayGoal(entryDay.toString(), goal))
        }
        id
    }

    /** Geçmiş (veya bugünkü) bir güne su kaydı ekler; gelecek günler ve geçersiz miktarlar [ADD_INVALID], üst sınırı aşanlar [ADD_OVER_CAP] ile reddedilir. */
    suspend fun addIntakeForDay(
        day: LocalDate,
        ml: Int,
        minuteOfDay: Int = 12 * 60,
        source: Int = SOURCE_APP,
        nowMs: Long = System.currentTimeMillis(),
        beverage: Int = BEVERAGE_WATER,
    ): Long {
        if (!isValidIntakeMl(ml)) return ADD_INVALID
        val currentZone = zone()
        val today = Instant.ofEpochMilli(nowMs).atZone(currentZone).toLocalDate()
        if (day.isAfter(today)) return ADD_INVALID
        val rawMs = day.atStartOfDay(currentZone).plusMinutes(minuteOfDay.coerceIn(0, 1439).toLong()).toInstant().toEpochMilli()
        val atMs = if (day == today) minOf(rawMs, nowMs) else rawMs
        return addIntake(ml, source, atMs, beverage)
    }

    suspend fun deleteIntake(id: Long) = dao.delete(id)

    /** Silinen kaydı aynı kimlikle geri koyar (geri al). */
    suspend fun restoreIntake(e: Intake) = dao.insert(e)

    /**
     * Kaydı düzenler. Düzenleme sonrası günün toplamı üst sınırı aşamaz ([WriteResult.OVER_CAP]);
     * miktarı azaltmak ya da aynı bırakmak her zaman serbesttir.
     */
    suspend fun updateIntake(id: Long, ml: Int, atMs: Long, beverage: Int = BEVERAGE_WATER): WriteResult = writeLock.withLock {
        if (!isValidIntakeMl(ml)) return@withLock WriteResult.INVALID
        val old = dao.byId(id) ?: return@withLock WriteResult.INVALID
        val currentZone = zone()
        val newDay = Instant.ofEpochMilli(atMs).atZone(currentZone).toLocalDate()
        val (from, to) = dayBoundsMs(newDay, currentZone)
        val othersMl = dao.sumInRange(from, to) - (if (old.atMs in from until to) old.ml else 0)
        val shrinks = old.atMs in from until to && ml <= old.ml
        if (!shrinks && !canAdd(othersMl, ml, capMlForDay(newDay))) return@withLock WriteResult.OVER_CAP
        dao.update(id, ml, atMs, beverage.takeIf { it in BEVERAGE_WATER..BEVERAGE_SPARKLING } ?: BEVERAGE_WATER)
        WriteResult.OK
    }

    suspend fun recordGoal(day: LocalDate, goalMl: Int) {
        if (goalMl <= 0) return
        dao.upsertGoal(DayGoal(day.toString(), goalMl))
    }

    /** Gece yarısı geçişi ve açılışta günün hedef anlık görüntüsünün geçmiş/istatistik için kaydedilmesini sağlar. */
    suspend fun ensureGoalRecorded(day: LocalDate = LocalDate.now(zone())) {
        val s = store.flow.first()
        if (s.onboarded) recordGoal(day, s.goalMl(day))
    }

    /** Son [days] günün günlük toplamları, eskiden yeniye. Gün sınırı [end]'e (varsayılan bugün) sabittir. */
    fun stats(days: Int, end: LocalDate = LocalDate.now(zone())): Flow<List<DayStat>> {
        val currentZone = zone()
        val start = end.minusDays(days - 1L)
        val from = dayBoundsMs(start, currentZone).first
        val to = dayBoundsMs(end, currentZone).second
        return combine(store.flow, dao.observeRange(from, to), dao.observeGoals(start.toString())) { s, list, goals ->
            buildDayStats(list.map { it.atMs to it.ml }, goals.associate { it.day to it.goalMl }, start, days, currentZone) { s.goalMl(it) }
        }
    }

    suspend fun exportData(): BackupData = BackupData(dao.all(), dao.allGoals(), store.flow.first())

    /**
     * Yedeği ekler: aynı an ve miktardaki kayıt yeniden eklenmez (iki kez geri yüklemek çoğaltmaz), günlük hedef
     * anlık görüntüleri yedektekiyle güncellenir, ayarlar yedektekilerle değişir. Eklenen kayıt sayısını döndürür.
     */
    suspend fun importData(d: BackupData): Int {
        val seen = dao.all().mapTo(HashSet()) { it.atMs to it.ml }
        var added = 0
        for (i in d.intakes) {
            if (isValidIntakeMl(i.ml) && seen.add(i.atMs to i.ml)) {
                dao.insert(i.copy(id = 0))
                added++
            }
        }
        d.goals.filter { it.goalMl > 0 }.forEach { dao.upsertGoal(it) }
        val cur = store.flow.first()
        val samePlace = d.settings.lat == cur.lat && d.settings.lon == cur.lon
        store.save(
            d.settings.copy(
                onboarded = true,
                tempC = cur.tempC.takeIf { samePlace }, tempDay = cur.tempDay.takeIf { samePlace },
                lastNotifiedMs = cur.lastNotifiedMs,
            ),
        )
        return added
    }

    suspend fun markNotified(ms: Long) = store.setLastNotified(ms)

    suspend fun setHintCount(n: Int) = store.setHintCount(n)

    suspend fun settingsNow(): Settings = store.flow.first()

    suspend fun saveTemperature(tempC: Double, day: String) {
        if (!tempC.isFinite()) return
        store.setTemperature(tempC, day)
        val parsedDay = runCatching { LocalDate.parse(day) }.getOrNull() ?: return
        val s = store.flow.first()
        if (s.onboarded) recordGoal(parsedDay, s.goalMl(parsedDay))
    }

    private fun minuteOfDay(ms: Long, zone: ZoneId): Int =
        Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }

    /**
     * Yalnızca [day] (varsayılan bugün) sınırları içindeki en son kaydı geri alır.
     * Gece yarısından sonra dünün kaydını silmez; geri alınan kaydı (yoksa null) döndürür.
     */
    suspend fun undoLast(day: LocalDate = LocalDate.now(zone())): Intake? {
        val currentZone = zone()
        val (from, to) = dayBoundsMs(day, currentZone)
        val last = dao.lastInRange(from, to) ?: return null
        dao.delete(last.id)
        return last
    }
}
