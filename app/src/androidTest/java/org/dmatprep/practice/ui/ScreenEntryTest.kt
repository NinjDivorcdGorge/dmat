package org.dmatprep.practice.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.dmatprep.practice.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenEntryTest {
    @get:Rule val ui = createComposeRule()

    @Test fun onboardingAndPracticeSlideInTheDirectionOfTravel() {
        val screen = mutableStateOf(Screen.KEY)
        showScreen(screen, reducedMotion = false)

        change(screen, Screen.HOME)
        assertTrue(left() > 0f)
        ui.mainClock.advanceTimeBy(240)
        assertEquals(0f, left(), 0.5f)

        change(screen, Screen.PRACTICE)
        val startingOffset = left()
        assertTrue(startingOffset > 0f)
        ui.mainClock.advanceTimeBy(96)
        val duringSlide = left()
        assertTrue(duringSlide > 0f && duringSlide < startingOffset)
        ui.mainClock.advanceTimeBy(144)
        assertEquals(0f, left(), 0.5f)

        change(screen, Screen.HOME)
        assertTrue(left() < 0f)
        ui.mainClock.advanceTimeBy(240)
        assertEquals(0f, left(), 0.5f)
    }

    @Test fun bottomTabsAndSettingsAnimateWithDraftExamStill() {
        val screen = mutableStateOf(Screen.HOME)
        showScreen(screen, reducedMotion = false)

        change(screen, Screen.STATS)
        assertTrue(left() > 0f)
        ui.mainClock.advanceTimeBy(200)
        change(screen, Screen.DRAFT)
        assertTrue(left() < 0f)
        ui.mainClock.advanceTimeBy(200)

        for (destination in listOf(Screen.EXAM, Screen.REVIEW, Screen.DRAFT)) {
            change(screen, destination)
            assertEquals(0f, left(), 0.5f)
        }
        change(screen, Screen.SETTINGS)
        assertTrue(top() > 0f)
        ui.mainClock.advanceTimeBy(240)
        change(screen, Screen.DRAFT)
        assertTrue(top() < 0f)
        ui.mainClock.advanceTimeBy(240)
        assertEquals(0f, top(), 0.5f)
    }

    @Test fun reducedMotionSkipsPracticeSlideInBothDirections() {
        val screen = mutableStateOf(Screen.HOME)
        showScreen(screen, reducedMotion = true)

        change(screen, Screen.PRACTICE)
        assertEquals(0f, left(), 0.5f)
        change(screen, Screen.HOME)
        assertEquals(0f, left(), 0.5f)
        change(screen, Screen.STATS)
        assertEquals(0f, left(), 0.5f)
        change(screen, Screen.SETTINGS)
        assertEquals(0f, top(), 0.5f)
    }

    @Test fun currentLessonPulsesAfterRestAndClearsWhenInterrupted() {
        val enabled = mutableStateOf(true)
        lateinit var pulse: State<Float>
        ui.mainClock.autoAdvance = false
        ui.setContent { pulse = rememberLessonIdle(enabled.value) }

        ui.mainClock.advanceTimeBy(2_000)
        assertEquals(0f, ui.runOnUiThread { pulse.value }, 0f)
        ui.mainClock.advanceTimeBy(550)
        assertTrue(ui.runOnUiThread { pulse.value } > 0f)

        ui.runOnUiThread { enabled.value = false }
        ui.mainClock.advanceTimeBy(64)
        assertEquals(0f, ui.runOnUiThread { pulse.value }, 0f)
        ui.mainClock.advanceTimeBy(5_000)
        assertEquals(0f, ui.runOnUiThread { pulse.value }, 0f)
    }

    private fun showScreen(screen: MutableState<Screen>, reducedMotion: Boolean) {
        ui.setContent {
            Box(Modifier.fillMaxSize()) {
                ScreenEntry(screen.value, reducedMotion) {
                    Box(Modifier.size(80.dp).testTag("screen"))
                }
            }
        }
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
    }

    private fun change(screen: MutableState<Screen>, destination: Screen) {
        ui.runOnUiThread { screen.value = destination }
        ui.mainClock.advanceTimeByFrame()
    }

    private fun top() = ui.onNodeWithTag("screen").fetchSemanticsNode().positionInRoot.y

    private fun left() = ui.onNodeWithTag("screen").fetchSemanticsNode().positionInRoot.x
}
