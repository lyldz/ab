package com.lyldz.ab.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth

data class DayStat(val day: LocalDate, val ml: Int, val goalMl: Int) {
    val reached: Boolean get() = goalMl > 0 && ml >= goalMl
}

data class StatSummary(
    val totalMl: Int,
    val avgMl: Int,
    val reachedDays: Int,
    val recordedDays: Int,
    val goalRatePct: Int,
    val best: DayStat?,
)

data class MonthSummary(val totalMl: Int, val avgMl: Int, val reachedDays: Int)

/** Calendar range for [month], clipped at [through]; future months have no range. */
fun calendarMonthRange(month: YearMonth, through: LocalDate): Pair<LocalDate, LocalDate>? {
    val start = month.atDay(1)
    val end = minOf(month.atEndOfMonth(), through)
    return if (start.isAfter(end)) null else start to end
}

/**
 * [start]'tan [days] gün için günlük toplamlar. Günün hedefi kayıtlı anlık değerden (goals),
 * yoksa [fallbackGoal]'dan gelir: sıcaklık gibi o güne özgü ekler sonradan bilinemez.
 */
fun buildDayStats(
    entries: List<Pair<Long, Int>>,
    goals: Map<String, Int>,
    start: LocalDate,
    days: Int,
    zone: ZoneId,
    fallbackGoal: (LocalDate) -> Int,
): List<DayStat> {
    val byDay = entries
        .groupBy({ Instant.ofEpochMilli(it.first).atZone(zone).toLocalDate() }, { it.second })
        .mapValues { it.value.sum() }
    return (0 until days).map { i ->
        val d = start.plusDays(i.toLong())
        val goal = goals[d.toString()]?.takeIf { it > 0 } ?: fallbackGoal(d)
        DayStat(d, byDay[d] ?: 0, goal)
    }
}

/** Ortalama ve "hedefe ulaşılan gün" yalnızca kaydı olan günler üzerinden hesaplanır. */
fun summarize(stats: List<DayStat>): StatSummary {
    val recorded = stats.filter { it.ml > 0 }
    return StatSummary(
        totalMl = recorded.sumOf { it.ml },
        avgMl = if (recorded.isEmpty()) 0 else recorded.sumOf { it.ml } / recorded.size,
        reachedDays = recorded.count { it.reached },
        recordedDays = recorded.size,
        goalRatePct = if (recorded.isEmpty()) 0 else recorded.count { it.reached } * 100 / recorded.size,
        best = recorded.maxByOrNull { it.ml },
    )
}

/** Daily average uses every elapsed calendar day, including days with no intake record. */
fun summarizeMonth(stats: List<DayStat>): MonthSummary {
    val recorded = stats.filter { it.ml > 0 }
    val total = stats.sumOf { it.ml }
    return MonthSummary(
        totalMl = total,
        avgMl = if (stats.isEmpty()) 0 else total / stats.size,
        reachedDays = recorded.count { it.reached },
    )
}

/**
 * Üst üste hedefe ulaşılan gün sayısı. [stats] eskiden yeniye, sonuncusu bugündür; bugün henüz
 * hedefe varmadıysa seri bozulmaz, dünden geriye sayılır.
 */
fun streakDays(stats: List<DayStat>): Int {
    val days = if (stats.lastOrNull()?.reached == false) stats.dropLast(1) else stats
    return days.takeLastWhile { it.reached }.size
}
