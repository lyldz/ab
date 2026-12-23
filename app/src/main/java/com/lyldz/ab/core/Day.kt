package com.lyldz.ab.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Uygulama ve depo katmanı için tek, çağrı anındaki sistem saat dilimi kaynağı. */
object AppZone {
    fun current(): ZoneId = runCatching { ZoneId.systemDefault() }.getOrDefault(ZoneId.of("UTC"))
}

/** Günün [başlangıç, bitiş) sınırları (ms). Yaz saati günlerinde 24 saat değildir. */
fun dayBoundsMs(day: LocalDate, zone: ZoneId): Pair<Long, Long> =
    day.atStartOfDay(zone).toInstant().toEpochMilli() to
        day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

/** Resolves a wall-clock minute, preferring the given offset if the minute occurs twice. */
fun atLocalMinute(day: LocalDate, minute: Int, zone: ZoneId, preferredOffset: ZoneOffset? = null): ZonedDateTime {
    val time = LocalTime.ofSecondOfDay(minute.coerceIn(0, 1439) * 60L)
    return ZonedDateTime.ofLocal(day.atTime(time), zone, preferredOffset)
}

/** Kaydın tarihini koruyup saatini (günün dakikası, 0..1439) değiştirir. */
fun withMinuteOfDay(atMs: Long, minute: Int, zone: ZoneId): Long {
    val original = Instant.ofEpochMilli(atMs).atZone(zone)
    return atLocalMinute(original.toLocalDate(), minute, zone, original.offset).toInstant().toEpochMilli()
}

/** Bir sonraki gece yarısına (ertesi günün başlangıcına) kalan milisaniye (en az 1 ms). */
fun msUntilNextMidnight(now: ZonedDateTime): Long {
    val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return (nextMidnight.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(1L)
}
