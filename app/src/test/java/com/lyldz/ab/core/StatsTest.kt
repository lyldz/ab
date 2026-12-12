package com.lyldz.ab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class StatsTest {
    private val utc = ZoneId.of("UTC")
    private fun ms(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(utc).toInstant().toEpochMilli()

    @Test fun groupsByLocalDayAndFillsEmptyDays() {
        val d1 = LocalDate.of(2026, 6, 1)
        val entries = listOf(ms(d1, 9) to 200, ms(d1, 20) to 300, ms(d1.plusDays(2), 8) to 500)
        val s = buildDayStats(entries, emptyMap(), d1, 3, utc) { 2000 }
        assertEquals(listOf(500, 0, 500), s.map { it.ml })
        assertEquals(d1.plusDays(1), s[1].day)
    }

    @Test fun snapshotGoalBeatsFallback() {
        val d1 = LocalDate.of(2026, 6, 1)
        val s = buildDayStats(emptyList(), mapOf("2026-06-02" to 2750), d1, 2, utc) { 2000 }
        assertEquals(listOf(2000, 2750), s.map { it.goalMl })
    }

    @Test fun midnightBelongsToNextDayInZone() {
        // 23:30 UTC, Istanbul (UTC+3) saatiyle ertesi gün
        val ist = ZoneId.of("Europe/Istanbul")
        val at = LocalDate.of(2026, 6, 1).atTime(23, 30).atZone(utc).toInstant().toEpochMilli()
        val s = buildDayStats(listOf(at to 250), emptyMap(), LocalDate.of(2026, 6, 1), 2, ist) { 2000 }
        assertEquals(listOf(0, 250), s.map { it.ml })
    }

    @Test fun summaryUsesRecordedDaysOnly() {
        val d = LocalDate.of(2026, 6, 1)
        val stats = listOf(DayStat(d, 2000, 2000), DayStat(d.plusDays(1), 0, 2000), DayStat(d.plusDays(2), 1000, 2000))
        val sum = summarize(stats)
        assertEquals(3000, sum.totalMl)
        assertEquals(1500, sum.avgMl)
        assertEquals(1, sum.reachedDays)
        assertEquals(2, sum.recordedDays)
        assertEquals(50, sum.goalRatePct)
        assertEquals(2000, sum.best!!.ml)
    }

    @Test fun emptySummary() {
        val sum = summarize(listOf(DayStat(LocalDate.of(2026, 6, 1), 0, 2000)))
        assertEquals(0, sum.totalMl)
        assertEquals(0, sum.avgMl)
        assertEquals(0, sum.recordedDays)
        assertEquals(0, sum.goalRatePct)
        assertNull(sum.best)
    }

    @Test
    fun calendarMonthRangeClipsCurrentMonthAndRejectsFutureMonth() {
        val month = YearMonth.of(2026, 6)
        assertEquals(
            LocalDate.of(2026, 6, 1) to LocalDate.of(2026, 6, 12),
            calendarMonthRange(month, LocalDate.of(2026, 6, 12)),
        )
        assertEquals(
            LocalDate.of(2026, 6, 1) to LocalDate.of(2026, 6, 30),
            calendarMonthRange(month, LocalDate.of(2026, 7, 1)),
        )
        assertNull(calendarMonthRange(YearMonth.of(2026, 7), LocalDate.of(2026, 6, 30)))
    }

    @Test
    fun monthlySummaryIncludesNoRecordDaysInDailyAverage() {
        val start = LocalDate.of(2026, 6, 1)
        val stats = listOf(
            DayStat(start, 2000, 2000),
            DayStat(start.plusDays(1), 0, 2000),
            DayStat(start.plusDays(2), 1000, 2000),
        )
        val summary = summarizeMonth(stats)
        assertEquals(3000, summary.totalMl)
        assertEquals(1000, summary.avgMl)
        assertEquals(1, summary.reachedDays)
        assertEquals(MonthSummary(0, 0, 0), summarizeMonth(listOf(DayStat(start, 0, 2000))))
        assertEquals(MonthSummary(0, 0, 0), summarizeMonth(emptyList()))
    }

    @Test
    fun streak_countsBackAndSkipsUnfinishedToday() {
        val d = java.time.LocalDate.of(2026, 1, 1)
        fun st(vararg ml: Int) = ml.mapIndexed { i, v -> DayStat(d.plusDays(i.toLong()), v, 2000) }
        assertEquals(0, streakDays(emptyList()))
        assertEquals(2, streakDays(st(500, 2000, 2500)))
        assertEquals(2, streakDays(st(500, 2000, 2500, 300))) // bugün bitmedi, seri durur
        assertEquals(0, streakDays(st(2000, 100, 100)))
        assertEquals(1, streakDays(st(2000)))
        assertEquals(0, streakDays(st(1999)))
        assertEquals(3, streakDays(st(2000, 2000, 2000)))
    }

    @Test
    fun buildDayStatsAcrossDstUsesSnapshotsAndFallback() {
        val ny = ZoneId.of("America/New_York")
        val d1 = LocalDate.of(2026, 3, 7)
        val dstDay = LocalDate.of(2026, 3, 8)
        val e1 = d1.atTime(23, 30).atZone(ny).toInstant().toEpochMilli()
        val e2 = dstDay.atTime(0, 30).atZone(ny).toInstant().toEpochMilli()
        val e3 = dstDay.atTime(22, 0).atZone(ny).toInstant().toEpochMilli()
        val stats = buildDayStats(
            entries = listOf(e1 to 200, e2 to 300, e3 to 500),
            goals = mapOf(d1.toString() to 2500),
            start = d1,
            days = 2,
            zone = ny,
        ) { 2000 }
        assertEquals(listOf(200, 800), stats.map { it.ml })
        assertEquals(listOf(2500, 2000), stats.map { it.goalMl })
    }
}
