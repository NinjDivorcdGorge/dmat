package org.dmatprep.practice.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTimingTest {
    private val draft = Exam(
        listOf(ExamSection(Course.FIGURES, emptyList(), 25 * 60_000L)),
        deadline = 2_000_000, monotonicDeadline = 1_600_000, bootCount = 3
    )

    @Test fun currentBootUsesElapsedTimeAndAutoSubmitsAtDeadline() {
        val before = draft.remaining(9_000_000, 1_599_001, currentBoot = 3)
        assertEquals(999L, before)
        assertFalse(draft.shouldAutoSubmit(before))
        assertTrue(draft.shouldAutoSubmit(draft.remaining(9_000_000, 1_600_000, currentBoot = 3)))
    }

    @Test fun rebootFallsBackToSavedWallClockDeadline() {
        assertEquals(1000L, draft.remaining(1_999_000, 100, currentBoot = 4))
        assertTrue(draft.shouldAutoSubmit(draft.remaining(2_000_001, 200, currentBoot = 4)))
    }

    @Test fun finishedSectionsBreaksAndPendingSectionsNeverAutoSubmit() {
        assertFalse(draft.copy(finished = true).shouldAutoSubmit(0))
        assertFalse(draft.copy(breakEnd = 1_000_000).shouldAutoSubmit(0))
        assertFalse(draft.copy(deadline = 0, monotonicDeadline = 0).shouldAutoSubmit(0))
    }
}
