package org.dmatprep.practice.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyPlanTest {
    @Test fun pathsStartWithEightDistinctSectionsAndContinueIndefinitely() {
        val initial = JourneyPlan.visibleSections(0)
        assertEquals(8, initial)
        Course.entries.forEach { course ->
            assertEquals(initial, (0 until initial).map { JourneyPlan.sectionTitle(course, it) }.distinct().size)
        }
        assertEquals(103, JourneyPlan.visibleSections(300))
        assertFalse(JourneyPlan.isCheckpoint(-1))
        assertFalse(JourneyPlan.isCheckpoint(3))
        assertTrue(JourneyPlan.isCheckpoint(2))
        assertTrue(JourneyPlan.isCheckpoint(23))
    }

    @Test fun latinRevisionRevisitsSmallerBoards() {
        val normal = JourneyPlan.coreQuestions(Course.LATIN, 6, 7)
        assertEquals(setOf(5), normal.map { Course.latinSize(it.lessonIndex) }.toSet())
        val checkpoint = JourneyPlan.coreQuestions(Course.LATIN, 8, 7)
        assertEquals(6, checkpoint.size)
        assertEquals(setOf(3, 4, 5), checkpoint.map { Course.latinSize(it.lessonIndex) }.toSet())
    }

    @Test fun mathRevisionIncludesEarlierMethodsEvenAtHigherDifficulty() {
        val checkpoint = JourneyPlan.coreQuestions(Course.MATH, 14, 9)
        assertTrue(checkpoint.any { it.difficulty <= 1 })
        assertTrue(checkpoint.any { it.difficulty >= 7 })
        assertTrue(JourneyPlan.coreQuestions(Course.MATH, 22, 9).map { it.difficulty }.distinct().size >= 3)
    }

    @Test fun generalCheckpointAlternatesBetweenCurrentAndEarlierBookletTopics() {
        val bank = listOf("Vectors", "Fluid mechanics", "Inventory planning", "Social science research")
            .flatMap { topic -> List(6) { index ->
                Question("$topic-$index", Course.GENERAL, topic, Body.Text("", "", emptyList()), emptyList(), "")
            } }
        val practice = JourneyPlan.generalBookletQuestions(3, bank, 4)
        assertEquals(setOf("Fluid mechanics"), practice.map(Question::topic).toSet())
        val revision = JourneyPlan.generalBookletQuestions(5, bank, 6)
        assertEquals(6, revision.map(Question::id).distinct().size)
        assertEquals(List(3) { listOf("Fluid mechanics", "Vectors") }.flatten(), revision.map(Question::topic))
        assertEquals(4, JourneyPlan.generalBookletQuestions(23, bank, 6).map(Question::topic).distinct().size)
    }
}
