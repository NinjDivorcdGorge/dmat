package org.dmatprep.practice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dmatprep.practice.R
import org.dmatprep.practice.data.PdfBank
import org.dmatprep.practice.domain.Body
import org.dmatprep.practice.domain.Clip
import org.dmatprep.practice.domain.Matrix
import org.dmatprep.practice.domain.PdfInput
import org.dmatprep.practice.domain.Question
import org.dmatprep.practice.domain.Shape
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

@Composable
internal fun QuestionCard(
    question: Question,
    values: List<String>,
    bank: PdfBank,
    enabled: Boolean,
    showFeedback: Boolean = false,
    numericEditor: (@Composable () -> Unit)? = null,
    changed: (List<String>) -> Unit
) {
    fun select(index: Int, value: String) {
        changed(List(question.correct.size) { if (it == index) value else values.getOrElse(it) { "" } })
    }
    fun correctChoice(index: Int) = if (showFeedback) question.correct.getOrNull(index) else null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (val body = question.body) {
            is Body.Grid -> {
                Prompt("Which letter belongs in the marked cell?")
                LatinGrid(body)
                Letters(body.cells.size, values.firstOrNull(), enabled, correct = correctChoice(0)) { select(0, it) }
            }
            is Body.Equations -> {
                Prompt("Find the value of each letter.")
                Panel {
                    body.lines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace))
                    }
                }
                if (numericEditor != null) numericEditor() else NumberFields(body.variables, values, enabled, ::select)
            }
            is Body.Sequence -> {
                Prompt("Choose the next two matrices.")
                val isDraft = LocalDraft.current
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    body.frames.forEachIndexed { index, matrix ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GridDrawing(matrix)
                            Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (isDraft) repeat(2) { offset ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp, MaterialTheme.colorScheme.outlineVariant,
                                    MaterialTheme.shapes.small), contentAlignment = Alignment.Center
                            ) { Text("?", style = MaterialTheme.typography.titleMedium) }
                            Text("${body.frames.size + offset + 1}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (isDraft) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        body.options.forEachIndexed { group, options ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Matrix ${body.frames.size + group + 1}", style = MaterialTheme.typography.titleMedium)
                                options.forEachIndexed { index, matrix ->
                                    val letter = ('A' + index).toString()
                                    MatrixChoice(matrix, letter, values.getOrNull(group) == letter, enabled,
                                        Modifier.fillMaxWidth()) { select(group, letter) }
                                }
                            }
                        }
                    }
                } else {
                    body.options.forEachIndexed { group, options ->
                        Text("Matrix ${body.frames.size + group + 1}", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            options.forEachIndexed { index, matrix ->
                                val letter = ('A' + index).toString()
                                val picked = values.getOrNull(group) == letter
                                MatrixChoice(matrix, letter, picked, enabled, Modifier.weight(1f),
                                    feedback = answerFeedback(letter, picked, correctChoice(group))) { select(group, letter) }
                            }
                        }
                    }
                }
            }
            is Body.Text -> {
                Panel { Text(body.passage, style = MaterialTheme.typography.bodyLarge) }
                body.figure?.let { GeneralQuestionFigure(it) }
                Prompt(body.prompt)
                body.choices.forEachIndexed { index, choice ->
                    val letter = ('A' + index).toString()
                    val picked = values.firstOrNull() == letter
                    Choice("$letter.  $choice", picked, enabled,
                        feedback = answerFeedback(letter, picked, correctChoice(0))) { select(0, letter) }
                }
            }
            is Body.Pdf -> {
                if (body.passage.isNotEmpty()) PdfClips(bank, body.passage, "Source passage")
                PdfClips(bank, body.prompt, "Source question")
                when (val input = body.input) {
                    is PdfInput.Choice -> Letters(input.options, values.firstOrNull(), enabled,
                        correct = correctChoice(0)) { select(0, it) }
                    is PdfInput.Numbers ->
                        if (numericEditor != null) numericEditor() else NumberFields(input.variables, values, enabled, ::select)
                    is PdfInput.Sequence -> input.counts.forEachIndexed { index, count ->
                        Text("Next matrix ${index + 1}", style = MaterialTheme.typography.titleMedium)
                        Letters(count, values.getOrNull(index), enabled, numbered = true,
                            correct = correctChoice(index)) { select(index, it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatrixChoice(matrix: Matrix, letter: String, picked: Boolean, enabled: Boolean, modifier: Modifier,
    feedback: Boolean? = null, action: () -> Unit) {
    AnswerTile(picked, enabled, modifier, feedback, action) {
        if (LocalDraft.current) {
            Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(51.dp)) { GridDrawing(matrix) }
                Text(letter, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = 76.dp)) { GridDrawing(matrix) }
                Text(answerLabel(letter, feedback), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun Prompt(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun Letters(
    count: Int, selected: String?, enabled: Boolean, numbered: Boolean = false, correct: String? = null,
    change: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            val letter = ('A' + index).toString()
            val picked = selected == letter
            Choice(if (numbered) "${index + 1}" else letter, picked, enabled, Modifier.weight(1f),
                feedback = answerFeedback(letter, picked, correct)) {
                change(letter)
            }
        }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier.fillMaxWidth(),
    feedback: Boolean? = null, action: () -> Unit) {
    AnswerTile(selected, enabled, modifier.heightIn(min = 50.dp), feedback, action) {
        Text(answerLabel(text, feedback), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    }
}

private fun answerFeedback(choice: String, picked: Boolean, correct: String?): Boolean? = when {
    correct == null -> null
    choice == correct -> true
    picked -> false
    else -> null
}

private fun answerLabel(text: String, feedback: Boolean?) = when (feedback) {
    true -> "$text  ✓"
    false -> "$text  ×"
    null -> text
}

@Composable
private fun AnswerTile(selected: Boolean, enabled: Boolean, modifier: Modifier, feedback: Boolean?, action: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val palette = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val (face, edge, ink) = when (feedback) {
        true -> Triple(palette.tertiaryContainer, palette.onTertiaryContainer, palette.onTertiaryContainer)
        false -> Triple(palette.errorContainer, palette.error, palette.onErrorContainer)
        null -> if (selected) Triple(palette.primaryContainer, palette.primary, palette.onPrimaryContainer)
            else Triple(palette.surface, palette.outlineVariant, palette.onSurface)
    }
    val tile = modifier.semantics {
        this.selected = selected
        if (feedback != null) stateDescription = if (feedback) "Correct answer" else "Incorrect answer"
    }
    if (LocalDraft.current) {
        Box(tile.clip(shape).background(face).border(1.dp, edge, shape)
            .clickable(enabled, role = Role.RadioButton, onClick = action), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides ink) { content() }
        }
    } else {
        RaisedControl(action, tile.border(2.dp, edge, shape), enabled, face, edge, shape, 4.dp,
            role = Role.RadioButton, interaction = remember { MutableInteractionSource() }) {
            CompositionLocalProvider(LocalContentColor provides ink) { content() }
        }
    }
}

@Composable
internal fun NumberFields(labels: List<String>, values: List<String>, enabled: Boolean, change: (Int, String) -> Unit,
    focusTarget: Int? = null, onFocused: (Int) -> Unit = {}) {
    val keyboard = LocalSoftwareKeyboardController.current
    val requesters = if (focusTarget == null) emptyList() else remember(labels.size) { List(labels.size) { FocusRequester() } }
    if (focusTarget != null) LaunchedEffect(Unit) {
        requesters.getOrNull(focusTarget)?.requestFocus()
        keyboard?.show()
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Enter a whole number from 1 to 20.", style = MaterialTheme.typography.bodyMedium)
        labels.chunked(2).forEachIndexed { row, chunk ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                chunk.forEachIndexed { col, label ->
                    val index = row * 2 + col
                    val focusModifier = requesters.getOrNull(index)?.let { requester ->
                        Modifier.focusRequester(requester).onFocusChanged { if (it.isFocused) onFocused(index) }
                    } ?: Modifier
                    OutlinedTextField(
                        values.getOrElse(index) { "" }, { change(index, it.filter { char -> char in '0'..'9' }.take(2)) },
                        enabled = enabled, singleLine = true, label = { Text(label) },
                        modifier = Modifier.weight(1f).then(focusModifier),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                            imeAction = if (index == labels.lastIndex) ImeAction.Done else ImeAction.Next)
                    )
                }
            }
        }
    }
}

@Composable
private fun LatinGrid(grid: Body.Grid) {
    val maximumWidth = if (LocalDraft.current) 272.dp else 315.dp
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = maximumWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            grid.cells.forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEachIndexed { c, letter ->
                        val target = r == grid.row && c == grid.column
                        val shape = RoundedCornerShape(9.dp)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(shape)
                                .background(if (target) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                .semantics {
                                    contentDescription = "Row ${r + 1}, column ${c + 1}, " +
                                        if (target) "marked cell" else letter?.toString() ?: "blank"
                                }, contentAlignment = Alignment.Center
                        ) {
                            Text(if (target) "?" else letter?.toString().orEmpty(), fontSize = 21.sp, fontWeight = FontWeight.Bold,
                                color = if (target) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

private data class PdfSymbol(val image: Int, val label: String)

private val squareSymbols = listOf(
    PdfSymbol(R.drawable.pdf_square_blue, "blue square"),
    PdfSymbol(R.drawable.pdf_square_yellow, "yellow square"),
    PdfSymbol(R.drawable.pdf_square_pink, "pink square")
)
private val triangleSymbols = listOf(
    PdfSymbol(R.drawable.pdf_triangle_yellow, "yellow triangle"),
    PdfSymbol(R.drawable.pdf_triangle_orange, "orange triangle"),
    PdfSymbol(R.drawable.pdf_triangle_green, "green triangle")
)
private val greenDiamond = PdfSymbol(R.drawable.pdf_diamond_green, "green diamond")
private val whiteDiamond = PdfSymbol(R.drawable.pdf_diamond_white, "white diamond")
private val orangeArrow = PdfSymbol(R.drawable.pdf_arrow_orange, "orange arrow")
private val blackArrow = PdfSymbol(R.drawable.pdf_arrow_black, "black arrow")

@Composable
private fun GridDrawing(matrix: Matrix) {
    val symbols = matrix.figures.map { figure ->
        when (figure.shape) {
            Shape.SQUARE -> squareSymbols[figure.color]
            Shape.TRIANGLE -> triangleSymbols[figure.color]
            Shape.DIAMOND -> if (figure.color == 3) whiteDiamond else greenDiamond
            Shape.ARROW -> if (figure.color == 3) blackArrow else orangeArrow
        }
    }
    val images = symbols.map { ImageBitmap.imageResource(it.image) }
    val label = matrix.figures.zip(symbols).joinToString(". ") { (figure, symbol) ->
        "${symbol.label}, row ${figure.row + 1}, column ${figure.column + 1}, rotation ${figure.turn * 90} degrees"
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = label }) {
        drawRect(Color.White)
        val step = size.width / matrix.size
        val ink = Color(0xFF242424)
        val linePixels = .55.dp.roundToPx().coerceAtLeast(1)
        val pixelCenter = if (linePixels % 2 == 0) 0f else .5f
        for (i in 1 until matrix.size) {
            val line = (step * i - pixelCenter).roundToInt() + pixelCenter
            drawLine(ink, Offset(line, 0f), Offset(line, size.height), linePixels.toFloat())
            drawLine(ink, Offset(0f, line), Offset(size.width, line), linePixels.toFloat())
        }
        matrix.figures.forEachIndexed { index, figure ->
            val mark = images[index]
            val center = Offset((figure.column + .5f) * step, (figure.row + .5f) * step)
            val scale = step * .55f / maxOf(mark.width, mark.height)
            val width = (mark.width * scale).roundToInt().coerceAtLeast(1)
            val height = (mark.height * scale).roundToInt().coerceAtLeast(1)
            rotate(figure.turn * 90f, center) {
                drawImage(mark, dstOffset = IntOffset((center.x - width / 2f).roundToInt(),
                    (center.y - height / 2f).roundToInt()), dstSize = IntSize(width, height))
            }
        }
        val rim = 1.dp.roundToPx().coerceAtLeast(1).toFloat()
        drawRect(ink, topLeft = Offset(rim / 2f, rim / 2f),
            size = Size(size.width - rim, size.height - rim), style = Stroke(rim))
    }
}

@Composable
internal fun PdfClips(bank: PdfBank, clips: List<Clip>, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        clips.forEach { clip ->
            key(clip) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val px = with(LocalDensity.current) { maxWidth.roundToPx() }
                    val aspect = ((clip.right - clip.left) / (clip.bottom - clip.top) * (595.32 / 841.92)).toFloat()
                    var scale by remember { mutableFloatStateOf(1f) }
                    var pan by remember { mutableStateOf(Offset.Zero) }
                    var highDetail by remember { mutableStateOf(false) }
                    val transform = rememberTransformableState { centroid, zoom, movement, _ ->
                        val previous = scale
                        scale = (previous * zoom).coerceIn(1f, 3f)
                        val deltaX = (scale - 1f) * px / 2
                        val deltaY = deltaX / aspect
                        val center = Offset(px / 2f, px / aspect / 2f)
                        val anchor = if (centroid == Offset.Unspecified) center else centroid
                        val adjusted = pan + movement + (center - anchor) * (scale / previous - 1f)
                        pan = Offset(adjusted.x.coerceIn(-deltaX, deltaX), adjusted.y.coerceIn(-deltaY, deltaY))
                    }
                    LaunchedEffect(transform) {
                        snapshotFlow { !transform.isTransformInProgress && scale >= 1.35f }.first { it }
                        highDetail = true
                    }
                    val rasterWidth = (if (highDetail) px * 2 else px).coerceAtMost(2_200)
                    val rendered by produceState<android.graphics.Bitmap?>(null, bank, rasterWidth) {
                        try { value = bank.render(clip, rasterWidth) } catch (_: java.io.IOException) {}
                    }
                    val bitmap = rendered
                    if (bitmap == null) {
                        Surface(Modifier.fillMaxWidth().aspectRatio(aspect), shape = MaterialTheme.shapes.small) {
                            Box(contentAlignment = Alignment.Center) { Text("Loading PDF…", style = MaterialTheme.typography.labelMedium) }
                        }
                    } else {
                        Box(Modifier.fillMaxWidth().aspectRatio(aspect).clip(MaterialTheme.shapes.small)
                            .transformable(transform, canPan = { scale > 1f })) {
                            Image(
                                bitmap.asImageBitmap(), "$label, PDF page ${clip.page}. ${clip.text}",
                                Modifier.matchParentSize().graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = pan.x
                                    translationY = pan.y
                                }, contentScale = ContentScale.FillWidth
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Explanation(question: Question, bank: PdfBank) {
    val body = question.body
    if (body is Body.Pdf) PdfClips(bank, body.solution, "Official solution")
    else {
        Text(question.explanation, style = MaterialTheme.typography.bodyLarge)
        question.source?.let { source ->
            val links = LocalUriHandler.current
            TextButton(onClick = { links.openUri(source.url) }) {
                Text("Source: ${source.title}", maxLines = 2)
            }
        }
    }
}

internal fun displayAnswer(question: Question, values: List<String>): String {
    if (values.none { it.isNotBlank() }) return "Unanswered"
    val body = question.body
    val variables = when (body) {
        is Body.Equations -> body.variables
        is Body.Pdf -> (body.input as? PdfInput.Numbers)?.variables
        else -> null
    }
    if (variables != null) return values.mapIndexed { index, value ->
        "${variables[index]} = ${value.ifBlank { "—" }}"
    }.joinToString(" · ")
    return values.joinToString(" · ") {
        if (it.isBlank()) "—"
        else if (body is Body.Pdf && body.input is PdfInput.Sequence) (it.first() - 'A' + 1).toString()
        else it
    }
}
