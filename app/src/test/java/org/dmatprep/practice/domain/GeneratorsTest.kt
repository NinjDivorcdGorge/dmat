package org.dmatprep.practice.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorsTest {
    @Test fun mathAnswersSatisfyEveryEquation() {
        for (difficulty in 0..9) repeat(100) { seed ->
            val question = Generators.question(Course.MATH, difficulty, seed.toLong())
            val equations = question.body as Body.Equations
            val solutions = equations.variables.zip(question.correct.map(String::toInt)).toMap()
            assertTrue(solutions.values.all { it in 1..20 })
            assertTrue(question.accepts(question.correct))
            equations.lines.forEach { line ->
                val (left, right) = line.split(" = ")
                val terms = left.replace(" − ", " + -").split(" + ")
                val value = terms.sumOf { term ->
                    val variable = term.last()
                    if (variable.isDigit()) term.toInt() else {
                        val factor = when (val prefix = term.dropLast(1)) {
                            "" -> 1
                            "-" -> -1
                            else -> prefix.toInt()
                        }
                        factor * solutions.getValue(variable.toString())
                    }
                }
                assertEquals(right.toInt(), value)
            }
        }
    }

    @Test fun latinTargetsHaveOneValidAnswer() {
        for (difficulty in 0..9) repeat(45) { seed ->
            val question = Generators.question(Course.LATIN, difficulty, seed.toLong())
            val grid = question.body as Body.Grid
            val board = grid.cells.map { it.toMutableList() }
            val letters = ('A' until 'A' + board.size).toList()
            assertEquals(null, board[grid.row][grid.column])
            val possible = letters.filter { letter ->
                if (letter in board[grid.row] || board.any { it[grid.column] == letter }) return@filter false
                board[grid.row][grid.column] = letter
                val solved = completes(board, letters)
                board[grid.row][grid.column] = null
                solved
            }
            assertEquals(question.correct.single(), possible.single().toString())
            assertTrue(question.explanation.contains("marked cell"))
        }
    }

    @Test fun latinCourseSectionsControlGridSize() {
        listOf(0 to 3, 2 to 3, 3 to 4, 5 to 4, 6 to 5, 12 to 5).forEach { (lesson, size) ->
            for (difficulty in 0..9) repeat(25) { seed ->
                val question = Generators.question(Course.LATIN, difficulty, seed.toLong(), lesson)
                val grid = question.body as Body.Grid
                assertEquals(size, grid.cells.size)
                assertTrue(grid.cells.all { it.size == size })
                assertEquals(null, grid.cells[grid.row][grid.column])
                assertTrue(question.explanation.contains("marked cell"))
            }
        }
    }

    @Test fun figureOptionsAreDistinctAndFiguresDoNotOverlap() {
        for (difficulty in 0..9) repeat(100) { seed ->
            val question = Generators.question(Course.FIGURES, difficulty, seed.toLong())
            val sequence = question.body as Body.Sequence
            assertEquals(4, sequence.frames.size)
            assertEquals(2, sequence.options.size)
            sequence.options.forEach { options -> assertEquals(3, options.distinct().size) }
            (sequence.frames + sequence.options.flatten()).forEach { frame ->
                assertEquals(frame.figures.size, frame.figures.map { it.row to it.column }.distinct().size)
                assertTrue(frame.figures.all { it.row in 0 until frame.size && it.column in 0 until frame.size })
            }
        }
    }

    private fun completes(board: List<MutableList<Char?>>, letters: List<Char>): Boolean {
        val row = board.indexOfFirst { null in it }
        if (row < 0) return true
        val column = board[row].indexOf(null)
        for (letter in letters) {
            if (letter in board[row] || board.any { it[column] == letter }) continue
            board[row][column] = letter
            val solved = completes(board, letters)
            board[row][column] = null
            if (solved) return true
        }
        return false
    }
}
