package com.lyldz.ab.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lyldz.ab.R
import com.lyldz.ab.ui.theme.Ab
import com.lyldz.ab.ui.theme.AbColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Geçmiş, Grafikler, Bugün ve Ayarlar. Simgeler bağımlılıksız, Canvas ile çizilir. */
@Composable
fun BottomBar(tab: Int, reducedMotion: Boolean = false, onTab: (Int) -> Unit) {
    val colors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = AbColors.Aqua1.copy(alpha = if (Ab.isDark) 0.18f else 0.28f),
        unselectedIconColor = Ab.muted,
        unselectedTextColor = Ab.muted,
    )
    Column {
        HorizontalDivider(color = Ab.line, thickness = 1.dp)
        NavigationBar(containerColor = Ab.card.copy(alpha = 0.96f), tonalElevation = 0.dp) {
            NavigationBarItem(
                selected = tab == 0,
                onClick = { onTab(0) },
                icon = { AnimatedNavIcon(tab == 0, reducedMotion) { ClockIcon() } },
                label = { Text(stringResource(R.string.nav_history)) },
                colors = colors,
            )
            NavigationBarItem(
                selected = tab == 1,
                onClick = { onTab(1) },
                icon = { AnimatedNavIcon(tab == 1, reducedMotion) { ChartIcon() } },
                label = { Text(stringResource(R.string.nav_stats)) },
                colors = colors,
            )
            NavigationBarItem(
                selected = tab == 2,
                onClick = { onTab(2) },
                icon = { AnimatedNavIcon(tab == 2, reducedMotion) { DropIcon() } },
                label = { Text(stringResource(R.string.nav_home)) },
                colors = colors,
            )
            NavigationBarItem(
                selected = tab == 3,
                onClick = { onTab(3) },
                icon = { AnimatedNavIcon(tab == 3, reducedMotion) { PersonIcon() } },
                label = { Text(stringResource(R.string.settings)) },
                colors = colors,
            )
        }
    }
}

@Composable
private fun AnimatedNavIcon(
    selected: Boolean,
    reducedMotion: Boolean,
    icon: @Composable () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val rotation = remember { Animatable(0f) }
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(selected, reducedMotion) {
        if (reducedMotion) {
            scale.snapTo(if (selected) 1.06f else 1f)
            rotation.snapTo(0f)
        } else if (selected) {
            scale.snapTo(0.88f)
            rotation.snapTo(-8f)
            coroutineScope {
                launch {
                    scale.animateTo(1.14f, spring(dampingRatio = 0.48f, stiffness = 520f))
                    scale.animateTo(1.06f, spring(dampingRatio = 0.72f, stiffness = 600f))
                }
                launch { rotation.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
            }
        } else {
            scale.animateTo(1f, tween(140))
            rotation.animateTo(0f, tween(140))
        }
    }

    Box(
        Modifier
            .size(40.dp)
            .drawBehind {
                if (selected) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(primary.copy(alpha = 0.1f), size.minDimension * 0.43f, center)
                    drawCircle(
                        primary.copy(alpha = 0.14f),
                        size.minDimension * 0.34f,
                        center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = rotation.value
            },
        ) {
            icon()
        }
    }
}

@Composable
private fun DropIcon() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        val p = Path().apply {
            moveTo(12 * k, 3 * k)
            cubicTo(13.5f * k, 7 * k, 19 * k, 10.5f * k, 19 * k, 15 * k)
            cubicTo(19 * k, 18.6f * k, 15.9f * k, 21 * k, 12 * k, 21 * k)
            cubicTo(8.1f * k, 21 * k, 5 * k, 18.6f * k, 5 * k, 15 * k)
            cubicTo(5 * k, 10.5f * k, 10.5f * k, 7 * k, 12 * k, 3 * k)
            close()
        }
        drawPath(p, c, style = Stroke(2 * k))
    }
}

@Composable
private fun ChartIcon() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        listOf(Triple(4f, 13f, 7f), Triple(10f, 7f, 13f), Triple(16f, 3f, 17f)).forEach { (x, y, h) ->
            drawRoundRect(c, Offset(x * k, y * k), Size(4 * k, h * k), CornerRadius(1 * k))
        }
    }
}

@Composable
private fun ClockIcon() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        drawCircle(c, 9 * k, Offset(12 * k, 12 * k), style = Stroke(2 * k))
        drawLine(c, Offset(12 * k, 7 * k), Offset(12 * k, 12 * k), 2 * k, StrokeCap.Round)
        drawLine(c, Offset(12 * k, 12 * k), Offset(15.5f * k, 14 * k), 2 * k, StrokeCap.Round)
    }
}

@Composable
private fun PersonIcon() {
    val c = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val k = size.width / 24f
        drawCircle(c, 4 * k, Offset(12 * k, 8 * k), style = Stroke(2 * k))
        val body = Path().apply {
            moveTo(4.5f * k, 20 * k)
            cubicTo(4.5f * k, 15.5f * k, 8 * k, 14 * k, 12 * k, 14 * k)
            cubicTo(16 * k, 14 * k, 19.5f * k, 15.5f * k, 19.5f * k, 20 * k)
        }
        drawPath(body, c, style = Stroke(2 * k, cap = StrokeCap.Round))
    }
}
