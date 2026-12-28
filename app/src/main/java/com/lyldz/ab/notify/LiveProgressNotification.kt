package com.lyldz.ab.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import com.lyldz.ab.R
import com.lyldz.ab.core.LiveWaterProgress

/**
 * Android 16 (API 36) Canlı Güncelleme ve Xiaomi HyperIsland bildirimi:
 * Notification.ProgressStyle + promoted ongoing + bir sonraki içme uyarısına canlı geri sayım kronometresi
 * (planlı gelecek uyarı yoksa güvenli %XX kısa çip yedeği).
 *
 * API < 36 cihazlar bu sınıfa girmez; Notifier içindeki standart NotificationCompat yolunu kullanır.
 * Üretim sırasında beklenmedik bir hata olursa Notifier aynı standart yola düşer.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
internal object LiveProgressNotification {

    internal const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    // Palette 2 (ui/theme/Theme.kt): Aqua1 -> Teal -> DeepTeal
    private const val COLOR_ACCENT = 0xFF22B8CF.toInt()
    private val SEGMENT_COLORS = intArrayOf(
        0xFF5CE1E6.toInt(),
        0xFF22B8CF.toInt(),
        0xFF0E7490.toInt(),
    )

    fun canPromote(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.canPostPromotedNotifications()
    }

    data class QuickAction(
        val label: String,
        val pendingIntent: PendingIntent,
    )

    fun build(
        context: Context,
        channelId: String,
        title: String,
        text: String,
        shortChipText: String,
        progress: LiveWaterProgress,
        contentIntent: PendingIntent,
        firstAction: QuickAction,
        secondAction: QuickAction,
        customLabel: String,
        customHint: String,
        customPendingIntent: PendingIntent,
        extras: Bundle,
        nextReminderAtMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
        promote: Boolean = canPromote(context),
    ): Notification {
        val styledSegments = progress.segments.mapIndexed { index, length ->
            val color = SEGMENT_COLORS[index.coerceAtMost(SEGMENT_COLORS.lastIndex)]
            Notification.ProgressStyle.Segment(length).setColor(color)
        }
        val style = Notification.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(styledSegments)
            .setProgress(progress.progress)

        val mergedExtras = Bundle(extras).apply {
            // API 36.0 Notification.Builder'da setter yok; platformun okuduğu extra doğrudan yazılır.
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, promote)
        }

        val icon = Icon.createWithResource(context, R.drawable.ic_stat_ab)
        val remoteInput = RemoteInput.Builder(KEY_TEXT)
            .setLabel(customHint)
            .build()

        // Fasıla ile uyumlu: HyperOS 3'te canlı geri sayım çipinin sol üst durum çubuğunda
        // görünmesini sağlamak için setCategory(CATEGORY_PROGRESS) ve setAutoCancel(false) eklenmez.
        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_ab)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(COLOR_ACCENT)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setStyle(style)
            .addExtras(mergedExtras)
            .addAction(Notification.Action.Builder(icon, firstAction.label, firstAction.pendingIntent).build())
            .addAction(Notification.Action.Builder(icon, secondAction.label, secondAction.pendingIntent).build())
            .addAction(
                Notification.Action.Builder(icon, customLabel, customPendingIntent)
                    .addRemoteInput(remoteInput)
                    .build(),
            )

        if (nextReminderAtMs != null && nextReminderAtMs > nowMs) {
            // Gelecekte planlı uyarı varsa statik kısa metin yerine canlı geri sayım kronometresi kullanılır.
            builder
                .setShowWhen(true)
                .setWhen(nextReminderAtMs)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            // Gelecekte planlı uyarı yoksa (hedef tamam, pencere dışı vb.) güvenli %XX kısa çipine dön.
            builder.setShortCriticalText(shortChipText)
        }

        return builder.build()
    }
}
