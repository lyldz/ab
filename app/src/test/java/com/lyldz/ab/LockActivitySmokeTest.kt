package com.lyldz.ab

import android.content.Intent
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyldz.ab.core.LockMode
import com.lyldz.ab.data.SOURCE_LOCK
import com.lyldz.ab.data.Settings
import com.lyldz.ab.ui.EXTRA_LOCK_TEST
import com.lyldz.ab.ui.LockActivity
import kotlinx.coroutines.runBlocking
import com.lyldz.ab.data.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** "Su zamanı" ekranı: açılış, İçtim kaydı, ertele hakkı, kapat ve otomatik kapanma. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LockActivitySmokeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var app: AbApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        runBlocking {
            app.repo.saveSettings(
                Settings(weightKg = 70, onboarded = true, lockMode = LockMode.FULLSCREEN, cupMl = 250, lockMaxSnoozePerDay = 2, lockAutoReleaseMin = 5),
            )
        }
    }

    @After
    fun tearDown() {
        runBlocking { SettingsStore(app).resetToDefaults(keepOnboarded = false) } // sonraki testler temiz onboarding görsün
    }

    private fun launch(test: Boolean = false): ActivityScenario<LockActivity> =
        ActivityScenario.launch(Intent(app, LockActivity::class.java).putExtra(EXTRA_LOCK_TEST, test))

    private fun waitUntil(block: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!block() && System.currentTimeMillis() < end) {
            compose.waitForIdle()
            Thread.sleep(50)
        }
        assertTrue(block())
    }

    @Test
    fun drinkAddsLockIntakeAndClosesScreen() {
        launch().use { sc ->
            compose.onNodeWithText("Time for water").assertExists()
            compose.onNodeWithText("I drank (250 ml)").performClick()
            waitUntil { runBlocking { app.repo.todayNow().entries.size } == 1 }
            val e = runBlocking { app.repo.todayNow().entries.single() }
            assertEquals(250, e.ml)
            assertEquals(SOURCE_LOCK, e.source)
            sc.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test
    fun snoozeUsesAllowanceAndExhaustedButtonIsDisabled() {
        launch().use {
            compose.onNodeWithText("Snooze 10 min").assertIsEnabled().performClick()
            waitUntil { runBlocking { app.repo.lockSnoozeCount() } == 1 }
        }
        assertTrue(runBlocking { app.repo.snoozeLock() })
        launch().use {
            compose.onNodeWithText("Snooze 10 min").assertIsNotEnabled()
            compose.onNodeWithText("No snoozes left for today").assertExists()
        }
    }

    @Test
    fun dismissAndBackAddNoWaterAndTestModeWritesNothing() {
        launch().use { sc ->
            compose.onNodeWithText("Dismiss").performClick()
            sc.onActivity { assertTrue(it.isFinishing) }
        }
        launch().use { sc ->
            sc.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            sc.onActivity { assertTrue(it.isFinishing) }
        }
        launch(test = true).use { sc ->
            compose.onNodeWithText("I drank (250 ml)").performClick()
            sc.onActivity { assertTrue(it.isFinishing) }
        }
        assertTrue(runBlocking { app.repo.todayNow().entries.isEmpty() })
        assertEquals(0, runBlocking { app.repo.lockSnoozeCount() })
    }

    @Test
    fun closesItselfAfterAutoReleaseTime() {
        launch().use { sc ->
            compose.onNodeWithText("Time for water").assertExists()
            compose.mainClock.advanceTimeBy(5 * 60_000L + 1_000L)
            compose.waitForIdle()
            sc.onActivity { assertTrue(it.isFinishing) }
        }
    }
}
