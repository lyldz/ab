package com.lyldz.ab.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.core.LockMode
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Su Kilidi teslim akışı: güncel veri doğrulaması, atomik kota/kademe, gün değişimi ve yedek dışı durum. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LockRepositoryTest {
    private val zone = ZoneId.of("UTC")
    private lateinit var ctx: Context
    private lateinit var db: AbDb
    private lateinit var store: SettingsStore
    private lateinit var repo: AbRepository
    private val h = 3_600_000L

    private fun at(d: LocalDate, hour: Int, min: Int = 0) =
        d.atStartOfDay(zone).plusHours(hour.toLong()).plusMinutes(min.toLong()).toInstant().toEpochMilli()

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AbDb::class.java).allowMainThreadQueries().build()
        store = SettingsStore(ctx)
        repo = AbRepository(db.intake(), store, zone)
        runBlocking { store.save(Settings(onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.FULLSCREEN, weightKg = 70)) }
    }

    @After fun tearDown() = db.close()

    @Test fun offModeSchedulesAndConsumesNothing() = runBlocking {
        val d = LocalDate.of(2031, 1, 6)
        store.save(repo.settingsNow().copy(lockMode = LockMode.OFF))
        assertNull(repo.nextLockAtMs(at(d, 11), zone))
        assertNull(repo.consumeLockFire(at(d, 11), zone))
        assertEquals(0, store.lockState(d, null).shown)
    }

    @Test fun disableLockTodayExhaustsQuotaOnlyForToday() = runBlocking {
        val d = LocalDate.of(2031, 2, 10)
        assertNotNull(repo.nextLockAtMs(at(d, 10), zone))
        assertTrue(repo.disableLockToday(at(d, 10), zone))
        assertEquals(12, store.lockState(d, null).shown)
        assertNull(repo.nextLockAtMs(at(d, 10), zone))
        assertNull(repo.consumeLockFire(at(d, 12), zone))
        assertNotNull(repo.nextLockAtMs(at(d.plusDays(1), 10), zone)) // ertesi gün sıfırlanır
    }

    @Test fun refundLockFireGivesBackQuotaAndTier() = runBlocking {
        val d = LocalDate.of(2031, 2, 11)
        val fire = repo.consumeLockFire(at(d, 10), zone)!!
        assertEquals(1, store.lockState(d, null).shown)
        assertTrue(repo.refundLockFire(at(d, 10), zone))
        assertEquals(0, store.lockState(d, null).shown)
        assertEquals(0, store.lockState(d, null).tier)
        assertTrue(fire.shownToday == 1)
        assertNotNull(repo.nextLockAtMs(at(d, 10), zone))
    }

    @Test fun duplicateDeliveryConsumesQuotaOnce() = runBlocking {
        val d = LocalDate.of(2031, 2, 3)
        val now = at(d, 10, 0)
        assertEquals(at(d, 10), repo.nextLockAtMs(now, zone))
        val pool = Executors.newFixedThreadPool(5)
        val futures = (1..5).map { pool.submit<Any?> { runBlocking { repo.consumeLockFire(now, zone) } } }
        val results = futures.map { it.get() }
        pool.shutdown()
        assertEquals(1, results.count { it != null })
        val st = store.lockState(d, null)
        assertEquals(1, st.shown)
        assertEquals(1, st.tier)
        assertEquals(at(d, 12), repo.nextLockAtMs(now, zone))
    }

    @Test fun staleAlarmAfterGoalIsReachedDoesNotConsume() = runBlocking {
        val d = LocalDate.of(2031, 3, 4)
        assertTrue(repo.addIntake(2000, atMs = at(d, 9)) > 0) // hedefi (1750) aşar
        assertNull(repo.consumeLockFire(at(d, 10, 1), zone))
        assertEquals(0, store.lockState(d, at(d, 9)).shown)
    }

    @Test fun newIntakeResetsOnlyTierAndReschedulesFromIt() = runBlocking {
        val d = LocalDate.of(2031, 4, 7)
        assertNotNull(repo.consumeLockFire(at(d, 10), zone))
        assertNotNull(repo.consumeLockFire(at(d, 12), zone))
        repo.addIntake(200, atMs = at(d, 12, 30))
        val st = store.lockState(d, at(d, 12, 30))
        assertEquals(2, st.shown)
        assertEquals(0, st.tier)
        assertEquals(at(d, 15, 30), repo.nextLockAtMs(at(d, 12, 40), zone))
    }

    @Test fun dayChangeResetsRuntimeStateOnEveryAccess() = runBlocking {
        val d = LocalDate.of(2031, 5, 5)
        assertNotNull(repo.consumeLockFire(at(d, 10), zone))
        assertEquals(1, store.lockState(d, null).shown)
        assertEquals(0, store.lockState(d.plusDays(1), null).shown)
        assertEquals(at(d.plusDays(1), 10), repo.nextLockAtMs(at(d.plusDays(1), 8), zone))
    }

    @Test fun lateFireDoesNotBurstConsecutiveLocks() = runBlocking {
        val d = LocalDate.of(2031, 6, 2)
        val now = at(d, 16)
        assertNotNull(repo.consumeLockFire(now, zone))
        assertNull(repo.consumeLockFire(now, zone))
        assertTrue(repo.nextLockAtMs(now, zone)!! > now)
    }

    @Test fun snoozeIsLimitedAndRetriggersAfterSnoozeMinutes() = runBlocking {
        val d = LocalDate.of(2031, 7, 7)
        assertNotNull(repo.consumeLockFire(at(d, 10), zone))
        assertTrue(repo.snoozeLock(at(d, 10, 1), zone))
        assertEquals(at(d, 10, 11), repo.nextLockAtMs(at(d, 10, 2), zone))
        assertNotNull(repo.consumeLockFire(at(d, 10, 11), zone))
        assertTrue(repo.snoozeLock(at(d, 10, 12), zone))
        assertNotNull(repo.consumeLockFire(at(d, 10, 22), zone))
        assertFalse(repo.snoozeLock(at(d, 10, 23), zone)) // günde en çok 2
    }

    @Test fun settingsResetAndBackupImportKeepRuntimeState() = runBlocking {
        val d = LocalDate.of(2031, 8, 4)
        assertNotNull(repo.consumeLockFire(at(d, 10), zone))
        repo.resetSettings()
        assertEquals(1, store.lockState(d, null).shown)
        assertEquals(LockMode.OFF, repo.settingsNow().lockMode)
        assertFalse(Backup.toJson(repo.exportData(), "t", 1L).contains("lock_"))
    }
}
