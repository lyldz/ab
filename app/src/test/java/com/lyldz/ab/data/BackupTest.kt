package com.lyldz.ab.data

import com.lyldz.ab.core.Activity
import com.lyldz.ab.ui.DropletStyle
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupTest {
    private val settings = Settings(
        weightKg = 82, activity = Activity.HIGH, cupMl = 250, windowStartMin = 420, windowEndMin = 1380,
        useActivity = false, useWeather = true, goalOverrideMl = 3000, city = "Ankara, Türkiye", lat = 39.9, lon = 32.9,
        name = "Deniz", themeMode = 2, onboarded = true, tempC = 31.0, tempDay = "2026-11-13", lastNotifiedMs = 5L,
        motionWater = false, dropletStyle = DropletStyle.BUBBLE, statusNotificationEnabled = false, weatherNotificationEnabled = false,
        preferExactAlarm = false, customReminderIntervalMin = 50, stopBeforeBedMin = 90, notifSecondActionMl = 750,
        widgetQuickAmounts = listOf(300, 600), tileToastEnabled = false, mlPerKg = 30, minGoalMl = 1800,
        goalWarnMl = 6000, paceToleranceMl = 80, waterWaveAnimation = false, showOverflowEffect = false,
        showHints = false, undoBannerMs = 3000, defaultStatsDays = 30, historyDays = 60, streakWindowDays = 120,
        minReminderMl = 150, maxReminderMl = 700, maxHints = 5, networkTimeoutSec = 15, backgroundWeatherTimeoutSec = 9,
    )
    private val data = BackupData(
        intakes = listOf(Intake(7, 2_000, 250, SOURCE_NOTIFICATION), Intake(3, 1_000, 200, SOURCE_APP)),
        goals = listOf(DayGoal("2026-11-12", 3125), DayGoal("2026-11-11", 2750)),
        settings = settings,
    )

    @Test fun roundTripKeepsEverythingButTransientFields() {
        val back = Backup.parse(Backup.toJson(data, "0.3.0", 123L))!!
        assertEquals(listOf(Triple(1_000L, 200, SOURCE_APP), Triple(2_000L, 250, SOURCE_NOTIFICATION)), back.intakes.map { Triple(it.atMs, it.ml, it.source) })
        assertEquals(listOf(DayGoal("2026-11-11", 2750), DayGoal("2026-11-12", 3125)), back.goals)
        val s = back.settings
        assertEquals(settings.copy(tempC = null, tempDay = null, lastNotifiedMs = null), s)
    }

    @Test fun unknownFormatOrVersionIsRejected() {
        assertNull(Backup.parse("not json"))
        assertNull(Backup.parse("""{"format":"other","version":1}"""))
        assertNull(Backup.parse("""{"format":"ab-backup","version":2}"""))
        assertNull(Backup.parse("""{"format":"ab-backup"}"""))
    }

    @Test fun badRowsAreSkippedAndBadSettingsFallBackToDefaults() {
        val json = """{"format":"ab-backup","version":1,
            "settings":{"weightKg":999,"cupMl":5,"windowStartMin":900,"windowEndMin":910,"goalOverrideMl":12,"themeMode":9,"activity":"X","lat":200.0,"lon":10.0,"city":"Z"},
            "intakes":[{"at":0,"ml":200},{"at":5,"ml":0},{"at":6,"ml":99999},{"at":7,"ml":300,"src":9},{"at":8,"ml":100}],
            "goals":[{"day":"bad","goal":3000},{"day":"2026-01-01","goal":5},{"day":"2026-01-02","goal":2500}]}"""
        val d = Backup.parse(json)!!
        val def = Settings()
        assertEquals(def.weightKg, d.settings.weightKg)
        assertEquals(def.cupMl, d.settings.cupMl)
        assertEquals(900, d.settings.windowStartMin) // pencere < 60 dk: sanitized ile aynı kanonik 900..1200
        assertEquals(1200, d.settings.windowEndMin)
        assertNull(d.settings.goalOverrideMl)
        assertEquals(def.themeMode, d.settings.themeMode)
        assertEquals(def.activity, d.settings.activity)
        assertNull(d.settings.lat) // geçersiz enlem: yer tümüyle yok sayılır
        assertNull(d.settings.city)
        assertTrue(d.settings.onboarded)
        assertEquals(listOf(7L to 300, 8L to 100), d.intakes.map { it.atMs to it.ml })
        assertEquals(SOURCE_APP, d.intakes.first().source) // geçersiz kaynak: uygulama
        assertEquals(listOf(DayGoal("2026-01-02", 2500)), d.goals)
    }

    @Test fun emptyBackupIsValid() {
        val d = Backup.parse("""{"format":"ab-backup","version":1}""")
        assertNotNull(d)
        assertTrue(d!!.intakes.isEmpty() && d.goals.isEmpty())
    }

    @Test fun backupReaderAcceptsExactLimitAndStopsAfterOneExtraByte() {
        val bytes = Backup.toJson(data, "0.5.6", 123L).toByteArray()
        assertNotNull(Backup.read(ByteArrayInputStream(bytes), bytes.size))
        val oversized = ByteArrayInputStream(bytes + ByteArray(8) { ' '.code.toByte() })
        assertNull(Backup.read(oversized, bytes.size))
        assertEquals(7, oversized.available())
    }

    @Test fun nonIntegerSchemaRowAndGoalValuesRejectWholeBackup() {
        val invalid = listOf(
            """{"format":"ab-backup","version":1.9,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":1.0,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":1.5,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":"1","intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":true,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":null,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":2,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":0,"intakes":[],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1.5,"ml":200.9}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1.0,"ml":200}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":"1","ml":200}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1,"ml":"200"}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1,"ml":true}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":null,"ml":200}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1,"ml":200,"src":1.5}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[{"at":1,"ml":200,"beverage":"1"}],"goals":[]}""",
            """{"format":"ab-backup","version":1,"intakes":[],"goals":[{"day":"2026-01-01","goal":2500.5}]}""",
            """{"format":"ab-backup","version":1,"intakes":[],"goals":[{"day":"2026-01-01","goal":"2500"}]}""",
            """{"format":"ab-backup","version":1,"intakes":[],"goals":[{"day":"2026-01-01","goal":null}]}""",
            """{"format":"ab-backup","version":1,"intakes":[],"goals":[{"day":"2026-01-01","goal":true}]}""",
        )
        for (json in invalid) assertNull(json, Backup.parse(json))

        val valid = Backup.parse(
            """{"format":"ab-backup","version":1,"intakes":[{"at":7,"ml":300,"src":3,"beverage":2}],"goals":[{"day":"2026-01-02","goal":2500}]}""",
        )!!
        assertEquals(listOf(Triple(7L, 300, 3)), valid.intakes.map { Triple(it.atMs, it.ml, it.source) })
        assertEquals(2, valid.intakes.single().beverage)
        assertEquals(listOf(DayGoal("2026-01-02", 2500)), valid.goals)
    }

    @Test fun nonIntegerSettingIntegersRejectWholeBackupForEveryField() {
        val sentinels = mapOf(
            "weightKg" to 82,
            "cupMl" to 250,
            "windowStartMin" to 420,
            "windowEndMin" to 1300,
            "goalOverrideMl" to 3000,
            "themeMode" to 1,
            "unit" to 1,
            "customReminderIntervalMin" to 45,
            "stopBeforeBedMin" to 90,
            "notifSecondActionMl" to 750,
            "mlPerKg" to 30,
            "minGoalMl" to 1800,
            "goalWarnMl" to 6000,
            "paceToleranceMl" to 80,
            "undoBannerMs" to 3000,
            "defaultStatsDays" to 30,
            "historyDays" to 60,
            "streakWindowDays" to 120,
            "minReminderMl" to 250,
            "maxReminderMl" to 700,
            "maxHints" to 5,
            "networkTimeoutSec" to 20,
            "backgroundWeatherTimeoutSec" to 9,
        )
        for ((field, sentinel) in sentinels) {
            for (bad in listOf("$sentinel.9", "$sentinel.0", "1e2", "\"$sentinel\"", "true", "null")) {
                val json = """{"format":"ab-backup","version":1,"settings":{"$field":$bad},"intakes":[],"goals":[]}"""
                assertNull("$field=$bad must reject the whole backup", Backup.parse(json))
            }
        }
    }

    @Test fun missingSettingIntegersKeepDefaultsAndOutOfRangeIntegersFallBack() {
        val defaults = Backup.parse("""{"format":"ab-backup","version":1}""")!!.settings
        assertEquals(defaults, Backup.parse("""{"format":"ab-backup","version":1,"settings":{}}""")!!.settings)
        val rangeInvalid = Backup.parse(
            """{"format":"ab-backup","version":1,"settings":{"weightKg":999,"cupMl":5,"goalOverrideMl":12,"customReminderIntervalMin":5,"themeMode":9,"unit":9,"stopBeforeBedMin":500,"notifSecondActionMl":99999,"mlPerKg":0,"minGoalMl":0,"goalWarnMl":0,"paceToleranceMl":-5,"undoBannerMs":0,"defaultStatsDays":999,"historyDays":0,"streakWindowDays":9999,"minReminderMl":0,"maxReminderMl":-5,"maxHints":999,"networkTimeoutSec":0,"backgroundWeatherTimeoutSec":100},"intakes":[],"goals":[]}""",
        )!!.settings
        assertEquals(defaults, rangeInvalid)
        val window = Backup.parse(
            """{"format":"ab-backup","version":1,"settings":{"windowStartMin":5000,"windowEndMin":0},"intakes":[],"goals":[]}""",
        )!!.settings
        assertEquals(1350, window.windowStartMin)
        assertEquals(1410, window.windowEndMin)
    }

    @Test fun windowBoundsAreCanonicalLikeSettingsSanitized() {
        val cases = listOf(
            0 to 1411, 0 to 1200, 390 to 910, 900 to 910, 1350 to 1410, 1380 to 1440,
            -100 to 1500, 1441 to 1500,
        )
        for ((start, end) in cases) {
            val json = """{"format":"ab-backup","version":1,"settings":{"windowStartMin":$start,"windowEndMin":$end},"intakes":[],"goals":[]}"""
            val parsed = Backup.parse(json)!!.settings
            val expected = Settings(windowStartMin = start, windowEndMin = end).sanitized()
            assertEquals("start=$start", expected.windowStartMin, parsed.windowStartMin)
            assertEquals("end=$end", expected.windowEndMin, parsed.windowEndMin)
        }
    }

    @Test fun maxReminderNeverFallsBelowMinInBackup() {
        val s = Backup.parse("""{"format":"ab-backup","version":1,"settings":{"minReminderMl":101,"maxReminderMl":100},"intakes":[],"goals":[]}""")!!.settings
        assertEquals(101, s.minReminderMl)
        assertEquals(101, s.maxReminderMl)
        val s2 = Backup.parse("""{"format":"ab-backup","version":1,"settings":{"minReminderMl":400,"maxReminderMl":150},"intakes":[],"goals":[]}""")!!.settings
        assertEquals(400, s2.minReminderMl)
        assertEquals(400, s2.maxReminderMl)
    }

    @Test fun backupNormalizesNegativeZeroCoordinates() {
        val d = Backup.parse("""{"format":"ab-backup","version":1,"settings":{"lat":-0.0,"lon":-0.0},"intakes":[],"goals":[]}""")!!
        assertEquals(0L, java.lang.Double.doubleToRawLongBits(d.settings.lat!!))
        assertEquals(0L, java.lang.Double.doubleToRawLongBits(d.settings.lon!!))
    }

    @Test fun jsonNullStringFieldsDoNotBecomeLiteralNull() {
        val keys = listOf("name", "city", "activity", "language", "dropletStyle", "cupPresets", "widgetQuickAmounts", "day")
        val nulls = JSONObject(keys.joinToString(",", prefix = "{", postfix = "}") { "\"$it\":null" })
        for (key in keys) assertNull(key, nulls.optStringOrNull(key))
        assertEquals("null", JSONObject("""{"name":"null"}""").optStringOrNull("name"))

        val d = Backup.parse(
            """{"format":"ab-backup","version":1,"settings":{"name":null,"city":null,"activity":null,"language":null,"dropletStyle":null,"cupPresets":null,"widgetQuickAmounts":null},"intakes":[],"goals":[]}""",
        )!!.settings
        assertEquals("", d.name)
        assertNull(d.city)
        assertEquals(Activity.NONE, d.activity)
        assertEquals("", d.language)
        assertEquals(DropletStyle.CLUSTER, d.dropletStyle)
        assertEquals(DEFAULT_CUP_PRESETS, d.cupPresets)
        assertEquals(DEFAULT_WIDGET_AMOUNTS, d.widgetQuickAmounts)

        val g = Backup.parse("""{"format":"ab-backup","version":1,"intakes":[],"goals":[{"day":null,"goal":2500}]}""")!!
        assertTrue(g.goals.isEmpty())
    }
}
