package com.lyldz.ab.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.core.dayBoundsMs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

/**
 * AbRepository ekleme, geri alma (bugüne kısıtlı undo), düzenleme/silme,
 * hedef anlık görüntüsü (history/stats) ve yedekleme entegrasyon testleri.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AbRepositoryTest {
    private val zone = ZoneId.of("UTC")
    private lateinit var ctx: Context
    private lateinit var db: AbDb
    private lateinit var repo: AbRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AbDb::class.java).allowMainThreadQueries().build()
        repo = AbRepository(db, SettingsStore(ctx), zone)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addIntakeAccumulatesAndOrdersNewestFirst() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val (start, _) = dayBoundsMs(LocalDate.now(zone), zone)

        repo.addIntake(200, SOURCE_APP, atMs = start + 8 * 3600_000L)
        repo.addIntake(330, SOURCE_WIDGET, atMs = start + 10 * 3600_000L)
        repo.addIntake(500, SOURCE_NOTIFICATION, atMs = start + 12 * 3600_000L)

        val today = repo.todayNow()
        assertEquals(1030, today.drankMl)
        assertEquals(listOf(500, 330, 200), today.entries.map { it.ml })
        assertEquals(12 * 60, today.anchorMin)
    }

    @Test
    fun undoLastRemovesOnlyTodaysEntryAndNeverDeletesYesterday() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val today = LocalDate.now(zone)
        val (todayStart, _) = dayBoundsMs(today, zone)
        val yesterdayMs = todayStart - 3600_000L // dün 23:00 UTC

        // Dün eklenen bir kayıt
        repo.addIntake(250, SOURCE_APP, atMs = yesterdayMs)
        assertEquals(0, repo.todayNow().drankMl)

        // Bugün henüz kayıt yokken undo yapılırsa dünün kaydı korunmalı ve null dönmeli
        val none = repo.undoLast()
        assertEquals(null, none)
        assertEquals(1, db.intake().all().size)
        assertEquals(250, db.intake().all().first().ml)

        // Bugün iki kayıt ekle, sonra undo yap: yalnızca bugünün son kaydı silinmeli
        repo.addIntake(200, SOURCE_APP, atMs = todayStart + 9 * 3600_000L)
        repo.addIntake(330, SOURCE_APP, atMs = todayStart + 10 * 3600_000L)
        assertEquals(530, repo.todayNow().drankMl)

        val undone1 = repo.undoLast()
        assertEquals(330, undone1?.ml)
        assertEquals(200, repo.todayNow().drankMl)
        assertEquals(2, db.intake().all().size)

        val undone2 = repo.undoLast()
        assertEquals(200, undone2?.ml)
        assertEquals(0, repo.todayNow().drankMl)
        // Dünün kaydı hâlâ sağlam
        assertEquals(1, db.intake().all().size)
        assertEquals(yesterdayMs, db.intake().all().first().atMs)
    }

    @Test
    fun addIntakeRejectsOutOfRangeAmounts() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val (todayStart, _) = dayBoundsMs(LocalDate.now(zone), zone)
        assertEquals(-1L, repo.addIntake(0, SOURCE_APP, atMs = todayStart + 3600_000L))
        assertEquals(-1L, repo.addIntake(-50, SOURCE_APP, atMs = todayStart + 3600_000L))
        assertEquals(-1L, repo.addIntake(5001, SOURCE_APP, atMs = todayStart + 3600_000L))
        assertTrue(repo.todayNow().entries.isEmpty())
    }

    @Test
    fun deleteRestoreAndUpdateIntakeWork() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val (todayStart, _) = dayBoundsMs(LocalDate.now(zone), zone)
        val id = repo.addIntake(200, SOURCE_APP, atMs = todayStart + 9 * 3600_000L)

        repo.updateIntake(id, 350, todayStart + 11 * 3600_000L)
        val updated = repo.todayNow().entries.single()
        assertEquals(350, updated.ml)
        assertEquals(todayStart + 11 * 3600_000L, updated.atMs)

        repo.deleteIntake(id)
        assertTrue(repo.todayNow().entries.isEmpty())

        repo.restoreIntake(updated)
        assertEquals(350, repo.todayNow().drankMl)
    }

    @Test
    fun statsUsesHistoricalGoalSnapshotAndGroupsByDay() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, goalOverrideMl = 2000, onboarded = true))
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val (yStart, _) = dayBoundsMs(yesterday, zone)
        val (tStart, _) = dayBoundsMs(today, zone)

        // Dünün hedefi 2750 ml olarak kaydedilmiş olsun, bugün ayar 2000 ml
        repo.recordGoal(yesterday, 2750)
        repo.recordGoal(today, 2000)
        repo.addIntake(2800, SOURCE_APP, atMs = yStart + 12 * 3600_000L)
        repo.addIntake(1000, SOURCE_APP, atMs = tStart + 9 * 3600_000L)

        val stats = repo.stats(2).first()
        assertEquals(2, stats.size)
        assertEquals(yesterday, stats[0].day)
        assertEquals(2800, stats[0].ml)
        assertEquals(2750, stats[0].goalMl)
        assertTrue(stats[0].reached)

        assertEquals(today, stats[1].day)
        assertEquals(1000, stats[1].ml)
        assertEquals(2000, stats[1].goalMl)
    }

    @Test
    fun exportAndImportBackupIsIdempotent() = runBlocking {
        repo.saveSettings(Settings(weightKg = 80, cupMl = 250, onboarded = true))
        val (tStart, _) = dayBoundsMs(LocalDate.now(zone), zone)
        repo.addIntake(250, SOURCE_APP, atMs = tStart + 8 * 3600_000L)
        repo.recordGoal(LocalDate.now(zone), 2500)

        val backup = repo.exportData()
        // Aynı yedeği iki kez içeri aktarmak kayıtları çoğaltmamalı
        assertEquals(0, repo.importData(backup))
        assertEquals(1, db.intake().all().size)
    }

    @Test
    fun addIntakeForDayRecordsPastDayAndRejectsFuture() = runBlocking {
        repo.saveSettings(Settings(weightKg = 80, onboarded = true))
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)
        val nowMs = dayBoundsMs(today, zone).first + 14 * 3600_000L

        assertEquals(-1L, repo.addIntakeForDay(tomorrow, 300, 10 * 60, nowMs = nowMs))
        val id = repo.addIntakeForDay(yesterday, 400, 15 * 60, nowMs = nowMs)
        assertTrue(id > 0L)

        val stats = repo.stats(2, today).first()
        assertEquals(400, stats[0].ml)
        assertEquals(0, stats[1].ml)
    }

    @Test
    fun addIntakeRejectsWhenOverDailyCapAndAllowsExactCap() = runBlocking {
        repo.saveSettings(Settings(weightKg = 80, onboarded = true))
        val cap = repo.todayNow().capMl
        val (start, _) = dayBoundsMs(LocalDate.now(zone), zone)

        assertTrue(repo.addIntake(cap - 300, atMs = start + 3600_000L) > 0L)
        assertEquals(ADD_OVER_CAP, repo.addIntake(301, atMs = start + 2 * 3600_000L)) // kısmi ekleme yok
        assertEquals(cap - 300, repo.todayNow().drankMl)
        assertTrue(repo.addIntake(300, atMs = start + 3 * 3600_000L) > 0L) // tam sınır
        assertEquals(cap, repo.todayNow().drankMl)
        assertEquals(ADD_OVER_CAP, repo.addIntake(1))
        assertEquals(-1L, repo.addIntake(0)) // geçersiz miktar ayrı kod
    }

    @Test
    fun pastDayUsesThatDaysGoalSnapshot() = runBlocking {
        repo.saveSettings(Settings(weightKg = 80, onboarded = true))
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)
        val nowMs = dayBoundsMs(today, zone).first + 14 * 3600_000L
        repo.recordGoal(yesterday, 1500) // dünün hedefi 1500 → sınır 3000
        assertEquals(3000, repo.capMlForDay(yesterday))

        assertTrue(repo.addIntakeForDay(yesterday, 2800, 10 * 60, nowMs = nowMs) > 0L)
        assertEquals(ADD_OVER_CAP, repo.addIntakeForDay(yesterday, 201, 11 * 60, nowMs = nowMs))
        assertTrue(repo.addIntakeForDay(yesterday, 200, 12 * 60, nowMs = nowMs) > 0L)
        // bugünün sınırı dünden bağımsız
        assertTrue(repo.addIntakeForDay(today, 500, 8 * 60, nowMs = nowMs) > 0L)
    }

    @Test
    fun editCannotPushDayOverCapButMayShrink() = runBlocking {
        repo.saveSettings(Settings(weightKg = 80, onboarded = true))
        val cap = repo.todayNow().capMl
        val (start, _) = dayBoundsMs(LocalDate.now(zone), zone)
        val a = repo.addIntake(cap - 500, atMs = start + 3600_000L)
        val b = repo.addIntake(500, atMs = start + 2 * 3600_000L)
        assertTrue(a > 0L && b > 0L)

        assertEquals(WriteResult.OVER_CAP, repo.updateIntake(b, 501, start + 2 * 3600_000L))
        assertEquals(500, db.intake().byId(b)!!.ml)
        assertEquals(WriteResult.OK, repo.updateIntake(b, 500, start + 2 * 3600_000L + 60_000L)) // aynı miktar, sadece saat
        assertEquals(WriteResult.OK, repo.updateIntake(b, 100, start + 2 * 3600_000L))
        assertEquals(WriteResult.OK, repo.updateIntake(b, 500, start + 2 * 3600_000L)) // tam sınıra geri
        assertEquals(WriteResult.INVALID, repo.updateIntake(b, 0, start))
    }

    @Test
    fun restoringDeletedIntakeChecksCapAndCanBeRetried() = runBlocking {
        repo.saveSettings(Settings(goalOverrideMl = 1000, onboarded = true))
        val start = dayBoundsMs(LocalDate.now(zone), zone).first
        val id = repo.addIntake(500, atMs = start)
        val entry = requireNotNull(db.intake().byId(id))
        repo.deleteIntake(id)
        val replacement = repo.addIntake(2000, atMs = start + 1000)

        assertEquals(WriteResult.OVER_CAP, repo.restoreIntake(entry))
        assertEquals(2000, repo.todayNow().drankMl)
        repo.deleteIntake(replacement)
        assertEquals(WriteResult.OK, repo.restoreIntake(entry))
        assertEquals(WriteResult.OK, repo.restoreIntake(entry))
        assertEquals(listOf(entry), repo.todayNow().entries)
    }

    @Test
    fun weatherResultIsRejectedAfterLocationChanges() = runBlocking {
        val day = LocalDate.now(zone)
        val original = Settings(onboarded = true, lat = 41.0, lon = 29.0)
        repo.saveSettings(original)
        assertTrue(repo.saveTemperature(30.0, day, 41.0, 29.0))
        repo.saveSettings(original.copy(cupMl = 250))
        assertEquals(30.0, repo.settingsNow().tempToday(day))

        repo.saveSettings(original.copy(lat = 39.9, lon = 32.9))
        assertFalse(repo.saveTemperature(31.0, day, 41.0, 29.0))
        assertNull(repo.settingsNow().tempToday(day))
    }

    @Test
    fun beverageTypeIsStoredAndUpdated() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true, enableBeverages = true))
        val (start, _) = dayBoundsMs(LocalDate.now(zone), zone)
        val id = repo.addIntake(250, SOURCE_APP, start + 8 * 3600_000L, BEVERAGE_TEA)

        assertEquals(BEVERAGE_TEA, db.intake().byId(id)?.beverage)
        assertEquals(WriteResult.OK, repo.updateIntake(id, 250, start + 9 * 3600_000L, BEVERAGE_COFFEE))
        assertEquals(BEVERAGE_COFFEE, db.intake().byId(id)?.beverage)
    }

    @Test
    fun repositoryZoneProviderTracksTimezoneChanges() = runBlocking {
        var currentZone = ZoneId.of("UTC")
        val dynamicRepo = AbRepository(db, SettingsStore(ctx), { currentZone })
        assertEquals(ZoneId.of("UTC"), dynamicRepo.zoneNow())

        currentZone = ZoneId.of("Europe/Istanbul")
        assertEquals(ZoneId.of("Europe/Istanbul"), dynamicRepo.zoneNow())

        val ms = Instant.parse("2026-12-11T22:30:00Z").toEpochMilli()
        val utcDay = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
        val istanbulDay = Instant.ofEpochMilli(ms).atZone(dynamicRepo.zoneNow()).toLocalDate()
        assertEquals(LocalDate.of(2026, 12, 12), istanbulDay)
        assertEquals(LocalDate.of(2026, 12, 11), utcDay)
    }

    @Test
    fun addIntakeSanitizesSourceAndBeverageRanges() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val start = dayBoundsMs(LocalDate.now(zone), zone).first
        val t1 = start + 1 * 3600_000L
        val t2 = start + 2 * 3600_000L
        val t3 = start + 3 * 3600_000L
        val t4 = start + 4 * 3600_000L
        val t5 = start + 5 * 3600_000L
        repo.addIntake(10, source = -1, atMs = t1, beverage = BEVERAGE_TEA)
        repo.addIntake(10, source = 4, atMs = t2, beverage = BEVERAGE_SPARKLING)
        repo.addIntake(10, source = SOURCE_TILE, atMs = t3, beverage = -5)
        repo.addIntake(10, source = SOURCE_WIDGET, atMs = t4, beverage = 99)
        repo.addIntake(10, source = SOURCE_TILE, atMs = t5, beverage = BEVERAGE_SPARKLING)
        val byAt = db.intake().all().associateBy { it.atMs }
        assertEquals(SOURCE_APP, byAt[t1]!!.source)
        assertEquals(BEVERAGE_TEA, byAt[t1]!!.beverage)
        assertEquals(SOURCE_APP, byAt[t2]!!.source)
        assertEquals(BEVERAGE_SPARKLING, byAt[t2]!!.beverage)
        assertEquals(SOURCE_TILE, byAt[t3]!!.source)
        assertEquals(BEVERAGE_WATER, byAt[t3]!!.beverage)
        assertEquals(SOURCE_WIDGET, byAt[t4]!!.source)
        assertEquals(BEVERAGE_WATER, byAt[t4]!!.beverage)
        assertEquals(SOURCE_TILE, byAt[t5]!!.source)
        assertEquals(BEVERAGE_SPARKLING, byAt[t5]!!.beverage)
    }

    @Test
    fun restoreIntakeSanitizesSourceAndBeverageRanges() = runBlocking {
        repo.saveSettings(Settings(weightKg = 70, onboarded = true))
        val start = dayBoundsMs(LocalDate.now(zone), zone).first
        val atMs = start + 1 * 3600_000L
        val id = repo.addIntake(100, source = SOURCE_APP, atMs = atMs, beverage = BEVERAGE_WATER)
        val original = requireNotNull(db.intake().byId(id))

        repo.deleteIntake(id)
        assertEquals(WriteResult.OK, repo.restoreIntake(original.copy(source = 99, beverage = -5)))
        val restored = requireNotNull(db.intake().byId(id))
        assertEquals(SOURCE_APP, restored.source)
        assertEquals(BEVERAGE_WATER, restored.beverage)

        repo.deleteIntake(id)
        assertEquals(WriteResult.OK, repo.restoreIntake(original.copy(source = SOURCE_TILE, beverage = BEVERAGE_COFFEE)))
        val restoredValid = requireNotNull(db.intake().byId(id))
        assertEquals(SOURCE_TILE, restoredValid.source)
        assertEquals(BEVERAGE_COFFEE, restoredValid.beverage)
    }
}
