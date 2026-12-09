package com.lyldz.ab.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterEffectsTest {
    @Test fun waveAmplitude_offIsFlat() {
        assertEquals(0f, waveAmplitudeTarget(false), 0f)
        assertEquals(1f, waveAmplitudeTarget(true), 0f)
    }

    @Test fun overflowTarget_offIsZeroEvenWhenExceeded() {
        assertEquals(0f, overflowTarget(false, 1.5f), 0f)
        assertEquals(0f, overflowTarget(true, 0.9f), 0f)
        assertEquals(1f, overflowTarget(true, 1.5f), 0f)
        assertEquals(0.5f, overflowTarget(true, 1.25f), 1e-6f)
    }

    @Test fun overflowDrawn_onlyWhenEnabledAndExceeded() {
        assertFalse(shouldDrawOverflow(false, 1f))
        assertFalse(shouldDrawOverflow(true, 0f))
        assertTrue(shouldDrawOverflow(true, 0.5f))
    }
}
