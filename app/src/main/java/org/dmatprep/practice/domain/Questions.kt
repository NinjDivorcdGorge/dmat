package org.dmatprep.practice.domain

enum class Course(val title: String, val shortTitle: String, val mark: String) {
    FIGURES("Figure Sequences", "Figures", "◇"),
    LATIN("Latin Squares", "Latin", "▦"),
    MATH("Math Equations", "Math", "∑"),
    GENERAL("General", "General", "✦");

    companion object {
        fun latinSize(lesson: Int) = 3 + (lesson / 3).coerceIn(0, 2)
    }

    fun section(level: Int): String {
        val index = (level / 3).coerceAtMost(3)
        return when (this) {
            FIGURES -> listOf("Position", "Orientation", "Combined rules", "Mixed patterns")[index]
            LATIN -> latinSize(level).let { "$it × $it grids" }
            MATH -> listOf("Substitution", "Elimination", "Multiple variables", "Mixed systems")[index]
            GENERAL -> listOf("Academic reasoning", "Technical reasoning", "Applied problems", "Mixed topics")[index]
        }
    }
}

enum class Shape { SQUARE, TRIANGLE, DIAMOND, ARROW }

data class Figure(val shape: Shape, val row: Int, val column: Int, val turn: Int, val color: Int)
data class Matrix(val size: Int, val figures: List<Figure>)
data class Clip(val page: Int, val left: Double, val top: Double, val right: Double, val bottom: Double, val text: String)

enum class FigureKind { TABLE, BAR_CHART }
data class FigureRow(val label: String, val value: String)
data class GeneralFigure(
    val kind: FigureKind, val caption: String, val labelHeader: String, val valueHeader: String, val rows: List<FigureRow>
)

sealed interface Body {
    data class Text(
        val passage: String, val prompt: String, val choices: List<String>, val figure: GeneralFigure? = null
    ) : Body
    data class Grid(val cells: List<List<Char?>>, val row: Int, val column: Int) : Body
    data class Sequence(val frames: List<Matrix>, val options: List<List<Matrix>>) : Body
    data class Equations(val lines: List<String>, val variables: List<String>) : Body
    data class Pdf(
        val passage: List<Clip>,
        val prompt: List<Clip>,
        val solution: List<Clip>,
        val input: PdfInput
    ) : Body
}

sealed interface PdfInput {
    data class Choice(val options: Int) : PdfInput
    data class Sequence(val counts: List<Int>) : PdfInput
    data class Numbers(val variables: List<String>) : PdfInput
}

data class QuestionSource(val title: String, val url: String)

data class Question(
    val id: String,
    val course: Course,
    val topic: String,
    val body: Body,
    val correct: List<String>,
    val explanation: String,
    val source: QuestionSource? = null
) {
    fun accepts(answer: List<String>): Boolean = when {
        answer.size != correct.size -> false
        body is Body.Equations || (body is Body.Pdf && body.input is PdfInput.Numbers) ->
            answer.map { it.toIntOrNull() } == correct.map { it.toInt() }
        else -> answer == correct
    }
}
