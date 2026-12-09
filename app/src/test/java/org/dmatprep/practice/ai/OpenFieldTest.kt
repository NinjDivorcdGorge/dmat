package org.dmatprep.practice.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenFieldTest {
    @Test fun acceptsASpecificNewFieldAndPlainSearchTerms() {
        val field = OpenField.fromPlan("Bookbinding", "signature folding handbook", listOf("Sports Officiating"))
        assertEquals("Bookbinding signature folding handbook", field.searchTerms)
    }

    @Test fun rejectsNamedSubjectsAndRecentlyUsedFields() {
        (GeneralTopic.namedSubjects + listOf("Marine Biology", "bookbinding")).forEach { name ->
            assertThrows(IllegalArgumentException::class.java) {
                OpenField.fromPlan(name, "introductory handbook", listOf("Bookbinding"))
            }
        }
    }

    @Test fun rejectsUrlsAndSearchOperators() {
        listOf("https://example.org", "site:example.org manual").forEach { query ->
            assertThrows(IllegalArgumentException::class.java) {
                OpenField.fromPlan("Bookbinding", query, emptyList())
            }
        }
    }
}
