package org.dmatprep.practice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.Screen
import org.dmatprep.practice.data.StreakDay
import org.dmatprep.practice.data.StreakDayStatus
import org.dmatprep.practice.domain.Course
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as DateTextStyle

@Composable
fun PrepApp(model: PrepViewModel) {
    val pathStates = rememberSaveableStateHolder()
    val screen = model.screen
    var coursePicker by remember(screen) { mutableStateOf(false) }
    val still = model.settings.reducedMotion
    val draft = screen in listOf(Screen.DRAFT, Screen.EXAM, Screen.REVIEW)
    PrepTheme(model.settings, draft) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ScreenEntry(screen, still) {
                        when (screen) {
                            Screen.NAME -> NameScreen(model)
                            Screen.KEY -> KeyScreen(model)
                            Screen.HOME -> JourneyHome(model, pathStates, coursePicker) { coursePicker = it }
                            Screen.BANK -> BankScreen(model)
                            Screen.PRACTICE -> PracticeScreen(model)
                            Screen.STATS -> StatsScreen(model)
                            Screen.SETTINGS -> SettingsScreen(model)
                            Screen.CHAT -> ChatScreen(model)
                            Screen.DRAFT -> DraftHome(model)
                            Screen.EXAM -> ExamScreen(model)
                            Screen.REVIEW -> ExamReview(model)
                        }
                    }
                }
                if (screen.hasBottomBar()) {
                    Box {
                        BottomBar(model, coursePicker)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = coursePicker, modifier = Modifier.matchParentSize(),
                            enter = fadeIn(tween(if (still) 0 else 160)), exit = fadeOut(tween(if (still) 0 else 130))
                        ) {
                            Box(Modifier.fillMaxSize().background(CoursePickerScrim)
                                .clickable(remember { MutableInteractionSource() }, indication = null) {
                                    coursePicker = false
                                }.semantics { hideFromAccessibility() })
                        }
                    }
                }
            }
        }
    }
    BackHandler(enabled = model.screen !in listOf(Screen.HOME, Screen.NAME)) {
        when (model.screen) {
            Screen.KEY -> model.show(Screen.NAME)
            Screen.PRACTICE -> model.exitPractice()
            Screen.SETTINGS -> model.closeSettings()
            Screen.CHAT -> model.closeChat()
            Screen.EXAM, Screen.REVIEW -> model.show(Screen.DRAFT)
            else -> model.show(Screen.HOME)
        }
    }
}

internal fun Screen.hasBottomBar() = when (this) {
    Screen.HOME, Screen.DRAFT, Screen.STATS -> true
    else -> false
}

@Composable
private fun BottomBar(model: PrepViewModel, covered: Boolean) {
    val still = LocalPrepSettings.current.reducedMotion
    val destinations = listOf(Screen.HOME to "Practice", Screen.DRAFT to "Draft", Screen.STATS to "Stats")
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().semantics { if (covered) hideFromAccessibility() }
                .padding(horizontal = 10.dp, vertical = 5.dp)) {
                destinations.forEach { (screen, label) ->
                    val selected = screen == model.screen
                    val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val lift by animateFloatAsState(if (selected) 1f else 0f,
                        if (still) snap() else spring(dampingRatio = .68f, stiffness = 590f), label = "Selected tab")
                    val chip = MaterialTheme.colorScheme.primaryContainer
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).semantics { this.selected = selected }
                            .clickable(role = Role.Tab) { model.show(screen) }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(Modifier.size(46.dp, 26.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.matchParentSize().graphicsLayer {
                                val depth = lift
                                alpha = depth.coerceIn(0f, 1f)
                                scaleX = .76f + .24f * depth
                                scaleY = .86f + .14f * depth
                            }.background(chip, CircleShape))
                            Box(Modifier.graphicsLayer {
                                translationY = -1.dp.toPx() * lift
                            }) { NavIcon(screen, ink) }
                        }
                        Text(label, style = MaterialTheme.typography.labelMedium, color = ink)
                    }
                }
            }
        }
    }
}

@Composable
internal fun NavIcon(screen: Screen, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 20
        val stroke = Stroke(1.65f * u, cap = StrokeCap.Round)
        fun segment(x: Float, y: Float, a: Float, b: Float) =
            drawLine(color, Offset(x * u, y * u), Offset(a * u, b * u), stroke.width, StrokeCap.Round)
        when (screen) {
            Screen.HOME -> {
                val book = Path().apply {
                    moveTo(2 * u, 4 * u); lineTo(8 * u, 4 * u); lineTo(10 * u, 6 * u)
                    lineTo(12 * u, 4 * u); lineTo(18 * u, 4 * u); lineTo(18 * u, 15 * u)
                    lineTo(12 * u, 15 * u); lineTo(10 * u, 17 * u); lineTo(8 * u, 15 * u)
                    lineTo(2 * u, 15 * u); close()
                }
                drawPath(book, color, style = stroke)
                segment(10f, 6f, 10f, 16f)
            }
            Screen.DRAFT -> {
                drawRoundRect(color, Offset(4 * u, 2 * u), Size(12 * u, 16 * u),
                    androidx.compose.ui.geometry.CornerRadius(2 * u), style = stroke)
                segment(7f, 7f, 13f, 7f); segment(7f, 10f, 13f, 10f); segment(7f, 13f, 11f, 13f)
            }
            Screen.STATS -> {
                segment(3f, 17f, 17f, 17f); segment(5f, 13f, 5f, 17f)
                segment(10f, 10f, 10f, 17f); segment(15f, 5f, 15f, 17f)
            }
            Screen.CHAT -> {
                val bubble = Path().apply {
                    moveTo(3 * u, 4 * u)
                    lineTo(17 * u, 4 * u)
                    lineTo(17 * u, 14 * u)
                    lineTo(9 * u, 14 * u)
                    lineTo(5 * u, 17 * u)
                    lineTo(5 * u, 14 * u)
                    lineTo(3 * u, 14 * u)
                    close()
                }
                drawPath(bubble, color, style = stroke)
                segment(7f, 8f, 13f, 8f)
                segment(7f, 11f, 11f, 11f)
            }
            Screen.SETTINGS -> {
                segment(4f, 5f, 16f, 5f); segment(4f, 10f, 16f, 10f); segment(4f, 15f, 16f, 15f)
                drawCircle(color, 2.2f * u, Offset(8 * u, 5 * u))
                drawCircle(color, 2.2f * u, Offset(13 * u, 10 * u))
                drawCircle(color, 2.2f * u, Offset(7 * u, 15 * u))
            }
            else -> Unit
        }
    }
}

@Composable
internal fun StreakFlame(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val x = size.width
        val y = size.height
        val outline = Path().apply {
            moveTo(.54f * x, .04f * y)
            cubicTo(.80f * x, .22f * y, .95f * x, .50f * y, .88f * x, .71f * y)
            cubicTo(.82f * x, .92f * y, .67f * x, .98f * y, .49f * x, .97f * y)
            cubicTo(.23f * x, .98f * y, .10f * x, .83f * y, .10f * x, .62f * y)
            cubicTo(.10f * x, .50f * y, .21f * x, .35f * y, .30f * x, .27f * y)
            cubicTo(.33f * x, .39f * y, .38f * x, .45f * y, .43f * x, .47f * y)
            cubicTo(.53f * x, .37f * y, .58f * x, .21f * y, .54f * x, .04f * y)
            close()
        }
        drawPath(outline, Brush.verticalGradient(listOf(Color(0xFFFFBC5B), Color(0xFFEB6D25))))
        val inner = Path().apply {
            moveTo(.54f * x, .52f * y)
            quadraticTo(.75f * x, .70f * y, .65f * x, .85f * y)
            quadraticTo(.49f * x, .97f * y, .36f * x, .84f * y)
            quadraticTo(.27f * x, .70f * y, .54f * x, .52f * y)
            close()
        }
        drawPath(inner, Color(0xFFFFDF86))
    }
}

@Composable
internal fun PageHeader(title: String, settings: (() -> Unit)? = null, back: (() -> Unit)? = null) {
    if (back != null) TextButton(onClick = back) { Text("‹ Back") }
    if (settings == null) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            SettingsButton(settings)
        }
    }
}

@Composable
internal fun SettingsButton(open: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = open, enabled = enabled, modifier = Modifier.semantics { contentDescription = "Settings" }) {
        NavIcon(Screen.SETTINGS, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BankScreen(model: PrepViewModel) {
    Page {
        PageHeader("dMAT PDF bank") { model.show(Screen.HOME) }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Course.entries.reversed().forEach { course ->
                val selected = model.bankCourse == course
                val background = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(background)
                        .semantics { this.selected = selected }
                        .clickable(role = Role.Tab) { model.openBank(course) }.padding(9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    CourseMark(course); Text(course.title, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Panel {
            model.bank.sets(model.bankCourse).forEach { set ->
                ActionRow(set.title, "${set.questions.size}") { model.startLesson(-1, set.questions) }
            }
        }
    }
}

@Composable
private fun StatsScreen(model: PrepViewModel) {
    val total = model.snapshot
    val selected = model.courseStats
    Page {
        PageHeader("Stats", settings = { model.show(Screen.SETTINGS) })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("${total.today}", "Solved today", Modifier.weight(1f))
            Metric(total.accuracy?.let { "$it%" } ?: "—", "Overall accuracy", Modifier.weight(1f))
        }
        val palette = MaterialTheme.colorScheme
        Surface(shape = MaterialTheme.shapes.large, color = palette.secondaryContainer,
            contentColor = palette.onSecondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${total.streak} day streak", style = MaterialTheme.typography.headlineLarge)
                        val bestUnit = if (total.best == 1) "day" else "days"
                        Text("Best streak · ${total.best} $bestUnit", style = MaterialTheme.typography.bodyMedium)
                    }
                    StreakFlame(Modifier.size(50.dp))
                }
                val next = when {
                    total.streak < 3 -> 3
                    else -> (total.streak / 7 + 1) * 7
                }
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { total.streak.toFloat() / next }, Modifier.fillMaxWidth().height(8.dp),
                    color = palette.onSecondaryContainer, trackColor = palette.onSecondaryContainer.copy(alpha = .18f),
                    gapSize = 0.dp, drawStopIndicator = {}
                )
                Text("Next milestone · $next days", style = MaterialTheme.typography.labelLarge)
                if (total.recentStreak.isNotEmpty()) StreakWeek(total.recentStreak)
                Text("${total.freezes} streak ${if (total.freezes == 1) "freeze" else "freezes"} available",
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        Panel {
            Text("Study time", style = MaterialTheme.typography.titleMedium)
            Text(studyTime(total.milliseconds), style = MaterialTheme.typography.headlineMedium)
        }
        Panel {
            Text(model.settings.course.title, style = MaterialTheme.typography.titleLarge)
            val progress = total.progress(model.settings.course)
            Text("Level ${progress.level} · Section ${progress.section} · ${progress.xp} XP", style = MaterialTheme.typography.bodyMedium)
            Text("Accuracy by topic", style = MaterialTheme.typography.titleMedium)
            if (selected.topics.isEmpty()) Text("No answers in this course yet.", style = MaterialTheme.typography.bodyMedium)
            selected.topics.forEach { topic ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("${topic.correct}/${topic.answered} · ${topic.accuracy}%", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StreakWeek(days: List<StreakDay>) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        days.forEachIndexed { index, day ->
            val today = index == days.lastIndex
            val linked = day.status != StreakDayStatus.MISSED
            val previous = linked && index > 0 && days[index - 1].status != StreakDayStatus.MISSED
            val next = linked && index < days.lastIndex && days[index + 1].status != StreakDayStatus.MISSED
            val face = when (day.status) {
                StreakDayStatus.PRACTICED -> colors.onSecondaryContainer
                StreakDayStatus.FROZEN -> colors.primaryContainer
                StreakDayStatus.MISSED -> colors.onSecondaryContainer.copy(alpha = .12f)
            }
            val ink = when (day.status) {
                StreakDayStatus.PRACTICED -> colors.secondaryContainer
                StreakDayStatus.FROZEN -> colors.onPrimaryContainer
                StreakDayStatus.MISSED -> colors.onSecondaryContainer
            }
            val description = when (day.status) {
                StreakDayStatus.PRACTICED -> "Practiced"
                StreakDayStatus.FROZEN -> "Streak freeze used"
                StreakDayStatus.MISSED -> "No practice"
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                contentDescription = "${if (today) "Today, " else ""}${day.date.format(format)}, $description"
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(day.date.dayOfWeek.getDisplayName(DateTextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelMedium)
                val outline = if (today) colors.onSecondaryContainer else Color.Transparent
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    if (previous || next) Canvas(Modifier.matchParentSize()) {
                        val half = size.width / 2
                        val overhang = 2.dp.toPx()
                        drawLine(colors.onSecondaryContainer.copy(alpha = .34f),
                            Offset(if (previous) -overhang else half, center.y),
                            Offset(if (next) size.width + overhang else half, center.y), 7.dp.toPx())
                    }
                    Box(Modifier.widthIn(max = 30.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(CircleShape).background(face).border(1.dp, outline, CircleShape), Alignment.Center) {
                        Text(day.date.dayOfMonth.toString(), color = ink, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Metric(value: String, label: String, modifier: Modifier = Modifier) {
    Panel(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

internal fun studyTime(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    return when {
        seconds >= 3600 -> "${seconds / 3600} h ${seconds / 60 % 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "$seconds s"
    }
}
