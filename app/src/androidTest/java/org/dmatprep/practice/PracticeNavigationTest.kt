package org.dmatprep.practice

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.dmatprep.practice.data.AppSettings
import org.dmatprep.practice.data.ExamStore
import org.dmatprep.practice.data.Settings
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.Exam
import org.dmatprep.practice.domain.QuestionRef
import org.dmatprep.practice.domain.ExamSection
import org.dmatprep.practice.domain.Generators
import org.dmatprep.practice.domain.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PracticeNavigationTest {
    @get:Rule val ui = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = AppSettings(context)
    private lateinit var originalSettings: Settings
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun saveSettings() {
        originalSettings = preferences.read()
    }

    @After fun restoreSettings() {
        scenario?.close()
        preferences.save(originalSettings)
    }

    @Test fun onboardingSkipOpensJourneyAndPdfBank() {
        launch(onboarded = false)
        ui.onNodeWithText("What’s your name?").assertIsDisplayed()
        ui.onNodeWithText("Continue").assertIsNotEnabled()
        val name = ui.onNodeWithText("Name")
        name.performClick()
        name.performTextInput("Test Learner")
        ui.onNode(isFocused()).performImeAction()
        ui.onNodeWithText("Add an API key").assertIsDisplayed()
        ui.onNodeWithText("Skip").performScrollTo().performClick()
        ui.onNodeWithText("Figures").assertIsDisplayed()
        ui.onNodeWithText("PDF bank").assertDoesNotExist()
        ui.onNodeWithText("SECTION 1").performClick()
        ui.onNodeWithText("PDF bank").performClick()
        ui.onNodeWithText("dMAT PDF bank").assertIsDisplayed()
        assertTrue(preferences.read().onboarded)
    }

    @Test fun touchingCoveredTabDismissesPickerWithoutChangingTabs() {
        launch()
        val draftPosition = ui.onNodeWithText("Draft").fetchSemanticsNode().boundsInRoot.center
        ui.onNodeWithText("Figures").performClick()
        ui.onNodeWithText("Figure Sequences").assertIsSelected()
        ui.onRoot().performTouchInput { click(draftPosition) }
        ui.onNodeWithText("Figure Sequences").assertDoesNotExist()
        ui.onNodeWithText("Practice").assertIsSelected()
        ui.onNodeWithText("SECTION 1").assertIsDisplayed()
    }

    @Test fun settingsOpenFromTheToolbarAndReturnToTheOriginatingTab() {
        launch()
        ui.onNodeWithText("Settings").assertDoesNotExist()
        ui.onNodeWithContentDescription("Settings").assertIsDisplayed()
        ui.onNodeWithText("Stats").performClick()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Settings").assertIsDisplayed()
        ui.onNodeWithText("Practice").assertDoesNotExist()
        ui.onNodeWithText("‹ Back").performClick()
        ui.onNodeWithText("Solved today").assertIsDisplayed()
    }

    @Test fun widgetIntentOpensStudyChat() {
        launch(reducedMotion = true)
        scenario?.close()
        val intent = android.content.Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_CHAT)
        scenario = ActivityScenario.launch(intent)
        ui.onNodeWithText("Study chat").assertIsDisplayed()
        ui.onNodeWithText("Open Settings").performClick()
        ui.onNodeWithText("AI models").assertIsDisplayed()
    }

    @Test fun lockedGeneralKeepsThePdfBankAvailable() {
        launch(course = Course.GENERAL)
        ui.onNodeWithText("General is locked").assertIsDisplayed()
        ui.onNodeWithText("PDF bank").performClick()
        ui.onNodeWithText("dMAT PDF bank").assertIsDisplayed()
    }

    @Test fun courseSwitchRestoresJourneyPositionWithReducedMotion() {
        launch(reducedMotion = true)
        ui.onNodeWithText("SECTION 1").performClick()
        ui.onNodeWithText("Section 2", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Section 2", substring = true).performClick()
        ui.onNodeWithText("SECTION 2").assertIsDisplayed()

        ui.onNodeWithText("Figures").performClick()
        ui.onNodeWithText("Latin Squares").performClick()
        ui.onNodeWithText("SECTION 1").assertIsDisplayed()
        ui.onNodeWithText("Latin").performClick()
        ui.onNodeWithText("Figure Sequences").performClick()
        ui.onNodeWithText("SECTION 2").assertIsDisplayed()

        ui.onNodeWithContentDescription("Jump to current lesson").performClick()
        ui.onNode(hasContentDescription("Up next", substring = true)).assertIsDisplayed()
    }

    @Test fun canPreviewLaterSectionsAndReturnToTheCurrentLesson() {
        launch(reducedMotion = true)
        ui.onNodeWithContentDescription("Revision checkpoint 3, Locked").assertExists()
        ui.onNodeWithText("SECTION 1").performClick()
        ui.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("PDF bank"))).performScrollToIndex(8)
        ui.onNodeWithText("Section 8 · Mixed revision").assertIsDisplayed().performClick()
        ui.onNodeWithText("SECTION 8").assertIsDisplayed()
        ui.onNodeWithContentDescription("Jump to current lesson").performClick()
        ui.onNodeWithContentDescription("Lesson 1, Up next").assertIsDisplayed()
    }

    @Test fun sectionJumpKeepsEarlierLessonsAvailableAndSavesPracticeAcrossActivityLaunches() {
        launch(course = Course.LATIN, reducedMotion = true)
        val store = context.getSharedPreferences("practice", android.content.Context.MODE_PRIVATE)
        val startKey = "start:LATIN"
        val lessonKey = "lesson:LATIN:3"
        val previousStart = store.getInt(startKey, 0)
        val previousLesson = store.getString(lessonKey, null)
        try {
            ui.onNodeWithText("SECTION 1").performClick()
            ui.onNodeWithText("Jump to section 2").performClick()
            ui.onNodeWithContentDescription("Lesson 4, Up next").assertIsDisplayed().performClick()
            ui.onNodeWithText("Start lesson").performClick()
            ui.waitUntil(5_000) { ui.onNodeWithText("1/6").isDisplayed() }
            ui.onNodeWithText("Check").assertDoesNotExist()
            ui.onNode(hasText("A") and hasClickAction()).performClick()
            ui.onNodeWithText("Continue").assertIsDisplayed()
            ui.onNodeWithContentDescription("Close lesson").performClick()
            scenario?.close()
            scenario = ActivityScenario.launch(MainActivity::class.java)
            ui.waitUntil(5_000) { ui.onNodeWithContentDescription("Lesson 4, In progress").isDisplayed() }
            ui.onNodeWithContentDescription("Lesson 4, In progress").performClick()
            ui.onNodeWithText("Resume lesson").performClick()
            ui.waitUntil(5_000) { ui.onNodeWithText("Continue").isDisplayed() }
            ui.onNodeWithText("Continue").assertIsEnabled().performClick()
            ui.onNodeWithText("2/6").assertIsDisplayed()
            ui.onNodeWithContentDescription("Close lesson").performClick()
            ui.onNodeWithText("SECTION 2").performClick()
            ui.onNodeWithText("Section 1 · 3 × 3 grids").performClick()
            ui.onNodeWithContentDescription("Lesson 1, Available").assertIsDisplayed().assertIsEnabled()
        } finally {
            scenario?.close()
            scenario = null
            store.edit().putInt(startKey, previousStart).putString(lessonKey, previousLesson).commit()
        }
    }

    @Test fun numericAnswerAndFocusSurviveKeyboardRoundTrip() {
        launch(course = Course.MATH)
        ui.onNode(hasContentDescription("Up next", substring = true)).performClick()
        ui.onNodeWithText("Start lesson").performClick()
        ui.waitUntil(5_000) { ui.onNodeWithContentDescription("Use keyboard").isDisplayed() }
        ui.onNodeWithText("Check").assertIsNotEnabled()
        ui.onNodeWithText("1").clickIntoView()
        ui.onNodeWithText("2").clickIntoView()
        ui.onNodeWithContentDescription("Next answer").clickIntoView()
        ui.onNodeWithContentDescription("Use keyboard").performClick()

        ui.onNodeWithText("12").assertExists()
        ui.onNode(hasText("B") and isFocused()).performTextInput("4")
        ui.onNodeWithText("Check").assertIsDisplayed()
        ui.onNodeWithContentDescription("Use number pad").performClick()
        ui.onNodeWithContentDescription("A, 12").assertExists()
        ui.onNodeWithContentDescription("B, 4").assertIsSelected()
        ui.onNodeWithText("Check").assertIsEnabled().performClick()
        ui.onNodeWithText("Continue").assertIsDisplayed()
    }

    @Test fun draftNavigatorKeepsActiveQuestionInViewAndSubmits() {
        launch(reducedMotion = true)
        ui.onNodeWithText("Draft").performClick()
        ui.onNodeWithText("Latin Squares").performScrollTo().performClick()
        val replace = ui.onNodeWithText("Start new Draft")
        if (replace.isDisplayed()) replace.performClick()
        ui.waitUntil(5_000) { ui.onNodeWithText("Task 1 / 20").isDisplayed() }
        val initialWidth = ui.onNodeWithContentDescription("Question 1, unanswered").fetchSemanticsNode().boundsInRoot.width
        repeat(7) { ui.onNodeWithText("Save and forward").performClick() }
        ui.onNodeWithText("Task 8 / 20").assertIsDisplayed()
        val activeWidth = ui.onNodeWithContentDescription("Question 8, unanswered").fetchSemanticsNode().boundsInRoot.width
        assertEquals(initialWidth, activeWidth, 1f)

        ui.onNodeWithText("End subtest").performClick()
        ui.onNodeWithText("Submit").performClick()
        ui.waitUntil(5_000) { ui.onNodeWithText("Draft review").isDisplayed() }
        ui.onNodeWithText("Draft review").assertIsDisplayed()
        ui.onNodeWithText("Correct").assertIsDisplayed()
    }

    @Test fun expiredSavedDraftSubmitsAndRestoresItsReview() {
        val exams = ExamStore(context)
        val previous = exams.read()
        val item = QuestionRef("generated", seed = 17)
        val correct = Generators.question(Course.MATH, item.difficulty, item.seed).correct
        val expired = Exam(
            sections = listOf(ExamSection(Course.MATH, listOf(item), 25 * 60_000L)),
            deadline = 1L, responses = mapOf("0:0" to Response(correct, 4_000L))
        )
        try {
            exams.save(expired)
            launch(reducedMotion = true)
            ui.waitUntil(5_000) { exams.read()?.finished == true }
            ui.onNodeWithText("Draft").performClick()
            ui.onNodeWithText("Last Draft review").performClick()
            ui.waitUntil(5_000) { ui.onNodeWithText("Draft review").isDisplayed() }
            ui.onNodeWithText("1/1").assertIsDisplayed()
            assertEquals(expired.responses, exams.read()?.responses)
        } finally {
            scenario?.close()
            scenario = null
            exams.save(previous)
        }
    }

    private fun launch(onboarded: Boolean = true, course: Course = Course.FIGURES, reducedMotion: Boolean = false) {
        preferences.save(Settings(
            name = if (onboarded) "Test Learner" else "", onboarded = onboarded, course = course,
            reducedMotion = reducedMotion, sound = false, haptics = false
        ))
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun SemanticsNodeInteraction.clickIntoView() {
        if (!isDisplayed()) performScrollTo()
        performClick()
    }
}
