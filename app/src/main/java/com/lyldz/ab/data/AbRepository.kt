package com.lyldz.ab.data

import androidx.room.withTransaction
import com.lyldz.ab.core.DayStat
import com.lyldz.ab.core.AppZone
import com.lyldz.ab.core.atLocalMinute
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
    private val db: AbDb,
    private val store: SettingsStore,
    private val zoneProvider: () -> ZoneId = { AppZone.current() },
) {
    constructor(db: AbDb, store: SettingsStore, zone: ZoneId) : this(db, store, { zone })

    private val dao = db.intake()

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

    suspend fun saveSettings(s: Settings) = writeLock.withLock {
        val current = store.flow.first()
        val safe = s.sanitized()
        val updated = when {
            !current.onboarded -> safe
            safe.lat == current.lat && safe.lon == current.lon ->
                safe.copy(tempC = current.tempC, tempDay = current.tempDay)
            else -> safe.copy(tempC = null, tempDay = null)
        }
        store.save(updated)
        if (updated.onboarded) {
            val today = LocalDate.now(zone())
            recordGoal(today, updated.goalMl(today))
        }
    }

    suspend fun resetSettings() = writeLock.withLock {
        store.resetToDefaults(keepOnboarded = true)
        val s = store.flow.first()
        val today = LocalDate.now(zone())
        recordGoal(today, s.goalMl(today))
    }

    /** Gün sınırı verilen güne (varsayılan: abone olunduğu an) sabittir; gün dönünce arayüz yeniden abone olmalı. */
    fun today(day: LocalDate = LocalDate.now(zone()), currentZone: ZoneId = zone()): Flow<Today> {
        val (from, to) = dayBoundsMs(day, currentZone)
        return combine(store.flow, dao.observeRange(from, to)) { s, list ->
            Today(
                goalMl = s.goalMl(day),
                drankMl = list.sumOf { it.ml },
                anchorMin = listOfNotNull(
                    list.firstOrNull()?.atMs,
                    s.lastNotifiedMs?.takeIf { it in from until to },
                ).maxOrNull()?.let { minuteOfDay(it, currentZone) },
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
        val safeSource = source.takeIf { it in SOURCE_APP..SOURCE_TILE } ?: SOURCE_APP
        val safeBeverage = beverage.takeIf { it in BEVERAGE_WATER..BEVERAGE_SPARKLING } ?: BEVERAGE_WATER
        val currentZone = zone()
        val entryDay = Instant.ofEpochMilli(atMs).atZone(currentZone).toLocalDate()
        val (from, to) = dayBoundsMs(entryDay, currentZone)
        if (!canAdd(dao.sumInRange(from, to), ml, capMlForDay(entryDay))) return@withLock ADD_OVER_CAP
        val id = dao.insert(Intake(atMs = atMs, ml = ml, source = safeSource, beverage = safeBeverage))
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
        val at = atLocalMinute(day, minuteOfDay, currentZone)
        if (at.toLocalDate() != day) return ADD_INVALID
        val rawMs = at.toInstant().toEpochMilli()
        val atMs = if (day == today) minOf(rawMs, nowMs) else rawMs
        return addIntake(ml, source, atMs, beverage)
    }

    suspend fun deleteIntake(id: Long) = writeLock.withLock { dao.delete(id) }

    /** Silinen kaydı aynı kimlikle geri koyar (geri al). */
    suspend fun restoreIntake(e: Intake): WriteResult = writeLock.withLock {
        if (!isValidIntakeMl(e.ml)) return@withLock WriteResult.INVALID
        if (dao.byId(e.id) != null) return@withLock WriteResult.OK
        val safe = e.copy(
            source = e.source.takeIf { it in SOURCE_APP..SOURCE_TILE } ?: SOURCE_APP,
            beverage = e.beverage.takeIf { it in BEVERAGE_WATER..BEVERAGE_SPARKLING } ?: BEVERAGE_WATER,
        )
        val currentZone = zone()
        val day = Instant.ofEpochMilli(safe.atMs).atZone(currentZone).toLocalDate()
        val (from, to) = dayBoundsMs(day, currentZone)
        if (!canAdd(dao.sumInRange(from, to), safe.ml, capMlForDay(day))) return@withLock WriteResult.OVER_CAP
        dao.insert(safe)
        WriteResult.OK
    }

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
    suspend fun ensureGoalRecorded(day: LocalDate = LocalDate.now(zone())) = writeLock.withLock {
        val s = store.flow.first()
        if (s.onboarded) recordGoal(day, s.goalMl(day))
    }

    /** Son [days] günün günlük toplamları, eskiden yeniye. Gün sınırı [end]'e (varsayılan bugün) sabittir. */
    fun stats(days: Int, end: LocalDate = LocalDate.now(zone()), currentZone: ZoneId = zone()): Flow<List<DayStat>> {
        val start = end.minusDays(days - 1L)
        val from = dayBoundsMs(start, currentZone).first
        val to = dayBoundsMs(end, currentZone).second
        return combine(store.flow, dao.observeRange(from, to), dao.observeGoals(start.toString())) { s, list, goals ->
            buildDayStats(list.map { it.atMs to it.ml }, goals.associate { it.day to it.goalMl }, start, days, currentZone) { s.goalMl(it) }
        }
    }

    suspend fun exportData(): BackupData = writeLock.withLock {
        val settings = store.flow.first()
        db.withTransaction { BackupData(dao.all(), dao.allGoals(), settings) }
    }

    /**
     * Yedeği ekler: aynı an ve miktardaki kayıt yeniden eklenmez (iki kez geri yüklemek çoğaltmaz), günlük hedef
     * anlık görüntüleri yedektekiyle güncellenir, ayarlar yedektekilerle değişir. Eklenen kayıt sayısını döndürür.
     */
    suspend fun importData(d: BackupData): Int = writeLock.withLock {
        val added = db.withTransaction {
            val seen = dao.all().mapTo(HashSet()) { it.atMs to it.ml }
            var count = 0
            for (i in d.intakes) {
                if (isValidIntakeMl(i.ml) && seen.add(i.atMs to i.ml)) {
                    dao.insert(i.copy(id = 0))
                    count++
                }
            }
            d.goals.filter { it.goalMl > 0 }.forEach { dao.upsertGoal(it) }
            count
        }
        val cur = store.flow.first()
        val samePlace = d.settings.lat == cur.lat && d.settings.lon == cur.lon
        store.save(
            d.settings.copy(
                onboarded = true,
                tempC = cur.tempC.takeIf { samePlace }, tempDay = cur.tempDay.takeIf { samePlace },
                lastNotifiedMs = cur.lastNotifiedMs,
            ),
        )
        added
    }

    suspend fun markNotified(ms: Long) = store.setLastNotified(ms)

    suspend fun setHintCount(n: Int) = store.setHintCount(n)

    suspend fun settingsNow(): Settings = store.flow.first()

    suspend fun saveTemperature(tempC: Double, day: LocalDate, lat: Double, lon: Double): Boolean = writeLock.withLock {
        if (!tempC.isFinite() || day != LocalDate.now(zone())) return@withLock false
        val s = store.flow.first()
        if (!s.useWeather || s.lat != lat || s.lon != lon || s.tempToday(day) != null) return@withLock false
        store.setTemperature(tempC, day.toString())
        if (s.onboarded) recordGoal(day, s.copy(tempC = tempC, tempDay = day.toString()).goalMl(day))
        true
    }

    private fun minuteOfDay(ms: Long, zone: ZoneId): Int =
        Instant.ofEpochMilli(ms).atZone(zone).let { it.hour * 60 + it.minute }

    /**
     * Yalnızca [day] (varsayılan bugün) sınırları içindeki en son kaydı geri alır.
     * Gece yarısından sonra dünün kaydını silmez; geri alınan kaydı (yoksa null) döndürür.
     */
    suspend fun undoLast(day: LocalDate = LocalDate.now(zone())): Intake? = writeLock.withLock {
        val currentZone = zone()
        val (from, to) = dayBoundsMs(day, currentZone)
        val last = dao.lastInRange(from, to) ?: return@withLock null
        dao.delete(last.id)
        last
    }
}
