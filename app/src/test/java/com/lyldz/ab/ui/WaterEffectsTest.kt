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

    @Test fun dropletVolumeScale_matchesReferenceAndBounds() {
        // 200 ml referans 1.0x, 400 ml tam 2.0x
        assertEquals(1.0f, dropletVolumeScale(200), 1e-5f)
        assertEquals(2.0f, dropletVolumeScale(400), 1e-5f)
        assertEquals(1.5f, dropletVolumeScale(300), 1e-5f)
        assertEquals(2.5f, dropletVolumeScale(500), 1e-5f)

        // Alt sınır: 50-100 ml görünür kalır (0.55x)
        assertEquals(DROPLET_MIN_SCALE, dropletVolumeScale(0), 1e-5f)
        assertEquals(DROPLET_MIN_SCALE, dropletVolumeScale(50), 1e-5f)
        assertEquals(DROPLET_MIN_SCALE, dropletVolumeScale(100), 1e-5f)

        // Üst sınır: 600-2000 ml ekranı kaplamaz (2.6x)
        assertEquals(DROPLET_MAX_SCALE, dropletVolumeScale(600), 1e-5f)
        assertEquals(DROPLET_MAX_SCALE, dropletVolumeScale(1000), 1e-5f)
        assertEquals(DROPLET_MAX_SCALE, dropletVolumeScale(2000), 1e-5f)
    }

    @Test fun rippleImpulseForVolume_scalesWithMlAndSofterOnUndo() {
        val add100 = rippleImpulseForVolume(100, isUndo = false)
        val add200 = rippleImpulseForVolume(200, isUndo = false)
        val add400 = rippleImpulseForVolume(400, isUndo = false)
        val undo200 = rippleImpulseForVolume(200, isUndo = true)
        val undo400 = rippleImpulseForVolume(400, isUndo = true)

        assertTrue(add100 < add200)
        assertTrue(add200 < add400)
        assertTrue(undo200 > 0f && undo200 < add200)
        assertTrue(undo400 > undo200 && undo400 < add400)
    }

    @Test fun undoDropletTrajectoryAndFade_detachesOutwardAndScalesByMl() {
        val start = Point2D(200f, 350f)
        val end = Point2D(70f, 700f)
        val control = undoDropletControlPoint(start, end, arcSide = -1f)

        // Önce su yüzeyinden hafifçe yukarı ve sola kopar
        assertTrue(control.y < start.y)
        assertTrue(control.x < (start.x + end.x) * 0.5f)

        // Başlangıç/bitiş noktaları ve ilerleme eğrisi
        assertEquals(0f, easeOutUndoDroplet(0f), 0f)
        assertEquals(1f, easeOutUndoDroplet(1f), 0f)
        val p0 = quadraticBezierPoint(start, control, end, easeOutUndoDroplet(0f))
        val p1 = quadraticBezierPoint(start, control, end, easeOutUndoDroplet(1f))
        assertEquals(start.x, p0.x, 1e-4f)
        assertEquals(start.y, p0.y, 1e-4f)
        assertEquals(end.x, p1.x, 1e-4f)
        assertEquals(end.y, p1.y, 1e-4f)

        // İlk yarıda tam görünür, sonunda yumuşakça sönümlenir
        assertEquals(1f, undoDropletAlpha(0f), 1e-5f)
        assertEquals(1f, undoDropletAlpha(0.5f), 1e-5f)
        assertTrue(undoDropletAlpha(0.75f) in 0.2f..0.8f)
        assertEquals(0f, undoDropletAlpha(1f), 1e-5f)

        // Miktara göre ölçek: 400 ml geri alma damlası 200 ml'nin 2 katıdır
        assertEquals(1.0f, undoDropletDynamicScale(0f, 200), 1e-5f)
        assertEquals(2.0f, undoDropletDynamicScale(0f, 400), 1e-5f)
        assertTrue(undoDropletDynamicScale(1f, 200) < undoDropletDynamicScale(0f, 200))
    }

    @Test fun dropletStyle_parsesIdsCaseInsensitivelyAndFallsBackToCluster() {
        assertEquals(DropletStyle.CLUSTER, DropletStyle.DEFAULT)
        assertEquals(DropletStyle.BUBBLE, DropletStyle.fromId("bubble"))
        assertEquals(DropletStyle.TAIL, DropletStyle.fromId("TAIL"))
        assertEquals(DropletStyle.CLUSTER, DropletStyle.fromId("  Cluster "))
        assertEquals(DropletStyle.CLUSTER, DropletStyle.fromId(null))
        assertEquals(DropletStyle.CLUSTER, DropletStyle.fromId(""))
        assertEquals(DropletStyle.CLUSTER, DropletStyle.fromId("unknown_style"))
    }

    @Test fun bubbleSquashStretch_stretchesMidFlightAndPreservesArea() {
        val start = bubbleSquashStretch(0f)
        val mid = bubbleSquashStretch(0.5f)
        val end = bubbleSquashStretch(1f)

        assertEquals(1f, start.along, 1e-5f)
        assertEquals(1f, start.across, 1e-5f)
        assertTrue(mid.along > 1.1f)
        assertTrue(mid.across < 0.95f)
        assertEquals(1f, mid.along * mid.across, 1e-4f)
        assertEquals(1f, end.along, 1e-4f)
        assertEquals(1f, end.across, 1e-4f)
    }

    @Test fun clusterSatellites_scaleCountWithVolumeAndConvergeAtEndpoints() {
        assertEquals(2, clusterSatelliteCount(100))
        assertEquals(3, clusterSatelliteCount(200))
        assertEquals(4, clusterSatelliteCount(300))
        assertEquals(5, clusterSatelliteCount(350))
        assertEquals(6, clusterSatelliteCount(500))

        val specs200 = clusterSatelliteSpecs(200, seed = 2L)
        val specs400 = clusterSatelliteSpecs(400, seed = 2L)
        assertEquals(3, specs200.size)
        assertEquals(5, specs400.size)
        assertTrue(specs400.all { it.radiusRatio in 0.2f..0.7f && it.lagT > 0f })

        // Farklı tohumlar yanal işareti çevirir
        val flipped = clusterSatelliteSpecs(200, seed = 3L)
        assertEquals(-specs200.first().lateralOffsetRatio, flipped.first().lateralOffsetRatio, 1e-5f)

        // Uydu damlacıklar başlangıçta start'tan çıkar, ortada ayrılır, sonda end'e kavuşur
        val start = Point2D(200f, 700f)
        val end = Point2D(200f, 300f)
        val control = dropletControlPoint(start, end, arcSide = 1f)
        val spec = specs200.first()
        val p0 = clusterSatellitePosition(start, control, end, spec, easedProgress = 0f, spreadPx = 30f)
        val pMid = clusterSatellitePosition(start, control, end, spec, easedProgress = 0.5f, spreadPx = 30f)
        val p1 = clusterSatellitePosition(start, control, end, spec, easedProgress = 1f, spreadPx = 30f)
        val mainMid = quadraticBezierPoint(start, control, end, 0.5f)

        assertEquals(start.x, p0.x, 1e-4f)
        assertEquals(start.y, p0.y, 1e-4f)
        assertTrue(pMid.x != mainMid.x || pMid.y != mainMid.y)
        assertEquals(end.x, p1.x, 1e-4f)
        assertEquals(end.y, p1.y, 1e-4f)
    }

    @Test fun impactSplash_clusterIsRicherAndBeadsFollowGravityArc() {
        val cluster200 = impactSplashBeadSpecs(DropletStyle.CLUSTER, 200)
        val cluster400 = impactSplashBeadSpecs(DropletStyle.CLUSTER, 400)
        val bubble200 = impactSplashBeadSpecs(DropletStyle.BUBBLE, 200)
        val tail200 = impactSplashBeadSpecs(DropletStyle.TAIL, 200)

        assertTrue(cluster200.size > bubble200.size)
        assertTrue(cluster400.size > cluster200.size)
        assertEquals(bubble200.size, tail200.size)
        assertTrue(cluster400.all { it.vyRatio < 0f && it.radiusRatio > 0f })

        val spec = cluster200.first()
        val f0 = splashBeadFrame(spec, progress = 0f, spreadPx = 30f, gravityPx = 80f)
        val fEarly = splashBeadFrame(spec, progress = 0.25f, spreadPx = 30f, gravityPx = 80f)
        val fEnd = splashBeadFrame(spec, progress = 1f, spreadPx = 30f, gravityPx = 80f)

        assertEquals(0f, f0.offsetX, 1e-5f)
        assertEquals(0f, f0.offsetY, 1e-5f)
        assertEquals(1f, f0.alpha, 1e-5f)
        // İlk aşamada yukarı fırlar (offsetY < 0)
        assertTrue(fEarly.offsetY < 0f)
        // Yerçekimiyle aşağı kıvrılır ve sonunda tamamen sönümlenir
        assertTrue(fEnd.offsetY > fEarly.offsetY)
        assertEquals(0f, fEnd.alpha, 1e-5f)
        assertTrue(fEnd.scale < f0.scale)
    }
}
