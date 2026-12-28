package com.lyldz.ab.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.lyldz.ab.R
import com.lyldz.ab.core.Plan
import com.lyldz.ab.core.atLocalMinute
import com.lyldz.ab.core.nextPlan
import com.lyldz.ab.core.paceMl
import com.lyldz.ab.core.roundTo10
import com.lyldz.ab.core.tempExtraMl
import androidx.glance.appwidget.updateAll
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.WeatherApi
import com.lyldz.ab.tile.AbTileService
import com.lyldz.ab.ui.fmtTime
import com.lyldz.ab.ui.fmtVol
import com.lyldz.ab.ui.fmtVolNum
import com.lyldz.ab.widget.AbWidget
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * Güncel gün durumu ve zamana göre sıradaki hatırlatma planını hesaplar.
 * Kurulum tamamlanmadıysa ya da hatırlatmalar kapalıysa null döner.
 */
internal fun computeNextPlan(now: ZonedDateTime, t: AbRepository.Today): Plan? {
    val s = t.settings
    if (!s.onboarded || !s.remindersEnabled) return null
    return nextPlan(
        now.hour * 60 + now.minute,
        s.windowStartMin,
        s.windowEndMin,
        t.goalMl,
        t.drankMl,
        s.reminderIntervalMin(),
        t.anchorMin,
        s.minReminderMl,
        s.maxReminderMl,
    )
}

/**
 * Verilen planın yerel saat dilimindeki tetiklenme anını (epoch ms) döndürür; plan yoksa null.
 */
internal fun reminderTriggerAtMs(now: ZonedDateTime, plan: Plan?): Long? {
    if (plan == null) return null
    return atLocalMinute(now.toLocalDate(), plan.nextAtMin, now.zone, now.offset)
        .toInstant()
        .toEpochMilli()
}

/**
 * Canlı durum bildirimi geri sayımı için bir sonraki içme uyarısının gelecekteki zamanını (epoch ms)
 * tek noktadan hesaplar. Hatırlatmalar kapalıysa, hedefe/üst sınıra ulaşıldıysa, pencere bittiyse ya da
 * hesaplanan zaman şu andan ileride değilse null döner (kronometre yerine %XX yedeği kullanılır).
 */
internal fun computeNextReminderAtMs(
    now: ZonedDateTime,
    t: AbRepository.Today,
    plan: Plan? = computeNextPlan(now, t),
): Long? {
    val triggerMs = reminderTriggerAtMs(now, plan) ?: return null
    return triggerMs.takeIf { it > now.toInstant().toEpochMilli() }
}

/**
 * Tek bir alarm tutar: sıradaki hatırlatma ya da (plan yoksa) yarının rutin başı.
 * shortcut: inexact setAndAllowWhileIdle, Doze'da dakikalar kayabilir; "tam zamanında"
 * ayarı (SCHEDULE_EXACT_ALARM) istenirse eklenir.
 */
class Reminders(private val context: Context, private val repo: AbRepository) {
    private val alarm: AlarmManager? = context.getSystemService(AlarmManager::class.java)
    private val alarmLock = Mutex()
    private val weatherLock = Mutex()

    private fun pending(notify: Boolean): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_NOTIFY, notify),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun morningPending(): PendingIntent = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_MORNING),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Android 12+'ta opsiyonel SCHEDULE_EXACT_ALARM izni verilmiş ve kullanıcı ayarı açıksa tam zamanında
     * alarm kurar; izin yoksa veya kapalıysa inexact setAndAllowWhileIdle'a düşer.
     */
    private fun scheduleAt(triggerMs: Long, pi: PendingIntent, preferExact: Boolean = true) {
        val am = alarm ?: return
        val safeMs = maxOf(triggerMs, System.currentTimeMillis() + 5_000L)
        val canExact = preferExact && (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
            )
        if (canExact) {
            runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeMs, pi) }
                .onFailure { runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeMs, pi) } }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeMs, pi) }
        }
    }

    /** Her gün rutin başında bir kez: sıcaklığı al. Sıradaki rutin başına kurulur. */
    private fun scheduleMorning(startMin: Int, now: ZonedDateTime, preferExact: Boolean) {
        val today = now.toLocalDate()
        val startToday = atLocalMinute(today, startMin, now.zone)
        val at = if (now.isBefore(startToday)) startToday else atLocalMinute(today.plusDays(1), startMin, now.zone)
        scheduleAt(at.toInstant().toEpochMilli(), morningPending(), preferExact)
    }

    /** Çevrimdışı durumda hava durumu isteğini zaman aşımı beklemeden atlamak için aktif ağ kontrolü. */
    private fun isNetworkAvailable(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    /**
     * Günde bir kez bugünün en yüksek sıcaklığını çeker (gün içinde tekrar çekmez). Çekildiyse
     * hava ekini (ml) döndürür; ayar kapalı, yer yok, bugün zaten alınmış ya da ağ yoksa null.
     * Başarısız olursa işaretlenmez; sonraki açılış ya da sabah alarmı yeniden dener.
     */
    suspend fun refreshWeather(zone: ZoneId = repo.zoneNow()): Int? = weatherLock.withLock {
        val s = repo.settingsNow()
        val lat = s.lat ?: return@withLock null
        val lon = s.lon ?: return@withLock null
        val today = LocalDate.now(zone)
        if (!s.useWeather || s.tempToday(today) != null || !isNetworkAvailable()) return@withLock null
        val timeout = minOf(s.networkTimeoutSec, s.backgroundWeatherTimeoutSec) * 1_000
        val t = withTimeoutOrNull(s.backgroundWeatherTimeoutSec * 1_000L) {
            WeatherApi.fetchMaxTemp(lat, lon, timeout)
        } ?: return@withLock null
        tempExtraMl(t).takeIf { repo.saveTemperature(t, today, lat, lon) }
    }

    suspend fun onMorning(zone: ZoneId = repo.zoneNow()) {
        reschedule(zone)
        val extra = refreshWeather(zone)
        if (extra == null) {
            refreshNotification(zone)
            return
        }
        val s = repo.settingsNow()
        val temp = s.tempC
        if (extra > 0 && s.onboarded && s.weatherNotificationEnabled && s.goalOverrideMl == null && temp != null) {
            Notifier.showWeather(context, temp.roundToInt(), repo.todayNow().goalMl, extra, s.unit)
        }
        reschedule(zone)
        refreshNotification(zone)
    }

    private suspend fun planNow(now: ZonedDateTime): Pair<AbRepository.Today, Plan?> {
        val t = repo.today(now.toLocalDate(), now.zone).first()
        return t to computeNextPlan(now, t)
    }

    /** Bir sonraki planlı içme uyarısının gelecekteki zamanını (epoch ms) verir; yoksa null. */
    suspend fun nextReminderAtMs(now: ZonedDateTime = ZonedDateTime.now(repo.zoneNow())): Long? {
        val (t, plan) = planNow(now)
        return computeNextReminderAtMs(now, t, plan)
    }

    /** Alarmı kurar ve widget ile Hızlı Ayarlar kutucuğunu tazeler; her veri değişiminden sonra bu çağrılır. */
    suspend fun reschedule(zone: ZoneId = repo.zoneNow()) {
        alarmLock.withLock { scheduleAlarm(zone) }
        runCatching { AbWidget().updateAll(context) }
        AbTileService.requestRefresh(context)
    }

    private suspend fun scheduleAlarm(zone: ZoneId) {
        val now = ZonedDateTime.now(zone)
        val (t, plan) = planNow(now)
        if (!t.settings.onboarded) {
            runCatching { alarm?.cancel(pending(true)) }
            runCatching { alarm?.cancel(morningPending()) }
            return
        }
        scheduleMorning(t.settings.windowStartMin, now, t.settings.preferExactAlarm)
        repo.ensureGoalRecorded(now.toLocalDate())
        if (!t.settings.remindersEnabled) {
            runCatching { alarm?.cancel(pending(true)) }
            Notifier.cancel(context)
            return
        }
        if (!t.settings.statusNotificationEnabled && Notifier.activeIsStatus(context) == true) {
            Notifier.cancel(context)
        }
        val triggerMs = reminderTriggerAtMs(now, plan)
        if (triggerMs != null) {
            scheduleAt(triggerMs, pending(true), t.settings.preferExactAlarm)
        } else {
            // hedef doldu ya da pencere bitti: yarın rutin başında ACTION_MORNING yeniden hesaplar
            runCatching { alarm?.cancel(pending(true)) }
        }
    }

    /**
     * Bildirimden, uygulamadan ya da widget'tan kayıt sonrası: bildirim hâlâ duruyorsa yerinde
     * kalır, ilerlemesi ve sıradaki hatırlatma saati güncellenir (yeniden ses çalmaz).
     */
    suspend fun refreshNotification(
        zone: ZoneId = repo.zoneNow(),
        force: Boolean = false,
        now: ZonedDateTime = ZonedDateTime.now(zone),
    ) {
        val activeIsStatus = Notifier.activeIsStatus(context)
        if (!force && activeIsStatus == null) return
        val (t, plan) = planNow(now)
        if (!t.settings.onboarded || !t.settings.remindersEnabled) {
            Notifier.cancel(context)
            return
        }
        val nowMin = now.hour * 60 + now.minute
        val inWindow = nowMin in t.settings.windowStartMin..t.settings.windowEndMin
        val unit = t.settings.unit
        val progress = "${fmtVolNum(t.drankMl, unit)} / ${fmtVol(t.goalMl, unit)}"
        val done = t.drankMl >= t.goalMl
        if (!t.settings.statusNotificationEnabled && (activeIsStatus != false || done || !inWindow)) {
            Notifier.cancel(context)
            return
        }
        val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(context)
        val title = when {
            done -> lctx.getString(R.string.notif_title_done)
            !inWindow -> lctx.getString(R.string.notif_title_idle)
            else -> paceTitle(t, nowMin, lctx)
        }
        val text = when {
            done -> progress
            plan != null -> lctx.getString(R.string.notif_text_after_vol, progress, fmtTime(plan.nextAtMin))
            else -> progress
        }
        val nextAtMs = computeNextReminderAtMs(now, t, plan)
        Notifier.show(
            context, title, text, t.drankMl, t.goalMl, plan?.amountMl ?: t.settings.cupMl,
            quiet = true, secondMl = t.settings.notifSecondActionMl, unit = unit,
            status = t.settings.statusNotificationEnabled || activeIsStatus != false,
            nextReminderAtMs = nextAtMs,
            nowMs = now.toInstant().toEpochMilli(),
        )
    }

    /** Bildirim başlığı: tempoya göre "X geridesin / ilerdesin / tam tempodasın" (ana ekranla aynı kural). */
    private fun paceTitle(t: AbRepository.Today, nowMin: Int, lctx: Context = com.lyldz.ab.ui.AppLocale.wrapContext(context)): String {
        val s = t.settings
        val diff = paceMl(t.goalMl, s.windowStartMin, s.windowEndMin, nowMin) - t.drankMl
        val tol = s.paceToleranceMl
        return when {
            diff >= tol && tol >= 0 && diff > 0 -> lctx.getString(R.string.pace_behind_vol, fmtVol(roundTo10(diff), s.unit))
            diff <= -tol && tol >= 0 && diff < 0 -> lctx.getString(R.string.pace_ahead_vol, fmtVol(roundTo10(-diff), s.unit))
            else -> lctx.getString(R.string.pace_on)
        }
    }

    suspend fun onFire(notify: Boolean, zone: ZoneId = repo.zoneNow()) {
        if (notify) {
            val now = ZonedDateTime.now(zone)
            val (t, plan) = planNow(now)
            // alarm erken/geç gelebilir; yalnızca zamanı gelmişse göster
            // 1 dk tolerans: saat ayarı ya da alarm kayması yüzünden dakika erken denk gelirse bildirim yutulmasın
            if (plan != null && plan.nextAtMin <= now.hour * 60 + now.minute + 1) {
                val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(context)
                val u = t.settings.unit
                val progress = "${fmtVolNum(t.drankMl, u)} / ${fmtVol(t.goalMl, u)}"
                val text = lctx.getString(R.string.notif_text_vol, fmtVol(plan.amountMl, u), progress)
                // önceki sessiz durum bildirimini kaldır ki yeni hatırlatma taze ses/titreşimle gelsin
                Notifier.cancel(context)
                Notifier.show(
                    context, paceTitle(t, now.hour * 60 + now.minute, lctx), text, t.drankMl, t.goalMl, plan.amountMl,
                    quiet = false, secondMl = t.settings.notifSecondActionMl, unit = u,
                )
                repo.markNotified(System.currentTimeMillis())
            }
        }
        reschedule(zone)
    }
}
