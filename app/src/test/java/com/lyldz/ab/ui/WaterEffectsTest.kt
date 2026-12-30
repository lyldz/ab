package com.lyldz.ab.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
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

    @Test fun orbVisualWaterLevel_emptyAndNegativeAreZeroAndKeepsRealLevels() {
        assertEquals(0f, orbVisualWaterLevel(0f), 0f)
        assertEquals(0f, orbVisualWaterLevel(-0.3f), 0f)
        assertEquals(0.5f, orbVisualWaterLevel(0.5f), 0f)
        assertEquals(1f, orbVisualWaterLevel(1f), 0f)
        assertEquals(1f, orbVisualWaterLevel(1.4f), 0f)
    }

    @Test fun shouldDrawOrbWater_onlyDrawsAboveEpsilon() {
        assertFalse(shouldDrawOrbWater(0f))
        assertFalse(shouldDrawOrbWater(-0.3f))
        assertFalse(shouldDrawOrbWater(ORB_WATER_VISIBLE_EPSILON * 0.5f))
        assertFalse(shouldDrawOrbWater(ORB_WATER_VISIBLE_EPSILON))
        assertTrue(shouldDrawOrbWater(ORB_WATER_VISIBLE_EPSILON * 1.1f))
        assertTrue(shouldDrawOrbWater(0.08f))
        assertTrue(shouldDrawOrbWater(0.5f))
        assertTrue(shouldDrawOrbWater(1f))
    }

    @Test fun orbSway_zeroGainIsFlat() {
        val offset = orbSwayOffset(swayPhase = 1.2f, waveGain = 0f, amplitudePx = 5f)
        assertEquals(0f, offset, 0f)
        assertEquals(0f, orbSwayTilt(x = 180f, centerX = 100f, innerRadius = 70f, swayOffsetPx = offset), 0f)
    }

    @Test fun orbSway_tiltIsSymmetricAndOppositeAcrossCenter() {
        val positive = orbSwayOffset(swayPhase = (PI / 2).toFloat(), waveGain = 1f, amplitudePx = 5f)
        val negative = orbSwayOffset(swayPhase = (3 * PI / 2).toFloat(), waveGain = 1f, amplitudePx = 5f)
        assertEquals(5f, positive, 1e-4f)
        assertEquals(-5f, negative, 1e-4f)
        assertEquals(0f, orbSwayTilt(100f, 100f, 70f, positive), 1e-5f)
        assertEquals(5f, orbSwayTilt(170f, 100f, 70f, positive), 1e-4f)
        assertEquals(-5f, orbSwayTilt(30f, 100f, 70f, positive), 1e-4f)
        assertEquals(-5f, orbSwayTilt(170f, 100f, 70f, negative), 1e-4f)
        // Disk dışına taşan x değerleri uçtaki eğimle sınırlanır
        assertEquals(5f, orbSwayTilt(400f, 100f, 70f, positive), 1e-4f)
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
        assertEquals(520L, DROPLET_FLIGHT_MS)
        assertEquals(0f, dropletProgress(0L), 0f)
        assertEquals(0.5f, dropletProgress(260L), 1e-5f)
        assertEquals(1f, dropletProgress(700L), 0f)
        assertFalse(hasDropletImpacted(0L))
        assertFalse(hasDropletImpacted(519L))
        assertTrue(hasDropletImpacted(520L))
        assertTrue(hasDropletImpacted(650L))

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

    @Test fun clusterSatellites_fanOutFiveToSevenDropletsWithWideSpreadAndStagger() {
        assertEquals(4, clusterSatelliteCount(100))
        assertEquals(5, clusterSatelliteCount(200))
        assertEquals(6, clusterSatelliteCount(350))
        assertEquals(6, clusterSatelliteCount(500))

        // Toplam damla sayısı her zaman 5..7 arasında
        assertEquals(5, clusterTotalDropletCount(100))
        assertEquals(6, clusterTotalDropletCount(200))
        assertEquals(7, clusterTotalDropletCount(400))

        // Yelpaze genişliği her hacimde 55..80 dp aralığında
        val spread100 = clusterSpreadDp(100)
        val spread200 = clusterSpreadDp(200)
        val spread400 = clusterSpreadDp(400)
        assertTrue(spread100 in 55f..80f)
        assertTrue(spread200 in 55f..80f)
        assertTrue(spread400 in 55f..80f)
        assertTrue(spread400 > spread200)

        val specs200 = clusterSatelliteSpecs(200, seed = 2L)
        val specs400 = clusterSatelliteSpecs(400, seed = 2L)
        assertEquals(5, specs200.size)
        assertEquals(6, specs400.size)
        assertTrue(specs400.all { it.radiusRatio in 0.3f..0.7f && it.lagT > 0f })
        // Kademeli varış için farklı lagT değerleri
        assertEquals(specs400.size, specs400.map { it.lagT }.distinct().size)

        // Farklı tohumlar yanal işareti çevirir
        val flipped = clusterSatelliteSpecs(200, seed = 3L)
        assertEquals(-specs200.first().lateralOffsetRatio, flipped.first().lateralOffsetRatio, 1e-5f)

        // Uydu damlacıklar başlangıçta start'tan çıkar, ortada genişçe ayrılır, sonda end'e kavuşur
        val start = Point2D(200f, 700f)
        val end = Point2D(200f, 300f)
        val control = dropletControlPoint(start, end, arcSide = 1f)
        val spec = specs200.first()
        val p0 = clusterSatellitePosition(start, control, end, spec, easedProgress = 0f, spreadPx = spread200)
        val pMid = clusterSatellitePosition(start, control, end, spec, easedProgress = 0.5f, spreadPx = spread200)
        val p1 = clusterSatellitePosition(start, control, end, spec, easedProgress = 1f, spreadPx = spread200)
        val mainMid = quadraticBezierPoint(start, control, end, 0.5f)

        assertEquals(start.x, p0.x, 1e-4f)
        assertEquals(start.y, p0.y, 1e-4f)
        assertTrue(pMid.x != mainMid.x || pMid.y != mainMid.y)
        assertEquals(end.x, p1.x, 1e-4f)
        assertEquals(end.y, p1.y, 1e-4f)
    }

    @Test fun bubbleStyle_largeGlassRadiusAndConcentricRipplesWithNoBeadScatter() {
        assertTrue(BUBBLE_BASE_RADIUS_DP in 13f..15f)
        assertTrue(impactSplashBeadSpecs(DropletStyle.BUBBLE, 200).isEmpty())
        assertTrue(impactSplashBeadSpecs(DropletStyle.BUBBLE, 400).isEmpty())

        val earlyRings = bubbleImpactRippleRings(0.1f)
        val midRings = bubbleImpactRippleRings(0.5f)
        val endRings = bubbleImpactRippleRings(1f)

        assertEquals(1, earlyRings.size)
        assertEquals(2, midRings.size)
        assertTrue(midRings.first().radiusRatio > earlyRings.first().radiusRatio)
        assertTrue(midRings.first().alpha < earlyRings.first().alpha)
        assertTrue(midRings[0].radiusRatio > midRings[1].radiusRatio)
        assertTrue(endRings.isEmpty())
    }

    @Test fun tailStyle_curvedRibbonTapersWithConfiguredOpacityAndDirectionalSplash() {
        assertTrue(TAIL_HEAD_RADIUS_DP in 6f..8f)
        assertTrue(TAIL_RIBBON_LENGTH_DP in 50f..65f)
        assertEquals(0.35f, TAIL_MIN_OPACITY, 1e-5f)
        assertEquals(0.75f, TAIL_MAX_OPACITY, 1e-5f)

        val start = Point2D(40f, 180f)
        val end = Point2D(260f, 200f)
        val control = Point2D(150f, 20f)
        val samples = tailRibbonSamples(start, control, end, easedProgress = 0.65f, targetLengthPx = 120f, segments = 12)

        assertEquals(13, samples.size)
        assertEquals(TAIL_MIN_OPACITY, samples.first().opacity, 1e-5f)
        assertEquals(TAIL_MAX_OPACITY, samples.last().opacity, 1e-5f)
        assertTrue(samples.last().widthFactor > samples.first().widthFactor)
        assertTrue(samples.all { it.opacity in TAIL_MIN_OPACITY..TAIL_MAX_OPACITY })

        // Yönlü sıçrama: sağa giderken çoğunluk +X, sola giderken çoğunluk -X
        val rightSplash = impactSplashBeadSpecs(DropletStyle.TAIL, 200, directionSign = 1f)
        val leftSplash = impactSplashBeadSpecs(DropletStyle.TAIL, 200, directionSign = -1f)
        assertTrue(rightSplash.size in 4..5)
        assertTrue(rightSplash.count { it.vxRatio > 0f } > rightSplash.count { it.vxRatio < 0f })
        assertTrue(leftSplash.count { it.vxRatio < 0f } > leftSplash.count { it.vxRatio > 0f })
    }

    @Test fun impactSplash_clusterCrownHasSevenToEightBeadsAndFollowsGravityArc() {
        val cluster200 = impactSplashBeadSpecs(DropletStyle.CLUSTER, 200)
        val cluster400 = impactSplashBeadSpecs(DropletStyle.CLUSTER, 400)
        val tail200 = impactSplashBeadSpecs(DropletStyle.TAIL, 200)

        assertEquals(7, cluster200.size)
        assertEquals(8, cluster400.size)
        assertTrue(cluster200.size > tail200.size)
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
