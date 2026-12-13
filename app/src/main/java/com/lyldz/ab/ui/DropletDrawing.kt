package com.lyldz.ab.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.lyldz.ab.ui.theme.AbColors
import kotlin.math.PI
import kotlin.math.atan2

internal data class FlyingDroplet(
    val id: Long,
    val ml: Int,
    val start: Point2D,
    val control: Point2D,
    val end: Point2D,
    val style: DropletStyle = DropletStyle.DEFAULT,
    val durationMs: Long = DROPLET_FLIGHT_MS,
    val startNanos: Long = 0L,
    val progress: Float = 0f,
)

internal data class ImpactSplash(
    val id: Long,
    val origin: Point2D,
    val ml: Int,
    val style: DropletStyle,
    val impactDirX: Float = 1f,
    val durationMs: Long = SPLASH_DURATION_MS,
    val startNanos: Long = 0L,
    val progress: Float = 0f,
)

/**
 * Seçili [DropletStyle] ile uçan su damlasını (ekleme, geri alma veya Ayarlar önizlemesi) çizer.
 * 3 stil birbirinden açıkça ayrılır:
 * - BUBBLE: tek büyük yarı saydam cam su küresi (iz yok)
 * - TAIL: Bezier eğrisini izleyen uzun, kavisli, incelen su şeridi + ince baş
 * - CLUSTER: 5–7 genişçe açılan ve kademeli ulaşan damlacık kümesi
 */
internal fun DrawScope.drawStyledDroplet(
    drop: FlyingDroplet,
    volScale: Float,
    eased: Float,
    alpha: Float,
    isDarkTheme: Boolean,
) {
    val safeAlpha = alpha.coerceIn(0f, 1f)
    if (safeAlpha <= 0.01f) return
    val pos = quadraticBezierPoint(drop.start, drop.control, drop.end, eased)
    val tan = quadraticBezierTangent(drop.start, drop.control, drop.end, eased)
    val angleDeg = (atan2(tan.y.toDouble(), tan.x.toDouble()) * 180.0 / PI).toFloat()

    when (drop.style) {
        DropletStyle.BUBBLE -> {
            // Tek büyük yarı saydam cam su küresi (arkada iz küreleri yok)
            val baseR = BUBBLE_BASE_RADIUS_DP.dp.toPx() * volScale
            val ss = bubbleSquashStretch(drop.progress)
            rotate(degrees = angleDeg, pivot = Offset(pos.x, pos.y)) {
                scale(scaleX = ss.along, scaleY = ss.across, pivot = Offset(pos.x, pos.y)) {
                    drawTranslucentGlassBubble(
                        center = Offset(pos.x, pos.y),
                        radius = baseR,
                        alpha = safeAlpha,
                        isDarkTheme = isDarkTheme,
                    )
                }
            }
        }

        DropletStyle.TAIL -> {
            // Bezier eğrisini izleyen uzun kavisli ve incelen su şeridi + ince ~7dp baş
            val headR = TAIL_HEAD_RADIUS_DP.dp.toPx() * volScale
            val ribbonLenPx = TAIL_RIBBON_LENGTH_DP.dp.toPx() * volScale.coerceIn(0.75f, 1.55f)
            val samples = tailRibbonSamples(
                start = drop.start,
                control = drop.control,
                end = drop.end,
                easedProgress = eased,
                targetLengthPx = ribbonLenPx,
                segments = 16,
            )
            if (samples.size >= 2) {
                val ribbonPath = Path().apply {
                    val first = samples.first()
                    val firstHalfW = headR * 0.90f * first.widthFactor
                    moveTo(
                        first.point.x + first.normalX * firstHalfW,
                        first.point.y + first.normalY * firstHalfW,
                    )
                    for (i in 1 until samples.size) {
                        val s = samples[i]
                        val hw = headR * 0.90f * s.widthFactor
                        lineTo(s.point.x + s.normalX * hw, s.point.y + s.normalY * hw)
                    }
                    for (i in samples.lastIndex downTo 0) {
                        val s = samples[i]
                        val hw = headR * 0.90f * s.widthFactor
                        lineTo(s.point.x - s.normalX * hw, s.point.y - s.normalY * hw)
                    }
                    close()
                }
                val tailTip = samples.first().point
                val tailHead = samples.last().point
                val tailBaseColor = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
                val tailHeadColor = if (isDarkTheme) AbColors.Aqua2 else AbColors.Ocean
                drawPath(
                    path = ribbonPath,
                    brush = Brush.linearGradient(
                        0.0f to tailBaseColor.copy(alpha = TAIL_MIN_OPACITY * safeAlpha),
                        0.50f to tailBaseColor.copy(alpha = ((TAIL_MIN_OPACITY + TAIL_MAX_OPACITY) * 0.5f) * safeAlpha),
                        1.0f to tailHeadColor.copy(alpha = TAIL_MAX_OPACITY * safeAlpha),
                        start = Offset(tailTip.x, tailTip.y),
                        end = Offset(tailHead.x, tailHead.y),
                    ),
                )
                // Şeridin omurgası boyunca parlak akış yansıması
                val spinePath = Path().apply {
                    moveTo(tailTip.x, tailTip.y)
                    for (i in 1 until samples.size) {
                        val p = samples[i].point
                        lineTo(p.x, p.y)
                    }
                }
                drawPath(
                    path = spinePath,
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = 0.22f * safeAlpha),
                        1.0f to Color.White.copy(alpha = 0.70f * safeAlpha),
                        start = Offset(tailTip.x, tailTip.y),
                        end = Offset(tailHead.x, tailHead.y),
                    ),
                    style = Stroke(
                        width = (headR * 0.26f).coerceAtLeast(1.2.dp.toPx()),
                        cap = StrokeCap.Round,
                    ),
                )
            }
            // İnce ve parlak ön baş
            drawGlossyWaterSphere(
                center = Offset(pos.x, pos.y),
                radius = headR,
                alpha = safeAlpha,
                isDarkTheme = isDarkTheme,
                rimWidthPx = 0.95.dp.toPx(),
            )
        }

        DropletStyle.CLUSTER -> {
            // 5–7 genişçe ayrılmış, kademeli ulaşan damlacık kümesi
            val mainR = CLUSTER_MAIN_RADIUS_DP.dp.toPx() * volScale
            val spreadPx = clusterSpreadDp(drop.ml).dp.toPx()
            val minSatR = 2.2.dp.toPx()
            for (spec in clusterSatelliteSpecs(drop.ml, drop.id)) {
                val satPos = clusterSatellitePosition(
                    start = drop.start,
                    control = drop.control,
                    end = drop.end,
                    spec = spec,
                    easedProgress = eased,
                    spreadPx = spreadPx,
                )
                val satR = (mainR * spec.radiusRatio).coerceAtLeast(minSatR)
                drawGlossyWaterSphere(
                    center = Offset(satPos.x, satPos.y),
                    radius = satR,
                    alpha = (safeAlpha * spec.alphaFactor).coerceIn(0f, 1f),
                    isDarkTheme = isDarkTheme,
                    rimWidthPx = 0.8.dp.toPx(),
                )
            }
            val ss = bubbleSquashStretch(drop.progress)
            rotate(degrees = angleDeg, pivot = Offset(pos.x, pos.y)) {
                scale(scaleX = ss.along, scaleY = ss.across, pivot = Offset(pos.x, pos.y)) {
                    drawGlossyWaterSphere(
                        center = Offset(pos.x, pos.y),
                        radius = mainR,
                        alpha = safeAlpha,
                        isDarkTheme = isDarkTheme,
                        rimWidthPx = 1.0.dp.toPx(),
                    )
                }
            }
        }
    }
}

/** BUBBLE stili için yarı saydam cam su küresi: şeffaf iç hacim, keskin dış kenar ve iç parlama yayı. */
private fun DrawScope.drawTranslucentGlassBubble(
    center: Offset,
    radius: Float,
    alpha: Float,
    isDarkTheme: Boolean,
) {
    if (radius <= 0.5f || alpha <= 0.01f) return
    val outerGlow = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
    val edgeColor = if (isDarkTheme) AbColors.Aqua2 else AbColors.Ocean
    val rimColor = if (isDarkTheme) Color.White else AbColors.DeepTeal

    // Yarı saydam cam gövde: orta kısım belirgin şekilde şeffaf, kenara doğru cam parlaklığı yoğunlaşır
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color.White.copy(alpha = 0.10f * alpha),
            0.48f to outerGlow.copy(alpha = 0.22f * alpha),
            0.80f to edgeColor.copy(alpha = 0.56f * alpha),
            1.0f to outerGlow.copy(alpha = 0.74f * alpha),
            center = center,
            radius = radius.coerceAtLeast(1f),
        ),
        radius = radius,
        center = center,
    )
    // Keskin dış cam kenarı (rim)
    val rimW = 1.6.dp.toPx()
    drawCircle(
        color = rimColor.copy(alpha = (if (isDarkTheme) 0.78f else 0.72f) * alpha),
        radius = (radius - rimW * 0.5f).coerceAtLeast(0.5f),
        center = center,
        style = Stroke(width = rimW),
    )
    // Keskin üst-sol iç parlama hilali (glass crescent highlight)
    val innerInset = radius * 0.22f
    val innerDiam = ((radius - innerInset) * 2f).coerceAtLeast(2f)
    val arcTopLeft = Offset(center.x - innerDiam * 0.5f, center.y - innerDiam * 0.5f)
    drawArc(
        color = Color.White.copy(alpha = 0.88f * alpha),
        startAngle = 202f,
        sweepAngle = 64f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = Size(innerDiam, innerDiam),
        style = Stroke(
            width = (radius * 0.13f).coerceAtLeast(1.5.dp.toPx()),
            cap = StrokeCap.Round,
        ),
    )
    // Alt-sağ hafif iç ışık kırılması (caustic rim)
    drawArc(
        color = AbColors.Aqua2.copy(alpha = 0.58f * alpha),
        startAngle = 24f,
        sweepAngle = 48f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = Size(innerDiam, innerDiam),
        style = Stroke(
            width = (radius * 0.08f).coerceAtLeast(1.0.dp.toPx()),
            cap = StrokeCap.Round,
        ),
    )
    // Keskin beyaz specular nokta
    drawCircle(
        color = Color.White.copy(alpha = 0.94f * alpha),
        radius = radius * 0.16f,
        center = Offset(center.x - radius * 0.36f, center.y - radius * 0.36f),
    )
}

/** Parlak radial gradyan, ince kenar ışıltısı (rim light) ve specular beyaz parlama noktalı cam su küresi. */
private fun DrawScope.drawGlossyWaterSphere(
    center: Offset,
    radius: Float,
    alpha: Float,
    isDarkTheme: Boolean,
    rimWidthPx: Float,
) {
    if (radius <= 0.5f || alpha <= 0.01f) return
    val highlightColor = AbColors.Aqua2
    val midColor = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
    val deepColor = if (isDarkTheme) AbColors.Teal else AbColors.Ocean
    val rimColor = if (isDarkTheme) Color.White else AbColors.DeepTeal

    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color.White.copy(alpha = 0.84f * alpha),
            0.28f to highlightColor.copy(alpha = 0.96f * alpha),
            0.68f to midColor.copy(alpha = 0.95f * alpha),
            1.0f to deepColor.copy(alpha = 0.92f * alpha),
            center = Offset(center.x - radius * 0.26f, center.y - radius * 0.26f),
            radius = (radius * 1.45f).coerceAtLeast(1f),
        ),
        radius = radius,
        center = center,
    )
    drawCircle(
        color = rimColor.copy(alpha = (if (isDarkTheme) 0.45f else 0.44f) * alpha),
        radius = (radius - rimWidthPx * 0.5f).coerceAtLeast(0.5f),
        center = center,
        style = Stroke(width = rimWidthPx),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.88f * alpha),
        radius = radius * 0.24f,
        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.30f),
    )
    if (radius >= 4.dp.toPx()) {
        drawCircle(
            color = Color.White.copy(alpha = 0.52f * alpha),
            radius = radius * 0.10f,
            center = Offset(center.x + radius * 0.25f, center.y + radius * 0.27f),
        )
    }
}

/**
 * Su yüzeyine çarpma anı efekti:
 * - BUBBLE: genişleyen eş merkezli dalga halkaları (boncuk sıçraması yok)
 * - TAIL: geliş yönüne doğru uzanan yönlü sıçrama boncukları
 * - CLUSTER: 7–8 boncuklu zengin taç sıçraması
 */
internal fun DrawScope.drawImpactSplash(
    splash: ImpactSplash,
    isDarkTheme: Boolean,
) {
    val volScale = dropletVolumeScale(splash.ml).coerceIn(0.7f, 1.85f)
    val beadColor = if (isDarkTheme) AbColors.Aqua2 else AbColors.Teal
    val rimColor = if (isDarkTheme) Color.White else AbColors.DeepTeal

    if (splash.style == DropletStyle.BUBBLE) {
        val maxRx = 34.dp.toPx() * volScale
        val ringColor = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
        val baseStroke = 2.1.dp.toPx()
        for (ring in bubbleImpactRippleRings(splash.progress)) {
            val rx = maxRx * ring.radiusRatio
            val ry = rx * 0.38f
            val topLeft = Offset(splash.origin.x - rx, splash.origin.y - ry)
            val ovalSize = Size(rx * 2f, ry * 2f)
            drawOval(
                color = ringColor.copy(alpha = 0.86f * ring.alpha),
                topLeft = topLeft,
                size = ovalSize,
                style = Stroke(width = baseStroke * ring.strokeRatio),
            )
            drawOval(
                color = Color.White.copy(alpha = 0.52f * ring.alpha),
                topLeft = topLeft,
                size = ovalSize,
                style = Stroke(width = (baseStroke * 0.42f * ring.strokeRatio).coerceAtLeast(0.6.dp.toPx())),
            )
        }
        return
    }

    val spreadPx = (if (splash.style == DropletStyle.CLUSTER) 34f else 30f).dp.toPx() * volScale
    val gravityPx = 72.dp.toPx() * volScale
    val baseBeadR = (if (splash.style == DropletStyle.CLUSTER) 3.4f else 3.1f).dp.toPx() * volScale
    val specs = impactSplashBeadSpecs(
        style = splash.style,
        ml = splash.ml,
        seed = splash.id,
        directionSign = if (splash.style == DropletStyle.TAIL) splash.impactDirX else null,
    )

    for (spec in specs) {
        val frame = splashBeadFrame(spec, splash.progress, spreadPx, gravityPx)
        if (frame.alpha <= 0.01f) continue
        val r = (baseBeadR * spec.radiusRatio * frame.scale).coerceAtLeast(0.8f)
        val cx = splash.origin.x + frame.offsetX
        val cy = splash.origin.y + frame.offsetY
        if (splash.style == DropletStyle.TAIL) {
            // Yönlü sıçrama: hareket vektörüne hizalı hafif uzatılmış su damlacıkları
            val vx = spec.vxRatio * spreadPx
            val vy = spec.vyRatio * spreadPx + gravityPx * splash.progress
            val streakAngle = (atan2(vy.toDouble(), vx.toDouble()) * 180.0 / PI).toFloat()
            rotate(degrees = streakAngle, pivot = Offset(cx, cy)) {
                scale(scaleX = 1.65f, scaleY = 0.72f, pivot = Offset(cx, cy)) {
                    drawCircle(
                        color = beadColor.copy(alpha = 0.92f * frame.alpha),
                        radius = r,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.80f * frame.alpha),
                        radius = r * 0.34f,
                        center = Offset(cx + r * 0.22f, cy - r * 0.16f),
                    )
                }
            }
        } else {
            drawCircle(
                color = beadColor.copy(alpha = 0.94f * frame.alpha),
                radius = r,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = rimColor.copy(alpha = 0.38f * frame.alpha),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 0.65.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.88f * frame.alpha),
                radius = r * 0.34f,
                center = Offset(cx - r * 0.25f, cy - r * 0.25f),
            )
        }
    }
}
