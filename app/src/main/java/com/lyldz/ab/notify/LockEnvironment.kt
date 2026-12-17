package com.lyldz.ab.notify

import android.app.KeyguardManager
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import com.lyldz.ab.core.PROTECTED_PACKAGES
import com.lyldz.ab.data.ForegroundApp
import com.lyldz.ab.data.UsageStatsForegroundApp

/** Kilit tetiğinde cihaz durumunu okur; her okuma hata verirse güvenli (kilidi engellemeyen) varsayılan döner. */
interface LockEnvironment {
    fun isInCall(): Boolean
    fun isScreenOn(): Boolean
    fun isKeyguardLocked(): Boolean
    fun canDrawOverlays(): Boolean
    /** Kullanım erişimi yoksa null: beyaz liste uygulanmaz. */
    fun foregroundPackage(nowMs: Long): String?
    fun protectedPackages(): Set<String>
}

class SystemLockEnvironment(
    private val context: Context,
    private val foreground: ForegroundApp = UsageStatsForegroundApp(context),
) : LockEnvironment {
    override fun isInCall(): Boolean = runCatching {
        val mode = context.getSystemService(AudioManager::class.java)?.mode
        mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
    }.getOrDefault(false)

    override fun isScreenOn(): Boolean =
        runCatching { context.getSystemService(PowerManager::class.java)?.isInteractive != false }.getOrDefault(true)

    override fun isKeyguardLocked(): Boolean =
        runCatching { context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)

    override fun canDrawOverlays(): Boolean = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)

    override fun foregroundPackage(nowMs: Long): String? = foreground.currentPackage(nowMs)

    override fun protectedPackages(): Set<String> {
        val dialer = runCatching { context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        return if (dialer.isNullOrBlank()) PROTECTED_PACKAGES else PROTECTED_PACKAGES + dialer
    }
}
