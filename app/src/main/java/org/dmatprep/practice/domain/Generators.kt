package org.dmatprep.practice.domain

import kotlin.math.abs
import kotlin.random.Random

object Generators {
    fun question(course: Course, difficulty: Int, seed: Long, lessonIndex: Int? = null): Question {
        val rank = difficulty.coerceIn(0, 9)
        val random = Random(seed)
        val id = "${course.name.lowercase()}-$seed"
        return when (course) {
            Course.FIGURES -> figures(id, rank, random)
            Course.LATIN -> latin(id, rank, random, lessonIndex?.let(Course::latinSize) ?: if (rank == 0) 4 else 5)
            Course.MATH -> equations(id, rank, random)
            Course.GENERAL -> error("General questions come from the question bank.")
        }
    }

    private data class Deduction(val row: Int, val column: Int, val symbol: Int, val excluded: List<Int>)

    private fun latin(id: String, difficulty: Int, random: Random, size: Int): Question {
        val order = (0 until size).toList()
        val rows = order.shuffled(random)
        val columns = order.shuffled(random)
        val symbols = order.shuffled(random)
        val full = Array(size) { r ->
            IntArray(size) { c -> symbols[(rows[r] + columns[c]) % size] }
        }
        val puzzle = Array(size) { full[it].copyOf() }
        var steps = emptyList<Deduction>()
        val maximumBlanks = minOf(size * size, 4 + difficulty * 2)
        val positions = (0 until size * size).shuffled(random)
        for (position in positions) {
            val r = position / size
            val c = position % size
            puzzle[r][c] = -1
            val solved = solveLatin(puzzle, order)
            if (solved == null) puzzle[r][c] = full[r][c] else steps = solved
            if (steps.size >= maximumBlanks) break
        }
        val targetIndex = if (difficulty < 2) random.nextInt(steps.size) else steps.lastIndex
        val target = steps[targetIndex]
        val marked = target.row to target.column
        val explanation = steps.take(targetIndex + 1).joinToString("\n\n") { step ->
            val label = if (step.row to step.column == marked) "The marked cell" else
                "Row ${step.row + 1}, column ${step.column + 1}"
            "$label can only be ${'A' + step.symbol}. Its row and column already contain " +
                step.excluded.joinToString(", ") { ('A' + it).toString() } + "."
        }
        return Question(
            id, Course.LATIN, if (difficulty < 2) "Rows and columns" else "Linked deductions",
            Body.Grid(puzzle.map { row -> row.map { if (it < 0) null else 'A' + it } }, target.row, target.column),
            listOf(('A' + target.symbol).toString()), explanation
        )
    }

    private fun solveLatin(puzzle: Array<IntArray>, symbols: List<Int>): List<Deduction>? {
        val board = Array(puzzle.size) { puzzle[it].copyOf() }
        val steps = mutableListOf<Deduction>()
        while (board.any { row -> row.any { it == -1 } }) {
            val step = board.indices.firstNotNullOfOrNull { r ->
                board.indices.firstNotNullOfOrNull { c ->
                    if (board[r][c] != -1) return@firstNotNullOfOrNull null
                    val present = (board[r].asList() + board.map { it[c] }).filter { it >= 0 }.toSet()
                    val remaining = symbols.filterNot(present::contains)
                    remaining.singleOrNull()?.let { Deduction(r, c, it, present.sorted()) }
                }
            } ?: return null
            board[step.row][step.column] = step.symbol
            steps += step
        }
        return steps
    }

    private fun equations(id: String, difficulty: Int, random: Random): Question {
        val solutions = List(4) { random.nextInt(1, 21) }
        val (a, b, c, d) = solutions
        val vars = listOf("A", "B", "C", "D").take(when (difficulty) {
            in 0..3 -> 2
            in 4..6 -> 3
            else -> 4
        })
        val factor = if (difficulty < 2) 1 else random.nextInt(2, 5)
        val sum = factor * a + b
        val diff = a - b
        val offset = random.nextInt(1, 9)
        val lines = mutableListOf("${multiple(factor, 'A')} + B = $sum")
        val explanation = mutableListOf<String>()
        if (difficulty < 2) {
            lines += "B + $offset = ${b + offset}"
            explanation += "Subtract $offset from ${b + offset} to get B = $b. " +
                "Substitute B into A + B = $sum to get A = $a."
        } else {
            lines += "A − B = $diff"
            explanation += "Add the first two equations to remove B. " +
                "${factor + 1}A = ${sum + diff}, so A = $a. Then B = A − ($diff) = $b."
        }
        if (vars.size >= 3) {
            val value = 2 * c + a - b
            lines += "2C + A − B = $value"
            explanation += "Substitute A and B to get 2C = ${value - a + b}, so C = $c."
        }
        if (vars.size == 4) {
            val value = 3 * d - b + c
            lines += "3D − B + C = $value"
            explanation += "Substitute B and C to get 3D = ${value + b - c}, so D = $d."
        }
        return Question(
            id, Course.MATH, when {
                vars.size > 2 -> "Multiple variables"
                difficulty >= 2 -> "Elimination"
                else -> "Substitution"
            }, Body.Equations(lines, vars),
            solutions.take(vars.size).map(Int::toString), explanation.joinToString("\n\n")
        )
    }

    private fun multiple(factor: Int, letter: Char): String = if (factor == 1) "$letter" else "$factor$letter"

    private fun figures(id: String, difficulty: Int, random: Random): Question {
        val size = 4
        val useBounce = difficulty >= 2 && random.nextBoolean()
        val useTurn = difficulty >= 2
        val useColor = difficulty >= 4
        val twoShapes = difficulty >= 4
        val accelerating = difficulty >= 6
        val start = random.nextInt(4)
        val lowerStart = random.nextInt(4)
        val direction = if (random.nextBoolean()) 1 else -1
        val turnStart = random.nextInt(4)
        val colorStart = random.nextInt(3)
        val shape = Shape.entries.random(random)
        val triangle = Shape.TRIANGLE
        val secondaryShape = if (shape == Shape.ARROW) Shape.DIAMOND else Shape.ARROW
        val ring = listOf(0 to 0, 0 to 1, 1 to 1, 1 to 0)
        val offset = random.nextInt(3)
        fun frame(index: Int): Matrix {
            val step = if (accelerating) index * (index + 1) / 2 else index
            val progress = start + direction * step
            val (row, column) = if (useBounce) {
                val bounce = Math.floorMod(progress, 6)
                offset to (3 - abs(3 - bounce))
            } else ring[Math.floorMod(progress, 4)].let { (r, c) -> r to (c + offset) }
            val main = Figure(
                if (useTurn) triangle else shape, row, column,
                if (useTurn) (turnStart + index) % 4 else turnStart,
                if (useColor) (colorStart + index) % 3 else colorStart
            )
            val figures = if (twoShapes) listOf(
                main, Figure(secondaryShape, 3, Math.floorMod(lowerStart - direction * index, 4), 0, 3)
            ) else listOf(main)
            return Matrix(size, figures)
        }
        val options = (4..5).map { index ->
            val correct = frame(index)
            val main = correct.figures.first()
            val distractors = buildList {
                for (column in 0 until size) if (column != main.column)
                    add(correct.copy(figures = listOf(main.copy(column = column)) + correct.figures.drop(1)))
                if (!useBounce) add(correct.copy(figures = listOf(main.copy(row = 1 - main.row)) + correct.figures.drop(1)))
                if (useTurn) add(correct.copy(figures = listOf(main.copy(turn = (main.turn + 1) % 4)) + correct.figures.drop(1)))
                if (useColor) add(correct.copy(figures = listOf(main.copy(color = (main.color + 1) % 3)) + correct.figures.drop(1)))
            }
            (distractors.shuffled(random).take(2) + correct).shuffled(random)
        }
        val explanation = buildList {
            val movement = when {
                useBounce -> "moves along its row and bounces at each edge"
                direction == 1 -> "moves clockwise around a 2 × 2 block"
                else -> "moves counterclockwise around a 2 × 2 block"
            }
            add("The first figure $movement. " +
                if (accelerating) "It moves 1, 2, 3, 4, then 5 steps." else "It moves one step at a time.")
            if (useTurn) add("The triangle rotates 90° clockwise in each new matrix.")
            if (useColor) add("The triangle cycles through yellow, orange, and green.")
            val secondaryDirection = if (direction == 1) "left" else "right"
            if (twoShapes) add("The second figure moves one cell $secondaryDirection along the bottom row, wrapping at the edge.")
        }
        return Question(
            id, Course.FIGURES, when {
                useColor -> "Combined rules"
                useTurn -> "Orientation"
                else -> "Position"
            }, Body.Sequence((0..3).map(::frame), options),
            options.mapIndexed { group, choices -> ('A' + choices.indexOf(frame(4 + group))).toString() },
            explanation.joinToString("\n\n")
        )
    }
}
