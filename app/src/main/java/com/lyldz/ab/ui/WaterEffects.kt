package com.lyldz.ab.ui

import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Su efekti anahtarlarının ve animasyon kinematiğinin saf mantığı (birim test edilebilir). */

internal const val DROPLET_FLIGHT_MS = 310L
internal const val UNDO_DROPLET_MS = 520L
internal const val DROPLET_REFERENCE_ML = 200f
internal const val DROPLET_MIN_SCALE = 0.55f
internal const val DROPLET_MAX_SCALE = 2.6f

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
