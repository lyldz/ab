package com.lyldz.ab.notify

import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NextReminderAtMsTest {
    private val utc = ZoneId.of("UTC")

    private fun today(
        settings: Settings = Settings(
            onboarded = true,
            remindersEnabled = true,
            windowStartMin = 6 * 60,
            windowEndMin = 20 * 60,
            customReminderIntervalMin = 60,
            goalOverrideMl = 2000,
        ),
        drankMl: Int = 400,
        anchorMin: Int? = 9 * 60 + 30,
        goalMl: Int = settings.goalOverrideMl ?: 2000,
    ) = AbRepository.Today(
        goalMl = goalMl,
        drankMl = drankMl,
        anchorMin = anchorMin,
        settings = settings,
        entries = emptyList(),
    )

    @Test
    fun returnsFutureEpochMsInsideWindowUsingAnchorAndInterval() {
        val now = ZonedDateTime.of(2026, 12, 28, 10, 0, 30, 0, utc)
        val expected = ZonedDateTime.of(2026, 12, 28, 10, 30, 0, 0, utc).toInstant().toEpochMilli()

        assertEquals(expected, computeNextReminderAtMs(now, today(anchorMin = 9 * 60 + 30)))
    }

    @Test
    fun returnsFirstPlannedReminderBeforeWindowStart() {
        val now = ZonedDateTime.of(2026, 12, 28, 5, 30, 0, 0, utc)
        val expected = ZonedDateTime.of(2026, 12, 28, 7, 0, 0, 0, utc).toInstant().toEpochMilli()

        assertEquals(expected, computeNextReminderAtMs(now, today(drankMl = 0, anchorMin = null)))
    }

    @Test
    fun returnsNullWhenRemindersDisabledOrNotOnboarded() {
        val now = ZonedDateTime.of(2026, 12, 28, 10, 0, 0, 0, utc)
        val base = today().settings

        assertNull(computeNextReminderAtMs(now, today(settings = base.copy(remindersEnabled = false))))
        assertNull(computeNextReminderAtMs(now, today(settings = base.copy(onboarded = false))))
    }

    @Test
    fun returnsNullWhenOutsideWindowOrNextSlotPastWindowEnd() {
        val afterBedWindow = ZonedDateTime.of(2026, 12, 28, 20, 5, 0, 0, utc)
        assertNull(computeNextReminderAtMs(afterBedWindow, today(anchorMin = 18 * 60)))

        // 19:30'da içilmiş, 60 dk aralık -> 20:30 pencere dışı (20:00)
        val nearEnd = ZonedDateTime.of(2026, 12, 28, 19, 30, 0, 0, utc)
        assertNull(computeNextReminderAtMs(nearEnd, today(anchorMin = 19 * 60 + 30)))
    }

    @Test
    fun returnsNullWhenGoalOrDailyCapReached() {
        val now = ZonedDateTime.of(2026, 12, 28, 10, 0, 0, 0, utc)

        assertNull(computeNextReminderAtMs(now, today(drankMl = 2000, goalMl = 2000)))
        assertNull(computeNextReminderAtMs(now, today(drankMl = 4000, goalMl = 2000)))
    }

    @Test
    fun returnsNullWhenReminderIsDueNowOrOverdue() {
        // 09:00 çıpa + 60 dk = 10:00; şimdi 10:00:00 (eşit) veya 10:15:20 (gecikmiş) -> kronometre yok
        val exactDue = ZonedDateTime.of(2026, 12, 28, 10, 0, 0, 0, utc)
        val overdue = ZonedDateTime.of(2026, 12, 28, 10, 15, 20, 0, utc)
        val t = today(anchorMin = 9 * 60)

        assertNull(computeNextReminderAtMs(exactDue, t))
        assertNull(computeNextReminderAtMs(overdue, t))

        // 1 saniye önce hâlâ gelecekte
        val oneSecBefore = ZonedDateTime.of(2026, 12, 28, 9, 59, 59, 0, utc)
        val expected = ZonedDateTime.of(2026, 12, 28, 10, 0, 0, 0, utc).toInstant().toEpochMilli()
        assertEquals(expected, computeNextReminderAtMs(oneSecBefore, t))
    }
}
