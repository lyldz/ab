package com.lyldz.ab

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.ui.CupDialogContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * B-07: bardak diyaloğu gövdesi alçak alanda ve %200 yazıda kaydırılarak sonuna kadar kullanılabilir.
 * Gövde AlertDialog penceresi olmadan çizilir: metin alanlı diyalog penceresi Robolectric'te boşa düşmüyor.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xxhdpi")
class CupDialogSmokeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    /** Boş ComponentActivity manifestte yok; ek test bağımlılığı yerine Robolectric'e tanıtılır. */
    private val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(registerActivity).around(compose)

    @Test
    fun smallHeightLargeFontContentScrollsAndKeepsBehaviour() {
        var saved = listOf(200, 250, 330)
        var picked: Int? = null
        compose.setContent {
            var list by remember { mutableStateOf(saved) }
            var custom by remember { mutableStateOf("") }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                Box(Modifier.height(100.dp)) {
                    CupDialogContent(
                        current = 200,
                        list = list,
                        unit = 0,
                        custom = custom,
                        onCustom = { custom = it },
                        onList = { list = it; saved = it },
                        onPick = { picked = it },
                    )
                }
            }
        }

        val field = compose.onNode(hasSetTextAction())
        field.assertIsNotDisplayed() // alan başlangıçta alçak kutunun altında
        field.performScrollTo().assertIsDisplayed().performTextInput("400")
        compose.onNodeWithText("Save to presets").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(listOf(200, 250, 330, 400), saved)

        compose.onNodeWithContentDescription("+250 ml").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(250, picked)

        compose.onNodeWithContentDescription("+330 ml").performScrollTo().performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(listOf(200, 250, 400), saved)
    }
}
