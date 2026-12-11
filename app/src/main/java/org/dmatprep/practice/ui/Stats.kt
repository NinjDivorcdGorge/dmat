package org.dmatprep.practice.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.Screen
import org.dmatprep.practice.data.Snapshot
import org.dmatprep.practice.data.StreakDay
import org.dmatprep.practice.data.StreakDayStatus
import org.dmatprep.practice.data.TopicStats
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as DateTextStyle

@Composable
internal fun StatsScreen(model: PrepViewModel) {
    val snapshot = model.snapshot
    val course = model.settings.course
    val progress = snapshot.progress(course)
    val topics = model.courseStats.topics
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 650.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            item {
                PageHeader("Stats", settings = { model.show(Screen.SETTINGS) })
            }
            item {
                StreakCard(snapshot, Modifier.padding(top = 10.dp))
            }
            item {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 9.dp)) {
                    val solved: @Composable ColumnScope.() -> Unit = {
                        StatNumber(snapshot.today.toString(), "Solved today")
                        Text("${snapshot.weekCorrect} this week", style = typography.bodyMedium,
                            color = colors.onSurfaceVariant)
                    }
                    val accuracy: @Composable ColumnScope.() -> Unit = {
                        StatNumber(snapshot.accuracy?.let { "$it%" } ?: "—", "Overall accuracy", colors.onPrimaryContainer)
                        Text(
                            if (snapshot.answered == 0) "No answers yet" else "${snapshot.correct} of ${snapshot.answered} correct",
                            style = typography.bodyMedium
                        )
                    }
                    if (maxWidth < 310.dp || LocalDensity.current.fontScale > 1.4f) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatsSurface(Modifier.fillMaxWidth(), colors.surfaceContainer, colors.onSurface, content = solved)
                            StatsSurface(Modifier.fillMaxWidth(), colors.primaryContainer, colors.onPrimaryContainer, content = accuracy)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatsSurface(Modifier.weight(1f), colors.surfaceContainer, colors.onSurface, content = solved)
                            StatsSurface(Modifier.weight(1f), colors.primaryContainer, colors.onPrimaryContainer, content = accuracy)
                        }
                    }
                }
            }
            item {
                StatsSurface(Modifier.fillMaxWidth().padding(top = 6.dp), colors.surfaceContainer, colors.onSurface) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Study time", Modifier.weight(1f), style = typography.titleMedium)
                        Text(studyTime(snapshot.milliseconds), style = typography.titleLarge)
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 19.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        CourseMark(course)
                        Column(Modifier.weight(1f)) {
                            Text(course.title, style = typography.titleLarge)
                            Text("Level ${progress.level} · Section ${progress.section} · ${progress.xp} XP",
                                style = typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    Text("Accuracy by topic", style = typography.titleMedium)
                }
            }
            if (topics.isEmpty()) {
                item {
                    StatsSurface(Modifier.fillMaxWidth(), colors.surfaceContainer, colors.onSurface) {
                        Text("No answers in this course yet.", style = typography.bodyMedium)
                    }
                }
            } else {
                itemsIndexed(topics, key = { _, topic -> topic.title }) { index, topic ->
                    TopicAccuracy(topic, first = index == 0, last = index == topics.lastIndex)
                }
            }
        }
    }
}

@Composable
private fun StreakCard(snapshot: Snapshot, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val milestone = if (snapshot.streak < 3) 3 else (snapshot.streak / 7 + 1) * 7
    val still = LocalPrepSettings.current.reducedMotion
    val fraction by animateFloatAsState(
        snapshot.streak.toFloat() / milestone, if (still) snap() else tween(240, easing = SlideEase),
        label = "Streak milestone"
    )
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(30.dp), color = colors.surfaceContainer, contentColor = colors.onSurface) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatNumber(snapshot.streak.toString(), if (snapshot.streak == 1) "Day streak" else "Days in a row")
                    val best = snapshot.best
                    Text("Best · $best ${if (best == 1) "day" else "days"}", style = type.bodyMedium,
                        color = colors.onSurfaceVariant)
                }
                Box(
                    Modifier.size(72.dp).background(colors.secondaryContainer, RoundedCornerShape(25.dp, 32.dp, 25.dp, 32.dp)),
                    Alignment.Center
                ) { StreakFlame(Modifier.size(43.dp)) }
            }
            if (snapshot.recentStreak.isNotEmpty()) StreakWeek(snapshot.recentStreak)
            LinearProgressIndicator(
                progress = { fraction }, Modifier.fillMaxWidth().height(7.dp),
                color = colors.secondary, trackColor = colors.onSurface.copy(alpha = .10f),
                gapSize = 3.dp, drawStopIndicator = {}
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Next milestone · $milestone days", Modifier.weight(1f), style = type.labelMedium)
                val freezes = snapshot.freezes
                Text("$freezes ${if (freezes == 1) "freeze" else "freezes"} available", style = type.labelMedium,
                    color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatNumber(value: String, label: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(value, style = MaterialTheme.typography.displaySmall, color = color)
    Text(label, style = MaterialTheme.typography.titleSmall, color = color)
}

@Composable
private fun StatsSurface(
    modifier: Modifier, color: Color, ink: Color, content: @Composable ColumnScope.() -> Unit
) {
    Surface(modifier, RoundedCornerShape(23.dp), color = color, contentColor = ink) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
private fun TopicAccuracy(topic: TopicStats, first: Boolean, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val top = if (first) 22.dp else 5.dp
    val bottom = if (last) 22.dp else 5.dp
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(top, top, bottom, bottom),
        color = colors.surfaceContainer, contentColor = colors.onSurface) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(topic.accuracy?.let { "$it%" } ?: "—", style = MaterialTheme.typography.titleMedium)
            }
            LinearProgressIndicator(
                progress = { if (topic.answered > 0) topic.correct.toFloat() / topic.answered else 0f },
                Modifier.fillMaxWidth().height(5.dp), color = colors.primary,
                trackColor = colors.onSurface.copy(alpha = .12f), gapSize = 2.dp, drawStopIndicator = {}
            )
            Text("${topic.correct} of ${topic.answered} correct", style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant)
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
                StreakDayStatus.MISSED -> colors.surfaceVariant
            }
            val ink = when (day.status) {
                StreakDayStatus.PRACTICED -> colors.secondaryContainer
                StreakDayStatus.FROZEN -> colors.onPrimaryContainer
                StreakDayStatus.MISSED -> colors.onSurfaceVariant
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
                val outline = if (today) colors.onSurface else Color.Transparent
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    if (previous || next) Canvas(Modifier.matchParentSize()) {
                        val half = size.width / 2
                        val overhang = 2.dp.toPx()
                        val forward = layoutDirection == LayoutDirection.Ltr
                        val left = if (forward) previous else next
                        val right = if (forward) next else previous
                        drawLine(colors.onSecondaryContainer.copy(alpha = .22f),
                            Offset(if (left) -overhang else half, center.y),
                            Offset(if (right) size.width + overhang else half, center.y), 7.dp.toPx())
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
