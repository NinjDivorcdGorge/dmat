package org.dmatprep.practice.ai

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneralTopicTest {
    @Test fun requestedBatchesStayBalancedAcrossNamedSubjectsAndTheOpenField() {
        val archive = mutableMapOf<String, Int>()
        val random = Random(12)
        repeat(12) { batch ->
            val size = if (batch % 2 == 0) 3 else 4
            val assigned = GeneralTopic.plan(archive, size, random)
            assertEquals(size, assigned.distinct().size)
            assigned.forEach { topic -> archive.merge(topic.title, 1, Int::plus) }
        }
        assertEquals(GeneralTopic.entries.map { it.title }.toSet(), archive.keys)
        assertEquals(9, archive.size)
        assertTrue(archive.values.max() - archive.values.min() <= 1)
    }

    @Test fun aLargeExistingTopicIsNotRequestedWhileSmallerTopicsCanFillTheBatch() {
        val archive = GeneralTopic.entries.associate { it.title to 2 } + ("Business" to 15) + ("Chemistry" to 0)
        val assigned = GeneralTopic.plan(archive, 4, Random(42))
        assertEquals(GeneralTopic.CHEMISTRY, assigned.first())
        assertFalse(GeneralTopic.BUSINESS in assigned)
    }

    @Test fun earlierTopicLabelsMapToTheirCanonicalBuckets() {
        assertEquals(GeneralTopic.COMPUTER_SCIENCE, GeneralTopic.fromTitle("Computational science"))
        assertEquals(GeneralTopic.NATURAL_SCIENCES, GeneralTopic.fromTitle("Natural science"))
        assertEquals(GeneralTopic.BUSINESS, GeneralTopic.fromTitle("Business administration"))
        assertEquals(GeneralTopic.SOCIAL_SCIENCES, GeneralTopic.fromTitle("Social science"))
    }
}
