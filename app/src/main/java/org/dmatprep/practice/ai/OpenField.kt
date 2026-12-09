package org.dmatprep.practice.ai

internal data class OpenField(val name: String, val searchTerms: String) {
    companion object {
        private val fieldName = Regex("[\\p{L}][\\p{L} &’'/()-]{2,63}")
        private val subjectNames = GeneralTopic.namedSubjects + listOf(
            "mathematical", "math", "maths", "statistics", "computing", "computer programming", "computational science",
            "natural science", "social science", "biology", "physics", "economic", "sociology", "anthropology",
            "psychology", "philosophy", "history", "literature", "accounting", "linguistics", "other"
        )
        private val excluded = subjectNames.map { Regex("\\b" + Regex.escape(it) + "\\b", RegexOption.IGNORE_CASE) }

        fun fromPlan(name: String, keywords: String, recent: List<String>): OpenField {
            val field = name.trim()
            require(fieldName.matches(field) && excluded.none { it.containsMatchIn(field) })
            require(recent.none { it.equals(field, ignoreCase = true) })
            val focus = keywords.trim()
            require(focus.length in 3..100 && focus.any(Char::isLetter) && focus.all { it.isLetter() || it in " -’'" })
            return OpenField(field, "$field $focus")
        }
    }
}
