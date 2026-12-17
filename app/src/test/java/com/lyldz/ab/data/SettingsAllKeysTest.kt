package com.lyldz.ab.data

import com.lyldz.ab.core.MAX_REMINDER_ML
import com.lyldz.ab.core.MIN_REMINDER_ML
import com.lyldz.ab.core.nextPlan
import com.lyldz.ab.ui.DropletStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saf JVM: her Settings alanı için varsayılan, uç değer, yedek gidiş-dönüşü ve eski davranış korunumu. */
class SettingsAllKeysTest {
    private val def = Settings()

    @Test fun everyFieldIsCoveredByThisSuite() {
        // Yeni bir alan eklenirse bu sayı ve aşağıdaki testler birlikte güncellenmeli.
        val fields = Settings::class.java.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
        assertEquals(58, fields.size)
    }

    @Test fun newSettingsDefaultToTheOldHardcodedValues() {
        assertEquals(MIN_REMINDER_ML, def.minReminderMl)
        assertEquals(MAX_REMINDER_ML, def.maxReminderMl)
        assertEquals(100, def.minReminderMl)
        assertEquals(500, def.maxReminderMl)
        assertEquals(3, def.maxHints)
        assertEquals(10, def.networkTimeoutSec)
        assertEquals(6, def.backgroundWeatherTimeoutSec)
        assertEquals(DropletStyle.CLUSTER, def.dropletStyle)
    }

    @Test fun everyNumericSettingClampsAtBothEdges() {
        val lo = Settings(
            weightKg = -1, cupMl = -1, windowStartMin = -5, windowEndMin = -5, stopBeforeBedMin = -1, notifSecondActionMl = -1,
            mlPerKg = -1, minGoalMl = -1, goalWarnMl = -1, paceToleranceMl = -1, undoBannerMs = -1, historyDays = -1,
            streakWindowDays = -1, longPressHints = -1, minReminderMl = -1, maxReminderMl = -1, maxHints = -1,
            networkTimeoutSec = -1, backgroundWeatherTimeoutSec = -1, customReminderIntervalMin = -1, goalOverrideMl = -1,
        ).sanitized()
        val hi = Settings(
            weightKg = Int.MAX_VALUE, cupMl = Int.MAX_VALUE, windowStartMin = Int.MAX_VALUE, windowEndMin = Int.MAX_VALUE,
            stopBeforeBedMin = Int.MAX_VALUE, notifSecondActionMl = Int.MAX_VALUE, mlPerKg = Int.MAX_VALUE, minGoalMl = Int.MAX_VALUE,
            goalWarnMl = Int.MAX_VALUE, paceToleranceMl = Int.MAX_VALUE, undoBannerMs = Int.MAX_VALUE, historyDays = Int.MAX_VALUE,
            streakWindowDays = Int.MAX_VALUE, longPressHints = Int.MAX_VALUE, minReminderMl = Int.MAX_VALUE, maxReminderMl = Int.MAX_VALUE,
            maxHints = Int.MAX_VALUE, networkTimeoutSec = Int.MAX_VALUE, backgroundWeatherTimeoutSec = Int.MAX_VALUE,
            customReminderIntervalMin = Int.MAX_VALUE, goalOverrideMl = Int.MAX_VALUE,
        ).sanitized()
        assertEquals(50, lo.minReminderMl); assertEquals(500, hi.minReminderMl)
        assertEquals(100.coerceAtLeast(lo.minReminderMl), lo.maxReminderMl); assertEquals(2000, hi.maxReminderMl)
        assertEquals(1, lo.maxHints); assertEquals(10, hi.maxHints)
        assertEquals(3, lo.networkTimeoutSec); assertEquals(30, hi.networkTimeoutSec)
        assertEquals(3, lo.backgroundWeatherTimeoutSec); assertEquals(30, hi.backgroundWeatherTimeoutSec)
        assertEquals(15, lo.mlPerKg); assertEquals(50, hi.mlPerKg)
        assertEquals(500, lo.minGoalMl); assertEquals(3000, hi.minGoalMl)
        assertEquals(2000, lo.goalWarnMl); assertEquals(8000, hi.goalWarnMl)
        assertEquals(0, lo.paceToleranceMl); assertEquals(500, hi.paceToleranceMl)
        assertEquals(1000, lo.undoBannerMs); assertEquals(10000, hi.undoBannerMs)
        assertEquals(7, lo.historyDays); assertEquals(365, hi.historyDays)
        assertEquals(30, lo.streakWindowDays); assertEquals(365, hi.streakWindowDays)
        assertEquals(0, lo.stopBeforeBedMin); assertEquals(240, hi.stopBeforeBedMin)
        assertEquals(0, lo.longPressHints); assertEquals(10, hi.longPressHints)
        assertEquals(null, lo.customReminderIntervalMin); assertEquals(null, hi.customReminderIntervalMin)
        assertEquals(null, lo.goalOverrideMl); assertEquals(null, hi.goalOverrideMl)
        // sınırlara çekilen ayarlarla hedef/aralık hesabı çökmez
        for (s in listOf(lo, hi)) { s.goalMl(java.time.LocalDate.of(2026, 11, 26)); s.reminderIntervalMin() }
    }

    @Test fun maxReminderNeverFallsBelowMin() {
        val s = Settings(minReminderMl = 400, maxReminderMl = 150).sanitized()
        assertTrue(s.maxReminderMl >= s.minReminderMl)
        assertEquals(400, s.minReminderMl)
        assertEquals(400, s.maxReminderMl)
    }

    private val booleans: List<Pair<String, (Settings, Boolean) -> Settings>> = listOf(
        "useActivity" to { s, v -> s.copy(useActivity = v) },
        "useWeather" to { s, v -> s.copy(useWeather = v) },
        "onboarded" to { s, v -> s.copy(onboarded = v) },
        "motionWater" to { s, v -> s.copy(motionWater = v) },
        "remindersEnabled" to { s, v -> s.copy(remindersEnabled = v) },
        "statusNotificationEnabled" to { s, v -> s.copy(statusNotificationEnabled = v) },
        "weatherNotificationEnabled" to { s, v -> s.copy(weatherNotificationEnabled = v) },
        "preferExactAlarm" to { s, v -> s.copy(preferExactAlarm = v) },
        "tileToastEnabled" to { s, v -> s.copy(tileToastEnabled = v) },
        "waterWaveAnimation" to { s, v -> s.copy(waterWaveAnimation = v) },
        "showOverflowEffect" to { s, v -> s.copy(showOverflowEffect = v) },
        "showHints" to { s, v -> s.copy(showHints = v) },
        "enableBeverages" to { s, v -> s.copy(enableBeverages = v) },
    )

    private fun read(s: Settings, name: String): Boolean = when (name) {
        "useActivity" -> s.useActivity; "useWeather" -> s.useWeather; "onboarded" -> s.onboarded
        "motionWater" -> s.motionWater; "remindersEnabled" -> s.remindersEnabled
        "statusNotificationEnabled" -> s.statusNotificationEnabled; "weatherNotificationEnabled" -> s.weatherNotificationEnabled
        "preferExactAlarm" -> s.preferExactAlarm; "tileToastEnabled" -> s.tileToastEnabled
        "waterWaveAnimation" -> s.waterWaveAnimation; "showOverflowEffect" -> s.showOverflowEffect; "showHints" -> s.showHints
        "enableBeverages" -> s.enableBeverages
        else -> error(name)
    }

    @Test fun everyBooleanToggleSurvivesSanitizeAndBackupBothWays() {
        assertEquals(13, booleans.size)
        for ((name, set) in booleans) for (v in listOf(true, false)) {
            val s = set(def.copy(onboarded = true), v)
            assertEquals(name, v, read(s.sanitized(), name))
            val back = Backup.parse(Backup.toJson(BackupData(emptyList(), emptyList(), s), "t", 1L))!!.settings
            if (name != "onboarded") assertEquals("$name backup", v, read(back, name)) else assertTrue(back.onboarded)
        }
    }

    @Test fun backupRoundTripKeepsNewSettingsAndOldBackupsFallBackToDefaults() {
        val s = def.copy(
            minReminderMl = 250,
            maxReminderMl = 900,
            maxHints = 7,
            networkTimeoutSec = 20,
            backgroundWeatherTimeoutSec = 12,
            dropletStyle = DropletStyle.TAIL,
        )
        val back = Backup.parse(Backup.toJson(BackupData(emptyList(), emptyList(), s), "t", 1L))!!.settings
        assertEquals(listOf(250, 900, 7, 20, 12), listOf(back.minReminderMl, back.maxReminderMl, back.maxHints, back.networkTimeoutSec, back.backgroundWeatherTimeoutSec))
        assertEquals(DropletStyle.TAIL, back.dropletStyle)
        val old = """{"format":"ab-backup","version":1,"app":"0.3.11","exportedAt":1,"settings":{"weightKg":80},"intakes":[],"goals":[]}"""
        val o = Backup.parse(old)!!.settings
        assertEquals(80, o.weightKg)
        assertEquals(listOf(100, 500, 3, 10, 6), listOf(o.minReminderMl, o.maxReminderMl, o.maxHints, o.networkTimeoutSec, o.backgroundWeatherTimeoutSec))
        assertEquals(DropletStyle.CLUSTER, o.dropletStyle)
    }

    @Test fun lockSettingsDefaultClampAndSurviveBackup() {
        assertEquals(com.lyldz.ab.core.LockMode.OFF, def.lockMode)
        assertEquals(com.lyldz.ab.core.LockPolicy(), def.lockPolicy())
        assertEquals(10, def.sanitized().lockSnoozeMin) // varsayılan ertele 10 dk, aralık dışına atılmaz
        val lo = Settings(lockFirstMin = 0, lockSecondMin = 0, lockRepeatMin = 0, lockMaxPerDay = 0, lockSnoozeMin = 0, lockMaxSnoozePerDay = -1, lockAutoReleaseMin = 0).sanitized()
        val hi = Settings(lockFirstMin = 9999, lockSecondMin = 9999, lockRepeatMin = 9999, lockMaxPerDay = 99, lockSnoozeMin = 999, lockMaxSnoozePerDay = 99, lockAutoReleaseMin = 99).sanitized()
        assertEquals(listOf(15, 15, 15, 1, 1, 0, 1), listOf(lo.lockFirstMin, lo.lockSecondMin, lo.lockRepeatMin, lo.lockMaxPerDay, lo.lockSnoozeMin, lo.lockMaxSnoozePerDay, lo.lockAutoReleaseMin))
        assertEquals(listOf(720, 720, 720, 12, 60, 5, 15), listOf(hi.lockFirstMin, hi.lockSecondMin, hi.lockRepeatMin, hi.lockMaxPerDay, hi.lockSnoozeMin, hi.lockMaxSnoozePerDay, hi.lockAutoReleaseMin))
        val custom = def.copy(lockMode = com.lyldz.ab.core.LockMode.OVERLAY, lockFirstMin = 200, lockSecondMin = 90, lockRepeatMin = 45, lockMaxPerDay = 4, lockSnoozeMin = 15, lockMaxSnoozePerDay = 1, lockAutoReleaseMin = 3)
        val json = Backup.toJson(BackupData(emptyList(), emptyList(), custom), "t", 1L)
        assertEquals(custom.copy(onboarded = true), Backup.parse(json)!!.settings)
        for (k in listOf("lock_day", "lock_shown_count", "lock_snooze_count", "lock_snooze_until_ms", "lock_tier_count", "lock_tier_ref_ms")) {
            assertFalse(k, json.contains(k)) // çalışma durumu yedeğe girmez
        }
    }

    @Test fun lockWhitelistSanitizesAndSurvivesBackupAndOldJson() {
        assertTrue(def.lockWhitelist.isEmpty())
        val many = (1..80).map { "com.app.n%02d".format(it) }.toSet() + setOf("bad name", "")
        assertEquals(50, Settings(lockWhitelist = many).sanitized().lockWhitelist.size)
        val custom = def.copy(lockWhitelist = setOf("com.example.notes", "org.x.y"))
        val json = Backup.toJson(BackupData(emptyList(), emptyList(), custom), "t", 1L)
        assertEquals(setOf("com.example.notes", "org.x.y"), Backup.parse(json)!!.settings.lockWhitelist)
        val old = """{"format":"ab-backup","version":1,"settings":{"weightKg":80},"intakes":[],"goals":[]}"""
        assertTrue(Backup.parse(old)!!.settings.lockWhitelist.isEmpty())
        val bad = """{"format":"ab-backup","version":1,"settings":{"lockWhitelist":["com.ok.app",5,null,"no spaces here",{"a":1}]},"intakes":[],"goals":[]}"""
        assertEquals(setOf("com.ok.app"), Backup.parse(bad)!!.settings.lockWhitelist)
        assertTrue(Backup.parse("""{"format":"ab-backup","version":1,"settings":{"lockWhitelist":"oops"}}""")!!.settings.lockWhitelist.isEmpty())
    }

    @Test fun oldBackupWithoutLockFieldsOpensWithLockDefaults() {
        val old = """{"format":"ab-backup","version":1,"settings":{"weightKg":80,"lockMode":"BOGUS","lockFirstMin":1,"lockSnoozeMin":"x"},"intakes":[],"goals":[]}"""
        val o = Backup.parse(old)!!.settings
        assertEquals(def.lockMode, o.lockMode)
        assertEquals(def.lockPolicy(), o.lockPolicy())
        assertEquals(def.lockPolicy(), Backup.parse("""{"format":"ab-backup","version":1}""")!!.settings.lockPolicy())
    }

    @Test fun badBackupValuesFallBackToDefaultsWithoutCrashing() {
        val bad = """{"format":"ab-backup","version":1,"settings":{"minReminderMl":0,"maxReminderMl":-5,"maxHints":999,"networkTimeoutSec":"x","backgroundWeatherTimeoutSec":1e12,"dropletStyle":"bogus"},"intakes":[],"goals":[]}"""
        val o = Backup.parse(bad)
        assertNotNull(o)
        val s = o!!.settings
        assertEquals(listOf(100, 500, 3, 10, 6), listOf(s.minReminderMl, s.maxReminderMl, s.maxHints, s.networkTimeoutSec, s.backgroundWeatherTimeoutSec))
        assertEquals(DropletStyle.CLUSTER, s.dropletStyle)
    }

    @Test fun nextPlanKeepsOldAmountsByDefaultAndHonoursCustomLimits() {
        val old = nextPlan(1000, 360, 1080, 6000, 0, 60, 1000)!!.amountMl
        assertEquals(500, old)
        assertEquals(500, nextPlan(1000, 360, 1080, 6000, 0, 60, 1000, 100, 500)!!.amountMl)
        assertEquals(800, nextPlan(1000, 360, 1080, 6000, 0, 60, 1000, 100, 800)!!.amountMl)
        assertEquals(100, nextPlan(480, 360, 1080, 600, 0, 30, 480)!!.amountMl) // varsayılan alt sınır 100
        assertEquals(250, nextPlan(480, 360, 1080, 600, 0, 30, 480, 250, 800)!!.amountMl) // özel alt sınır
        assertEquals(30, nextPlan(600, 360, 1080, 2000, 1970, 60, 590, 250, 800)!!.amountMl) // kalandan fazla değil
        assertFalse(nextPlan(600, 360, 1080, 2000, 2500, 60, 500, 0, 0) != null)
    }

    @Test fun textAndListFieldsClampAndFallbackSafely() {
        val longName = "A".repeat(80)
        val longCity = "İstanbul ".repeat(20)
        val s = Settings(
            name = longName,
            city = "   ",
            cupPresets = listOf(-10, 0, 250, 250, 99999, 150, 330, 500, 750, 1000, 1200, 1500, 2000),
            widgetQuickAmounts = listOf(-5, 99999, 300, 300, 500, 750, 1000),
            language = "fr",
        ).sanitized()
        assertEquals(30, s.name.length)
        assertEquals(null, s.city)
        assertEquals("", s.language)
        assertEquals(listOf(150, 250, 330, 500, 750, 1000, 1200, 1500), s.cupPresets)
        assertEquals(listOf(300, 500, 750), s.widgetQuickAmounts)

        val emptyLists = Settings(
            city = longCity,
            cupPresets = emptyList(),
            widgetQuickAmounts = listOf(1, 2, 99999),
            language = "tr",
        ).sanitized()
        assertEquals(100, emptyLists.city!!.length)
        assertEquals("tr", emptyLists.language)
        assertEquals(DEFAULT_CUP_PRESETS, emptyLists.cupPresets)
        assertEquals(DEFAULT_WIDGET_AMOUNTS, emptyLists.widgetQuickAmounts)

        val back = Backup.parse(Backup.toJson(BackupData(emptyList(), emptyList(), s.copy(city = longCity, lat = 41.0, lon = 29.0, language = "en")), "t", 1L))!!.settings
        assertEquals(30, back.name.length)
        assertEquals(100, back.city!!.length)
        assertEquals("en", back.language)
        assertEquals(s.cupPresets, back.cupPresets)
        assertEquals(s.widgetQuickAmounts, back.widgetQuickAmounts)

        val badBackup = """{"format":"ab-backup","version":1,"settings":{"name":"${"Z".repeat(60)}","city":"   ","lat":41.0,"lon":29.0,"language":"de","cupPresets":"bad,0,-5","widgetQuickAmounts":""},"intakes":[],"goals":[]}"""
        val parsedBad = Backup.parse(badBackup)!!.settings
        assertEquals(30, parsedBad.name.length)
        assertEquals(null, parsedBad.city)
        assertEquals("", parsedBad.language)
        assertEquals(DEFAULT_CUP_PRESETS, parsedBad.cupPresets)
        assertEquals(DEFAULT_WIDGET_AMOUNTS, parsedBad.widgetQuickAmounts)
    }
}
