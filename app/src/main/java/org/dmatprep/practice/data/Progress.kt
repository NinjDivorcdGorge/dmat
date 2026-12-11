package org.dmatprep.practice.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.JourneyPlan
import org.dmatprep.practice.domain.Question
import java.time.LocalDate
import kotlin.math.roundToInt

data class TopicStats(val title: String, val answered: Int, val correct: Int) {
    val accuracy get() = if (answered == 0) null else (correct * 100.0 / answered).roundToInt()
}

data class CourseProgress(
    val completed: Set<Int> = emptySet(),
    val xp: Int = 0,
    val sectionStart: Int = 0
) {
    val nextLesson = maxOf(sectionStart, (completed.maxOrNull() ?: -1) + 1)
    fun completedIn(section: Int) = (0 until JourneyPlan.LESSONS_PER_SECTION).count {
        section * JourneyPlan.LESSONS_PER_SECTION + it in completed
    }
    val level get() = xp / 100 + 1
    val section get() = JourneyPlan.sectionIndex(nextLesson) + 1
}

enum class StreakDayStatus { MISSED, PRACTICED, FROZEN }

data class StreakDay(val date: LocalDate, val status: StreakDayStatus)

data class Snapshot(
    val today: Int = 0,
    val answered: Int = 0,
    val correct: Int = 0,
    val milliseconds: Long = 0,
    val streak: Int = 0,
    val best: Int = 0,
    val freezes: Int = 0,
    val practicedToday: Boolean = false,
    val topics: List<TopicStats> = emptyList(),
    val courses: Map<Course, CourseProgress> = emptyMap(),
    val weekAnswers: Int = 0,
    val weekCorrect: Int = 0,
    val recentStreak: List<StreakDay> = emptyList()
) {
    fun progress(course: Course) = courses[course] ?: CourseProgress()
    val accuracy get() = TopicStats("", answered, correct).accuracy
}

class Progress(private val db: PrepDatabase) {
    private val store get() = db.store()

    suspend fun record(
        attemptId: String, question: Question, mode: String, duration: Long, correct: Boolean
    ) = withContext(Dispatchers.IO) {
        db.runInTransaction {
            store.addAttempt(PrepDatabase.Attempt().apply {
                id = attemptId
                course = question.course.name
                topic = question.topic
                this.mode = mode
                day = LocalDate.now().toEpochDay()
                time = System.currentTimeMillis()
                this.duration = duration
                this.correct = correct
            })
            settleFreeze(LocalDate.now().toEpochDay())
        }
    }

    suspend fun finishLesson(id: String, course: Course, points: Int, pathIndex: Int) = withContext(Dispatchers.IO) {
        store.addLesson(PrepDatabase.Lesson().apply {
            this.id = id
            this.course = course.name
            this.points = points
            this.pathIndex = pathIndex
            day = LocalDate.now().toEpochDay()
        })
    }

    suspend fun difficulty(course: Course): Int = withContext(Dispatchers.IO) {
        val attempts = store.adaptation(course.name)
        if (attempts.size < 4) return@withContext 0
        val correct = attempts.filter { it.correct }
        val accuracy = correct.size.toDouble() / attempts.size
        val successfulTimes = correct.map { it.duration }.filter { it > 0 }.sorted()
        val median = successfulTimes.getOrNull(successfulTimes.size / 2) ?: Long.MAX_VALUE
        val fastThreshold = when (course) {
            Course.FIGURES -> 23_000
            Course.LATIN -> 18_000
            Course.MATH -> 25_000
            Course.GENERAL -> 40_000
        }
        val mastered = (store.lessons().filter { it.course == course.name && it.pathIndex >= 0 }
            .distinctBy { it.pathIndex }.size)
        val base = (mastered / 2).coerceAtMost(7)
        (base + when {
            accuracy >= 0.85 && median <= fastThreshold -> 2
            accuracy >= 0.72 -> 1
            accuracy < 0.50 -> -2
            accuracy < 0.65 -> -1
            else -> 0
        }).coerceIn(0, 9)
    }

    suspend fun snapshot(course: Course? = null): Snapshot = withContext(Dispatchers.IO) {
        val today = LocalDate.now().toEpochDay()
        val attempts = store.attempts()
        val lessons = store.lessons()
        val days = attempts.filter { it.correct }.map { it.day }.distinct().sorted()
        db.runInTransaction { settleFreeze(today, days) }
        val frozen = store.frozenDays()
        val extendedDays = days.toSet() + frozen
        val streak = if (today in extendedDays) consecutive(today, extendedDays) else consecutive(today - 1, extendedDays)
        val best = longest(days, frozen)
        val selected = if (course == null) attempts else attempts.filter { it.course == course.name }
        val lastWeek = selected.filter { it.day >= today - 6 }
        Snapshot(
            today = selected.count { it.day == today && it.correct },
            answered = selected.size,
            correct = selected.count { it.correct },
            milliseconds = selected.sumOf { it.duration },
            streak = streak,
            best = best,
            freezes = (earned(best) - frozen.size).coerceIn(0, 2),
            practicedToday = today in days,
            topics = selected.groupBy { it.topic }.map { (topic, results) ->
                TopicStats(topic, results.size, results.count { it.correct })
            }.sortedBy { it.title },
            courses = Course.entries.associateWith { key ->
                val completed = lessons.filter { it.course == key.name }
                CourseProgress(completed.mapNotNull { it.pathIndex.takeIf { value -> value >= 0 } }.toSet(),
                    completed.sumOf { it.points })
            },
            weekAnswers = lastWeek.size,
            weekCorrect = lastWeek.count { it.correct },
            recentStreak = (today - 6..today).map { day ->
                StreakDay(LocalDate.ofEpochDay(day), when (day) {
                    in days -> StreakDayStatus.PRACTICED
                    in frozen -> StreakDayStatus.FROZEN
                    else -> StreakDayStatus.MISSED
                })
            }
        )
    }

    private fun settleFreeze(today: Long, recordedDays: List<Long>? = null) {
        val days = recordedDays ?: store.attempts().filter { it.correct }.map { it.day }.distinct().sorted()
        val frozen = store.frozenDays()
        if (today - 2 !in days || today - 1 in days || today - 1 in frozen) return
        if (earned(longest(days, frozen)) <= frozen.size) return
        store.addFrozenDay(PrepDatabase.FrozenDay().apply { day = today - 1 })
    }

    private fun earned(best: Int): Int = (if (best >= 3) 1 else 0) + best / 7

    private fun consecutive(day: Long, dates: Set<Long>): Int {
        var cursor = day
        while (cursor in dates) cursor--
        return (day - cursor).toInt()
    }

    private fun longest(days: List<Long>, frozen: List<Long>): Int {
        val dates = (days + frozen).distinct().sorted()
        var previous = Long.MIN_VALUE
        var chain = 0
        var best = 0
        for (day in dates) {
            chain = if (day == previous + 1) chain + 1 else 1
            best = maxOf(chain, best)
            previous = day
        }
        return best
    }
}
