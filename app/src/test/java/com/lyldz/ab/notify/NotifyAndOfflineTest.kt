package com.lyldz.ab.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.lyldz.ab.core.LockFire
import com.lyldz.ab.core.LockMode
import android.content.Intent
import android.net.ConnectivityManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import java.time.LocalDate
import java.time.ZoneId

/**
 * AndroidManifest DATE_CHANGED receiver kaydı, Android 13+ POST_NOTIFICATIONS izni
 * ve çevrimdışı (ağ yokken) alarm/hava durumu güvenilirliği testleri.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NotifyAndOfflineTest {
    private lateinit var ctx: Application
    private lateinit var db: AbDb
    private lateinit var repo: AbRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AbDb::class.java).allowMainThreadQueries().build()
        repo = AbRepository(db.intake(), SettingsStore(ctx), ZoneId.of("UTC"))
    }

    @After
    fun tearDown() {
        runBlocking { SettingsStore(ctx).resetToDefaults(keepOnboarded = false) } // DataStore testler arasında paylaşılır
        db.close()
    }

    @Test
    fun manifestRegistersSystemEventsReceiverForDateChanged() {
        val receivers = ctx.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_DATE_CHANGED), 0)
        assertTrue(
            "SystemEventsReceiver must handle ACTION_DATE_CHANGED in AndroidManifest.xml",
            receivers.any { it.activityInfo.name == SystemEventsReceiver::class.java.name },
        )
        assertTrue(Intent.ACTION_DATE_CHANGED in SystemEventsReceiver.SUPPORTED_SYSTEM_ACTIONS)
        assertTrue(Intent.ACTION_BOOT_COMPLETED in SystemEventsReceiver.SUPPORTED_SYSTEM_ACTIONS)
        assertTrue(Intent.ACTION_TIME_CHANGED in SystemEventsReceiver.SUPPORTED_SYSTEM_ACTIONS)
        assertTrue(Intent.ACTION_TIMEZONE_CHANGED in SystemEventsReceiver.SUPPORTED_SYSTEM_ACTIONS)
        assertTrue(Intent.ACTION_MY_PACKAGE_REPLACED in SystemEventsReceiver.SUPPORTED_SYSTEM_ACTIONS)
    }

    @Test
    fun notifierChecksPostNotificationsPermissionOnApi33Plus() {
        val appShadow = shadowOf(ctx)
        appShadow.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(Notifier.hasPermission(ctx))

        appShadow.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(Notifier.hasPermission(ctx))
    }

    @Test
    fun refreshWeatherSkipsCleanlyWhenOfflineAndDoesNotMarkTempDay() = runBlocking {
        repo.saveSettings(
            Settings(
                onboarded = true,
                useWeather = true,
                lat = 41.0,
                lon = 29.0,
                tempC = null,
                tempDay = null,
            ),
        )
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(cm).setDefaultNetworkActive(false)
        shadowOf(cm).setActiveNetworkInfo(null)
        shadowOf(cm).clearAllNetworks()

        val reminders = Reminders(ctx, repo)
        val extra = reminders.refreshWeather(ZoneId.of("UTC"))
        assertNull(extra)
        assertNull(repo.settingsNow().tempDay)
    }

    @Test
    fun onMorningAndRescheduleWorkOfflineAndRecordDailyGoal() = runBlocking {
        val zone = ZoneId.of("UTC")
        repo.saveSettings(
            Settings(
                weightKg = 70,
                onboarded = true,
                useWeather = true,
                lat = 41.0,
                lon = 29.0,
            ),
        )
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(cm).clearAllNetworks()

        val reminders = Reminders(ctx, repo)
        reminders.onMorning(zone)

        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        assertNotNull(shadowOf(am).nextScheduledAlarm)

        val todayStr = LocalDate.now(zone).toString()
        val goals = db.intake().allGoals()
        assertTrue(goals.any { it.day == todayStr && it.goalMl == repo.todayNow().goalMl })
        assertEquals(null, repo.settingsNow().tempDay)
    }

    private class RecordingPresenter : LockPresenter {
        val fires = mutableListOf<LockFire>()
        override suspend fun present(context: Context, fire: LockFire) {
            fires += fire
        }
    }

    private fun lockNotification() = shadowOf(ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotification(LOCK_NOTIF_ID)

    @Test
    @Config(sdk = [34])
    fun showLockFallsBackToHeadsUpWithoutFullScreenPermission() {
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // Robolectric'te Android 14 tam ekran izni varsayılan olarak verilmemiş sayılır
        assertFalse(nm.canUseFullScreenIntent())

        Notifier.showLock(ctx, "3 saattir su içmedin", cupMl = 250)

        val n = lockNotification()
        assertNotNull(n)
        assertNull(n.fullScreenIntent)
        assertNotNull(n.contentIntent)
        assertEquals(1, n.actions.size)
        assertEquals(LOCK_CHANNEL_ID, n.channelId)
    }

    @Test
    @Config(sdk = [33])
    fun showLockAttachesFullScreenIntentWhenAllowed() {
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        Notifier.showLock(ctx, "text", cupMl = 250)
        assertNotNull(lockNotification().fullScreenIntent)

        Notifier.showLock(ctx, "text", cupMl = 250, allowFullScreen = false) // uygulama ön planda
        assertNull(lockNotification().fullScreenIntent)
    }

    @Test
    fun showLockWithoutNotificationPermissionPostsNothing() {
        shadowOf(ctx).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notifier.showLock(ctx, "text", cupMl = 250)
        assertNull(lockNotification())
    }

    @Test
    fun lockFireDuringCallIsRetriedWithoutSpendingQuota() = runBlocking {
        val zone = ZoneId.of("UTC")
        val day = LocalDate.of(2031, 3, 3)
        val noon = day.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
        repo.saveSettings(Settings(weightKg = 70, onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.FULLSCREEN))
        val presenter = RecordingPresenter()
        val reminders = Reminders(ctx, repo, presenter) { noon }
        val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        audio.mode = AudioManager.MODE_IN_CALL
        reminders.onLockFire(zone)
        assertTrue(presenter.fires.isEmpty())
        assertEquals(noon + LOCK_CALL_RETRY_MS, shadowOf(am).nextScheduledAlarm?.triggerAtTime)
        assertTrue("kilit hâlâ zamanı gelmiş olmalı", repo.nextLockAtMs(noon, zone)!! <= noon)

        audio.mode = AudioManager.MODE_NORMAL
        reminders.onLockFire(zone)
        assertEquals(1, presenter.fires.size)
        assertEquals(1, presenter.fires.single().shownToday)
    }

    private class FakeEnv(
        var screenOn: Boolean = true,
        var keyguard: Boolean = false,
        var pkg: String? = null,
    ) : LockEnvironment {
        override fun isInCall() = false
        override fun isScreenOn() = screenOn
        override fun isKeyguardLocked() = keyguard
        override fun foregroundPackage(nowMs: Long) = pkg
        override fun protectedPackages() = com.lyldz.ab.core.PROTECTED_PACKAGES
    }

    @Test
    fun overlayLockIsDeferredWithoutSpendingQuotaThenShownWhenClear() = runBlocking {
        val zone = ZoneId.of("UTC")
        val noon = LocalDate.of(2031, 3, 4).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
        repo.saveSettings(
            Settings(weightKg = 70, onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.OVERLAY, lockWhitelist = setOf("com.example.notes")),
        )
        val presenter = RecordingPresenter()
        val env = FakeEnv()
        val reminders = Reminders(ctx, repo, presenter, env) { noon }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        for (setup in listOf<() -> Unit>({ env.screenOn = false }, { env.screenOn = true; env.keyguard = true }, { env.keyguard = false; env.pkg = "com.example.notes" }, { env.pkg = "com.waze" })) {
            setup()
            reminders.onLockFire(zone)
            assertTrue(presenter.fires.isEmpty())
            assertEquals(noon + LOCK_CALL_RETRY_MS, shadowOf(am).nextScheduledAlarm?.triggerAtTime)
            assertTrue(repo.nextLockAtMs(noon, zone)!! <= noon)
        }
        env.pkg = null // kullanım erişimi yok / başka uygulama: filtre uygulanmaz
        reminders.onLockFire(zone)
        assertEquals(1, presenter.fires.size)
    }

    @Test
    fun softModeIgnoresScreenAndForegroundChecksButOverlayModeDefersEvenWithoutPermission() = runBlocking {
        val zone = ZoneId.of("UTC")
        val noon = LocalDate.of(2031, 3, 6).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
        repo.saveSettings(Settings(weightKg = 70, onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.OVERLAY))
        val presenter = RecordingPresenter()
        Reminders(ctx, repo, presenter, FakeEnv(screenOn = false)) { noon }.onLockFire(zone)
        assertTrue(presenter.fires.isEmpty()) // katman izni olmasa da seçili mod OVERLAY: kota harcanmadan ertelenir

        repo.saveSettings(Settings(weightKg = 70, onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.FULLSCREEN))
        Reminders(ctx, repo, presenter, FakeEnv(screenOn = false)) { noon }.onLockFire(zone)
        assertEquals(1, presenter.fires.size) // FULLSCREEN: #95 davranışı
    }

    @Test
    fun overlayStartFailureFallsBackToFullScreenPresenter() = runBlocking {
        val zone = ZoneId.of("UTC")
        repo.saveSettings(Settings(weightKg = 70, onboarded = true, lockMode = LockMode.OVERLAY, cupMl = 250))
        shadowOf(ctx).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val fire = LockFire(LockMode.OVERLAY, 1, 1, com.lyldz.ab.core.LockPolicy())
        var started = 0
        FullScreenLockPresenter(repo, startOverlay = { _, _ -> started++; false }).present(ctx, fire)
        assertEquals(1, started)
        assertNotNull(lockNotification()) // katman başlamadı: tam ekran bildirim
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        FullScreenLockPresenter(repo, startOverlay = { _, _ -> started++; true }).present(ctx, fire)
        assertEquals(2, started)
        assertNull(lockNotification()) // katman başladı: bildirim yok
    }

    @Test
    fun lockFireWithModeOffShowsNothing() = runBlocking {
        val zone = ZoneId.of("UTC")
        val noon = LocalDate.of(2031, 3, 5).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
        repo.saveSettings(Settings(weightKg = 70, onboarded = true, windowStartMin = 420, windowEndMin = 1260, lockMode = LockMode.OFF))
        val presenter = RecordingPresenter()
        Reminders(ctx, repo, presenter) { noon }.onLockFire(zone)
        assertTrue(presenter.fires.isEmpty())
    }
}
