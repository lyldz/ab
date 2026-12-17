package com.lyldz.ab.notify

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.util.concurrent.TimeUnit

/** Sert kilit hizmetinin güvenli düşüş (FULLSCREEN) ve temizlik yolları. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LockOverlayServiceTest {
    private lateinit var app: Application

    private class FailingForegroundService : LockOverlayService() {
        override fun enterForeground(notification: Notification) {
            throw IllegalStateException("ForegroundServiceStartNotAllowedException")
        }
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        ShadowSettings.setCanDrawOverlays(false)
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(true)
    }

    private fun lockNotification() =
        shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotification(LOCK_NOTIF_ID)

    private fun awaitUntil(cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return true
            Thread.sleep(25)
        }
        return cond()
    }

    private fun <T : LockOverlayService> controller(service: T): ServiceController<T> =
        ServiceController.of(service, Intent(app, LockOverlayService::class.java)).create()

    @Test
    fun startIsRefusedWithoutOverlayPermissionAndAllowedWithIt() {
        ShadowSettings.setCanDrawOverlays(false)
        assertFalse(LockOverlayService.start(app, 5))
        assertNull(shadowOf(app).nextStartedService)

        ShadowSettings.setCanDrawOverlays(true)
        assertTrue(LockOverlayService.start(app, 5))
        assertNotNull(shadowOf(app).nextStartedService)
    }

    @Test
    fun foregroundStartFailureFallsBackToFullScreenAndStops() {
        ShadowSettings.setCanDrawOverlays(true)
        val service = FailingForegroundService()
        val c = controller(service).startCommand(0, 1)
        assertTrue("tam ekran bildirimi gösterilmeli", awaitUntil { lockNotification() != null })
        assertTrue(shadowOf(service).isStoppedBySelf)
        c.destroy()
        assertFalse(LockOverlayService.active)
    }

    @Test
    fun missingOverlayPermissionAfterStartFallsBackToFullScreenAndStops() {
        ShadowSettings.setCanDrawOverlays(false)
        val service = LockOverlayService()
        val c = controller(service).startCommand(0, 1)
        assertTrue(awaitUntil { lockNotification() != null })
        assertTrue(shadowOf(service).isStoppedBySelf)
        c.destroy()
        assertFalse(LockOverlayService.active)
    }

    @Test
    fun screenOffBeforeShowKeepsOverlayHiddenAndStopsAfterGiveUp() {
        ShadowSettings.setCanDrawOverlays(true)
        shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager).turnScreenOn(false)
        val service = LockOverlayService()
        val c = controller(service).startCommand(0, 1)
        assertTrue(awaitUntil { LockOverlayService.active })
        // veri yüklemesi eşzamansız: önce hizmet bekleme durumuna geçer, sonra 5 dk'lık bırakma zamanlayıcısı çalışır
        Thread.sleep(500)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(lockNotification())
        assertFalse(shadowOf(service).isStoppedBySelf)
        assertTrue(awaitUntil { shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MINUTES); shadowOf(service).isStoppedBySelf })
        c.destroy()
        assertFalse(LockOverlayService.active)
    }
}
