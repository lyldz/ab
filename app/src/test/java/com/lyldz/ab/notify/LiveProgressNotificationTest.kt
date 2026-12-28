package com.lyldz.ab.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.MainActivity
import com.lyldz.ab.core.LiveProgress
import com.lyldz.ab.data.AbDb
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.Settings
import com.lyldz.ab.data.SettingsStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@SuppressLint("NewApi")
class LiveProgressNotificationTest {
    private lateinit var ctx: Application
    private lateinit var db: AbDb
    private lateinit var repo: AbRepository
    private val utc = ZoneId.of("UTC")

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AbDb::class.java).allowMainThreadQueries().build()
        repo = AbRepository(db, SettingsStore(ctx), utc)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun dummyPi(code: Int): PendingIntent = PendingIntent.getActivity(
        ctx,
        code,
        Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    @Test
    fun buildWithFutureReminderUsesCountdownChronometerWithoutShortChipOrProgressCategory() {
        val nowMs = 1_798_450_000_000L
        val nextAtMs = nowMs + 45 * 60_000L

        val promoted = LiveProgressNotification.build(
            context = ctx,
            channelId = STATUS_CHANNEL_ID,
            title = "Tam tempodasın",
            text = "800 / 2.000 ml · Sonraki hatırlatma: 14:30",
            shortChipText = "%40",
            progress = LiveProgress.compute(800, 2000),
            contentIntent = dummyPi(10),
            firstAction = LiveProgressNotification.QuickAction("+200 ml", dummyPi(11)),
            secondAction = LiveProgressNotification.QuickAction("+500 ml", dummyPi(12)),
            customLabel = "Özel",
            customHint = "ml",
            customPendingIntent = dummyPi(13),
            extras = Bundle(),
            nextReminderAtMs = nextAtMs,
            nowMs = nowMs,
            promote = true,
        )

        assertTrue(promoted.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(promoted.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(promoted.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
        assertEquals(nextAtMs, promoted.`when`)
        assertNull(promoted.shortCriticalText)
        assertNull(promoted.category)
        assertTrue(promoted.extras.getBoolean(LiveProgressNotification.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertTrue((promoted.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(0, promoted.flags and Notification.FLAG_AUTO_CANCEL)
        assertEquals(3, promoted.actions?.size)
        assertNotNull(promoted.actions?.last()?.remoteInputs?.singleOrNull())

        val unpromoted = LiveProgressNotification.build(
            context = ctx,
            channelId = STATUS_CHANNEL_ID,
            title = "Tam tempodasın",
            text = "800 / 2.000 ml",
            shortChipText = "%40",
            progress = LiveProgress.compute(800, 2000),
            contentIntent = dummyPi(10),
            firstAction = LiveProgressNotification.QuickAction("+200 ml", dummyPi(11)),
            secondAction = LiveProgressNotification.QuickAction("+500 ml", dummyPi(12)),
            customLabel = "Özel",
            customHint = "ml",
            customPendingIntent = dummyPi(13),
            extras = Bundle(),
            nextReminderAtMs = nextAtMs,
            nowMs = nowMs,
            promote = false,
        )
        assertFalse(unpromoted.extras.getBoolean(LiveProgressNotification.EXTRA_REQUEST_PROMOTED_ONGOING))
    }

    @Test
    fun buildWithoutFutureReminderFallsBackToShortChipAndDisablesChronometer() {
        val nowMs = 1_798_450_000_000L

        for (candidate in listOf(null, nowMs, nowMs - 60_000L)) {
            val n = LiveProgressNotification.build(
                context = ctx,
                channelId = STATUS_CHANNEL_ID,
                title = "Bugünün hedefi tamam",
                text = "800 / 2.000 ml",
                shortChipText = "%40",
                progress = LiveProgress.compute(800, 2000),
                contentIntent = dummyPi(20),
                firstAction = LiveProgressNotification.QuickAction("+200 ml", dummyPi(21)),
                secondAction = LiveProgressNotification.QuickAction("+500 ml", dummyPi(22)),
                customLabel = "Özel",
                customHint = "ml",
                customPendingIntent = dummyPi(23),
                extras = Bundle(),
                nextReminderAtMs = candidate,
                nowMs = nowMs,
                promote = true,
            )

            assertFalse("Chronometer must be off for nextReminderAtMs=$candidate", n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse("CountDown must be off for nextReminderAtMs=$candidate", n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
            assertEquals("%40", n.shortCriticalText)
            assertNull(n.category)
            assertTrue(n.extras.getBoolean(LiveProgressNotification.EXTRA_REQUEST_PROMOTED_ONGOING))
        }
    }

    @Test
    fun refreshNotificationUpdatesCountdownOnIntakeAndFallsBackWhenGoalOrWindowEnds() = runBlocking {
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = ctx.getSystemService(NotificationManager::class.java)!!
        repo.saveSettings(
            Settings(
                onboarded = true,
                remindersEnabled = true,
                statusNotificationEnabled = true,
                windowStartMin = 6 * 60,
                windowEndMin = 20 * 60,
                customReminderIntervalMin = 60,
                goalOverrideMl = 2000,
                language = "tr",
            ),
        )
        val reminders = Reminders(ctx, repo)

        // 09:30'da içilmiş, şimdi 10:00:30 -> sonraki uyarı 10:30:00 (gelecekte)
        val drank0930 = ZonedDateTime.of(2026, 12, 28, 9, 30, 0, 0, utc).toInstant().toEpochMilli()
        val now1000 = ZonedDateTime.of(2026, 12, 28, 10, 0, 30, 0, utc)
        val expected1030 = ZonedDateTime.of(2026, 12, 28, 10, 30, 0, 0, utc).toInstant().toEpochMilli()
        repo.addIntake(400, atMs = drank0930)

        reminders.refreshNotification(zone = utc, force = true, now = now1000)
        val first = nm.activeNotifications.single { it.id == NOTIF_ID }.notification
        assertEquals(STATUS_CHANNEL_ID, first.channelId)
        assertTrue(first.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(first.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(expected1030, first.`when`)
        assertNull(first.shortCriticalText)
        assertNull(first.category)
        assertEquals(
            LiveProgressNotification.canPromote(ctx),
            first.extras.getBoolean(LiveProgressNotification.EXTRA_REQUEST_PROMOTED_ONGOING),
        )

        // 10:00:30'da yeni su içilince çıpa kayar -> sonraki uyarı 11:00:00
        repo.addIntake(200, atMs = now1000.toInstant().toEpochMilli())
        val expected1100 = ZonedDateTime.of(2026, 12, 28, 11, 0, 0, 0, utc).toInstant().toEpochMilli()
        reminders.refreshNotification(zone = utc, now = now1000)
        val shifted = nm.activeNotifications.single { it.id == NOTIF_ID }.notification
        assertTrue(shifted.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(shifted.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(expected1100, shifted.`when`)
        assertNull(shifted.shortCriticalText)

        val locales = ctx.resources.configuration.locales
        val locale = if (locales.isEmpty) Locale.getDefault() else locales[0]

        // Pencere bittiğinde (20:30) geri sayım kapanır ve %XX yedeğine düşer
        val afterWindow = ZonedDateTime.of(2026, 12, 28, 20, 30, 0, 0, utc)
        reminders.refreshNotification(zone = utc, now = afterWindow)
        val bedtime = nm.activeNotifications.single { it.id == NOTIF_ID }.notification
        assertFalse(bedtime.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(bedtime.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(LiveProgress.shortChipText(600, 2000, locale), bedtime.shortCriticalText)

        // Günlük hedef tamamlandığında da geri sayım kapanır ve %100 yedeğine düşer
        repo.addIntake(1400, atMs = now1000.toInstant().toEpochMilli())
        reminders.refreshNotification(zone = utc, now = now1000)
        val completed = nm.activeNotifications.single { it.id == NOTIF_ID }.notification
        assertFalse(completed.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(completed.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(LiveProgress.shortChipText(2000, 2000, locale), completed.shortCriticalText)
    }
}
