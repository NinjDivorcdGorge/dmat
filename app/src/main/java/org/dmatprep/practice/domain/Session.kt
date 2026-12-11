package org.dmatprep.practice.domain

import java.util.UUID

data class Response(val values: List<String>, val time: Long)

data class PracticeSession(
    val course: Course,
    val questions: List<Question>,
    val pathIndex: Int,
    val fromBank: Boolean,
    val previousLevel: Int,
    val previousStreak: Int,
    val id: String = UUID.randomUUID().toString(),
    val index: Int = 0,
    val current: List<String> = emptyList(),
    val answers: List<Response> = emptyList(),
    val combo: Int = 0,
    val bestCombo: Int = 0,
    val comboBonus: Int = 0,
    val lostCombo: Boolean = false,
    val warning: String? = null,
    val sourceMessage: String? = null,
    val finished: Boolean = false,
    val firstCompletion: Boolean = false,
    val questionRefs: List<QuestionRef> = emptyList()
) {
    val question get() = questions[index]
    val checked get() = answers.size > index
    val hasCompleteAnswer get() = current.size == question.correct.size && current.all { it.isNotBlank() }
    val correct get() = answers.withIndex().count { (index, answer) -> questions[index].accepts(answer.values) }
    val multiplier get() = (1 + combo / 2).coerceAtMost(4)
    val xp get() = correct * 5 + answers.size * 2 + comboBonus
}

data class QuestionRef(val source: String, val difficulty: Int = 0, val seed: Long = 0, val lesson: Int = 0)
data class ExamSection(val course: Course, val items: List<QuestionRef>, val duration: Long)

data class Exam(
    val sections: List<ExamSection>,
    val id: String = UUID.randomUUID().toString(),
    val section: Int = 0,
    val index: Int = 0,
    val deadline: Long = 0,
    val monotonicDeadline: Long = 0,
    val bootCount: Int = -1,
    val responses: Map<String, Response> = emptyMap(),
    val finished: Boolean = false,
    val breakStart: Long = 0,
    val breakEnd: Long = 0
) {
    val current get() = sections[section]
    val onBreak get() = breakEnd > 0
    val awaitingSection get() = !finished && !onBreak && deadline == 0L
    fun key(section: Int = this.section, index: Int = this.index) = "$section:$index"

    fun remaining(wallTime: Long, elapsedTime: Long, currentBoot: Int): Long = when {
        finished || awaitingSection -> 0L
        onBreak -> breakEnd - wallTime
        bootCount != -1 && bootCount == currentBoot -> monotonicDeadline - elapsedTime
        else -> deadline - wallTime
    }.coerceAtLeast(0)

    fun shouldAutoSubmit(remaining: Long): Boolean =
        remaining == 0L && !finished && !onBreak && !awaitingSection
}
