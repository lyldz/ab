package com.lyldz.ab.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process

/** Kullanım olayı: [type] `UsageEvents.Event` değeridir (1 = ön plana geçti, 2/23 = arka plana geçti/durdu). */
data class UsageEventRecord(val pkg: String, val type: Int, val cls: String? = null)

private const val EVENT_FOREGROUND = 1
private const val EVENT_BACKGROUND = 2
private const val EVENT_STOPPED = 23

/** Olaylar zaman sırasıyla verilir; son ön plana geçen paket, sonradan arka plana geçmediyse ön plandadır. */
fun resolveForeground(events: List<UsageEventRecord>): String? {
    var current: String? = null
    var currentCls: String? = null
    for (e in events) {
        when (e.type) {
            EVENT_FOREGROUND -> { current = e.pkg; currentCls = e.cls }
            // olay activity düzeyindedir: aynı uygulamanın başka activity'si öndeyken eskisinin durması paketi silmez
            EVENT_BACKGROUND, EVENT_STOPPED -> if (e.pkg == current && (e.cls == null || currentCls == null || e.cls == currentCls)) {
                current = null
                currentCls = null
            }
        }
    }
    return current
}

/** Ön plan uygulamasını bulur; kullanım erişimi yoksa ya da okunamazsa [currentPackage] null döner. */
interface ForegroundApp {
    fun hasAccess(): Boolean
    fun currentPackage(nowMs: Long): String?
}

/**
 * [UsageStatsManager] ile okur. Sürekli aynı uygulamada kalınırsa (ör. uzun navigasyon) yeni olay üretilmez; bu yüzden
 * pencere dar tutulmaz ([LOOKBACK_MS]).
 */
class UsageStatsForegroundApp(private val context: Context) : ForegroundApp {
    override fun hasAccess(): Boolean = hasUsageAccess(context)

    override fun currentPackage(nowMs: Long): String? {
        if (!hasAccess()) return null
        return runCatching {
            val usm = context.getSystemService(UsageStatsManager::class.java) ?: return null
            val events = usm.queryEvents(nowMs - LOOKBACK_MS, nowMs) ?: return null
            val list = ArrayList<UsageEventRecord>()
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                val pkg = e.packageName ?: continue
                list.add(UsageEventRecord(pkg, e.eventType, e.className))
            }
            resolveForeground(list)
        }.getOrNull()
    }

    private companion object {
        const val LOOKBACK_MS = 6 * 60 * 60_000L
    }
}

/** Kullanım erişimi (PACKAGE_USAGE_STATS) izni verilmiş mi? */
fun hasUsageAccess(context: Context): Boolean = runCatching {
    val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    } else {
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    }
    if (mode == AppOpsManager.MODE_DEFAULT) {
        context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
    } else {
        mode == AppOpsManager.MODE_ALLOWED
    }
}.getOrDefault(false)
