package com.lyldz.ab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSuppressionTest {
    private val wl = setOf("com.example.notes")

    private fun deferral(
        inCall: Boolean = false,
        overlay: Boolean = true,
        screenOn: Boolean = true,
        keyguard: Boolean = false,
        pkg: String? = null,
        whitelist: Set<String> = wl,
    ) = lockDeferral(inCall, overlay, screenOn, keyguard, whitelist, { pkg })

    @Test fun shouldSuppressWhitelistNavAndProtectedApps() {
        assertTrue(shouldSuppress("com.example.notes", wl))
        assertTrue(shouldSuppress("com.waze", emptySet()))
        assertTrue(shouldSuppress("ru.yandex.yandexnavi", emptySet()))
        assertTrue(shouldSuppress("com.google.android.apps.maps", emptySet()))
        assertTrue(shouldSuppress("com.android.dialer", emptySet()))
        assertFalse(shouldSuppress("com.example.game", wl))
    }

    @Test fun withoutUsageAccessPackageIsNullAndNothingIsSuppressed() {
        assertFalse(shouldSuppress(null, wl))
        assertNull(deferral(pkg = null))
    }

    @Test fun deferralDecisions() {
        assertEquals(LockDeferral.CALL, deferral(inCall = true))
        assertEquals(LockDeferral.CALL, deferral(inCall = true, overlay = false))
        assertEquals(LockDeferral.SCREEN_OFF, deferral(screenOn = false))
        assertEquals(LockDeferral.KEYGUARD, deferral(keyguard = true))
        assertEquals(LockDeferral.SUPPRESSED_APP, deferral(pkg = "com.example.notes"))
        assertEquals(LockDeferral.SUPPRESSED_APP, deferral(pkg = "com.waze", whitelist = emptySet()))
        assertNull(deferral(pkg = "com.example.game"))
    }

    @Test fun softModeIgnoresScreenKeyguardAndForeground() {
        assertNull(deferral(overlay = false, screenOn = false, keyguard = true, pkg = "com.waze"))
    }

    @Test fun foregroundIsOnlyQueriedWhenNeeded() {
        var calls = 0
        lockDeferral(true, true, true, false, wl, { calls++; null })
        lockDeferral(false, true, false, false, wl, { calls++; null })
        assertEquals(0, calls)
        lockDeferral(false, true, true, false, wl, { calls++; null })
        assertEquals(1, calls)
    }

    @Test fun sanitizeWhitelistKeepsValidPackagesAndCapsAtFifty() {
        val raw = listOf(" com.a.b ", "not a package", "", "x", "com.a.b", "1bad.name") + (1..60).map { "com.app.n%02d".format(it) }
        val out = sanitizeWhitelist(raw)
        assertEquals(MAX_LOCK_WHITELIST, out.size)
        assertTrue("com.a.b" in out)
        assertFalse("x" in out)
        assertFalse("1bad.name" in out)
    }

    @Test fun countdownAutoReleasesAndPausesWhileScreenIsOff() {
        val c = LockCountdown(5 * 60_000L, startMs = 1_000L)
        assertEquals(5 * 60_000L, c.remainingMs(1_000L))
        assertFalse(c.isExpired(1_000L + 4 * 60_000L))
        c.pause(1_000L + 2 * 60_000L)
        assertEquals(3 * 60_000L, c.remainingMs(1_000L + 60 * 60_000L)) // duran sayaç ilerlemez
        c.resume(10_000_000L)
        assertEquals(3 * 60_000L, c.remainingMs(10_000_000L))
        assertFalse(c.isExpired(10_000_000L + 3 * 60_000L - 1))
        assertTrue(c.isExpired(10_000_000L + 3 * 60_000L))
    }
}
