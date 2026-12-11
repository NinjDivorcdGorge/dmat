package org.dmatprep.practice.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.domain.Body
import org.dmatprep.practice.domain.JourneyPlan
import org.dmatprep.practice.domain.PdfInput
import org.dmatprep.practice.domain.PracticeSession
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

@Composable
internal fun PracticeScreen(model: PrepViewModel) {
    val session = model.practice ?: return
    if (session.finished) {
        LessonComplete(model, session)
        return
    }
    val config = LocalPrepSettings.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val keyboardVisible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val numbers = when (val body = session.question.body) {
        is Body.Equations -> body.variables
        is Body.Pdf -> (body.input as? PdfInput.Numbers)?.variables.orEmpty()
        else -> emptyList()
    }
    var nativeInput by rememberSaveable(session.id) { mutableStateOf(false) }
    var activeNumber by rememberSaveable(session.id, session.index) { mutableIntStateOf(0) }
    fun editNumber(index: Int, value: String) {
        val current = model.practice?.current.orEmpty()
        model.practiceAnswer(List(numbers.size) { if (it == index) value else current.getOrElse(it) { "" } })
    }
    val checked = session.checked
    val hasPad = numbers.isNotEmpty() && !nativeInput && !checked && !keyboardVisible
    val inlinePad = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } < 520.dp
    val keypad: @Composable () -> Unit = {
        fun value() = model.practice?.current?.getOrNull(activeNumber).orEmpty()
        PracticeNumberPad(
            digit = { digit ->
                val current = value()
                if (current.length < 2) editNumber(activeNumber, current + digit)
            },
            erase = { editNumber(activeNumber, value().dropLast(1)) },
            next = if (activeNumber < numbers.lastIndex) ({ activeNumber = (activeNumber + 1).coerceAtMost(numbers.lastIndex) }) else null
        )
    }
    val fraction = session.answers.size.toFloat() / session.questions.size
    val progress by animateFloatAsState(fraction, tween(if (config.reducedMotion) 0 else 160,
        easing = androidx.compose.animation.core.LinearEasing), label = "Lesson progress")
    val palette = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    var feedbackViewport by remember(session.id, session.index) { mutableIntStateOf(0) }
    var positionedFeedback by rememberSaveable(session.id, session.index) { mutableStateOf(false) }
    val correct = session.checked && session.question.accepts(session.current)
    LaunchedEffect(session.id, session.index) { scroll.scrollTo(0) }
    LaunchedEffect(feedbackViewport) {
        if (feedbackViewport > 0 && !positionedFeedback) {
            positionedFeedback = true
            if (config.reducedMotion) scroll.scrollTo(scroll.maxValue)
            else scroll.animateScrollTo(scroll.maxValue, tween(160, easing = SlideEase))
        }
    }
    if (session.checked) FeedbackEffect(if (correct) Cue.CORRECT else Cue.INCORRECT, "${session.id}:${session.index}")

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val feedbackHeight = maxHeight * .43f
        Column(Modifier.widthIn(max = 650.dp).fillMaxWidth().fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = model::exitPractice, enabled = !model.busy,
                    modifier = Modifier.semantics { contentDescription = "Close lesson" }) {
                    Canvas(Modifier.size(18.dp)) {
                        val ink = palette.onSurfaceVariant.copy(alpha = if (model.busy) .38f else .85f)
                        val inset = 2.dp.toPx()
                        val start = Offset(inset, inset)
                        val end = Offset(size.width - inset, size.height - inset)
                        drawLine(ink, start, end, 2.4.dp.toPx(), StrokeCap.Round)
                        drawLine(ink, Offset(start.x, end.y), Offset(end.x, start.y), 2.4.dp.toPx(), StrokeCap.Round)
                    }
                }
                PracticeProgress(fraction, { progress }, Modifier.weight(1f).padding(start = 5.dp).height(13.dp))
                Text("${session.index + 1}/${session.questions.size}", Modifier.padding(start = 9.dp),
                    style = MaterialTheme.typography.labelMedium, color = palette.onSurfaceVariant)
                Box(Modifier.width(42.dp), Alignment.CenterEnd) {
                    if (session.checked && session.combo in 2..6 && session.combo % 2 == 0) {
                        LightningFlash("${session.id}:${session.combo}", palette.primary, Modifier.size(42.dp, 28.dp))
                    }
                    if (session.combo >= 2 && config.reducedMotion) Text("×${session.multiplier}", color = palette.primary)
                    else if (session.combo >= 2) {
                        val pop = remember(session.id, session.multiplier) { Animatable(.93f) }
                        LaunchedEffect(session.id, session.multiplier) {
                            pop.animateTo(1f, spring(dampingRatio = .7f, stiffness = 475f))
                        }
                        Text("×${session.multiplier}", Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                            style = MaterialTheme.typography.titleLarge, color = palette.primary)
                    }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .onSizeChanged { if (checked && !positionedFeedback) feedbackViewport = it.height }
                    .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (session.index == 0 && session.sourceMessage != null) {
                    Panel { Text(session.sourceMessage, style = MaterialTheme.typography.bodyMedium) }
                }
                key(session.id, session.question.id, session.index) {
                    QuestionCard(session.question, session.current, model.bank, enabled = !session.checked,
                        showFeedback = session.checked, numericEditor = {
                            if (nativeInput && !checked) {
                                NumberFields(numbers, session.current, true, ::editNumber, activeNumber) { activeNumber = it }
                            } else PracticeNumberSlots(numbers, session.current, activeNumber, !checked) { activeNumber = it }
                        }, changed = model::practiceAnswer)
                }
                if (hasPad && inlinePad) keypad()
            }
            if (checked || numbers.isNotEmpty()) HorizontalDivider(color = palette.outlineVariant)
            val feedbackColor = if (correct) palette.tertiaryContainer else palette.errorContainer
            val feedbackInk = if (correct) palette.onTertiaryContainer else palette.onErrorContainer
            Column(Modifier.fillMaxWidth().background(if (checked) feedbackColor else palette.surface)) {
                if (hasPad && !inlinePad) Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp)) {
                    keypad()
                }
                if (checked) {
                    val reveal = remember(session.id, session.index) { Animatable(if (config.reducedMotion) 1f else 0f) }
                    LaunchedEffect(config.reducedMotion) {
                        if (config.reducedMotion) reveal.snapTo(1f)
                        else reveal.animateTo(1f, tween(220, easing = SlideEase))
                    }
                    Column(Modifier.fillMaxWidth().heightIn(max = feedbackHeight)
                        .graphicsLayer { alpha = reveal.value; translationY = (1f - reveal.value) * 12.dp.toPx() }
                        .verticalScroll(rememberScrollState()).padding(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (correct) "Correct" else "Correct answer  ${displayAnswer(session.question, session.question.correct)}",
                            style = MaterialTheme.typography.titleLarge, color = feedbackInk
                        )
                        if (session.lostCombo) Text("Combo ended", color = feedbackInk,
                            style = MaterialTheme.typography.labelLarge)
                        else if (session.combo >= 2) Text(if (session.fromBank) "${session.combo} in a row" else "${session.combo} in a row · ×${session.multiplier} XP",
                            color = feedbackInk, style = MaterialTheme.typography.labelLarge)
                        Explanation(session.question, model.bank)
                        session.warning?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = feedbackInk) }
                    }
                }
                if (checked || numbers.isNotEmpty()) {
                    val label = when {
                        !checked -> "Check"
                        session.index == session.questions.lastIndex -> "Finish"
                        else -> "Continue"
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (numbers.isNotEmpty() && !checked) {
                            PracticeKeyboardToggle(nativeInput) {
                                if (nativeInput) {
                                    keyboard?.hide()
                                    focus.clearFocus()
                                }
                                nativeInput = !nativeInput
                            }
                        }
                        Primary(label, {
                            focus.clearFocus()
                            keyboard?.hide()
                            if (checked) model.nextPractice() else model.checkPractice()
                        }, Modifier.weight(1f),
                            enabled = !model.busy && (checked || session.hasCompleteAnswer))
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeProgress(target: Float, progress: () -> Float, modifier: Modifier) {
    val palette = MaterialTheme.colorScheme
    Canvas(modifier.semantics {
        contentDescription = "Lesson progress"
        progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
    }) {
        val rounding = CornerRadius(size.height / 2f)
        drawRoundRect(palette.surfaceVariant, cornerRadius = rounding)
        val fill = progress() * size.width
        if (fill > 0f) {
            drawRoundRect(palette.primary, size = Size(fill, size.height),
                cornerRadius = CornerRadius(minOf(fill, size.height) / 2f))
            if (fill > size.height) {
                val inset = size.height * .26f
                drawRoundRect(Color.White.copy(alpha = .28f), Offset(inset, inset),
                    Size(fill - inset * 2f, size.height * .24f), CornerRadius(size.height * .12f))
            }
        }
    }
}

@Composable
private fun LessonComplete(model: PrepViewModel, lesson: PracticeSession) {
    val settings = LocalPrepSettings.current
    var celebrated by rememberSaveable(lesson.id) { mutableStateOf(false) }
    val burst = remember(lesson.id) { Animatable(if (settings.reducedMotion || celebrated) 1f else 0f) }
    LaunchedEffect(lesson.id, settings.reducedMotion) {
        if (settings.reducedMotion || celebrated) burst.snapTo(1f)
        else {
            celebrated = true
            burst.animateTo(1f, tween(640, easing = SlideEase))
        }
    }
    val progress = model.snapshot.progress(lesson.course)
    val levelUp = !lesson.fromBank && progress.level > lesson.previousLevel
    val checkpoint = !lesson.fromBank && lesson.firstCompletion && JourneyPlan.isCheckpoint(lesson.pathIndex)
    FeedbackEffect(if (checkpoint) Cue.CHECKPOINT else Cue.COMPLETE, lesson.id)
    val streak = model.snapshot.streak
    val milestone = streak > lesson.previousStreak && (streak == 3 || streak % 7 == 0)
    Page {
        Spacer(Modifier.height(35.dp))
        Box(Modifier.fillMaxWidth().height(145.dp), Alignment.Center) {
            val palette = listOf(Color(0xFFFFBB57), Color(0xFF799BFD), Color(0xFF9C75EE), Color(0xFF69BDAB))
            Canvas(Modifier.fillMaxSize()) {
                val travel = burst.value
                if (travel >= 1f) return@Canvas
                repeat(18) { index ->
                    val angle = 2 * PI * index / 18
                    val distance = (28.dp.toPx() + travel * 74.dp.toPx()) * (if (index % 3 == 0) .66f else 1f)
                    val particle = center + Offset((cos(angle) * distance).toFloat(), (sin(angle) * distance * .76).toFloat())
                    drawCircle(palette[index % palette.size].copy(alpha = 1f - travel * travel),
                        (3 + index % 3).dp.toPx() * (1f - travel * .35f), particle)
                }
            }
            val background = MaterialTheme.colorScheme.secondaryContainer
            if (checkpoint) LightningFlash(lesson.id, MaterialTheme.colorScheme.primary, Modifier.size(196.dp, 104.dp))
            Box(Modifier.size(88.dp).graphicsLayer {
                val fraction = burst.value
                val scale = if (settings.reducedMotion) 1f else .92f + .08f * fraction + .16f * sin(fraction * PI).toFloat()
                scaleX = scale; scaleY = scale
                shape = CircleShape; clip = true
            }.background(background), Alignment.Center) {
                if (milestone) StreakFlame(Modifier.size(49.dp))
                else Text("✓", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Text(when {
            checkpoint -> "Checkpoint complete"
            levelUp -> "Level ${progress.level} reached"
            lesson.fromBank -> "Exercise complete"
            else -> "Lesson complete"
        },
            style = MaterialTheme.typography.headlineLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Metric("${lesson.correct}/${lesson.questions.size}", "Correct", Modifier.weight(1f))
            if (!lesson.fromBank) Metric("+${lesson.xp}", "XP", Modifier.weight(1f).graphicsLayer {
                val fraction = ((burst.value - .12f) / .72f).coerceIn(0f, 1f)
                val scale = .89f + .11f * fraction + .15f * sin(fraction * PI).toFloat()
                scaleX = scale
                scaleY = scale
            })
        }
        Metric("${lesson.bestCombo}", "Best combo")
        if (streak > 0) Panel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("$streak-day streak", style = MaterialTheme.typography.titleMedium)
                    if (milestone) {
                        Text("${model.snapshot.freezes} ${if (model.snapshot.freezes == 1) "freeze" else "freezes"} available",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val flame = remember(lesson.id) { Animatable(1f) }
                var flamePlayed by rememberSaveable(lesson.id) { mutableStateOf(false) }
                val extended = streak > lesson.previousStreak
                LaunchedEffect(extended, settings.reducedMotion) {
                    if (extended && !settings.reducedMotion && !flamePlayed) {
                        flamePlayed = true
                        delay(170)
                        flame.snapTo(.92f)
                        flame.animateTo(1f, spring(dampingRatio = .58f, stiffness = 220f))
                    } else flame.snapTo(1f)
                }
                StreakFlame(Modifier.size(30.dp).graphicsLayer {
                    scaleX = flame.value
                    scaleY = flame.value
                })
            }
        }
        if (!lesson.fromBank) {
            Text("Keep learning?", style = MaterialTheme.typography.titleLarge)
            Primary("Next lesson", model::continuePractice, Modifier.fillMaxWidth(), !model.busy)
        }
        TextButton(onClick = model::exitPractice, modifier = Modifier.fillMaxWidth()) {
            Text(if (lesson.fromBank) "Done" else "Back to path")
        }
    }
}

private enum class Cue { CORRECT, INCORRECT, COMPLETE, CHECKPOINT }

@Composable
private fun FeedbackEffect(cue: Cue, event: Any) {
    val settings = LocalPrepSettings.current
    val view = LocalView.current
    var played by rememberSaveable(cue, event) { mutableStateOf(false) }
    LaunchedEffect(cue, event) {
        if (played) return@LaunchedEffect
        played = true
        if (settings.haptics) {
            val code = if (Build.VERSION.SDK_INT >= 30) {
                if (cue == Cue.INCORRECT) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.CONFIRM
            } else HapticFeedbackConstants.CLOCK_TICK
            view.performHapticFeedback(code)
        }
        if (settings.sound) playCue(cue)
    }
}

private suspend fun playCue(cue: Cue) = withContext(Dispatchers.Default) {
    val rate = 22_050
    val notes = when (cue) {
        Cue.CORRECT -> listOf(587.33, 783.99)
        Cue.INCORRECT -> listOf(246.94)
        Cue.COMPLETE -> listOf(493.88, 659.25, 739.99, 987.77)
        Cue.CHECKPOINT -> listOf(440.0, 554.37, 659.25, 880.0, 1108.73)
    }
    val interval = if (cue == Cue.COMPLETE || cue == Cue.CHECKPOINT) .082 else .054
    val duration = notes.size * interval + .16
    val samples = ShortArray((duration * rate).toInt()) { index ->
        val time = index.toDouble() / rate
        val value = notes.withIndex().sumOf { (number, pitch) ->
            val local = time - number * interval
            if (local < 0) 0.0 else {
                val envelope = (local * 250).coerceAtMost(1.0) * exp(-local * 29)
                (sin(2 * PI * pitch * local) + .25 * sin(4 * PI * pitch * local)) * envelope * .12
            }
        }
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
    }
    val sound = try {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(samples.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
    } catch (_: IllegalArgumentException) {
        return@withContext
    } catch (_: UnsupportedOperationException) {
        return@withContext
    }
    try {
        if (sound.state == AudioTrack.STATE_INITIALIZED && sound.write(samples, 0, samples.size) > 0) {
            sound.play()
            delay((duration * 1000).toLong() + 15)
        }
    } catch (_: IllegalStateException) {
    } finally {
        sound.release()
    }
}
