package com.lyldz.ab.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.lyldz.ab.ui.theme.Ab
import com.lyldz.ab.ui.theme.AbColors
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyldz.ab.BuildConfig
import com.lyldz.ab.R
import com.lyldz.ab.core.baseGoalMl
import com.lyldz.ab.core.canAdd
import com.lyldz.ab.core.DayStat
import androidx.compose.ui.draw.alpha
import com.lyldz.ab.core.nextPlan
import com.lyldz.ab.core.paceMl
import com.lyldz.ab.core.roundTo10
import com.lyldz.ab.core.tempExtraMl
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.Intake
import com.lyldz.ab.data.BEVERAGE_WATER
import com.lyldz.ab.data.BEVERAGE_TEA
import com.lyldz.ab.data.BEVERAGE_COFFEE
import com.lyldz.ab.data.BEVERAGE_SPARKLING
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt

private const val MAX_HINTS = 3
private var hintShownThisRun = false

private data class FlyingDroplet(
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

private data class ImpactSplash(
    val id: Long,
    val origin: Point2D,
    val ml: Int,
    val style: DropletStyle,
    val durationMs: Long = SPLASH_DURATION_MS,
    val startNanos: Long = 0L,
    val progress: Float = 0f,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    today: AbRepository.Today,
    nowMin: Int,
    onAdd: (Int, Int) -> Unit,
    onUndo: () -> Unit,
    onDelete: (Intake) -> Unit,
    onRestore: (Intake) -> Unit,
    onEdit: (Intake, Int, Int, Int) -> Unit,
    onSetCup: (Int) -> Unit,
    onSetPresets: (List<Int>) -> Unit = {},
    openCustom: Boolean = false,
    onCustomConsumed: () -> Unit = {},
    streak: Int = 0,
    onOpenSettings: () -> Unit = {},
    onOpenProfile: () -> Unit = onOpenSettings,
    hintsShown: Int = MAX_HINTS,
    onHintCount: (Int) -> Unit = {},
    calendarStats: List<DayStat> = emptyList(),
    calendarMonth: YearMonth = YearMonth.now(),
    calendarSelectedDate: LocalDate = LocalDate.now(),
    calendarSelectedEntries: List<Intake> = emptyList(),
    onCalendarMonthChange: (YearMonth) -> Unit = {},
    onCalendarDaySelect: (LocalDate) -> Unit = {},
) {
    val s = today.settings
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var undoBanner by remember { mutableStateOf<Triple<Long, String, () -> Unit>?>(null) }
    var custom by rememberSaveable { mutableStateOf(openCustom) }
    var rootBounds by remember { mutableStateOf<Rect?>(null) }
    var orbBounds by remember { mutableStateOf<Rect?>(null) }
    var addButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var latestTimelineCircleBounds by remember { mutableStateOf<Rect?>(null) }
    val flyingDroplets = remember { mutableStateListOf<FlyingDroplet>() }
    val undoDroplets = remember { mutableStateListOf<FlyingDroplet>() }
    val impactSplashes = remember { mutableStateListOf<ImpactSplash>() }
    var nextDropletId by remember { mutableLongStateOf(0L) }
    var lastChangeMl by remember { mutableIntStateOf(0) }
    var burstBaseDrankMl by remember { mutableIntStateOf(today.drankMl) }
    var landedBurstMl by remember { mutableIntStateOf(0) }
    var prevDrankMl by remember { mutableIntStateOf(today.drankMl) }
    LaunchedEffect(today.drankMl, s.motionWater) {
        if (!s.motionWater) {
            flyingDroplets.clear()
            undoDroplets.clear()
            impactSplashes.clear()
            landedBurstMl = 0
        } else if (today.drankMl < prevDrankMl) {
            flyingDroplets.clear()
            landedBurstMl = 0
        }
        prevDrankMl = today.drankMl
    }
    LaunchedEffect(flyingDroplets.isNotEmpty()) {
        if (flyingDroplets.isEmpty()) return@LaunchedEffect
        while (flyingDroplets.isNotEmpty()) {
            withFrameNanos { now ->
                var i = flyingDroplets.lastIndex
                while (i >= 0) {
                    val drop = flyingDroplets[i]
                    val start = if (drop.startNanos == 0L) now else drop.startNanos
                    val elapsedMs = ((now - start) / 1_000_000L).coerceAtLeast(0L)
                    if (hasDropletImpacted(elapsedMs, drop.durationMs)) {
                        flyingDroplets.removeAt(i)
                        lastChangeMl = drop.ml
                        landedBurstMl += drop.ml
                        impactSplashes.add(
                            ImpactSplash(
                                id = drop.id,
                                origin = drop.end,
                                ml = drop.ml,
                                style = drop.style,
                            ),
                        )
                    } else {
                        flyingDroplets[i] = drop.copy(
                            startNanos = start,
                            progress = dropletProgress(elapsedMs, drop.durationMs),
                        )
                    }
                    i--
                }
            }
        }
        landedBurstMl = 0
    }
    LaunchedEffect(impactSplashes.isNotEmpty()) {
        if (impactSplashes.isEmpty()) return@LaunchedEffect
        while (impactSplashes.isNotEmpty()) {
            withFrameNanos { now ->
                var i = impactSplashes.lastIndex
                while (i >= 0) {
                    val splash = impactSplashes[i]
                    val start = if (splash.startNanos == 0L) now else splash.startNanos
                    val elapsedMs = ((now - start) / 1_000_000L).coerceAtLeast(0L)
                    if (hasDropletImpacted(elapsedMs, splash.durationMs)) {
                        impactSplashes.removeAt(i)
                    } else {
                        impactSplashes[i] = splash.copy(
                            startNanos = start,
                            progress = dropletProgress(elapsedMs, splash.durationMs),
                        )
                    }
                    i--
                }
            }
        }
    }
    LaunchedEffect(undoDroplets.isNotEmpty()) {
        if (undoDroplets.isEmpty()) return@LaunchedEffect
        while (undoDroplets.isNotEmpty()) {
            withFrameNanos { now ->
                var i = undoDroplets.lastIndex
                while (i >= 0) {
                    val drop = undoDroplets[i]
                    val start = if (drop.startNanos == 0L) now else drop.startNanos
                    val elapsedMs = ((now - start) / 1_000_000L).coerceAtLeast(0L)
                    if (hasDropletImpacted(elapsedMs, drop.durationMs)) {
                        undoDroplets.removeAt(i)
                    } else {
                        undoDroplets[i] = drop.copy(
                            startNanos = start,
                            progress = dropletProgress(elapsedMs, drop.durationMs),
                        )
                    }
                    i--
                }
            }
        }
    }
    val visualDrankMl = visualDrankMlForFlight(
        actualDrankMl = today.drankMl,
        hasFlyingDroplets = flyingDroplets.isNotEmpty(),
        burstBaseDrankMl = burstBaseDrankMl,
        landedBurstMl = landedBurstMl,
    )
    val visualFraction = (visualDrankMl.toFloat() / today.goalMl.coerceAtLeast(1)).coerceAtLeast(0f)
    val animatedDrankMl by rememberSmoothed(visualDrankMl.toFloat(), epsilon = 0.5f)
    val shownDrankMl = animatedDrankMl.roundToInt().coerceAtLeast(0)
    val shownFraction = (animatedDrankMl / today.goalMl.coerceAtLeast(1)).coerceAtLeast(0f)
    val shownRemaining = today.goalMl - shownDrankMl
    LaunchedEffect(undoBanner?.first) {
        if (undoBanner != null) {
            delay(s.undoBannerMs.toLong())
            undoBanner = null
        }
    }
    LaunchedEffect(openCustom) {
        if (openCustom) {
            custom = true
            onCustomConsumed()
        }
    }
    var editing by remember { mutableStateOf<Intake?>(null) }
    var cupDialog by remember { mutableStateOf(false) }
    var goalInfo by remember { mutableStateOf(false) }
    var hintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(s.showHints) {
        if (!s.showHints) {
            hintVisible = false
            return@LaunchedEffect
        }
        // uygulama başına bir kez, ilk maxHints açılışta; sekme değiştirince tekrar çıkmaz
        if (!hintShownThisRun && hintsShown < s.maxHints) {
            hintShownThisRun = true
            onHintCount(hintsShown + 1)
            delay(700)
            hintVisible = true
            delay(5000)
            hintVisible = false
        }
    }

    fun showUndo(message: String, undo: () -> Unit) {
        undoBanner = Triple(System.nanoTime(), message, undo)
    }

    fun spawnUndoDroplet(ml: Int, targetBounds: Rect? = latestTimelineCircleBounds ?: addButtonBounds) {
        val root = rootBounds
        val orbRect = orbBounds
        if (!s.motionWater || root == null || orbRect == null || orbRect.isEmpty) return
        val id = ++nextDropletId
        val orbOuter = minOf(orbRect.width, orbRect.height) / 2f
        val ringInsetPx = with(density) { ORB_RING_INSET_DP.dp.toPx() }
        val orbInner = orbInnerRadius(orbOuter, ringInsetPx)
        val orbCenterX = orbRect.center.x - root.left
        val orbCenterY = orbRect.center.y - root.top
        val surfaceFraction = visualFraction.coerceIn(0.08f, 0.94f)
        val end = if (targetBounds != null && !targetBounds.isEmpty) {
            Point2D(
                x = targetBounds.center.x - root.left,
                y = targetBounds.center.y - root.top,
            )
        } else {
            Point2D(
                x = orbCenterX,
                y = orbCenterY + orbOuter * 1.15f,
            )
        }
        val arcSide = if (end.x >= orbCenterX) 1f else -1f
        val start = Point2D(
            x = orbCenterX + orbInner * 0.12f * arcSide,
            y = orbWaterSurfaceY(orbCenterY, orbInner, surfaceFraction),
        )
        val control = undoDropletControlPoint(start, end, arcSide = arcSide)
        undoDroplets.add(
            FlyingDroplet(
                id = id,
                ml = ml,
                start = start,
                control = control,
                end = end,
                style = s.dropletStyle,
                durationMs = UNDO_DROPLET_MS,
            ),
        )
    }

    fun performUndo(targetEntry: Intake? = null) {
        val entry = targetEntry ?: today.entries.maxByOrNull { it.id } ?: return
        undoBanner = null
        lastChangeMl = entry.ml
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        flyingDroplets.clear()
        landedBurstMl = 0
        spawnUndoDroplet(entry.ml)
        if (targetEntry != null) onDelete(entry) else onUndo()
    }

    // Asıl denetim repository'de; burada yalnızca "Eklendi" geri-al hapını ve uçan damla efektini yönetmek için bakılır.
    fun add(ml: Int, beverage: Int = BEVERAGE_WATER) {
        val allowed = canAdd(today.drankMl, ml, today.capMl)
        onAdd(ml, beverage)
        if (!allowed) return
        lastChangeMl = ml
        val root = rootBounds
        val orbRect = orbBounds
        val btnRect = addButtonBounds
        val hasCoords = root != null && orbRect != null && btnRect != null && !orbRect.isEmpty && !btnRect.isEmpty
        if (shouldSpawnDroplet(s.motionWater, allowed, hasCoords) && root != null && orbRect != null && btnRect != null) {
            if (flyingDroplets.isEmpty()) {
                burstBaseDrankMl = today.drankMl
                landedBurstMl = 0
            }
            val id = ++nextDropletId
            val arcSide = if (id % 2L == 0L) -1f else 1f
            val start = Point2D(
                x = btnRect.center.x - root.left,
                y = btnRect.top + btnRect.height * 0.35f - root.top,
            )
            val orbOuter = minOf(orbRect.width, orbRect.height) / 2f
            val ringInsetPx = with(density) { ORB_RING_INSET_DP.dp.toPx() }
            val orbInner = orbInnerRadius(orbOuter, ringInsetPx)
            val orbCenterX = orbRect.center.x - root.left
            val orbCenterY = orbRect.center.y - root.top
            val end = Point2D(
                x = orbCenterX + orbInner * 0.08f * arcSide,
                y = orbWaterSurfaceY(orbCenterY, orbInner, visualFraction),
            )
            val control = dropletControlPoint(start, end, arcSide)
            flyingDroplets.add(
                FlyingDroplet(
                    id = id,
                    ml = ml,
                    start = start,
                    control = control,
                    end = end,
                    style = s.dropletStyle,
                ),
            )
        }
        showUndo(context.getString(R.string.added_vol, fmtVol(ml, s.unit))) { performUndo() }
    }

    val remaining = today.goalMl - today.drankMl
    val pace = paceMl(today.goalMl, s.windowStartMin, s.windowEndMin, nowMin)
    val plan = if (s.remindersEnabled) {
        nextPlan(nowMin, s.windowStartMin, s.windowEndMin, today.goalMl, today.drankMl, s.reminderIntervalMin(), today.anchorMin, s.minReminderMl, s.maxReminderMl)
    } else {
        null
    }

    val temp = s.tempToday(LocalDate.now())
    val hasWeather = s.useWeather && temp != null
    Scaffold(contentWindowInsets = WindowInsets.statusBars) { padding ->
        // tek sayfa: gösterge, kalan boşluğa göre büyür/küçülür; çok küçük ekranda içerik kayar
        BoxWithConstraints(
            Modifier.padding(padding).fillMaxSize().onGloballyPositioned { rootBounds = it.boundsInRoot() },
        ) {
            val reserved = if (hasWeather) 398.dp else 380.dp
            val orb = (maxHeight - reserved).coerceIn(148.dp, 360.dp).coerceAtMost(maxWidth - 24.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // üst çubuk: wordmark ve sürüm, (isim varsa) selamlama, profil ve hedef düğmesi
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Image(
                            painterResource(if (Ab.isDark) R.drawable.ic_wordmark_light else R.drawable.ic_wordmark),
                            contentDescription = stringResource(R.string.app_name), modifier = Modifier.height(38.dp),
                        )
                        Text(
                            stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                            color = Ab.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    Text(
                        if (s.name.isBlank()) "" else stringResource(R.string.greet_hello, s.name),
                        color = Ab.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    val profileDesc = stringResource(R.string.profile_desc)
                    val initial = s.name.trim().firstOrNull()?.toString()?.uppercase(Locale("tr"))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(Ab.card).border(1.dp, Ab.line, CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenProfile).semantics { contentDescription = profileDesc },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (initial != null) {
                            Text(
                                initial,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Ab.strong,
                            )
                        } else {
                            ProfileIcon(Ab.strong)
                        }
                    }
                }

                // hedef (i: nasıl hesaplandı), altında bugünün sıcaklığı, altında tempo
                val infoDesc = stringResource(R.string.info_desc)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(999.dp))
                            .clickable(role = Role.Button) { goalInfo = true }
                            .semantics { contentDescription = infoDesc }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.goal_label_vol, fmtVol(today.goalMl, s.unit)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        InfoBadge()
                    }
                    if (s.useWeather && temp != null) {
                        val extra = tempExtraMl(temp)
                        val degrees = temp.roundToInt().toString()
                        Text(
                            if (extra > 0 && s.goalOverrideMl == null) stringResource(R.string.home_weather_vol, degrees, fmtVol(extra, s.unit))
                            else stringResource(R.string.home_weather_none, degrees),
                            style = MaterialTheme.typography.bodySmall, color = Ab.muted,
                        )
                    }
                    val tol = s.paceToleranceMl
                    Text(
                        when {
                            remaining <= 0 -> stringResource(R.string.home_plan_done)
                            plan == null -> stringResource(R.string.home_plan_none)
                            pace - today.drankMl >= tol && pace > today.drankMl -> stringResource(R.string.pace_behind_vol, fmtVol(roundTo10(pace - today.drankMl), s.unit))
                            today.drankMl - pace >= tol && today.drankMl > pace -> stringResource(R.string.pace_ahead_vol, fmtVol(roundTo10(today.drankMl - pace), s.unit))
                            else -> stringResource(R.string.pace_on)
                        },
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                    )
                }

                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    WaterOrb(
                        fraction = visualFraction,
                        description = stringResource(R.string.home_progress, fmtMl(today.drankMl), fmtMl(today.goalMl)),
                        modifier = Modifier.size(orb).onGloballyPositioned { orbBounds = it.boundsInRoot() },
                        motion = s.motionWater,
                        waveAnimation = s.waterWaveAnimation,
                        showOverflow = s.showOverflowEffect,
                        lastChangeMl = lastChangeMl,
                    ) { overWater ->
                        val primaryColor = if (overWater) Color.White else if (Ab.isDark) Color(0xFFF0F9FF) else AbColors.Navy
                        val secondaryColor = if (overWater) Color.White.copy(alpha = 0.92f) else Ab.muted
                        val dropTint = if (overWater) Color.White else if (Ab.isDark) AbColors.Aqua1 else AbColors.DeepTeal
                        val statusColor = when {
                            overWater -> Color.White.copy(alpha = 0.94f)
                            shownRemaining < 0 -> if (Ab.isDark) AbColors.Aqua1 else MaterialTheme.colorScheme.primary
                            else -> Ab.muted
                        }
                        val waterShadow = if (overWater) {
                            Shadow(color = AbColors.Navy.copy(alpha = 0.30f), offset = Offset(0f, 1.5f), blurRadius = 4f)
                        } else {
                            null
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Canvas(Modifier.size(width = 10.dp, height = 13.dp)) {
                                    drawPath(dropPath(size.width, size.height), dropTint)
                                }
                                Text(
                                    "${(shownFraction * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge.copy(shadow = waterShadow),
                                    fontWeight = FontWeight.Bold,
                                    color = primaryColor,
                                )
                            }
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    fmtVolNum(shownDrankMl, s.unit),
                                    fontSize = (orb.value * 0.15f).coerceIn(26f, 40f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = primaryColor,
                                    style = TextStyle(shadow = waterShadow),
                                )
                                Text(
                                    " ${unitLabel(s.unit)}",
                                    color = secondaryColor,
                                    style = TextStyle(shadow = waterShadow),
                                    modifier = Modifier.padding(bottom = 5.dp),
                                )
                            }
                            Text(
                                if (shownRemaining < 0) stringResource(R.string.over_label_vol, fmtVol(-shownRemaining, s.unit))
                                else stringResource(R.string.left_label_vol, fmtVol(shownRemaining, s.unit)),
                                style = MaterialTheme.typography.bodySmall.copy(shadow = waterShadow),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (shownRemaining < 0 || overWater) FontWeight.SemiBold else FontWeight.Normal,
                                color = statusColor,
                            )
                        }
                    }
                }

                val nextAt = plan?.nextAtMin
                val nextNeed = if (plan != null) paceMl(today.goalMl, s.windowStartMin, s.windowEndMin, plan.nextAtMin) - today.drankMl else 0
                TimelineCard(
                    entries = today.entries,
                    nextAtMin = nextAt,
                    nextNeedMl = nextNeed,
                    streak = streak,
                    unit = s.unit,
                    onEntry = { editing = it },
                    onUndoLatest = { performUndo(it) },
                    onLatestCircleBounds = { latestTimelineCircleBounds = it },
                )

                val pill = RoundedCornerShape(999.dp)
                val addDesc = stringResource(R.string.add_ml, fmtMl(s.cupMl))
                val pickCupDesc = stringResource(R.string.pick_cup_desc)
                Box(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().height(54.dp)
                            .onGloballyPositioned { addButtonBounds = it.boundsInRoot() }
                            .shadow(10.dp, pill, ambientColor = AbColors.Aqua1, spotColor = AbColors.Aqua1)
                            .alpha(if (canAdd(today.drankMl, s.cupMl, today.capMl)) 1f else 0.45f)
                            .clip(pill).background(Brush.horizontalGradient(listOf(AbColors.Aqua1, AbColors.Aqua2))),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.weight(1f).height(54.dp)
                                // basınca bardak boyutu kadar ekler, uzun basınca ölçü seçtirir
                                .combinedClickable(
                                    role = Role.Button,
                                    onLongClick = { hintVisible = false; onHintCount(s.maxHints.coerceAtLeast(MAX_HINTS)); cupDialog = true },
                                ) { add(s.cupMl) }
                                .semantics { contentDescription = addDesc }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${stringResource(R.string.add_water)} (${fmtVol(s.cupMl, s.unit)})",
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AbColors.Navy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(Modifier.width(1.dp).height(28.dp).background(AbColors.Navy.copy(alpha = 0.18f)))
                        Box(
                            Modifier.widthIn(min = 56.dp).height(54.dp)
                                .clickable(role = Role.Button) {
                                    hintVisible = false
                                    onHintCount(s.maxHints.coerceAtLeast(MAX_HINTS))
                                    cupDialog = true
                                }
                                .semantics { contentDescription = pickCupDesc }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CupPickerIcon(AbColors.Navy)
                        }
                    }
                    // uzun basmayı keşfettirmek için geçici ok işaretli ipucu (ilk birkaç açılışta, bir kez uzun basınca kalkar)
                    HintHost(hintVisible, stringResource(R.string.hint_long_press), Modifier.align(Alignment.TopCenter).offset(y = (-54).dp))
                }

            }
            // Su ekleme, geri alma uçan damlaları ve çarpma sıçraması katmanı: en üst z-index'te, kırpılmadan çizilir
            val isDarkTheme = Ab.isDark
            if (flyingDroplets.isNotEmpty() || undoDroplets.isNotEmpty() || impactSplashes.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize().zIndex(2f)) {
                    for (drop in flyingDroplets) {
                        val volScale = dropletVolumeScale(drop.ml)
                        val eased = easeInOutDroplet(drop.progress)
                        val alpha = 1f - ((drop.progress - 0.88f) / 0.12f).coerceIn(0f, 1f) * 0.35f
                        drawStyledDroplet(
                            drop = drop,
                            volScale = volScale,
                            eased = eased,
                            alpha = alpha,
                            isDarkTheme = isDarkTheme,
                        )
                    }
                    for (drop in undoDroplets) {
                        val alpha = undoDropletAlpha(drop.progress)
                        if (alpha <= 0.01f) continue
                        val dynScale = undoDropletDynamicScale(drop.progress, drop.ml)
                        val eased = easeOutUndoDroplet(drop.progress)
                        drawStyledDroplet(
                            drop = drop,
                            volScale = dynScale,
                            eased = eased,
                            alpha = alpha,
                            isDarkTheme = isDarkTheme,
                        )
                    }
                    for (splash in impactSplashes) {
                        drawImpactSplash(splash = splash, isDarkTheme = isDarkTheme)
                    }
                }
            }
            // düğmeleri kapatmayan ince üst geri-al hapı
            val currentUndo = undoBanner
            AnimatedVisibility(
                visible = currentUndo != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).zIndex(3f),
            ) {
                currentUndo?.let { (_, msg, action) ->
                    val pillShape = RoundedCornerShape(999.dp)
                    Row(
                        Modifier.shadow(8.dp, pillShape, ambientColor = AbColors.Aqua1, spotColor = AbColors.Aqua1)
                            .clip(pillShape)
                            .background(Ab.card.copy(alpha = 0.96f))
                            .border(1.dp, AbColors.Aqua1.copy(alpha = 0.65f), pillShape)
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(msg, style = MaterialTheme.typography.labelLarge, color = Ab.strong)
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(pillShape)
                                .clickable(role = Role.Button) {
                                    undoBanner = null
                                    action()
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.undo),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (goalInfo) GoalInfoDialog(today, temp, onDismiss = { goalInfo = false }, onProfile = { goalInfo = false; onOpenProfile() })
    if (cupDialog) {
        CupDialog(
            current = s.cupMl,
            presets = s.cupPresets,
            unit = s.unit,
            enableBeverages = s.enableBeverages,
            onDismiss = { cupDialog = false },
            onPick = { ml, beverage -> cupDialog = false; onSetCup(ml); add(ml, beverage) },
            onSavePresets = onSetPresets,
        )
    }
    if (custom) CustomDialog(onDismiss = { custom = false }, onAdd = { custom = false; add(it) })
    editing?.let { e ->
        EditDialog(
            e, onDismiss = { editing = null },
            enableBeverages = s.enableBeverages,
            onSave = { ml, minute, beverage -> editing = null; onEdit(e, ml, minute, beverage) },
            onDelete = {
                editing = null
                lastChangeMl = e.ml
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                spawnUndoDroplet(e.ml)
                onDelete(e)
                showUndo(context.getString(R.string.deleted_vol, fmtVol(e.ml, s.unit))) { onRestore(e) }
            },
        )
    }
}

private fun minuteOfDay(atMs: Long): Int =
    Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }

@Composable
private fun EditDialog(
    e: Intake,
    enableBeverages: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int) -> Unit,
    onDelete: () -> Unit,
) {
    var text by remember { mutableStateOf(e.ml.toString()) }
    var minute by remember { mutableIntStateOf(minuteOfDay(e.atMs)) }
    var beverage by remember { mutableIntStateOf(e.beverage) }
    val ml = text.toIntOrNull()?.takeIf { it in 1..5000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(4) },
                    suffix = { Text(stringResource(R.string.unit_ml)) },
                    isError = ml == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Stepper(
                    stringResource(R.string.edit_time), fmtTime(minute),
                    stringResource(R.string.earlier), stringResource(R.string.later),
                    { minute = (minute - 5).coerceIn(0, 1439) }, { minute = (minute + 5).coerceIn(0, 1439) },
                )
                if (enableBeverages) BeverageChips(selected = beverage, onSelect = { beverage = it })
                TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(R.string.menu_delete))
                }
            }
        },
        confirmButton = { TextButton(onClick = { ml?.let { onSave(it, minute, beverage) } }, enabled = ml != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CustomDialog(onDismiss: () -> Unit, onAdd: (Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    val ml = text.toIntOrNull()?.takeIf { it in 1..5000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(4) },
                suffix = { Text(stringResource(R.string.unit_ml)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { ml?.let(onAdd) }, enabled = ml != null) { Text(stringResource(R.string.ok_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** İpucunu belirip kaybolan animasyonla gösterir (üst düzey çağrı: dış Column kapsamıyla karışmasın). */
@Composable
private fun HintHost(visible: Boolean, text: String, modifier: Modifier) {
    AnimatedVisibility(visible = visible, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut(), modifier = modifier) {
        HintBubble(text)
    }
}

/** Aşağı bakan oklu ipucu balonu. */
@Composable
private fun HintBubble(text: String) {
    val bg = MaterialTheme.colorScheme.inverseSurface
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(text, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Canvas(Modifier.size(width = 18.dp, height = 9.dp)) {
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }, bg)
        }
    }
}

/** Bugünün kayıtları: çizgi üzerinde onay işaretli düğümler, en son dolu daireye tek dokunuşla geri alma; çoksa yatay kayar. */
@Composable
private fun TimelineCard(
    entries: List<Intake>,
    nextAtMin: Int?,
    nextNeedMl: Int,
    streak: Int,
    unit: Int = UNIT_ML,
    onEntry: (Intake) -> Unit,
    onUndoLatest: (Intake) -> Unit = {},
    onLatestCircleBounds: (Rect?) -> Unit = {},
) {
    val shape = RoundedCornerShape(24.dp)
    val context = LocalContext.current
    val sorted = entries.sortedBy { it.atMs }
    val latestId = sorted.lastOrNull()?.id
    val scroll = rememberScrollState()
    val lineC = Ab.line
    LaunchedEffect(sorted.size) {
        if (sorted.isEmpty()) onLatestCircleBounds(null)
        scroll.animateScrollTo(scroll.maxValue)
    }
    Column(
        Modifier.fillMaxWidth().shadow(6.dp, shape, ambientColor = AbColors.Navy.copy(alpha = 0.08f), spotColor = AbColors.Navy.copy(alpha = 0.08f))
            .clip(shape).background(Ab.card).border(1.dp, Ab.line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tl_title), color = Ab.muted,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            )
            Text(
                context.resources.getQuantityString(R.plurals.tl_count, sorted.size, sorted.size) +
                    if (streak > 0) "  ·  " + context.resources.getQuantityString(R.plurals.streak_days, streak, streak) else "",
                color = Ab.faint, style = MaterialTheme.typography.labelMedium,
            )
        }
        if (sorted.isEmpty() && nextAtMin == null) {
            Text(stringResource(R.string.history_empty), color = Ab.faint)
        } else {
            val itemCount = sorted.size + if (nextAtMin != null) 1 else 0
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.horizontalScroll(scroll).widthIn(min = maxWidth).drawBehind {
                        if (itemCount >= 2) {
                            val y = 16.dp.toPx()
                            drawLine(lineC, Offset(38.dp.toPx(), y), Offset(size.width - 38.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round)
                        }
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    sorted.forEach { e ->
                        val isLatest = e.id == latestId
                        TimelineNode(
                            done = true,
                            time = fmtTime(minuteOfDay(e.atMs)),
                            detail = fmtVol(e.ml, unit),
                            isLatest = isLatest,
                            onClick = if (isLatest) ({ onUndoLatest(e) }) else ({ onEntry(e) }),
                            onLongClick = if (isLatest) ({ onEntry(e) }) else null,
                            onCircleBounds = if (isLatest) ({ onLatestCircleBounds(it) }) else null,
                        )
                    }
                    if (nextAtMin != null) {
                        TimelineNode(
                            done = false, time = stringResource(R.string.tl_next),
                            detail = fmtTime(nextAtMin) + if (nextNeedMl > 0) " · +${fmtVol(roundTo10(nextNeedMl), unit)}" else "",
                        )
                    }
                }
            }
        }
    }
}

/** Bölünmüş ana düğmenin sağ tarafındaki minimalist bardak + aşağı ok simgesi. */
@Composable
private fun CupPickerIcon(color: Color) {
    Canvas(Modifier.size(width = 26.dp, height = 18.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // sol tarafta minimalist bardak
        val glass = Path().apply {
            moveTo(w * 0.08f, h * 0.16f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.43f, h * 0.86f)
            lineTo(w * 0.15f, h * 0.86f)
            close()
        }
        drawPath(glass, color, style = stroke)
        // sağ tarafta aşağı açılır ok (chevron)
        val chevron = Path().apply {
            moveTo(w * 0.64f, h * 0.40f)
            lineTo(w * 0.78f, h * 0.62f)
            lineTo(w * 0.92f, h * 0.40f)
        }
        drawPath(chevron, color, style = stroke)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineNode(
    done: Boolean,
    time: String,
    detail: String,
    isLatest: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onCircleBounds: ((Rect) -> Unit)? = null,
) {
    val faint = Ab.faint
    val cardC = Ab.card
    val isDark = Ab.isDark
    val entryDesc = when {
        isLatest && onClick != null -> stringResource(R.string.undo_last_vol_desc, detail)
        onClick != null -> stringResource(R.string.tl_entry_desc, time, detail)
        else -> null
    }
    Column(
        Modifier.width(76.dp).heightIn(min = 48.dp).let {
            if (onClick != null) {
                val clickMod = if (onLongClick != null) {
                    it.clip(RoundedCornerShape(12.dp))
                        .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
                } else {
                    it.clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onClick)
                }
                clickMod.semantics(mergeDescendants = true) { entryDesc?.let { d -> contentDescription = d } }
            } else {
                it
            }
        }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Canvas(
            Modifier.size(32.dp).let { mod ->
                if (onCircleBounds != null) mod.onGloballyPositioned { onCircleBounds(it.boundsInRoot()) } else mod
            },
        ) {
            val r = size.minDimension / 2f
            if (done) {
                if (isLatest) {
                    // En son dolu daire: tek dokunuşla geri alınabilir olduğunu hissettiren ince vurgu halkası
                    drawCircle(
                        color = (if (isDark) AbColors.Aqua1 else AbColors.Teal).copy(alpha = 0.55f),
                        radius = r - 0.8.dp.toPx(),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                    drawCircle(Brush.linearGradient(listOf(AbColors.Aqua1, AbColors.Aqua2)), r - 2.6.dp.toPx())
                } else {
                    drawCircle(Brush.linearGradient(listOf(AbColors.Aqua1, AbColors.Aqua2)), r)
                }
                val check = Path().apply {
                    moveTo(size.width * .30f, size.height * .52f)
                    lineTo(size.width * .44f, size.height * .66f)
                    lineTo(size.width * .70f, size.height * .38f)
                }
                drawPath(check, Color.White, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                drawCircle(cardC, r)
                drawCircle(
                    faint, r - 1.dp.toPx(), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))),
                )
                drawCircle(faint, 2.5.dp.toPx())
            }
        }
        Text(time, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (done) Ab.strong else Ab.muted)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = Ab.faint, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProfileIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val k = size.width / 24f
        val stroke = Stroke(1.9f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color, radius = 3.8f * k, center = Offset(12 * k, 8.2f * k), style = stroke)
        val shoulders = Path().apply {
            moveTo(4.8f * k, 19.6f * k)
            cubicTo(4.8f * k, 15.6f * k, 8.0f * k, 14.0f * k, 12.0f * k, 14.0f * k)
            cubicTo(16.0f * k, 14.0f * k, 19.2f * k, 15.6f * k, 19.2f * k, 19.6f * k)
        }
        drawPath(shoulders, color, style = stroke)
    }
}

private fun customCupMl(text: String): Int? = text.toIntOrNull()?.takeIf { it in 50..2000 }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeverageChips(selected: Int, onSelect: (Int) -> Unit) {
    val choices = listOf(
        BEVERAGE_WATER to R.string.beverage_water,
        BEVERAGE_TEA to R.string.beverage_tea,
        BEVERAGE_COFFEE to R.string.beverage_coffee,
        BEVERAGE_SPARKLING to R.string.beverage_sparkling,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { (beverage, label) ->
            FilterChip(
                selected = selected == beverage,
                onClick = { onSelect(beverage) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

@Composable
private fun CupDialog(
    current: Int,
    presets: List<Int>,
    unit: Int,
    enableBeverages: Boolean,
    onDismiss: () -> Unit,
    onPick: (Int, Int) -> Unit,
    onSavePresets: (List<Int>) -> Unit,
) {
    var custom by remember { mutableStateOf("") }
    var list by remember(presets) { mutableStateOf(presets) }
    var beverage by remember { mutableIntStateOf(BEVERAGE_WATER) }
    val customMl = customCupMl(custom)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cup_dialog_title)) },
        text = {
            CupDialogContent(
                current = current,
                list = list,
                unit = unit,
                custom = custom,
                onCustom = { custom = it },
                onList = { list = it; onSavePresets(it) },
                enableBeverages = enableBeverages,
                beverage = beverage,
                onBeverage = { beverage = it },
                onPick = { ml -> onPick(ml, beverage) },
            )
        },
        confirmButton = { TextButton(onClick = { customMl?.let { onPick(it, beverage) } }, enabled = customMl != null) { Text(stringResource(R.string.cup_set)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** [CupDialog] gövdesi: yatayda, büyük yazıda ve klavye açıkken kaydırılır. Diyalog penceresi olmadan test edilir. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun CupDialogContent(
    current: Int,
    list: List<Int>,
    unit: Int,
    enableBeverages: Boolean = false,
    beverage: Int = BEVERAGE_WATER,
    onBeverage: (Int) -> Unit = {},
    custom: String,
    onCustom: (String) -> Unit,
    onList: (List<Int>) -> Unit,
    onPick: (Int) -> Unit,
) {
    val customMl = customCupMl(custom)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (enableBeverages) BeverageChips(selected = beverage, onSelect = onBeverage)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            list.forEach { ml ->
                val selected = ml == current
                val cupDesc = stringResource(R.string.add_ml, fmtMl(ml))
                Column(
                    Modifier.heightIn(min = 48.dp)
                        .combinedClickable(
                            role = Role.RadioButton,
                            onLongClick = {
                                if (list.size > 2) {
                                    onList(list - ml)
                                }
                            },
                        ) { onPick(ml) }
                        .semantics(mergeDescendants = true) { contentDescription = cupDesc }
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        contentAlignment = Alignment.Center,
                    ) { CupIcon(ml) }
                    Text(fmtVol(ml, unit), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (list.size > 2) {
            Text(stringResource(R.string.cup_remove_hint), style = MaterialTheme.typography.labelSmall, color = Ab.faint)
        }
        OutlinedTextField(
            value = custom,
            onValueChange = { onCustom(it.filter(Char::isDigit).take(4)) },
            label = { Text(stringResource(R.string.cup_custom_hint)) },
            suffix = { Text(stringResource(R.string.unit_ml)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (customMl != null && customMl !in list && list.size < 8) {
            TextButton(
                onClick = {
                    onList((list + customMl).distinct().sorted())
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.cup_save_preset)) }
        }
    }
}

/** Hedefin yanındaki "i" simgesi. */
@Composable
private fun InfoBadge() {
    val c = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(22.dp).border(1.5.dp, c, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text("i", color = c, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
}

/** Hedefin parçaları: kilo, hareket, bugünün sıcaklığı ve konum. */
@Composable
private fun GoalInfoDialog(today: AbRepository.Today, temp: Double?, onDismiss: () -> Unit, onProfile: () -> Unit) {
    val s = today.settings
    val tempExtra = if (s.useWeather && temp != null) tempExtraMl(temp) else 0
    val off = stringResource(R.string.gi_off)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goal_info_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow(stringResource(R.string.gi_weight, s.weightKg.toString()), fmtVol(baseGoalMl(s.weightKg, s.mlPerKg, s.minGoalMl), s.unit))
                Text(stringResource(R.string.gi_formula_dyn, s.mlPerKg, fmtMl(s.minGoalMl)), style = MaterialTheme.typography.bodySmall, color = Ab.muted)
                InfoRow(
                    stringResource(R.string.gi_activity, stringResource(activityLabel(s.activity))),
                    if (s.useActivity) "+${fmtVol(s.activity.extraMl, s.unit)}" else off,
                )
                InfoRow(
                    stringResource(R.string.gi_temp),
                    when {
                        !s.useWeather -> off
                        temp == null -> stringResource(R.string.gi_no_temp)
                        else -> stringResource(R.string.gi_temp_value_vol, temp.roundToInt().toString(), fmtVol(tempExtra, s.unit))
                    },
                )
                InfoRow(
                    stringResource(R.string.gi_location),
                    s.city ?: if (s.lat != null) stringResource(R.string.weather_city_location) else stringResource(R.string.weather_city_none),
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ab.line))
                if (s.goalOverrideMl != null) Text(stringResource(R.string.gi_manual), color = MaterialTheme.colorScheme.tertiary)
                InfoRow(stringResource(R.string.gi_total), fmtVol(today.goalMl, s.unit), bold = true)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onProfile) { Text(stringResource(R.string.profile_desc)) } },
    )
}

@Composable
private fun InfoRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

/**
 * Seçili [DropletStyle] ile uçan su damlasını (ekleme veya geri alma) çizer.
 * Eski sivri uçlu damla yerine 3 organik su stilini (BUBBLE, TAIL, CLUSTER) destekler.
 */
private fun DrawScope.drawStyledDroplet(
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
    val trailScale = volScale.coerceIn(0.62f, 1.85f)

    when (drop.style) {
        DropletStyle.BUBBLE -> {
            // Arkada süzülen 2 minik inci kabarcık
            for (step in 1..2) {
                val trailT = (eased - step * 0.068f).coerceAtLeast(0f)
                val trailPos = quadraticBezierPoint(drop.start, drop.control, drop.end, trailT)
                val trailR = (3.8f - step * 1.0f).dp.toPx() * trailScale
                val trailAlpha = ((0.64f - step * 0.18f) * safeAlpha).coerceIn(0f, 1f)
                drawGlossyWaterSphere(
                    center = Offset(trailPos.x, trailPos.y),
                    radius = trailR,
                    alpha = trailAlpha,
                    isDarkTheme = isDarkTheme,
                    rimWidthPx = 0.7.dp.toPx(),
                )
            }
            // Hareket yönünde hafifçe esneyen (squash & stretch) parlak cam su küresi
            val baseR = 8.5.dp.toPx() * volScale
            val ss = bubbleSquashStretch(drop.progress)
            rotate(degrees = angleDeg, pivot = Offset(pos.x, pos.y)) {
                scale(scaleX = ss.along, scaleY = ss.across, pivot = Offset(pos.x, pos.y)) {
                    drawGlossyWaterSphere(
                        center = Offset(pos.x, pos.y),
                        radius = baseR,
                        alpha = safeAlpha,
                        isDarkTheme = isDarkTheme,
                        rimWidthPx = 1.1.dp.toPx(),
                    )
                }
            }
        }

        DropletStyle.TAIL -> {
            // Arkada süzülen 2 küçük su boncuğu
            for (step in 1..2) {
                val trailT = (eased - (0.095f + step * 0.055f)).coerceAtLeast(0f)
                val trailPos = quadraticBezierPoint(drop.start, drop.control, drop.end, trailT)
                val trailR = (3.4f - step * 0.85f).dp.toPx() * trailScale
                val trailAlpha = ((0.58f - step * 0.16f) * safeAlpha).coerceIn(0f, 1f)
                drawGlossyWaterSphere(
                    center = Offset(trailPos.x, trailPos.y),
                    radius = trailR,
                    alpha = trailAlpha,
                    isDarkTheme = isDarkTheme,
                    rimWidthPx = 0.65.dp.toPx(),
                )
            }
            // Gerçek fizik yönü: dolgun yuvarlak gövde önde (+X), şeffaflaşan yumuşak akış kuyruğu arkada (-X)
            val headR = 8.0.dp.toPx() * volScale
            val tailLen = headR * 2.35f
            val tailPath = fluidTailPath(headR, tailLen)
            val tailStartColor = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
            val midColor = if (isDarkTheme) AbColors.Aqua1 else AbColors.Teal
            val frontHighlight = AbColors.Aqua2
            val frontDeep = if (isDarkTheme) AbColors.Teal else AbColors.Ocean
            rotate(degrees = angleDeg, pivot = Offset(pos.x, pos.y)) {
                translate(left = pos.x, top = pos.y) {
                    drawPath(
                        path = tailPath,
                        brush = Brush.horizontalGradient(
                            0.0f to tailStartColor.copy(alpha = 0.08f * safeAlpha),
                            0.36f to midColor.copy(alpha = 0.62f * safeAlpha),
                            0.72f to frontHighlight.copy(alpha = 0.96f * safeAlpha),
                            1.0f to frontDeep.copy(alpha = 0.94f * safeAlpha),
                            startX = -tailLen - headR * 0.22f,
                            endX = headR,
                        ),
                    )
                    // Ön baştaki parlak cam derinliği ve kenar ışıltısı
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = 0.72f * safeAlpha),
                            0.40f to frontHighlight.copy(alpha = 0.42f * safeAlpha),
                            1.0f to Color.Transparent,
                            center = Offset(headR * 0.18f, -headR * 0.22f),
                            radius = (headR * 0.95f).coerceAtLeast(1f),
                        ),
                        radius = headR * 0.92f,
                        center = Offset.Zero,
                    )
                    val rimColor = if (isDarkTheme) Color.White else AbColors.DeepTeal
                    drawPath(
                        path = tailPath,
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.45f to rimColor.copy(alpha = 0.18f * safeAlpha),
                            1.0f to rimColor.copy(alpha = (if (isDarkTheme) 0.42f else 0.46f) * safeAlpha),
                            startX = -tailLen - headR * 0.22f,
                            endX = headR,
                        ),
                        style = Stroke(width = 0.95.dp.toPx()),
                    )
                    // Ön baş specular parlama noktası
                    drawCircle(
                        color = Color.White.copy(alpha = 0.88f * safeAlpha),
                        radius = headR * 0.23f,
                        center = Offset(headR * 0.26f, -headR * 0.26f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.52f * safeAlpha),
                        radius = headR * 0.10f,
                        center = Offset(-headR * 0.16f, headR * 0.24f),
                    )
                }
            }
        }

        DropletStyle.CLUSTER -> {
            val mainR = 7.8.dp.toPx() * volScale
            val spreadPx = 24.dp.toPx() * volScale.coerceIn(0.75f, 1.75f)
            val minSatR = 2.1.dp.toPx()
            // Etrafta/arkada hafif farklı parabolik yörüngelerde uçan uydu su damlacıkları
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
                    rimWidthPx = 0.75.dp.toPx(),
                )
            }
            // Merkezde yumuşak yuvarlak ana sıvı damlası
            val ss = bubbleSquashStretch(drop.progress)
            rotate(degrees = angleDeg, pivot = Offset(pos.x, pos.y)) {
                scale(scaleX = ss.along, scaleY = ss.across, pivot = Offset(pos.x, pos.y)) {
                    drawGlossyWaterSphere(
                        center = Offset(pos.x, pos.y),
                        radius = mainR,
                        alpha = safeAlpha,
                        isDarkTheme = isDarkTheme,
                        rimWidthPx = 1.05.dp.toPx(),
                    )
                }
            }
        }
    }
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
    // Specular beyaz parlama noktası + minik ikincil yansıma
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
 * Gerçek fizik yönünde ters damla + yumuşak yuvarlatılmış akış kuyruğu yolu:
 * Dolgun yuvarlak gövde (0, 0) merkezli önde (+X), sivri ucu olmayan yuvarlatılmış kuyruk arkada (-X).
 */
private fun fluidTailPath(headRadius: Float, tailLength: Float): Path = Path().apply {
    val r = headRadius
    val k = 0.5522848f * r
    val tailTipHalf = r * 0.16f
    moveTo(0f, -r)
    // Ön dolgun yarım daire (+X yönünde)
    cubicTo(k, -r, r, -k, r, 0f)
    cubicTo(r, k, k, r, 0f, r)
    // Alt yumuşak daralan kuyruk (-X yönünde)
    cubicTo(-tailLength * 0.35f, r * 0.92f, -tailLength * 0.78f, r * 0.34f, -tailLength, tailTipHalf)
    // Sivri olmayan yuvarlatılmış kuyruk ucu
    cubicTo(-tailLength - r * 0.22f, tailTipHalf * 0.85f, -tailLength - r * 0.22f, -tailTipHalf * 0.85f, -tailLength, -tailTipHalf)
    // Üst yumuşak daralan kuyruk
    cubicTo(-tailLength * 0.78f, -r * 0.34f, -tailLength * 0.35f, -r * 0.92f, 0f, -r)
    close()
}

/** Su yüzeyine çarpma anında yukarı/yana sıçrayıp yerçekimiyle sönümlenen minik sıçrama boncukları. */
private fun DrawScope.drawImpactSplash(
    splash: ImpactSplash,
    isDarkTheme: Boolean,
) {
    val volScale = dropletVolumeScale(splash.ml).coerceIn(0.7f, 1.85f)
    val spreadPx = 28.dp.toPx() * volScale
    val gravityPx = 68.dp.toPx() * volScale
    val baseBeadR = 3.2.dp.toPx() * volScale
    val beadColor = if (isDarkTheme) AbColors.Aqua2 else AbColors.Teal
    val rimColor = if (isDarkTheme) Color.White else AbColors.DeepTeal

    for (spec in impactSplashBeadSpecs(splash.style, splash.ml, splash.id)) {
        val frame = splashBeadFrame(spec, splash.progress, spreadPx, gravityPx)
        if (frame.alpha <= 0.01f) continue
        val r = (baseBeadR * spec.radiusRatio * frame.scale).coerceAtLeast(0.8f)
        val cx = splash.origin.x + frame.offsetX
        val cy = splash.origin.y + frame.offsetY
        drawCircle(
            color = beadColor.copy(alpha = 0.92f * frame.alpha),
            radius = r,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = rimColor.copy(alpha = 0.35f * frame.alpha),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 0.6.dp.toPx()),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.85f * frame.alpha),
            radius = r * 0.32f,
            center = Offset(cx - r * 0.25f, cy - r * 0.25f),
        )
    }
}
