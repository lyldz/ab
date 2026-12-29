package com.lyldz.ab.data

import com.lyldz.ab.core.Activity
import com.lyldz.ab.core.MAX_MANUAL_GOAL_ML
import com.lyldz.ab.core.MAX_WEIGHT_KG
import com.lyldz.ab.core.MIN_MANUAL_GOAL_ML
import com.lyldz.ab.core.MIN_WEIGHT_KG
import com.lyldz.ab.core.isValidCupMl
import com.lyldz.ab.ui.DropletStyle
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

data class BackupData(val intakes: List<Intake>, val goals: List<DayGoal>, val settings: Settings)

/** Android AOSP `org.json` JSON `null` için `optString`'i "null" döndürebilir; önce `isNull` kontrol edilir. */
internal fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else optString(key, "")

/**
 * Yedek dosyası (JSON, sürüm 1): içme kayıtları, günlük hedef anlık görüntüleri ve tüm ayarlar. Geçici
 * alanlar (bugünün sıcaklığı, son bildirim, kurulum bayrağı) yazılmaz. Okurken her alan doğrulanır:
 * türü tam sayı olmayan satır/şema dosyayı reddeder, aralık dışı satır atlanır, aralık dışı ayar
 * varsayılana döner; biçim tanınmazsa null.
 */
object Backup {
    const val FORMAT = "ab-backup"
    const val VERSION = 1
    private const val MAX_BACKUP_BYTES = 20_000_000
    private const val MAX_INTAKES = 100_000
    private const val MAX_GOALS = 10_000

    /** Yalnızca gerçek JSON tam sayı token'larını (Int/Long) kabul eder; ondalıklı, string, boolean ve null reddedilir. */
    private fun JSONObject.strictIntOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return when (val raw = opt(key)) {
            is Int -> raw
            is Long -> raw.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()
            else -> null
        }
    }

    private fun JSONObject.strictLongOrNull(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return when (val raw = opt(key)) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> null
        }
    }

    /**
     * Ayar tam sayısı: anahtar yoksa [default]; anahtar varsa ve tür tam sayı değilse null (dosya reddedilir);
     * tür tam sayı ama aralık dışıysa [default].
     */
    private fun JSONObject.strictIntSetting(key: String, default: Int, valid: (Int) -> Boolean): Int? {
        if (!has(key)) return default
        val raw = strictIntOrNull(key) ?: return null
        return if (valid(raw)) raw else default
    }

    /** Reads at most one byte past the size limit, including for streams of unknown length. */
    internal fun read(input: InputStream, maxBytes: Int = MAX_BACKUP_BYTES): BackupData? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var remaining = maxBytes
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(remaining, buffer.size))
            if (count == -1) return parse(output.toString(Charsets.UTF_8.name()))
            output.write(buffer, 0, count)
            remaining -= count
        }
        return if (input.read() == -1) parse(output.toString(Charsets.UTF_8.name())) else null
    }

    fun toJson(d: BackupData, appVersion: String, exportedAtMs: Long): String {
        val s = d.settings.sanitized()
        val settings = JSONObject()
            .put("weightKg", s.weightKg)
            .put("enableBeverages", s.enableBeverages)
            .put("activity", s.activity.name)
            .put("cupMl", s.cupMl)
            .put("windowStartMin", s.windowStartMin)
            .put("windowEndMin", s.windowEndMin)
            .put("useActivity", s.useActivity)
            .put("useWeather", s.useWeather)
            .put("name", s.name)
            .put("themeMode", s.themeMode)
            .put("motionWater", s.motionWater)
            .put("dropletStyle", s.dropletStyle.id)
            .put("remindersEnabled", s.remindersEnabled)
            .put("language", s.language)
            .put("unit", s.unit)
            .put("cupPresets", encodeCupPresets(s.cupPresets))
            .put("statusNotificationEnabled", s.statusNotificationEnabled)
            .put("weatherNotificationEnabled", s.weatherNotificationEnabled)
            .put("preferExactAlarm", s.preferExactAlarm)
            .put("stopBeforeBedMin", s.stopBeforeBedMin)
            .put("notifSecondActionMl", s.notifSecondActionMl)
            .put("widgetQuickAmounts", encodeWidgetAmounts(s.widgetQuickAmounts))
            .put("tileToastEnabled", s.tileToastEnabled)
            .put("mlPerKg", s.mlPerKg)
            .put("minGoalMl", s.minGoalMl)
            .put("goalWarnMl", s.goalWarnMl)
            .put("paceToleranceMl", s.paceToleranceMl)
            .put("waterWaveAnimation", s.waterWaveAnimation)
            .put("showOverflowEffect", s.showOverflowEffect)
            .put("showHints", s.showHints)
            .put("undoBannerMs", s.undoBannerMs)
            .put("defaultStatsDays", s.defaultStatsDays)
            .put("historyDays", s.historyDays)
            .put("streakWindowDays", s.streakWindowDays)
            .put("minReminderMl", s.minReminderMl)
            .put("maxReminderMl", s.maxReminderMl)
            .put("maxHints", s.maxHints)
            .put("networkTimeoutSec", s.networkTimeoutSec)
            .put("backgroundWeatherTimeoutSec", s.backgroundWeatherTimeoutSec)
        s.customReminderIntervalMin?.let { settings.put("customReminderIntervalMin", it) }
        s.goalOverrideMl?.let { settings.put("goalOverrideMl", it) }
        s.city?.let { settings.put("city", it) }
        s.lat?.let { settings.put("lat", it) }
        s.lon?.let { settings.put("lon", it) }
        val intakes = JSONArray()
        d.intakes.sortedBy { it.atMs }.forEach {
            intakes.put(JSONObject().put("at", it.atMs).put("ml", it.ml).put("src", it.source).put("beverage", it.beverage))
        }
        val goals = JSONArray()
        d.goals.sortedBy { it.day }.forEach { goals.put(JSONObject().put("day", it.day).put("goal", it.goalMl)) }
        return JSONObject()
            .put("format", FORMAT).put("version", VERSION).put("app", appVersion).put("exportedAt", exportedAtMs)
            .put("settings", settings).put("intakes", intakes).put("goals", goals)
            .toString(2)
    }

    fun parse(json: String): BackupData? = runCatching {
        val root = JSONObject(json)
        if (root.optStringOrNull("format") != FORMAT || root.strictIntOrNull("version") !in 1..VERSION) return null
        val def = Settings()
        val so = root.optJSONObject("settings") ?: JSONObject()
        val startRaw = if (so.has("windowStartMin")) (so.strictIntOrNull("windowStartMin") ?: return null) else def.windowStartMin
        val endRaw = if (so.has("windowEndMin")) (so.strictIntOrNull("windowEndMin") ?: return null) else def.windowEndMin
        val (start, end) = sanitizeWindow(startRaw, endRaw)
        val lat = if (so.has("lat")) so.optDouble("lat", Double.NaN).takeIf { it in -90.0..90.0 }?.let(::normalizeZero) else null
        val lon = if (so.has("lon")) so.optDouble("lon", Double.NaN).takeIf { it in -180.0..180.0 }?.let(::normalizeZero) else null
        val place = lat != null && lon != null
        val minReminderMl = so.strictIntSetting("minReminderMl", def.minReminderMl) { it in 50..500 } ?: return null
        val maxReminderMl = so.strictIntSetting("maxReminderMl", def.maxReminderMl) { it in 100..2000 } ?: return null
        val settings = def.copy(
            weightKg = so.strictIntSetting("weightKg", def.weightKg) { it in MIN_WEIGHT_KG..MAX_WEIGHT_KG } ?: return null,
            enableBeverages = so.optBoolean("enableBeverages", def.enableBeverages),
            activity = so.optStringOrNull("activity")?.let { runCatching { Activity.valueOf(it) }.getOrNull() } ?: def.activity,
            cupMl = so.strictIntSetting("cupMl", def.cupMl, ::isValidCupMl) ?: return null,
            windowStartMin = start,
            windowEndMin = end,
            useActivity = so.optBoolean("useActivity", def.useActivity),
            useWeather = so.optBoolean("useWeather", def.useWeather),
            goalOverrideMl = if (so.has("goalOverrideMl")) {
                val raw = so.strictIntOrNull("goalOverrideMl") ?: return null
                raw.takeIf { it in MIN_MANUAL_GOAL_ML..MAX_MANUAL_GOAL_ML }
            } else null,
            city = if (place) so.optStringOrNull("city")?.takeIf { it.isNotBlank() }?.take(100) else null,
            lat = if (place) lat else null,
            lon = if (place) lon else null,
            name = so.optStringOrNull("name")?.take(30) ?: def.name,
            themeMode = so.strictIntSetting("themeMode", def.themeMode) { it in 0..2 } ?: return null,
            motionWater = so.optBoolean("motionWater", def.motionWater),
            dropletStyle = if (so.has("dropletStyle")) DropletStyle.fromId(so.optStringOrNull("dropletStyle")) else def.dropletStyle,
            remindersEnabled = so.optBoolean("remindersEnabled", def.remindersEnabled),
            language = so.optStringOrNull("language")?.takeIf { it == "" || it == "tr" || it == "en" } ?: def.language,
            unit = so.strictIntSetting("unit", def.unit) { it in 0..1 } ?: return null,
            cupPresets = if (so.has("cupPresets")) parseCupPresets(so.optStringOrNull("cupPresets")) else def.cupPresets,
            statusNotificationEnabled = so.optBoolean("statusNotificationEnabled", def.statusNotificationEnabled),
            weatherNotificationEnabled = so.optBoolean("weatherNotificationEnabled", def.weatherNotificationEnabled),
            preferExactAlarm = so.optBoolean("preferExactAlarm", def.preferExactAlarm),
            customReminderIntervalMin = if (so.has("customReminderIntervalMin")) {
                val raw = so.strictIntOrNull("customReminderIntervalMin") ?: return null
                raw.takeIf { it in 15..240 }
            } else null,
            stopBeforeBedMin = so.strictIntSetting("stopBeforeBedMin", def.stopBeforeBedMin) { it in 0..240 } ?: return null,
            notifSecondActionMl = so.strictIntSetting("notifSecondActionMl", def.notifSecondActionMl, ::isValidCupMl) ?: return null,
            widgetQuickAmounts = if (so.has("widgetQuickAmounts")) parseWidgetAmounts(so.optStringOrNull("widgetQuickAmounts")) else def.widgetQuickAmounts,
            tileToastEnabled = so.optBoolean("tileToastEnabled", def.tileToastEnabled),
            mlPerKg = so.strictIntSetting("mlPerKg", def.mlPerKg) { it in 15..50 } ?: return null,
            minGoalMl = so.strictIntSetting("minGoalMl", def.minGoalMl) { it in 500..3000 } ?: return null,
            goalWarnMl = so.strictIntSetting("goalWarnMl", def.goalWarnMl) { it in 2000..8000 } ?: return null,
            paceToleranceMl = so.strictIntSetting("paceToleranceMl", def.paceToleranceMl) { it in 0..500 } ?: return null,
            waterWaveAnimation = so.optBoolean("waterWaveAnimation", def.waterWaveAnimation),
            showOverflowEffect = so.optBoolean("showOverflowEffect", def.showOverflowEffect),
            showHints = so.optBoolean("showHints", def.showHints),
            undoBannerMs = so.strictIntSetting("undoBannerMs", def.undoBannerMs) { it in 1000..10000 } ?: return null,
            defaultStatsDays = so.strictIntSetting("defaultStatsDays", def.defaultStatsDays) { it == 7 || it == 30 } ?: return null,
            historyDays = so.strictIntSetting("historyDays", def.historyDays) { it in 7..365 } ?: return null,
            streakWindowDays = so.strictIntSetting("streakWindowDays", def.streakWindowDays) { it in 30..365 } ?: return null,
            minReminderMl = minReminderMl,
            maxReminderMl = maxReminderMl.coerceAtLeast(minReminderMl),
            maxHints = so.strictIntSetting("maxHints", def.maxHints) { it in 1..10 } ?: return null,
            networkTimeoutSec = so.strictIntSetting("networkTimeoutSec", def.networkTimeoutSec) { it in 3..30 } ?: return null,
            backgroundWeatherTimeoutSec = so.strictIntSetting("backgroundWeatherTimeoutSec", def.backgroundWeatherTimeoutSec) { it in 3..30 } ?: return null,
            onboarded = true,
        )
        val intakes = mutableListOf<Intake>()
        root.optJSONArray("intakes")?.let { a ->
            for (i in 0 until minOf(a.length(), MAX_INTAKES)) {
                val o = a.optJSONObject(i) ?: continue
                val at = if (o.has("at")) (o.strictLongOrNull("at") ?: return null) else 0L
                val ml = if (o.has("ml")) (o.strictIntOrNull("ml") ?: return null) else 0
                val src = if (o.has("src")) (o.strictIntOrNull("src") ?: return null) else SOURCE_APP
                val beverage = if (o.has("beverage")) (o.strictIntOrNull("beverage") ?: return null) else BEVERAGE_WATER
                if (at <= 0L || ml !in 1..5000) continue
                intakes += Intake(
                    atMs = at,
                    ml = ml,
                    source = src.takeIf { it in 0..3 } ?: SOURCE_APP,
                    beverage = beverage.takeIf { it in 0..3 } ?: BEVERAGE_WATER,
                )
            }
        }
        val goals = mutableListOf<DayGoal>()
        root.optJSONArray("goals")?.let { a ->
            for (i in 0 until minOf(a.length(), MAX_GOALS)) {
                val o = a.optJSONObject(i) ?: continue
                val g = if (o.has("goal")) (o.strictIntOrNull("goal") ?: return null) else 0
                val day = o.optStringOrNull("day")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: continue
                if (g in 100..20000) goals += DayGoal(day.toString(), g)
            }
        }
        BackupData(intakes, goals, settings)
    }.getOrNull()
}
