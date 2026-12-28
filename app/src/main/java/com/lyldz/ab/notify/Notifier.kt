package com.lyldz.ab.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.lyldz.ab.MainActivity
import com.lyldz.ab.R
import com.lyldz.ab.core.LiveProgress
import com.lyldz.ab.ui.UNIT_ML
import com.lyldz.ab.ui.fmtVol
import java.util.Locale

const val CHANNEL_ID = "reminders"
const val STATUS_CHANNEL_ID = "status_live"
const val NOTIF_ID = 1
const val ACTION_ADD = "com.lyldz.ab.ADD"
const val ACTION_FIRE = "com.lyldz.ab.FIRE"
const val ACTION_MORNING = "com.lyldz.ab.MORNING"
const val GOAL_CHANNEL_ID = "goal_updates"
const val GOAL_NOTIF_ID = 2
const val EXTRA_ML = "ml"
const val EXTRA_NOTIFY = "notify"
const val KEY_TEXT = "ml_text"

object Notifier {
    private const val EXTRA_STATUS_NOTIFICATION = "com.lyldz.ab.STATUS_NOTIFICATION"
    private const val TEST_NOTIFICATION_ID = 3
    fun createChannel(ctx: Context) {
        val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(lctx.getString(R.string.channel_name))
                .build(),
        )
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(STATUS_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(lctx.getString(R.string.status_channel_name))
                .setShowBadge(false)
                .setVibrationEnabled(false)
                .setSound(null, null)
                .build(),
        )
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(GOAL_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(lctx.getString(R.string.goal_channel_name))
                .build(),
        )
    }

    /** Android 13+ POST_NOTIFICATIONS izni ve sistem bildirim anahtarı birlikte açık mı? */
    fun hasPermission(ctx: Context): Boolean {
        val runtimeOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return runtimeOk && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    /**
     * Android bir bildirimde en fazla 3 düğme gösterir: önerilen miktar (plan yoksa bardak), 500 (ilki 500 ise 1000) ve
     * uygulamayı açmadan miktar yazılan "Özel" satır içi giriş.
     */
    @SuppressLint("MissingPermission") // hasPermission() Android 13+ izni ve bildirim anahtarını kapsar
    fun show(
        ctx: Context,
        title: String,
        text: String,
        drankMl: Int,
        goalMl: Int,
        firstMl: Int,
        quiet: Boolean = false,
        secondMl: Int = 500,
        unit: Int = UNIT_ML,
        status: Boolean = quiet,
        nextReminderAtMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!hasPermission(ctx)) return
        createChannel(ctx)
        val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(ctx)
        val nm = NotificationManagerCompat.from(ctx)

        val open = openMainPendingIntent(ctx)
        val second = if (firstMl == secondMl) (if (secondMl == 1000) 500 else 1000) else secondMl
        val customPi = PendingIntent.getBroadcast(
            ctx, 3, addIntent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE, // RemoteInput mutable ister
        )
        val safeGoal = goalMl.coerceAtLeast(1)

        if (status && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val live = runCatching {
                val locales = lctx.resources.configuration.locales
                val locale = if (locales.isEmpty) Locale.getDefault() else locales[0]
                val progress = LiveProgress.compute(drankMl, safeGoal)
                val chip = LiveProgress.shortChipText(drankMl, safeGoal, locale)
                LiveProgressNotification.build(
                    context = ctx,
                    channelId = STATUS_CHANNEL_ID,
                    title = title,
                    text = text,
                    shortChipText = chip,
                    progress = progress,
                    contentIntent = open,
                    firstAction = LiveProgressNotification.QuickAction("+${fmtVol(firstMl, unit)}", addPendingIntent(ctx, 1, firstMl)),
                    secondAction = LiveProgressNotification.QuickAction("+${fmtVol(second, unit)}", addPendingIntent(ctx, 2, second)),
                    customLabel = lctx.getString(R.string.notif_custom),
                    customHint = lctx.getString(R.string.notif_custom_hint),
                    customPendingIntent = customPi,
                    extras = Bundle().apply { putBoolean(EXTRA_STATUS_NOTIFICATION, true) },
                    nextReminderAtMs = nextReminderAtMs,
                    nowMs = nowMs,
                )
            }.getOrNull()
            if (live != null) {
                nm.notify(NOTIF_ID, live)
                return
            }
        }

        val custom = RemoteInput.Builder(KEY_TEXT).setLabel(lctx.getString(R.string.notif_custom_hint)).build()
        val channelId = if (status) STATUS_CHANNEL_ID else CHANNEL_ID
        val n = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_ab)
            .setContentTitle(title)
            .setContentText(text)
            .setSilent(quiet)
            .setOnlyAlertOnce(quiet) // güncellemede ses/titreşim tekrar etmez
            .addExtras(Bundle().apply { putBoolean(EXTRA_STATUS_NOTIFICATION, status) })
            .setProgress(safeGoal, drankMl.coerceIn(0, safeGoal), false)
            .setCategory(if (status) NotificationCompat.CATEGORY_PROGRESS else NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setOngoing(status)
            .setAutoCancel(!status)
            .addAction(addAction(ctx, 1, firstMl, unit))
            .addAction(addAction(ctx, 2, second, unit))
            .addAction(
                NotificationCompat.Action.Builder(0, lctx.getString(R.string.notif_custom), customPi)
                    .addRemoteInput(custom)
                    .build(),
            )
            .build()
        nm.notify(NOTIF_ID, n)
    }

    /** Sabah sıcaklığı hedefi yükselttiyse bir kez haber verir. */
    @SuppressLint("MissingPermission") // hasPermission() Android 13+ izni ve bildirim anahtarını kapsar
    fun showWeather(ctx: Context, tempC: Int, goalMl: Int, extraMl: Int, unit: Int = UNIT_ML) {
        if (!hasPermission(ctx)) return
        val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val open = openMainPendingIntent(ctx)
        nm.notify(
            GOAL_NOTIF_ID,
            NotificationCompat.Builder(ctx, GOAL_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_ab)
                .setContentTitle(lctx.getString(R.string.weather_notif_title, tempC.toString()))
                .setContentText(lctx.getString(R.string.weather_notif_text_vol, fmtVol(goalMl, unit), fmtVol(extraMl, unit)))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Aktif hatırlatma bildirimini kaldırır (ör. hatırlatmalar kapatıldığında). */
    fun cancel(ctx: Context) {
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIF_ID) }
    }

    /** Ayarlar'dan tek dokunuşla taze, sesli test bildirimi gönderir; izin yoksa false döner. */
    @SuppressLint("MissingPermission")
    fun showTest(ctx: Context): Boolean {
        if (!hasPermission(ctx)) return false
        val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        nm.cancel(TEST_NOTIFICATION_ID)
        nm.notify(
            TEST_NOTIFICATION_ID,
            NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_ab)
                .setContentTitle(lctx.getString(R.string.notif_test_title))
                .setContentText(lctx.getString(R.string.notif_test_text))
                .setContentIntent(openMainPendingIntent(ctx))
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    /** Returns true for status, false for a timed reminder, or null when dismissed. */
    fun activeIsStatus(ctx: Context): Boolean? = runCatching {
        ctx.getSystemService(NotificationManager::class.java)?.activeNotifications
            ?.firstOrNull { it.id == NOTIF_ID }?.notification?.extras?.getBoolean(EXTRA_STATUS_NOTIFICATION)
    }.getOrNull()

    private fun openMainPendingIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx,
        0,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun addIntent(ctx: Context) =
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_ADD)

    private fun addPendingIntent(ctx: Context, code: Int, ml: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, addIntent(ctx).putExtra(EXTRA_ML, ml),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun addAction(ctx: Context, code: Int, ml: Int, unit: Int = UNIT_ML): NotificationCompat.Action =
        NotificationCompat.Action.Builder(0, "+${fmtVol(ml, unit)}", addPendingIntent(ctx, code, ml)).build()
}
