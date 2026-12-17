package com.lyldz.ab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LockTest {
    private val zone = ZoneId.of("UTC")
    private val p = LockPolicy()
    private val day = LocalDate.of(2026, 3, 10)
    private val h = 3_600_000L
    private val m = 60_000L
    private fun at(hour: Int, min: Int = 0, d: LocalDate = day, z: ZoneId = zone) =
        d.atStartOfDay(z).plusHours(hour.toLong()).plusMinutes(min.toLong()).toInstant().toEpochMilli()

    // pencere 07:00..21:00
    private fun next(
        now: Long, last: Long? = null, shown: Int = 0, snooze: Long? = null, goal: Boolean = false,
        policy: LockPolicy = p, tier: Int = shown, z: ZoneId = zone, start: Int = 420, end: Int = 1260,
    ) = nextLockAtMs(now, z, start, end, last, shown, snooze, goal, policy, tier)

    @Test fun defaultsMatchTheAgreedRules() {
        assertEquals(LockPolicy(180, 120, 60, 6, 10, 2, 5), p)
    }

    @Test fun firstLockIsWindowStartPlus3hWhenNoIntake() {
        assertEquals(at(10), next(at(8)))
        assertEquals(at(10), next(at(5))) // aralıktan önce de aynı ilk kilit
    }

    @Test fun firstLockIsIntakePlus3h() {
        assertEquals(at(12, 30), next(at(9), last = at(9, 30)))
    }

    @Test fun tiersAre3hThen2hThen1hEach() {
        val last = at(8)
        assertEquals(at(11), next(at(9), last, shown = 0))
        assertEquals(at(13), next(at(11, 5), last, shown = 1))
        assertEquals(at(14), next(at(13, 5), last, shown = 2))
        assertEquals(at(15), next(at(14, 5), last, shown = 3))
    }

    @Test fun newIntakeResetsTierButNotTheDailyQuota() {
        val s = LockState(day = day.toString(), shown = 2, tier = 2, tierRefMs = at(8))
        val n = s.normalized(day, at(12))
        assertEquals(0, n.tier)
        assertEquals(2, n.shown)
        assertEquals(at(12), n.tierRefMs)
        assertEquals(at(15), next(at(12, 1), last = at(12), shown = n.shown, tier = n.tier))
        assertEquals(s, s.normalized(day, at(8))) // kayıt aynı: dokunma
    }

    @Test fun undoingTheLastIntakeAlsoResetsTier() {
        val s = LockState(day = day.toString(), shown = 1, tier = 1, tierRefMs = at(12))
        assertEquals(0, s.normalized(day, null).tier)
    }

    @Test fun dayChangeResetsEverything() {
        val s = LockState(day = "2026-03-09", shown = 5, tier = 4, tierRefMs = 1L, snoozeCount = 2, snoozeUntilMs = 9L)
        assertEquals(LockState(day = day.toString(), tierRefMs = null), s.normalized(day, null))
    }

    @Test fun outsideTheWindowNeverLocks() {
        assertNull(next(at(21, 1)))
        assertNull(next(at(23, 59)))
        assertNull(next(at(19), last = at(19))) // 22:00 aralık dışı
    }

    @Test fun goalReachedStopsLocks() {
        assertNull(next(at(8), goal = true))
    }

    @Test fun dailyMaxStopsLocksAndIsConfigurable() {
        assertNull(next(at(8), shown = 6, tier = 0))
        assertEquals(at(10), next(at(8), shown = 5, tier = 0)) // 5 < 6
        assertNull(next(at(8), shown = 2, policy = p.copy(maxPerDay = 2)))
    }

    @Test fun snoozeLimitIsTwoPerDay() {
        assertTrue(canSnooze(0, p)); assertTrue(canSnooze(1, p)); assertFalse(canSnooze(2, p))
        assertFalse(canSnooze(0, p.copy(maxSnoozePerDay = 0)))
    }

    @Test fun snoozeUntilInTheFutureDelaysTheLock() {
        val now = at(10, 1)
        assertEquals(at(10, 11), next(now, snooze = at(10, 11)))
        assertEquals(at(10), next(now, snooze = at(9))) // geçmiş ertele etkisiz
        assertNull(next(at(20, 50), last = at(17, 40), snooze = at(21, 30)))
    }

    @Test fun snoozeReplaysTheSameTierAfterSnoozeMinutes() {
        val st = LockState(day = day.toString(), shown = 1, tier = 1, tierRefMs = null)
        val sn = applyLockSnooze(st, at(10, 2), p)!!
        assertEquals(0, sn.tier)
        assertEquals(1, sn.snoozeCount)
        assertEquals(at(10, 12), next(at(10, 2), shown = sn.shown, snooze = sn.snoozeUntilMs, tier = sn.tier))
        val limit = st.copy(snoozeCount = 2)
        assertNull(applyLockSnooze(limit, at(10, 2), p))
    }

    @Test fun lastFiveMinutesBeforeWindowEnd() {
        // son kayıt 17:56 -> 20:56 (bitişten 4 dk önce) geçerli; 17:58 -> 20:58 de; bitiş 21:00 dahil, sonrası null
        assertEquals(at(20, 56), next(at(18), last = at(17, 56)))
        assertEquals(at(21), next(at(18), last = at(18)))
        assertNull(next(at(18), last = at(18, 1)))
    }

    @Test fun midnightBoundaryUsesTodaysIntakeOnly() {
        // dünkü kayıt referans sayılmaz; bugün aralık başından hesaplanır
        assertEquals(at(10), next(at(8), last = at(23, 30, day.minusDays(1))))
        assertEquals(at(10, d = day.plusDays(1)), next(at(0, 30, day.plusDays(1)), last = at(23, 30)))
    }

    @Test fun lockCrossingMidnightWindowIsNull() {
        val now = at(23, 50)
        assertNull(nextLockAtMs(now, zone, 420, 1260, at(21), 0, null, false, p))
    }

    @Test fun springForwardDayCountsRealElapsedTime() {
        val z = ZoneId.of("Europe/Berlin")
        val d = LocalDate.of(2026, 3, 29) // 02:00 -> 03:00
        val start = d.atStartOfDay(z).plusMinutes(420).toInstant().toEpochMilli()
        val now = start + 30 * m
        assertEquals(start + 3 * h, next(now, z = z))
        val last = start + 60 * m
        assertEquals(last + 3 * h, next(now, last = last, z = z))
    }

    @Test fun fallBackDayCountsRealElapsedTime() {
        val z = ZoneId.of("Europe/Berlin")
        val d = LocalDate.of(2026, 10, 25) // 03:00 -> 02:00, gün 25 saat
        val start = d.atStartOfDay(z).plusMinutes(420).toInstant().toEpochMilli()
        assertEquals(start + 3 * h, next(start + m, z = z))
        val end = d.atStartOfDay(z).plusMinutes(1260).toInstant().toEpochMilli()
        assertEquals(end, next(start, last = end - 3 * h, z = z))
    }

    @Test fun windowStartClampsEarlyIntake() {
        // 05:00'te içilen su: 08:00 hesaplanır ama pencere 09:00'da başlasa kilit 09:00'dan önce olmaz
        assertEquals(at(9), next(at(5), last = at(5), start = 540))
    }

    @Test fun lateFireSkipsMissedTiersAndConsumesOneQuota() {
        val st = LockState(day = day.toString(), tier = 0, tierRefMs = at(8))
        val now = at(15) // ref+7h: kademeler 3h, 5h, 6h geçmiş, 7h tam
        val due = next(now, last = at(8), shown = 0)
        val after = applyLockFire(st, due, now, at(8), p)!!
        assertEquals(1, after.shown)
        assertEquals(4, after.tier)
        assertEquals(at(16), next(now, last = at(8), shown = after.shown, tier = after.tier))
    }

    @Test fun duplicateOrEarlyFireDoesNotConsumeQuota() {
        val st = LockState(day = day.toString())
        val ref = at(8)
        val first = applyLockFire(st, at(11), at(11, 0), ref, p)!!
        assertEquals(1, first.shown)
        val dueNext = next(at(11, 0), last = ref, shown = first.shown, tier = first.tier)
        assertNull(applyLockFire(first, dueNext, at(11, 0), ref, p)) // aynı alarmın tekrarı
        assertNull(applyLockFire(st, at(11), at(10, 0), ref, p)) // erken
        assertNull(applyLockFire(st, null, at(11), ref, p)) // kilit yok
        assertEquals(1, applyLockFire(st, at(11), at(10, 59, day), ref, p)?.shown) // 1 dk tolerans
    }

    @Test fun everyValidFireAdvancesTierAndCounter() {
        var st = LockState(day = day.toString())
        val ref = at(8)
        val times = listOf(at(11), at(13), at(14), at(15))
        times.forEachIndexed { i, t ->
            val due = next(t, last = ref, shown = st.shown, tier = st.tier)
            assertEquals(t, due)
            st = applyLockFire(st, due, t, ref, p)!!
            assertEquals(i + 1, st.shown)
            assertEquals(i + 1, st.tier)
        }
    }
}
