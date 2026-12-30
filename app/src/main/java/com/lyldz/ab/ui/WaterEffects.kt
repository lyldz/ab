package com.lyldz.ab.ui

import java.util.Locale
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Uçan su damlası görsel stilleri (DataStore ve JSON yedekleme ile uyumlu kararlı kimlikler). */
enum class DropletStyle(val id: String) {
    /** Seçenek 1 — Cam Su Küresi: tek büyük yarı saydam cam küre (izsiz) + çarpmada eş merkezli dalga halkası. */
    BUBBLE("bubble"),
    /** Seçenek 2 — Akış Kuyruğu: Bezier eğrisini izleyen uzun, incelen su şeridi + ince baş ve yönlü çarpma sıçraması. */
    TAIL("tail"),
    /** Seçenek 3 — Çoklu Sıvı Serpintisi (varsayılan): genişçe açılan 5–7 damlacık + zengin taç sıçraması (7–8 boncuk). */
    CLUSTER("cluster"),
    ;

    companion object {
        val DEFAULT: DropletStyle = CLUSTER

        fun fromId(raw: String?): DropletStyle {
            val normalized = raw?.trim()?.lowercase(Locale.ROOT) ?: return DEFAULT
            return entries.firstOrNull { it.id == normalized || it.name.equals(normalized, ignoreCase = true) }
                ?: DEFAULT
        }
    }
}

/** Su efekti anahtarlarının ve animasyon kinematiğinin saf mantığı (birim test edilebilir). */

internal const val DROPLET_FLIGHT_MS = 520L
internal const val UNDO_DROPLET_MS = 520L
internal const val SPLASH_DURATION_MS = 380L
internal const val DROPLET_REFERENCE_ML = 200f
internal const val DROPLET_MIN_SCALE = 0.55f
internal const val DROPLET_MAX_SCALE = 2.6f

internal const val BUBBLE_BASE_RADIUS_DP = 14f
internal const val TAIL_HEAD_RADIUS_DP = 7f
internal const val TAIL_RIBBON_LENGTH_DP = 58f
internal const val TAIL_MIN_OPACITY = 0.35f
internal const val TAIL_MAX_OPACITY = 0.75f
internal const val CLUSTER_MAIN_RADIUS_DP = 6.2f
internal const val CLUSTER_BASE_SPREAD_DP = 66f
internal const val CLUSTER_MIN_SPREAD_DP = 55f
internal const val CLUSTER_MAX_SPREAD_DP = 80f

/**
 * Eklenen veya silinen su miktarına (ml) göre damla boyut çarpanı:
 * 200 ml → 1.0x (referans), 400 ml → 2.0x; alt sınır 0.55x (küçük miktarlar görünür kalır),
 * üst sınır 2.6x (çok yüksek miktarlar ekranı kaplamaz).
 */
internal fun dropletVolumeScale(ml: Int): Float =
    (ml.coerceAtLeast(0) / DROPLET_REFERENCE_ML).coerceIn(DROPLET_MIN_SCALE, DROPLET_MAX_SCALE)

/**
 * Su yüzeyindeki çarpma (ekleme) veya çekilme (geri alma) dalga/çalkantı şiddeti.
 * Damla hacmi büyüdükçe çalkantı artar; geri almada daha yumuşak bir çekilme dalgası üretir.
 */
internal fun rippleImpulseForVolume(ml: Int, isUndo: Boolean = false): Float {
    val volScale = dropletVolumeScale(ml)
    val base = (0.58f * volScale).coerceIn(0.32f, 1.55f)
    return if (isUndo) base * 0.72f else base
}

internal data class Point2D(val x: Float, val y: Float)

internal enum class WaterChangeDirection {
    INCREASE,
    DECREASE,
    NONE,
}

internal data class UndoDropletFrame(
    val offsetXRatio: Float,
    val offsetYRatio: Float,
    val alpha: Float,
    val scale: Float,
)

/** Dalga genlik çarpanı hedefi: "Sürekli su dalgası" kapalıyken yüzey düz ve durgun (0). */
internal fun waveAmplitudeTarget(waveEnabled: Boolean): Float = if (waveEnabled) 1f else 0f

/** Taşma hedefi (0..1): "Taşma efekti" kapalıyken ya da hedef aşılmamışken 0 → halka ve zerrecik çizilmez. */
internal fun overflowTarget(showOverflow: Boolean, fraction: Float): Float =
    if (showOverflow) ((fraction - 1f) / 0.5f).coerceIn(0f, 1f) else 0f

/** Taşma halkası/zerrecikleri çizilsin mi? Kapalıyken hiçbir koşulda çizilmez. */
internal fun shouldDrawOverflow(showOverflow: Boolean, overflow: Float): Boolean = showOverflow && overflow > 0.01f

/** %100 hedef dış parlaması hedefi: hedefe ulaşılınca 1, altına düşünce 0 (yumuşak sönüm). */
internal fun goalGlowTarget(fraction: Float): Float = if (fraction >= 1f) 1f else 0f

/** Hedef parlaması çizilsin mi? */
internal fun shouldDrawGoalGlow(goalGlow: Float): Boolean = goalGlow > 0.01f

/** Su seviyesi değişim yönü: ekleme (INCREASE), geri alma/silme (DECREASE) veya sabit (NONE). */
internal fun waterChangeDirection(
    previousFraction: Float,
    currentFraction: Float,
    epsilon: Float = 0.005f,
): WaterChangeDirection {
    val delta = currentFraction - previousFraction
    return when {
        delta > epsilon -> WaterChangeDirection.INCREASE
        delta < -epsilon -> WaterChangeDirection.DECREASE
        else -> WaterChangeDirection.NONE
    }
}

/** Uçan su damlası yalnızca "Dolum çalkantısı" açık, ekleme mümkün ve koordinatlar hazırken başlar. */
internal fun shouldSpawnDroplet(
    motionEnabled: Boolean,
    canAdd: Boolean,
    hasCoordinates: Boolean,
): Boolean = motionEnabled && canAdd && hasCoordinates

/** WaterOrb iç su diski yarıçapı (Vessels.kt ile tek kaynak). */
internal fun orbInnerRadius(outerRadius: Float, ringInsetPx: Float): Float =
    (outerRadius * 0.82f - ringInsetPx).coerceAtLeast(0f)

/** WaterOrb içindeki su yüzeyinin dikey konumu (fraction 0 = alt, 1 = üst). */
internal fun orbWaterSurfaceY(centerY: Float, innerRadius: Float, fraction: Float): Float {
    val top = centerY - innerRadius
    val bottom = centerY + innerRadius
    return bottom - (bottom - top) * fraction.coerceIn(0f, 1f)
}

/** Su çizimi için görünürlük eşiği: bu değer ve altındaki seviyelerde kap tamamen boş/kuru görünür. */
internal const val ORB_WATER_VISIBLE_EPSILON = 0.001f

/** Çizimde kullanılan su seviyesi: gerçek doluluk korunur; 0 ve negatif değerler 0'a (tamamen boş) düşer. */
internal fun orbVisualWaterLevel(level: Float): Float =
    level.coerceIn(0f, 1f)

/** Boş (%0) halde kap tamamen kuru görünsün diye dalga, parıltı ve su maskesi yalnızca anlamlı su varken çizilir. */
internal fun shouldDrawOrbWater(level: Float): Boolean =
    level.isFinite() && level > ORB_WATER_VISIBLE_EPSILON

/** Yavaş sarkaç sallanmasının anlık uç yüksekliği (px); [waveGain] 0 iken sıfır (düz, durgun yüzey). */
internal fun orbSwayOffset(swayPhase: Float, waveGain: Float, amplitudePx: Float): Float =
    amplitudePx * waveGain * sin(swayPhase)

/** Yüzeyin yatay konuma göre eğimi: merkezde 0, uçlarda ters işaretli ve simetrik ([swayOffsetPx] kadar). */
internal fun orbSwayTilt(x: Float, centerX: Float, innerRadius: Float, swayOffsetPx: Float): Float {
    if (innerRadius <= 0f) return 0f
    return swayOffsetPx * ((x - centerX) / innerRadius).coerceIn(-1f, 1f)
}

/**
 * Düğmeden WaterOrb su yüzeyine giden parabolik (Quadratic Bezier) yay için kontrol noktası.
 * [arcSide] ardışık dokunuşlarda (-1 / +1) hafif yanal kavisle damlaların üst üste binmesini önler.
 */
internal fun dropletControlPoint(
    start: Point2D,
    end: Point2D,
    arcSide: Float = 1f,
): Point2D {
    val dist = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()
    val midX = (start.x + end.x) * 0.5f
    val highY = minOf(start.y, end.y)
    return Point2D(
        x = midX + dist * 0.22f * arcSide,
        y = highY - dist * 0.16f,
    )
}

/** Quadratic Bezier eğrisi üzerindeki nokta: B(t) = (1-t)^2 P0 + 2(1-t)t P1 + t^2 P2. */
internal fun quadraticBezierPoint(
    start: Point2D,
    control: Point2D,
    end: Point2D,
    t: Float,
): Point2D {
    val u = t.coerceIn(0f, 1f)
    val inv = 1f - u
    return Point2D(
        x = inv * inv * start.x + 2f * inv * u * control.x + u * u * end.x,
        y = inv * inv * start.y + 2f * inv * u * control.y + u * u * end.y,
    )
}

/** Quadratic Bezier eğrisi teğet vektörü: damlayı uçuş yönüne hafifçe çevirmek için. */
internal fun quadraticBezierTangent(
    start: Point2D,
    control: Point2D,
    end: Point2D,
    t: Float,
): Point2D {
    val u = t.coerceIn(0f, 1f)
    val inv = 1f - u
    return Point2D(
        x = 2f * inv * (control.x - start.x) + 2f * u * (end.x - control.x),
        y = 2f * inv * (control.y - start.y) + 2f * u * (end.y - control.y),
    )
}

/** Damla uçuşu yumuşak ivme eğrisi: doğal kalkış ve su yüzeyine net iniş. */
internal fun easeInOutDroplet(t: Float): Float {
    val u = t.coerceIn(0f, 1f)
    return 0.35f * u + 0.65f * u * u
}

/** Geçen süreye göre damla ilerlemesi (0..1). */
internal fun dropletProgress(elapsedMs: Long, durationMs: Long = DROPLET_FLIGHT_MS): Float =
    (elapsedMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

/** Damla su yüzeyine çarptı mı? */
internal fun hasDropletImpacted(elapsedMs: Long, durationMs: Long = DROPLET_FLIGHT_MS): Boolean =
    elapsedMs >= durationMs.coerceAtLeast(1L)

/** Geri alma / silme anında su yüzeyi kenarından kopup soluklaşan damlacığın karesi. */
internal fun undoDropletFrame(progress: Float): UndoDropletFrame {
    val p = progress.coerceIn(0f, 1f)
    return UndoDropletFrame(
        offsetXRatio = 0.16f * p,
        offsetYRatio = -0.10f * sin(p * PI.toFloat()) + 0.07f * p,
        alpha = (1f - p).pow(1.4f),
        scale = 1f - 0.45f * p,
    )
}

/**
 * Geri alma / silme damlasının su yüzeyinden dışarı/aşağı doğru parabolik yayı için kontrol noktası.
 * Önce su yüzeyinden hafifçe yukarı ve yana kopar, ardından hedefe (geri al düğmesi / aşağı) süzülür.
 */
internal fun undoDropletControlPoint(
    start: Point2D,
    end: Point2D,
    arcSide: Float = -1f,
): Point2D {
    val dist = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()
    val midX = (start.x + end.x) * 0.5f
    val highY = minOf(start.y, end.y)
    return Point2D(
        x = midX + dist * 0.24f * arcSide,
        y = highY - dist * 0.22f,
    )
}

/** Geri alma damlası ilerleme eğrisi: yüzeyden belirgin kopuş ve yerçekimli iniş. */
internal fun easeOutUndoDroplet(t: Float): Float {
    val u = t.coerceIn(0f, 1f)
    return 0.25f * u + 0.75f * u * u
}

/** Geri alma damlası opaklığı: ilk %55 tam görünür, ardından yumuşakça sönümlenir. */
internal fun undoDropletAlpha(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.55f) return 1f
    val fade = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
    return (1f - fade).pow(1.4f)
}

/** Geri alma damlasının miktara göre ölçeklenmiş anlık boyutu (uçuş sonunda hafifçe küçülür). */
internal fun undoDropletDynamicScale(progress: Float, ml: Int): Float {
    val p = progress.coerceIn(0f, 1f)
    return dropletVolumeScale(ml) * (1f - 0.35f * p)
}

/**
 * Uçuşta damla varken görünen su miktarı: Room güncellemesi asenkron gelse bile asla geri düşmez,
 * damla su yüzeyine çarptığı anda yükselir.
 */
internal fun visualDrankMlForFlight(
    actualDrankMl: Int,
    hasFlyingDroplets: Boolean,
    burstBaseDrankMl: Int,
    landedBurstMl: Int,
): Int {
    val safeActual = actualDrankMl.coerceAtLeast(0)
    if (!hasFlyingDroplets) return safeActual
    return minOf(safeActual, (burstBaseDrankMl + landedBurstMl).coerceAtLeast(0))
}

/** Cam su küresi ve ana damla için hareket yönünde alan koruyan esneme/basılma (squash & stretch). */
internal data class SquashStretch(val along: Float, val across: Float)

/**
 * Uçuş ortasında hareket yönüne doğru hafifçe uzar (`along > 1`), dikey eksende daralır (`across < 1`);
 * başlangıç ve çarpma anında yuvarlak formuna (1, 1) döner.
 */
internal fun bubbleSquashStretch(progress: Float): SquashStretch {
    val p = progress.coerceIn(0f, 1f)
    val stretch = 1f + 0.18f * sin(p * PI.toFloat())
    return SquashStretch(along = stretch, across = 1f / stretch)
}

/** Çoklu sıvı serpintisindeki her bir uydu damlacığın boyut, gecikme ve yörünge sapma tanımı. */
internal data class ClusterSatelliteSpec(
    val radiusRatio: Float,
    val lagT: Float,
    val lateralOffsetRatio: Float,
    val arcLiftRatio: Float,
    val alphaFactor: Float,
)

/**
 * Çoklu sıvı serpintisindeki uydu damlacık sayısı (ana damla + uydular = 5..7 damla):
 * <200 ml → 4 uydu (toplam 5), 200..349 ml → 5 uydu (toplam 6), 350 ml+ → 6 uydu (toplam 7).
 */
internal fun clusterSatelliteCount(ml: Int): Int = when {
    ml >= 350 -> 6
    ml >= 200 -> 5
    else -> 4
}

/** Çoklu sıvı serpintisindeki toplam uçan damla sayısı (ana damla + uydular): 5..7 arası. */
internal fun clusterTotalDropletCount(ml: Int): Int = 1 + clusterSatelliteCount(ml)

/** Çoklu sıvı serpintisi yelpaze genişliği (dp): hacme göre ölçeklenir, her zaman 55..80 dp aralığındadır. */
internal fun clusterSpreadDp(ml: Int): Float =
    (CLUSTER_BASE_SPREAD_DP * dropletVolumeScale(ml).coerceIn(0.85f, 1.22f))
        .coerceIn(CLUSTER_MIN_SPREAD_DP, CLUSTER_MAX_SPREAD_DP)

private val CLUSTER_BASE_SPECS = listOf(
    ClusterSatelliteSpec(radiusRatio = 0.62f, lagT = 0.06f, lateralOffsetRatio = -0.96f, arcLiftRatio = -0.34f, alphaFactor = 0.96f),
    ClusterSatelliteSpec(radiusRatio = 0.56f, lagT = 0.10f, lateralOffsetRatio = 0.98f, arcLiftRatio = -0.22f, alphaFactor = 0.94f),
    ClusterSatelliteSpec(radiusRatio = 0.48f, lagT = 0.14f, lateralOffsetRatio = -0.58f, arcLiftRatio = 0.34f, alphaFactor = 0.90f),
    ClusterSatelliteSpec(radiusRatio = 0.46f, lagT = 0.18f, lateralOffsetRatio = 0.64f, arcLiftRatio = 0.38f, alphaFactor = 0.88f),
    ClusterSatelliteSpec(radiusRatio = 0.40f, lagT = 0.21f, lateralOffsetRatio = -1.00f, arcLiftRatio = 0.16f, alphaFactor = 0.84f),
    ClusterSatelliteSpec(radiusRatio = 0.36f, lagT = 0.24f, lateralOffsetRatio = 0.32f, arcLiftRatio = -0.42f, alphaFactor = 0.82f),
)

/** Akış kuyruğu (TAIL) için Bezier eğrisi boyunca örneklenen şerit kesiti. */
internal data class TailRibbonSample(
    val point: Point2D,
    val normalX: Float,
    val normalY: Float,
    /** 0 = ince kuyruk ucu, 1 = başa bitişik en kalın kesit. */
    val widthFactor: Float,
    /** TAIL_MIN_OPACITY (0.35) .. TAIL_MAX_OPACITY (0.75) arası kuyruk opaklığı. */
    val opacity: Float,
)

/**
 * Quadratic Bezier uçuş eğrisini takip eden uzun, kavisli ve incelen su şeridi örnekleri üretir.
 * Örnekler kuyruk ucundan (index 0) baş noktasına (son eleman) doğru sıralıdır.
 */
internal fun tailRibbonSamples(
    start: Point2D,
    control: Point2D,
    end: Point2D,
    easedProgress: Float,
    targetLengthPx: Float,
    segments: Int = 16,
): List<TailRibbonSample> {
    val headT = easedProgress.coerceIn(0f, 1f)
    if (headT <= 0.01f || targetLengthPx <= 1f || segments < 2) return emptyList()
    val approxArcLen = (
        hypot((control.x - start.x).toDouble(), (control.y - start.y).toDouble()) +
            hypot((end.x - control.x).toDouble(), (end.y - control.y).toDouble())
        ).toFloat().coerceAtLeast(1f)
    val spanT = (targetLengthPx / approxArcLen).coerceIn(0.18f, 0.62f)
    val tailStartT = (headT - spanT).coerceAtLeast(0f)
    val actualSpan = headT - tailStartT
    if (actualSpan <= 0.005f) return emptyList()

    return List(segments + 1) { idx ->
        val frac = idx.toFloat() / segments.toFloat()
        val t = tailStartT + actualSpan * frac
        val pt = quadraticBezierPoint(start, control, end, t)
        val tan = quadraticBezierTangent(start, control, end, t)
        val len = hypot(tan.x.toDouble(), tan.y.toDouble()).toFloat().coerceAtLeast(1e-4f)
        val nx = -tan.y / len
        val ny = tan.x / len
        val widthFactor = 0.10f + 0.90f * frac.pow(1.25f)
        val opacity = TAIL_MIN_OPACITY + (TAIL_MAX_OPACITY - TAIL_MIN_OPACITY) * frac
        TailRibbonSample(
            point = pt,
            normalX = nx,
            normalY = ny,
            widthFactor = widthFactor,
            opacity = opacity,
        )
    }
}

/** Cam küre (BUBBLE) çarpma anında su yüzeyinde genişleyen eş merkezli dalga halkası. */
internal data class BubbleRippleRing(
    val radiusRatio: Float,
    val strokeRatio: Float,
    val alpha: Float,
)

/**
 * BUBBLE çarpma anındaki genişleyen eş merkezli dalga halkaları (boncuk sıçraması yok).
 * Ana dış halka hemen açılır, ikincil iç halka hafif gecikmeyle eş merkezli olarak izler.
 */
internal fun bubbleImpactRippleRings(progress: Float): List<BubbleRippleRing> {
    val p = progress.coerceIn(0f, 1f)
    val rings = mutableListOf<BubbleRippleRing>()
    val outerAlpha = (1f - p).pow(1.35f)
    if (outerAlpha > 0.01f) {
        rings += BubbleRippleRing(
            radiusRatio = 0.28f + 1.08f * (1f - (1f - p).pow(2f)),
            strokeRatio = (1f - 0.55f * p).coerceAtLeast(0.35f),
            alpha = outerAlpha,
        )
    }
    val innerP = ((p - 0.16f) / 0.84f).coerceIn(0f, 1f)
    if (innerP > 0f) {
        val innerAlpha = (1f - innerP).pow(1.45f) * 0.78f
        if (innerAlpha > 0.01f) {
            rings += BubbleRippleRing(
                radiusRatio = 0.16f + 0.74f * (1f - (1f - innerP).pow(2f)),
                strokeRatio = (0.78f - 0.42f * innerP).coerceAtLeast(0.28f),
                alpha = innerAlpha,
            )
        }
    }
    return rings
}

/**
 * Verilen hacim ve deterministik tohum (damla kimliği) için uydu damlacık listesi üretir.
 * Ardışık eklemelerde yanal işaret çevrilerek serpinti doğal şekilde çeşitlenir.
 */
internal fun clusterSatelliteSpecs(ml: Int, seed: Long = 0L): List<ClusterSatelliteSpec> {
    val count = clusterSatelliteCount(ml)
    val flip = if (seed % 2L == 0L) 1f else -1f
    return CLUSTER_BASE_SPECS.take(count).map { spec ->
        spec.copy(lateralOffsetRatio = spec.lateralOffsetRatio * flip)
    }
}

/**
 * Serpinti uydu damlacığının kendi hafif sapmalı parabolik yörüngesindeki anlık konumu.
 * Uçuş başında başlangıç noktasından çıkar, ortada geride ve yanlarda süzülür, `easedProgress == 1f`
 * anında su yüzeyindeki hedefe (end) temizce kavuşur.
 */
internal fun clusterSatellitePosition(
    start: Point2D,
    control: Point2D,
    end: Point2D,
    spec: ClusterSatelliteSpec,
    easedProgress: Float,
    spreadPx: Float,
): Point2D {
    val p = easedProgress.coerceIn(0f, 1f)
    val satT = (p - spec.lagT * (1f - p)).coerceIn(0f, 1f)
    val satControl = Point2D(
        x = control.x + spec.lateralOffsetRatio * spreadPx,
        y = control.y + spec.arcLiftRatio * spreadPx,
    )
    return quadraticBezierPoint(start, satControl, end, satT)
}

/** Çarpma anında su yüzeyinden yukarı/yana sıçrayan boncukların ilk hız ve boyut oranı. */
internal data class SplashBeadSpec(
    val vxRatio: Float,
    val vyRatio: Float,
    val radiusRatio: Float,
)

/** Çarpma sıçrama boncuğunun belirli bir ilerlemedeki konum, opaklık ve ölçek karesi. */
internal data class SplashBeadFrame(
    val offsetX: Float,
    val offsetY: Float,
    val alpha: Float,
    val scale: Float,
)

private val SPLASH_CLUSTER_SPECS = listOf(
    SplashBeadSpec(vxRatio = -1.24f, vyRatio = -0.62f, radiusRatio = 0.72f),
    SplashBeadSpec(vxRatio = -0.88f, vyRatio = -1.00f, radiusRatio = 0.92f),
    SplashBeadSpec(vxRatio = -0.44f, vyRatio = -1.22f, radiusRatio = 1.00f),
    SplashBeadSpec(vxRatio = -0.06f, vyRatio = -1.30f, radiusRatio = 0.86f),
    SplashBeadSpec(vxRatio = 0.36f, vyRatio = -1.20f, radiusRatio = 0.96f),
    SplashBeadSpec(vxRatio = 0.84f, vyRatio = -0.98f, radiusRatio = 0.90f),
    SplashBeadSpec(vxRatio = 1.26f, vyRatio = -0.60f, radiusRatio = 0.70f),
    SplashBeadSpec(vxRatio = 0.14f, vyRatio = -1.06f, radiusRatio = 0.74f),
)

private val SPLASH_TAIL_DIRECTIONAL_SPECS = listOf(
    SplashBeadSpec(vxRatio = 0.54f, vyRatio = -1.16f, radiusRatio = 0.96f),
    SplashBeadSpec(vxRatio = 0.96f, vyRatio = -0.92f, radiusRatio = 0.86f),
    SplashBeadSpec(vxRatio = 1.34f, vyRatio = -0.62f, radiusRatio = 0.70f),
    SplashBeadSpec(vxRatio = 0.22f, vyRatio = -1.02f, radiusRatio = 0.74f),
    SplashBeadSpec(vxRatio = -0.24f, vyRatio = -0.64f, radiusRatio = 0.56f),
)

/**
 * Seçili damla stili ve su miktarına göre çarpma sıçrama boncuklarını döndürür:
 * - BUBBLE: boncuk sıçraması yok (yalnızca genişleyen eş merkezli dalga halkası çizer).
 * - TAIL: geliş yönüne doğru yönlü sıçrama (4..5 boncuk).
 * - CLUSTER: zengin taç sıçraması (7..8 boncuk).
 */
internal fun impactSplashBeadSpecs(
    style: DropletStyle,
    ml: Int,
    seed: Long = 0L,
    directionSign: Float? = null,
): List<SplashBeadSpec> {
    val flip = directionSign?.let { if (it < 0f) -1f else 1f } ?: if (seed % 2L == 0L) 1f else -1f
    val raw = when (style) {
        DropletStyle.BUBBLE -> return emptyList()
        DropletStyle.TAIL -> SPLASH_TAIL_DIRECTIONAL_SPECS.take(if (ml >= 350) 5 else 4)
        DropletStyle.CLUSTER -> SPLASH_CLUSTER_SPECS.take(if (ml >= 350) 8 else 7)
    }
    return raw.map { it.copy(vxRatio = it.vxRatio * flip) }
}

/**
 * Çarpma boncuğunun balistik hareketi: başlangıçta yukarı (`vyRatio < 0`) ve yana fırlar,
 * yerçekimi (`gravityPx`) etkisiyle kıvrılarak aşağı yönelip yumuşakça sönümlenir.
 */
internal fun splashBeadFrame(
    spec: SplashBeadSpec,
    progress: Float,
    spreadPx: Float,
    gravityPx: Float,
): SplashBeadFrame {
    val p = progress.coerceIn(0f, 1f)
    return SplashBeadFrame(
        offsetX = spec.vxRatio * spreadPx * p,
        offsetY = spec.vyRatio * spreadPx * p + 0.5f * gravityPx * p * p,
        alpha = (1f - p).pow(1.5f),
        scale = (1f - 0.55f * p).coerceAtLeast(0f),
    )
}
