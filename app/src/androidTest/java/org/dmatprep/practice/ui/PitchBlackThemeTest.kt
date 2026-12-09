package org.dmatprep.practice.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.dmatprep.practice.MainActivity
import org.dmatprep.practice.data.AppSettings
import org.dmatprep.practice.data.ColorMode
import org.dmatprep.practice.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PitchBlackThemeTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun selectedThemeSurvivesRelaunchAndRendersBlackInBothModes() {
        val preferences = AppSettings(InstrumentationRegistry.getInstrumentation().targetContext)
        val original = preferences.read()
        try {
            preferences.save(Settings(onboarded = true, color = ColorMode.LIGHT, reducedMotion = true))
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.onNodeWithContentDescription("Settings").performClick()
                val option = ui.onNodeWithText("Pitch black")
                option.performScrollTo().performClick()
                option.assertIsSelected()
                assertEquals(ColorMode.PITCH_BLACK, preferences.read().color)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                ui.onNodeWithText("Practice").assertIsSelected()
                assertBlackCanvas()
                scenario.onActivity { activity ->
                    val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    assertFalse(bars.isAppearanceLightStatusBars)
                    assertFalse(bars.isAppearanceLightNavigationBars)
                }
                ui.onNodeWithText("Draft").performClick()
                ui.onNodeWithText("Full exam").assertIsDisplayed()
                assertBlackCanvas()
                ui.onNodeWithContentDescription("Settings").performClick()
                ui.onNodeWithText("Pitch black").performScrollTo().assertIsDisplayed().assertIsSelected()
            }
        } finally {
            preferences.save(original)
        }
    }

    private fun assertBlackCanvas() {
        val image = ui.onRoot().captureToImage().toPixelMap()
        assertEquals(Color.Black.toArgb(), image[1, image.height / 2].toArgb())
    }
}
