package com.lyldz.ab

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.data.AbRepository
import com.lyldz.ab.data.Settings
import com.lyldz.ab.ui.HomeScreen
import com.lyldz.ab.ui.theme.AbTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** #69: üst çubukta sürüm etiketi; dar ekran + %200 yazı + uzun isimde profil düğmesi yerinde kalır. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class HomeHeaderSmokeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val registerActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(registerActivity).around(compose)

    @Test
    fun versionLabelFitsNarrowScreenWithLargeFont() {
        val today = AbRepository.Today(
            goalMl = 2000,
            drankMl = 0,
            anchorMin = null,
            settings = Settings(name = "Maximiliano Alexander", showHints = false),
            entries = emptyList(),
        )
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                AbTheme {
                    HomeScreen(
                        today = today,
                        nowMin = 720,
                        onAdd = { _, _, _ -> },
                        onUndo = {},
                        onDelete = {},
                        onRestore = {},
                        onEdit = { _, _, _, _ -> },
                        onSetCup = {},
                    )
                }
            }
        }

        val version = compose.onNodeWithText("v${BuildConfig.VERSION_NAME}")
        version.assertIsDisplayed()
        val profile = compose.onNodeWithContentDescription("Profile & goal")
        profile.assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        assertTrue(version.getUnclippedBoundsInRoot().right <= profile.getUnclippedBoundsInRoot().left)
        assertTrue(profile.getUnclippedBoundsInRoot().right <= 320.dp)
    }
}
