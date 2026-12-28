package com.lyldz.ab.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.lyldz.ab.AbApp
import com.lyldz.ab.data.ADD_OVER_CAP
import com.lyldz.ab.data.SOURCE_NOTIFICATION
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.lyldz.ab.core.AppZone

private fun BroadcastReceiver.async(context: Context, block: suspend (AbApp) -> Unit) {
    val app = context.applicationContext as? AbApp ?: return
    val result = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block(app)
        } catch (e: Exception) {
            Log.e("ab", "receiver failed", e) // arka planda çökme yerine günlüğe yaz
        } finally {
            result.finish()
        }
    }
}

/** Alarm ve bildirim düğmeleri; dışarıdan erişilemez. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> {
                val notify = intent.getBooleanExtra(EXTRA_NOTIFY, true)
                async(context) { it.reminders.onFire(notify) }
            }
            ACTION_MORNING -> async(context) { it.reminders.onMorning() }
            ACTION_ADD -> {
                val ml = intent.getIntExtra(EXTRA_ML, 0).takeIf { it > 0 }
                    ?: RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_TEXT)
                        ?.trim()?.toString()?.toIntOrNull()
                async(context) { app ->
                    if (ml != null && ml in 1..5000) {
                        if (app.addWater(ml, SOURCE_NOTIFICATION) == ADD_OVER_CAP) {
                            app.reminders.refreshNotification() // sınırda bildirim takılı kalmasın
                        }
                    } else {
                        app.reminders.reschedule()
                        app.reminders.refreshNotification()
                    }
                }
            }
        }
    }
}

internal fun rescheduleAfterSystemEvent(receiver: BroadcastReceiver, context: Context) {
    receiver.async(context) { app ->
        val zone = AppZone.current()
        app.reminders.reschedule(zone)
        app.reminders.refreshNotification(zone, force = app.repo.settingsNow().statusNotificationEnabled)
    }
}
