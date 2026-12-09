package org.dmatprep.practice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.Screen
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.Exam
import java.util.Locale

@Composable
internal fun DraftHome(model: PrepViewModel) {
    var start by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Course?>(null) }
    val previous = model.exam
    if (start && previous != null && !previous.finished) AlertDialog(
        onDismissRequest = { start = false },
        title = { Text("Replace current Draft?") },
        text = { Text("Your answers in the unfinished section will be lost.") },
        confirmButton = {
            TextButton(onClick = { start = false; model.startExam(selected) }) { Text("Start new Draft") }
        },
        dismissButton = { TextButton(onClick = { start = false }) { Text("Cancel") } }
    )
    fun begin(course: Course?) {
        selected = course
        if (previous != null && !previous.finished) start = true else model.startExam(course)
    }
    Page {
        PageHeader("Draft", settings = { model.show(Screen.SETTINGS) })
        if (previous != null) Panel {
            ActionRow(if (previous.finished) "Last Draft review" else "Resume Draft") { model.resumeExam() }
        }
        Panel {
            Text("Full exam", style = MaterialTheme.typography.titleLarge)
            Text("Three Core sections · 25 min each", style = MaterialTheme.typography.bodyMedium)
            Text("30 min break · General Academic · 90 min", style = MaterialTheme.typography.bodyMedium)
            Primary("Start full exam", { begin(null) }, Modifier.fillMaxWidth(), !model.busy)
        }
        Panel {
            Text("Timed sections", style = MaterialTheme.typography.titleLarge)
            listOf(Course.FIGURES, Course.MATH, Course.LATIN, Course.GENERAL).forEach { course ->
                ActionRow(course.title, if (course == Course.GENERAL) "90 min" else "25 min") { begin(course) }
            }
        }
    }
}

@Composable
internal fun ExamScreen(model: PrepViewModel) {
    val exam = model.exam ?: return
    if (exam.finished) return
    if (exam.awaitingSection) {
        Page {
            PageHeader(exam.current.course.title) { model.show(Screen.DRAFT) }
            Text("${exam.current.items.size} questions · ${exam.current.duration / 60_000L} min", style = MaterialTheme.typography.titleMedium)
            Primary("Start section", model::startNextSection, Modifier.fillMaxWidth())
        }
        return
    }
    if (exam.onBreak) {
        Page {
            PageHeader("Break") { model.show(Screen.DRAFT) }
            Text(clock(model.seconds), style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Monospace))
            Text("Next section  ${exam.current.course.title}", style = MaterialTheme.typography.titleMedium)
            Primary("Start section", model::finishBreak, Modifier.fillMaxWidth(), model.seconds == 0L)
        }
        return
    }
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    var confirm by rememberSaveable { mutableStateOf(false) }
    val questions = model.examQuestions(exam.section)
    val question = questions[exam.index]
    val values = exam.responses[exam.key()]?.values.orEmpty()
    val answered = questions.indices.count { index ->
        exam.responses[exam.key(exam.section, index)]?.values?.any { it.isNotBlank() } == true
    }
    LaunchedEffect(exam.section, exam.index) { scroll.scrollTo(0) }
    LaunchedEffect(exam.section) { confirm = false }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text("Submit section?") },
        text = { Text("$answered of ${questions.size} questions answered.") },
        confirmButton = { TextButton(onClick = { confirm = false; model.submitSection() }) { Text("Submit") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep working") } }
    )
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 900.dp).fillMaxWidth().fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ExamTimer { model.seconds }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = { focus.clearFocus(); confirm = true }, enabled = !model.busy,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text("End subtest") }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(exam.current.course.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(
                            onClick = { model.show(Screen.DRAFT) },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text("‹ Draft") }
                    }
                }
            }
            HorizontalDivider()
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Task ${exam.index + 1} / ${questions.size}", style = MaterialTheme.typography.labelLarge)
                key(exam.section, exam.index) { QuestionCard(question, values, model.bank, !model.busy, changed = model::examAnswer) }
            }
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                ExamNavigation(exam, questions.indices.toList(), !model.busy) {
                    focus.clearFocus()
                    model.examMove(it)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { focus.clearFocus(); model.examMove(exam.index - 1) },
                        enabled = exam.index > 0 && !model.busy) { Text("Save and back") }
                    Spacer(Modifier.weight(1f))
                    if (exam.index < questions.lastIndex) {
                        Primary("Save and forward", { focus.clearFocus(); model.examMove(exam.index + 1) }, enabled = !model.busy)
                    } else {
                        Primary("Review and submit", { focus.clearFocus(); confirm = true }, enabled = !model.busy)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamTimer(readSeconds: () -> Long) {
    val seconds = readSeconds()
    val palette = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (seconds < 60) palette.errorContainer else palette.surface,
        contentColor = if (seconds < 60) palette.onErrorContainer else palette.onSurface
    ) {
        Text(clock(seconds), Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace))
    }
}

@Composable
private fun ExamNavigation(exam: Exam, indices: List<Int>, enabled: Boolean, navigate: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(exam.section, exam.index) {
        val layout = state.layoutInfo
        if (layout.visibleItemsInfo.none {
            it.index == exam.index && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }) {
            state.scrollToItem((exam.index - 1).coerceAtLeast(0))
        }
    }
    LazyRow(
        Modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        items(indices, key = { it }) { index ->
            val isHere = exam.index == index
            val answered = exam.responses[exam.key(exam.section, index)]?.values?.any { it.isNotBlank() } == true
            val shape = MaterialTheme.shapes.small
            val background = when {
                isHere -> MaterialTheme.colorScheme.primary
                answered -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surface
            }
            Box(
                Modifier.width(45.dp).heightIn(min = 44.dp).clip(shape).background(background)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                    .semantics { contentDescription = "Question ${index + 1}, " + if (answered) "answered" else "unanswered" }
                    .clickable(enabled, role = Role.Button) { navigate(index) }, Alignment.Center
            ) {
                Text("${index + 1}", color = if (isHere) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun ExamReview(model: PrepViewModel) {
    val exam = model.exam ?: return
    var section by rememberSaveable(exam.id) { mutableStateOf(0) }
    var expanded by rememberSaveable(exam.id, section) { mutableStateOf(-1) }
    val selected = model.examQuestions(section)
    val score = exam.sections.indices.sumOf { group ->
        model.examQuestions(group).withIndex().count { (index, question) ->
            question.accepts(exam.responses[exam.key(group, index)]?.values.orEmpty())
        }
    }
    val total = exam.sections.sumOf { it.items.size }
    Page {
        PageHeader("Draft review") { model.show(Screen.DRAFT) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Metric("$score/$total", "Correct", Modifier.weight(1f))
            Metric(studyTime(exam.responses.values.sumOf { it.time }), "Study time", Modifier.weight(1f))
        }
        if (exam.sections.size > 1) Panel {
            exam.sections.forEachIndexed { index, group ->
                ActionRow(group.course.title, if (section == index) "Selected" else null) { section = index }
            }
        }
        Text(exam.sections[section].course.title, style = MaterialTheme.typography.headlineMedium)
        selected.forEachIndexed { index, question ->
            val answer = exam.responses[exam.key(section, index)]
            val values = answer?.values.orEmpty()
            val result = when {
                values.none { it.isNotBlank() } -> "Unanswered"
                question.accepts(values) -> "Correct"
                else -> "Incorrect"
            }
            Panel {
                ActionRow("Question ${index + 1}", result) { expanded = if (expanded == index) -1 else index }
                if (expanded == index) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Your answer  ${displayAnswer(question, values)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Correct answer  ${displayAnswer(question, question.correct)}", style = MaterialTheme.typography.titleMedium)
                    Text(studyTime(answer?.time ?: 0), style = MaterialTheme.typography.labelMedium)
                    QuestionCard(question, values, model.bank, false) {}
                    Explanation(question, model.bank)
                }
            }
        }
    }
}

private fun clock(seconds: Long): String = if (seconds >= 3600)
    String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
