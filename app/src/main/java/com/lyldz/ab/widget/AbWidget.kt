package com.lyldz.ab.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.lyldz.ab.AbApp
import com.lyldz.ab.EXTRA_CUSTOM
import com.lyldz.ab.MainActivity
import com.lyldz.ab.R
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.SOURCE_WIDGET
import com.lyldz.ab.ui.fmtVol
import com.lyldz.ab.ui.fmtVolNum

private val BG = ColorProvider(Color(0xFFF4F9FB), Color(0xFF06131F))
private val TEXT = ColorProvider(Color(0xFF0B253A), Color(0xFFF0F9FF))
private val PRIMARY = ColorProvider(Color(0xFF5CE1E6), Color(0xFF5CE1E6))
private val ON_PRIMARY = ColorProvider(Color(0xFF0B253A), Color(0xFF0B253A))
private val TRACK = ColorProvider(Color(0x445CE1E6), Color(0x445CE1E6))

private val ML_KEY = ActionParameters.Key<Int>("ml")

class AbWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val today = (context.applicationContext as AbApp).repo.todayNow()
        provideContent { Content(context, today) }
    }
}

class AbWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AbWidget()
}

/** Uygulamayı açmadan kayıt: ortak yol AbApp.addWater (bildirimi kapatır, alarmı ve widget'ı tazeler). */
class AddWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val ml = parameters[ML_KEY] ?: return
        val app = context.applicationContext as AbApp
        if (!app.repo.todayNow().settings.onboarded) return
        app.addWater(ml, SOURCE_WIDGET)
    }
}

@Composable
private fun Content(ctx: Context, t: AbRepository.Today) {
    val lctx = com.lyldz.ab.ui.AppLocale.wrapContext(ctx)
    val open = actionStartActivity(
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )
    val custom = actionStartActivity(
        Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_CUSTOM, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )
    if (!t.settings.onboarded) {
        Column(
            GlanceModifier.fillMaxSize().background(BG).cornerRadius(20.dp).padding(14.dp).clickable(open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                lctx.getString(R.string.tile_setup),
                style = TextStyle(color = TEXT, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
        }
        return
    }
    val unit = t.settings.unit
    val amounts = (listOf(t.settings.cupMl) + t.settings.widgetQuickAmounts).distinct()
    val customOnSeparateRow = amounts.size > 3
    val buttonPadding = if (customOnSeparateRow) 3.dp else 12.dp
    val progressModifier = GlanceModifier.fillMaxWidth()
        .let { if (customOnSeparateRow) it.height(4.dp) else it }
    val rowModifier = GlanceModifier.fillMaxWidth()
        .let { if (customOnSeparateRow) it.height(28.dp) else it }

    Column(
        GlanceModifier.fillMaxSize().background(BG).cornerRadius(20.dp)
            .padding(horizontal = 14.dp, vertical = if (customOnSeparateRow) 4.dp else 14.dp)
            .clickable(open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${fmtVolNum(t.drankMl, unit)} / ${fmtVol(t.goalMl, unit)}",
            style = TextStyle(color = TEXT, fontSize = if (customOnSeparateRow) 18.sp else 20.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(GlanceModifier.height(if (customOnSeparateRow) 2.dp else 8.dp))
        LinearProgressIndicator(
            progress = (t.drankMl.toFloat() / t.goalMl.coerceAtLeast(1)).coerceIn(0f, 1f),
            modifier = progressModifier,
            color = PRIMARY,
            backgroundColor = TRACK,
        )
        Spacer(GlanceModifier.height(if (customOnSeparateRow) 2.dp else 10.dp))
        Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
            amounts.forEachIndexed { index, ml ->
                if (index > 0) Spacer(GlanceModifier.width(6.dp))
                Pill(
                    "+${fmtVolNum(ml, unit)}",
                    GlanceModifier.defaultWeight(),
                    actionRunCallback<AddWaterAction>(actionParametersOf(ML_KEY to ml)),
                    buttonPadding,
                )
            }
            if (!customOnSeparateRow) {
                Spacer(GlanceModifier.width(6.dp))
                Pill(lctx.getString(R.string.add_custom), GlanceModifier.defaultWeight(), custom, buttonPadding)
            }
        }
        if (customOnSeparateRow) {
            Spacer(GlanceModifier.height(2.dp))
            Pill(lctx.getString(R.string.add_custom), rowModifier, custom, buttonPadding)
        }
    }
}

@Composable
private fun Pill(label: String, modifier: GlanceModifier, action: Action, verticalPadding: Dp) {
    Text(
        label,
        modifier = modifier.background(PRIMARY).cornerRadius(16.dp).padding(vertical = verticalPadding).clickable(action),
        style = TextStyle(color = ON_PRIMARY, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        maxLines = 1,
    )
}
