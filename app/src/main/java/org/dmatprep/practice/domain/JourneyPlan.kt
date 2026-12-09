package org.dmatprep.practice.domain

internal data class JourneyQuestion(val difficulty: Int, val lessonIndex: Int)

internal object JourneyPlan {
    const val LESSONS_PER_SECTION = 3
    const val QUESTIONS_PER_LESSON = 6
    private const val STARTING_SECTIONS = 8

    private val bookletTopics = listOf("Vectors", "Fluid mechanics", "Inventory planning", "Social science research")
    private val titles = mapOf(
        Course.FIGURES to listOf(
            "Position", "Orientation", "Combined rules", "Mixed patterns",
            "Changing pace", "Earlier patterns", "Moving pairs", "Mixed revision"
        ),
        Course.LATIN to listOf(
            "3 × 3 grids", "4 × 4 grids", "5 × 5 grids", "Linked deductions",
            "Longer deductions", "Mixed grid sizes", "Sparse grids", "Mixed revision"
        ),
        Course.MATH to listOf(
            "Substitution", "Elimination", "Multiple variables", "Mixed systems",
            "Four variables", "Earlier methods", "Longer systems", "Mixed revision"
        ),
        Course.GENERAL to bookletTopics + listOf("Math and mechanics", "Planning and research", "Mixed topics", "Mixed revision")
    )
    private val figureRanks = listOf(0..1, 2..3, 4..5, 0..5, 6..9, 0..3, 4..9, 0..9)
    private val latinRanks = listOf(0..2, 1..4, 2..5, 2..5, 4..7, 1..6, 6..9, 0..9)
    private val mathRanks = listOf(0..1, 2..3, 4..6, 0..6, 7..9, 0..3, 4..9, 0..9)

    fun sectionIndex(lesson: Int) = lesson / LESSONS_PER_SECTION

    fun sectionTitle(course: Course, section: Int) = titles.getValue(course)[curriculumIndex(section)]

    fun visibleSections(completed: Int) = maxOf(STARTING_SECTIONS, sectionIndex(completed) + 3)

    fun isCheckpoint(lesson: Int) = lesson >= 0 && lesson % LESSONS_PER_SECTION == LESSONS_PER_SECTION - 1

    private fun curriculumIndex(section: Int) = if (section < STARTING_SECTIONS) section else 4 + section % 4

    fun coreQuestions(course: Course, lesson: Int, adaptiveRank: Int): List<JourneyQuestion> =
        List(QUESTIONS_PER_LESSON) { position ->
            val section = sectionIndex(lesson)
            val checkpoint = isCheckpoint(lesson)
            val practiceSection = when {
                checkpoint && position == 5 && section > 1 -> 0
                checkpoint && position >= 3 -> (section - 1).coerceAtLeast(0)
                else -> section
            }
            val stage = curriculumIndex(practiceSection)
            val ranks = when (course) {
                Course.FIGURES -> figureRanks
                Course.LATIN -> latinRanks
                Course.MATH -> mathRanks
                Course.GENERAL -> error("General questions come from the question bank.")
            }
            val rankStage = when {
                course == Course.LATIN -> stage
                stage == 3 -> position % 3
                stage == 7 -> when (position % 3) {
                    0 -> 0
                    1 -> 2
                    else -> 4
                }
                else -> stage
            }
            val rankRange = ranks[rankStage]
            val variation = position % 3 - 1
            val rank = (adaptiveRank + variation).coerceIn(rankRange)
            val sizeSection = if (course == Course.LATIN && (stage == 5 || stage == 7)) {
                position % 3
            } else practiceSection
            JourneyQuestion(rank, sizeSection * LESSONS_PER_SECTION)
        }

    fun generalBookletQuestions(lesson: Int, bank: List<Question>, count: Int): List<Question> {
        val section = curriculumIndex(sectionIndex(lesson))
        val topics = when (section) {
            in bookletTopics.indices -> if (isCheckpoint(lesson) && section > 0) {
                bookletTopics.subList(section - 1, section + 1).reversed()
            } else listOf(bookletTopics[section])
            4 -> bookletTopics.take(2)
            5 -> bookletTopics.takeLast(2)
            else -> bookletTopics
        }
        val topicsInBank = bank.groupBy(Question::topic)
        val queues = topics.mapNotNull(topicsInBank::get).map { questions ->
            val pivot = (lesson.toLong() * 4 % questions.size).toInt()
            questions.drop(pivot) + questions.take(pivot)
        }
        val mixed = (0 until (queues.maxOfOrNull { it.size } ?: 0)).flatMap { row ->
            queues.mapNotNull { it.getOrNull(row) }
        }
        return (mixed + bank).distinctBy(Question::id).take(count)
    }
}
