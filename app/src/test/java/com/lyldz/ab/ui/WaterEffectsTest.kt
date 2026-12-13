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

    @Test fun goalGlow_activatesAt100PercentAndFadesBelow() {
        assertEquals(0f, goalGlowTarget(0f), 0f)
        assertEquals(0f, goalGlowTarget(0.99f), 0f)
        assertEquals(1f, goalGlowTarget(1f), 0f)
        assertEquals(1f, goalGlowTarget(1.35f), 0f)
        assertFalse(shouldDrawGoalGlow(0f))
        assertFalse(shouldDrawGoalGlow(0.01f))
        assertTrue(shouldDrawGoalGlow(0.25f))
    }

    @Test fun waterChangeDirection_detectsAddRemoveAndNoop() {
        assertEquals(WaterChangeDirection.INCREASE, waterChangeDirection(0.4f, 0.5f))
        assertEquals(WaterChangeDirection.DECREASE, waterChangeDirection(0.5f, 0.4f))
        assertEquals(WaterChangeDirection.NONE, waterChangeDirection(0.5f, 0.502f))
        assertEquals(WaterChangeDirection.NONE, waterChangeDirection(0.5f, 0.498f))
    }

    @Test fun shouldSpawnDroplet_requiresMotionCanAddAndCoordinates() {
        assertTrue(shouldSpawnDroplet(motionEnabled = true, canAdd = true, hasCoordinates = true))
        assertFalse(shouldSpawnDroplet(motionEnabled = false, canAdd = true, hasCoordinates = true))
        assertFalse(shouldSpawnDroplet(motionEnabled = true, canAdd = false, hasCoordinates = true))
        assertFalse(shouldSpawnDroplet(motionEnabled = true, canAdd = true, hasCoordinates = false))
    }

    @Test fun orbWaterSurfaceY_mapsFractionFromBottomToTop() {
        val inner = orbInnerRadius(outerRadius = 100f, ringInsetPx = 12f)
        assertEquals(70f, inner, 1e-5f)
        assertEquals(270f, orbWaterSurfaceY(centerY = 200f, innerRadius = inner, fraction = 0f), 1e-5f)
        assertEquals(200f, orbWaterSurfaceY(centerY = 200f, innerRadius = inner, fraction = 0.5f), 1e-5f)
        assertEquals(130f, orbWaterSurfaceY(centerY = 200f, innerRadius = inner, fraction = 1f), 1e-5f)
        // 1.0 üstü ve 0.0 altı güvenli şekilde kırpılır
        assertEquals(130f, orbWaterSurfaceY(centerY = 200f, innerRadius = inner, fraction = 1.4f), 1e-5f)
        assertEquals(270f, orbWaterSurfaceY(centerY = 200f, innerRadius = inner, fraction = -0.2f), 1e-5f)
    }

    @Test fun quadraticBezier_hitsEndpointsAndArcsAboveEnd() {
        val start = Point2D(200f, 700f)
        val end = Point2D(200f, 300f)
        val controlRight = dropletControlPoint(start, end, arcSide = 1f)
        val controlLeft = dropletControlPoint(start, end, arcSide = -1f)

        assertTrue(controlRight.x > start.x)
        assertTrue(controlLeft.x < start.x)
        assertTrue(controlRight.y < end.y)

        val p0 = quadraticBezierPoint(start, controlRight, end, 0f)
        val p1 = quadraticBezierPoint(start, controlRight, end, 1f)
        val pMid = quadraticBezierPoint(start, controlRight, end, 0.5f)
        assertEquals(start.x, p0.x, 1e-4f)
        assertEquals(start.y, p0.y, 1e-4f)
        assertEquals(end.x, p1.x, 1e-4f)
        assertEquals(end.y, p1.y, 1e-4f)
        assertTrue(pMid.x > start.x)

        // Başlangıçta yukarı hareket eder (dy < 0)
        val tanStart = quadraticBezierTangent(start, controlRight, end, 0f)
        assertTrue(tanStart.y < 0f)
    }

    @Test fun dropletTiming_progressAndImpactBounds() {
        assertEquals(0f, dropletProgress(0L, 310L), 0f)
        assertEquals(0.5f, dropletProgress(155L, 310L), 1e-5f)
        assertEquals(1f, dropletProgress(500L, 310L), 0f)
        assertFalse(hasDropletImpacted(0L, 310L))
        assertFalse(hasDropletImpacted(309L, 310L))
        assertTrue(hasDropletImpacted(310L, 310L))
        assertTrue(hasDropletImpacted(400L, 310L))

        assertEquals(0f, easeInOutDroplet(0f), 0f)
        assertEquals(1f, easeInOutDroplet(1f), 0f)
        assertTrue(easeInOutDroplet(0.5f) in 0.25f..0.75f)
    }

    @Test fun undoDropletFrame_detachesAndFadesCleanly() {
        val start = undoDropletFrame(0f)
        val mid = undoDropletFrame(0.5f)
        val end = undoDropletFrame(1f)

        assertEquals(1f, start.alpha, 1e-5f)
        assertEquals(1f, start.scale, 1e-5f)
        assertEquals(0f, start.offsetXRatio, 1e-5f)

        assertTrue(mid.alpha in 0.1f..0.8f)
        assertTrue(mid.offsetXRatio > 0f)
        assertTrue(mid.scale < start.scale)

        assertEquals(0f, end.alpha, 1e-5f)
        assertTrue(end.scale < mid.scale)
    }

    @Test fun visualDrankMlForFlight_neverDipsBeforeAsyncDbUpdateAndRisesOnImpact() {
        // 400 ml içilmişken +200 eklendi; DB henüz 400 iken geri düşmemeli
        assertEquals(400, visualDrankMlForFlight(actualDrankMl = 400, hasFlyingDroplets = true, burstBaseDrankMl = 400, landedBurstMl = 0))
        // DB 600 oldu ama damla hâlâ havada → 400'de bekler
        assertEquals(400, visualDrankMlForFlight(actualDrankMl = 600, hasFlyingDroplets = true, burstBaseDrankMl = 400, landedBurstMl = 0))
        // Ardışık 2. damla havadayken 1. damla (+200) indi → 600'e çıkar
        assertEquals(600, visualDrankMlForFlight(actualDrankMl = 800, hasFlyingDroplets = true, burstBaseDrankMl = 400, landedBurstMl = 200))
        // Tüm damlalar indi → gerçek değere eşit
        assertEquals(800, visualDrankMlForFlight(actualDrankMl = 800, hasFlyingDroplets = false, burstBaseDrankMl = 400, landedBurstMl = 400))
    }
}
