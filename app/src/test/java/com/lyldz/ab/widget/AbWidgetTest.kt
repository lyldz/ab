package com.lyldz.ab.widget

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.AbApp
import com.lyldz.ab.R
import com.lyldz.ab.data.Settings
import com.lyldz.ab.ui.fmtVolNum
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en")
class AbWidgetTest {
    @Test
    fun minSizeWidgetShowsAllThreeExtrasAndTheCustomAction() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>() as AbApp
        val settings = Settings(onboarded = true, cupMl = 200, widgetQuickAmounts = listOf(300, 750, 2000))
        app.repo.saveSettings(settings)

        val size = DpSize(250.dp, 110.dp)
        val views = withTimeout(15_000) { AbWidget().compose(app, size = size) }
        val frame = FrameLayout(app)
        frame.addView(views.apply(app, frame), FrameLayout.LayoutParams(-1, -1))
        val density = app.resources.displayMetrics.density
        val width = (size.width.value * density).roundToInt()
        val height = (size.height.value * density).roundToInt()
        frame.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        frame.layout(0, 0, width, height)

        val expectedLabels = (listOf(settings.cupMl) + settings.widgetQuickAmounts)
            .map { "+${fmtVolNum(it, settings.unit)}" } + app.getString(R.string.add_custom)
        val labels = textViews(frame).filter { it.text.toString() in expectedLabels }.toList()
        assertEquals(expectedLabels, labels.map { it.text.toString() })
        for (label in labels) {
            val bounds = Rect(0, 0, label.width, label.height)
            frame.offsetDescendantRectToMyCoords(label, bounds)
            assertTrue("${label.text} is outside the widget: $bounds", Rect(0, 0, width, height).contains(bounds))
            assertTrue("${label.text} has no visible area: $bounds", !bounds.isEmpty)
        }
    }

    private fun textViews(view: View): Sequence<TextView> = when (view) {
        is TextView -> sequenceOf(view)
        is ViewGroup -> (0 until view.childCount).asSequence().flatMap { textViews(view.getChildAt(it)) }
        else -> emptySequence()
    }
}
