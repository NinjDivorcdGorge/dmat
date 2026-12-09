package org.dmatprep.practice.ai

import kotlin.random.Random

internal enum class GeneralTopic(val title: String, val searchTerms: String) {
    MATHEMATICS("Mathematics", "open textbook probability linear algebra discrete mathematics"),
    COMPUTER_SCIENCE("Computer Science", "open textbook data structures algorithms databases"),
    NATURAL_SCIENCES("Natural Sciences", "open textbook introductory physics ecology scientific measurement"),
    CHEMISTRY("Chemistry", "open textbook chemical equilibrium periodic trends stoichiometry"),
    BUSINESS("Business", "open textbook introductory business operations management accounting"),
    ECONOMICS("Economics", "open textbook supply demand opportunity cost microeconomics"),
    SOCIAL_SCIENCES("Social Sciences", "open textbook social science research methods sampling surveys"),
    HUMANITIES("Humanities", "open textbook humanities primary sources art history interpretation"),
    OTHER("Other fields", "");

    companion object {
        val namedSubjects = entries.filterNot { it == OTHER }.map { it.title }

        fun fromTitle(title: String): GeneralTopic? = when (title.trim().lowercase()) {
            "computational science" -> COMPUTER_SCIENCE
            "natural science" -> NATURAL_SCIENCES
            "business administration" -> BUSINESS
            "social science" -> SOCIAL_SCIENCES
            else -> entries.firstOrNull { it.title.equals(title.trim(), ignoreCase = true) }
        }

        fun plan(counts: Map<String, Int>, count: Int, random: Random = Random.Default): List<GeneralTopic> =
            entries.shuffled(random).sortedBy { counts[it.title] ?: 0 }.take(count)
    }
}
