package org.dmatprep.practice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.dmatprep.practice.PrepViewModel
import org.dmatprep.practice.Screen
import org.dmatprep.practice.data.CourseProgress
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.JourneyPlan
import kotlin.coroutines.coroutineContext

internal val SlideEase = CubicBezierEasing(.22f, .75f, .25f, 1f)
internal val CoursePickerScrim = Color.Black.copy(alpha = .55f)
private val examScreens = setOf(Screen.EXAM, Screen.REVIEW)
internal val homeTabs = listOf(Screen.HOME, Screen.DRAFT, Screen.STATS)

@Composable
internal fun ScreenEntry(screen: Screen, still: Boolean, content: @Composable () -> Unit) {
    val previous = remember { mutableStateOf(screen) }
    val prior = remember(screen) { previous.value }
    val tabs = screen.hasBottomBar() && prior.hasBottomBar()
    val settings = screen == Screen.SETTINGS || prior == Screen.SETTINGS
    val exam = screen in examScreens || prior in examScreens
    val static = still || exam || prior == screen
    val back = screen == Screen.NAME || prior == Screen.PRACTICE || prior == Screen.SETTINGS ||
        (screen == Screen.HOME && prior != Screen.KEY)
    val direction = if (tabs) {
        if (homeTabs.indexOf(screen) > homeTabs.indexOf(prior)) 1 else -1
    } else if (back) -1 else 1
    val entry = remember(screen) { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(screen, static) {
        previous.value = screen
        if (static) entry.snapTo(1f) else entry.animateTo(1f, tween(
            if (settings) 220 else if (tabs) 180 else 200, easing = SlideEase
        ))
    }
    val rtl = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val frame = Modifier.fillMaxSize().clipToBounds()
    Box(frame) {
        Box(if (static) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
            val distance = 1f - entry.value
            if (settings) {
                translationY = (if (screen == Screen.SETTINGS) 16.dp else (-10).dp).toPx() * distance
            } else {
                translationX = rtl * direction * (if (tabs) 18.dp.toPx() else size.width * .06f) * distance
            }
            if (tabs || settings) alpha = 1f - .30f * distance
        }) { content() }
    }
}

@Composable
internal fun RaisedControl(
    onClick: () -> Unit, modifier: Modifier, enabled: Boolean, face: Color, lip: Color,
    shape: Shape, depth: Dp, role: Role = Role.Button, interaction: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val source = interaction ?: if (enabled) remember { MutableInteractionSource() } else null
    val still = LocalPrepSettings.current.reducedMotion
    val travel = if (source != null && !still) {
        val depthFraction = remember(source) { Animatable(0f) }
        LaunchedEffect(source) {
            if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
            source.interactions.collectLatest { event ->
                when (event) {
                    is PressInteraction.Press -> depthFraction.animateTo(1f, tween(100, easing = SlideEase))
                    is PressInteraction.Release -> {
                        if (depthFraction.value < .45f) depthFraction.snapTo(.45f)
                        depthFraction.animateTo(0f, spring(dampingRatio = .78f, stiffness = 720f))
                    }
                    is PressInteraction.Cancel -> depthFraction.animateTo(0f, tween(100, easing = SlideEase))
                    else -> Unit
                }
            }
        }
        depthFraction.asState()
    } else null
    Box(modifier.clip(shape).background(lip).clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)) {
        val faceMotion = if (travel == null) Modifier else Modifier.graphicsLayer { translationY = travel.value * depth.toPx() }
        val labelMotion = if (travel == null) Modifier.offset(y = -depth / 2) else Modifier.graphicsLayer {
            translationY = (travel.value - .5f) * depth.toPx()
        }
        Box(Modifier.matchParentSize().padding(bottom = depth).then(faceMotion).background(face, shape))
        Box(Modifier.align(Alignment.Center).then(labelMotion), contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
internal fun JourneyHome(model: PrepViewModel, states: SaveableStateHolder, switcher: Boolean, setSwitcher: (Boolean) -> Unit) {
    val course = model.settings.course
    val still = model.settings.reducedMotion
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = if (switcher) "Close course switcher" else "Switch course") {
                    setSwitcher(!switcher)
                }.heightIn(min = 54.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CourseMark(course)
                Text(course.shortTitle, Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                DisclosureArrow(switcher, palette.onSurfaceVariant)
            }
            TextButton({ model.show(Screen.STATS) }, enabled = !switcher, modifier = Modifier.semantics {
                contentDescription = "${model.snapshot.streak} day streak"
            }) {
                StreakFlame(Modifier.size(20.dp))
                Text(" ${model.snapshot.streak}")
            }
            IconButton(onClick = model::openChat, enabled = !switcher,
                modifier = Modifier.semantics { contentDescription = "Study chat" }) {
                NavIcon(Screen.CHAT, palette.onSurfaceVariant)
            }
            SettingsButton({ model.show(Screen.SETTINGS) }, enabled = !switcher)
        }
        HorizontalDivider()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxSize().clipToBounds()
                .semantics { if (switcher) hideFromAccessibility() }, contentAlignment = Alignment.TopCenter) {
                states.SaveableStateProvider(course.name) {
                    if (course == Course.GENERAL && model.credential == null) {
                        Panel(Modifier.widthIn(max = 640.dp).padding(12.dp)) {
                            Text("General is locked", style = MaterialTheme.typography.headlineMedium)
                            Text("Add an API key in Settings to start General lessons.")
                            Primary("Add API key", { model.show(Screen.SETTINGS) }, Modifier.fillMaxWidth())
                            ActionRow("PDF bank") { model.openBank(Course.GENERAL) }
                        }
                    } else {
                        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                            model.error?.let {
                                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    color = palette.error, style = MaterialTheme.typography.bodyMedium)
                            }
                            JourneyPath(course, model.snapshot.progress(course), model.savedLessons, model.busy, switcher,
                                openBank = { model.openBank(course) }, start = { model.startLesson(it) },
                                jump = { model.jumpToSection(course, it) })
                        }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible = switcher, enter = fadeIn(tween(if (still) 0 else 160)),
                exit = fadeOut(tween(if (still) 0 else 130))) {
                Box(Modifier.fillMaxSize().background(CoursePickerScrim)
                    .clickable(remember { MutableInteractionSource() }, indication = null,
                        onClickLabel = "Close course switcher") { setSwitcher(false) })
            }
            androidx.compose.animation.AnimatedVisibility(visible = switcher,
                enter = fadeIn(tween(if (still) 0 else 160)) +
                    slideInVertically(tween(if (still) 0 else 180, easing = SlideEase)) { -it / 6 },
                exit = fadeOut(tween(if (still) 0 else 130)) +
                    slideOutVertically(tween(if (still) 0 else 130, easing = SlideEase)) { -it / 6 }) {
                Surface(Modifier.fillMaxWidth(), shadowElevation = 4.dp) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(12.dp)) {
                        val tileWidth = maxOf(
                            ((maxWidth - 24.dp) / 4).coerceIn(68.dp, 120.dp),
                            68.dp * LocalDensity.current.fontScale
                        )
                        Column(Modifier.align(Alignment.Center).widthIn(max = 504.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Course.entries.forEach { item ->
                                    val current = item == course
                                    val shape = RoundedCornerShape(14.dp)
                                    Column(Modifier.width(tileWidth).clip(shape)
                                        .semantics { selected = current }.clickable(role = Role.Tab) {
                                            setSwitcher(false)
                                            model.chooseCourse(item)
                                        }.padding(horizontal = 2.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(Modifier.size(52.dp)
                                            .border(2.dp, if (current) palette.primary else Color.Transparent, shape),
                                            Alignment.Center) { CourseMark(item) }
                                        Text(item.title, style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(if (item == Course.GENERAL && model.credential == null) "Locked" else "Level ${model.snapshot.progress(item).level}",
                                            style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            if (course != Course.GENERAL || model.credential != null) {
                                val progress = model.snapshot.progress(course)
                                val section = JourneyPlan.sectionIndex(progress.nextLesson)
                                val count = progress.completedIn(section)
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Section ${section + 1}", style = MaterialTheme.typography.labelMedium)
                                    LinearProgressIndicator(progress = { count.toFloat() / JourneyPlan.LESSONS_PER_SECTION },
                                        modifier = Modifier.weight(1f))
                                    Text("$count/${JourneyPlan.LESSONS_PER_SECTION}", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    BackHandler(switcher) { setSwitcher(false) }
}

@Composable
private fun JourneyPath(
    course: Course, progress: CourseProgress, saved: Set<Int>, busy: Boolean, covered: Boolean,
    openBank: () -> Unit, start: (Int) -> Unit, jump: (Int) -> Unit
) {
    val still = LocalPrepSettings.current.reducedMotion
    val scope = rememberCoroutineScope()
    val lessonsPerSection = JourneyPlan.LESSONS_PER_SECTION
    val rowsPerSection = lessonsPerSection + 1
    val activeSection = JourneyPlan.sectionIndex(progress.nextLesson)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = activeSection * rowsPerSection)
    var lastActive by rememberSaveable { mutableIntStateOf(progress.nextLesson) }
    var selection by remember { mutableStateOf<Int?>(null) }
    var sections by remember { mutableStateOf(false) }
    val visibleSection by remember { derivedStateOf { state.firstVisibleItemIndex / rowsPerSection } }
    val palette = MaterialTheme.colorScheme
    val sectionCount = JourneyPlan.visibleSections(progress.nextLesson)
    val activeItem = progress.nextLesson + activeSection + 1
    val activeOffscreen by remember(activeItem) {
        derivedStateOf {
            val layout = state.layoutInfo
            layout.visibleItemsInfo.isNotEmpty() &&
                layout.visibleItemsInfo.none { item ->
                    item.index == activeItem && item.offset >= layout.viewportStartOffset &&
                        item.offset + item.size <= layout.viewportEndOffset
                }
        }
    }
    val activeAbove by remember(activeItem) { derivedStateOf { activeItem <= state.firstVisibleItemIndex } }
    suspend fun scroll(index: Int) {
        if (still) state.scrollToItem(index) else state.animateScrollToItem(index)
    }
    LaunchedEffect(activeItem) {
        if (lastActive != progress.nextLesson) {
            scroll(activeItem)
            lastActive = progress.nextLesson
        }
    }
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight()) {
        Row(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(14.dp)).background(palette.primary)
            .clickable(enabled = !covered, role = Role.Button, onClickLabel = if (sections) "Close sections" else "Browse sections") {
                sections = !sections
            }.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("SECTION ${visibleSection + 1}", color = palette.onPrimary.copy(alpha = .85f),
                    style = MaterialTheme.typography.labelLarge)
                Text(JourneyPlan.sectionTitle(course, visibleSection), color = palette.onPrimary,
                    style = MaterialTheme.typography.titleLarge)
            }
            LessonCompass(Modifier.padding(end = 2.dp), palette.onPrimary.copy(alpha = .74f))
            DisclosureArrow(sections, palette.onPrimary)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
          val amplitude = minOf(76.dp, (maxWidth - 90.dp).coerceAtLeast(0.dp) / 2)
          val popupWidth = (maxWidth - 24.dp).coerceIn(1.dp, 338.dp)
          val lessonHeight = 88.dp
          val endPadding = (maxHeight - lessonHeight * lessonsPerSection).coerceAtLeast(96.dp)
          LazyColumn(state = state, modifier = Modifier.fillMaxSize().semantics { if (sections) hideFromAccessibility() },
              userScrollEnabled = !sections && !covered, contentPadding = PaddingValues(bottom = endPadding)) {
            items(sectionCount * rowsPerSection, key = { it }) { item ->
                val section = item / rowsPerSection
                val step = item % rowsPerSection - 1
                if (item == 0) {
                    Spacer(Modifier.height(5.dp))
                } else if (step < 0) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(Modifier.weight(1f))
                        Text(JourneyPlan.sectionTitle(course, section), style = MaterialTheme.typography.labelLarge)
                        HorizontalDivider(Modifier.weight(1f))
                    }
                } else {
                    val index = section * lessonsPerSection + step
                    val current = index == progress.nextLesson
                    val done = index in progress.completed
                    val available = index <= progress.nextLesson
                    val resumable = index in saved
                    val checkpoint = JourneyPlan.isCheckpoint(index)
                    Box(Modifier.fillMaxWidth().height(lessonHeight), contentAlignment = Alignment.Center) {

                        val dx = amplitude * journeyOffset(index.toDouble())
                        JourneyConnector(amplitude, step > 0, !checkpoint, index,
                            index - 1 in progress.completed, done)
                        Box(Modifier.offset(x = dx).size(90.dp, 88.dp), Alignment.Center) {
                            val interaction = if (current) remember { MutableInteractionSource() } else null
                            val idle = if (interaction != null) {
                                val pressed by interaction.collectIsPressedAsState()
                                val focused = LocalWindowInfo.current.isWindowFocused
                                rememberLessonIdle(focused && !still && !busy && !covered && !sections && !pressed &&
                                    selection == null && !activeOffscreen && !state.isScrollInProgress)
                            } else null
                            if (idle != null) ActiveLessonRing(idle)
                            val status = when {
                                resumable -> "In progress"
                                current -> "Up next"
                                done -> "Completed"
                                available -> "Available"
                                else -> "Locked"
                            }
                            val face = when {
                                current -> palette.primary
                                done -> palette.tertiaryContainer
                                else -> palette.surfaceVariant
                            }
                            val depthColor = if (current || done) {
                                androidx.compose.ui.graphics.lerp(face, Color.Black, .27f)
                            } else palette.outlineVariant
                            RaisedControl({ selection = index }, Modifier.size(72.dp, 64.dp).semantics {
                                contentDescription = "${if (checkpoint) "Revision checkpoint" else "Lesson"} ${index + 1}, $status"
                            }, !busy && !covered && !sections && available, face, depthColor,
                                RoundedCornerShape(if (checkpoint) 20.dp else 29.dp), 8.dp, interaction = interaction) {
                                val glyphMotion = if (idle == null) Modifier else Modifier.graphicsLayer {
                                    translationY = -2.dp.toPx() * idle.value
                                }
                                when {
                                    done -> Text("✓", fontSize = 26.sp, color = palette.onTertiaryContainer)
                                    checkpoint -> Text("⚑", glyphMotion, fontSize = 26.sp, color = if (current) palette.onPrimary else palette.outline)
                                    current || available -> LessonCompass(glyphMotion,
                                        if (current) palette.onPrimary else palette.onSurfaceVariant)
                                    else -> Canvas(Modifier.size(19.dp)) {
                                        val stroke = Stroke(2.dp.toPx())
                                        drawArc(palette.outline, 180f, 180f, false,
                                            Offset(size.width * .26f, size.height * .09f),
                                            Size(size.width * .48f, size.height * .55f), style = stroke)
                                        drawRoundRect(palette.outline, Offset(size.width * .14f, size.height * .41f),
                                            Size(size.width * .72f, size.height * .49f), CornerRadius(2.dp.toPx()), style = stroke)
                                    }
                                }
                            }
                            if (selection == index) {
                                LessonPopup(popupWidth, palette.primaryContainer, { selection = null }) {
                                    val title = JourneyPlan.sectionTitle(course, section)
                                    val label = if (checkpoint) "Revision checkpoint" else "Lesson ${step + 1}"
                                    Text("$title · $label",
                                        style = MaterialTheme.typography.titleMedium, color = palette.onPrimaryContainer)
                                    Box(contentAlignment = Alignment.Center) {
                                        val action = when {
                                            resumable -> "Resume lesson"
                                            checkpoint && done -> "Revise again"
                                            checkpoint -> "Start revision"
                                            done -> "Practice again"
                                            else -> "Start lesson"
                                        }
                                        Primary(action, {
                                            selection = null
                                            start(index)
                                        }, Modifier.fillMaxWidth(), !busy)
                                        if (current) LightningFlash(index, palette.onPrimary, Modifier.size(212.dp, 39.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
          }
          androidx.compose.animation.AnimatedVisibility(activeOffscreen && !sections, Modifier.align(Alignment.BottomEnd).padding(12.dp),
              enter = fadeIn(tween(if (still) 0 else 140)), exit = fadeOut(tween(if (still) 0 else 110))) {
              SmallFloatingActionButton(onClick = { scope.launch { scroll(activeItem) } },
                  modifier = Modifier.semantics { contentDescription = "Jump to current lesson" }) {
                  Text(if (activeAbove) "↑" else "↓", style = MaterialTheme.typography.titleLarge)
              }
          }
          androidx.compose.animation.AnimatedVisibility(sections,
              enter = fadeIn(tween(if (still) 0 else 160)) +
                  slideInVertically(tween(if (still) 0 else 160, easing = SlideEase)) { -it / 32 },
              exit = fadeOut(tween(if (still) 0 else 120))) {
              LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(12.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  item {
                      Panel { ActionRow("PDF bank", onClick = openBank) }
                  }
                  items(sectionCount) { section ->
                          val done = progress.completedIn(section)
                      Panel {
                          ActionRow("Section ${section + 1} · ${JourneyPlan.sectionTitle(course, section)}",
                              "$done/$lessonsPerSection") {
                              sections = false
                              scope.launch { scroll(section * rowsPerSection) }
                          }
                          LinearProgressIndicator(progress = { done.toFloat() / lessonsPerSection }, Modifier.fillMaxWidth().height(6.dp),
                              trackColor = palette.surfaceVariant, gapSize = 0.dp, drawStopIndicator = {})
                          if (section > activeSection) {
                              TextButton(enabled = !busy, onClick = {
                                  sections = false
                                  jump(section)
                              }, modifier = Modifier.align(Alignment.End)) {
                                  Text("Jump to section ${section + 1}")
                              }
                          }
                      }
                  }
              }
          }
        }
    }
    BackHandler(sections) { sections = false }
}

@Composable
internal fun LessonCompass(modifier: Modifier, color: Color) {
    Canvas(modifier.size(29.dp)) {
        val unit = size.width / 29f
        drawCircle(color.copy(alpha = .58f), 8.8f * unit, style = Stroke(1.5f * unit))
        val needle = Path().apply {
            moveTo(20f * unit, 8f * unit)
            lineTo(17f * unit, 17f * unit)
            lineTo(9f * unit, 21f * unit)
            lineTo(12f * unit, 12f * unit)
            close()
        }
        drawPath(needle, color)
        drawCircle(color, 1.6f * unit, Offset(24f * unit, 5f * unit))
    }
}

@Composable
internal fun rememberLessonIdle(enabled: Boolean): State<Float> {
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(enabled) {
        pulse.snapTo(0f)
        if (!enabled || coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        delay(2_400)
        while (isActive) {
            pulse.animateTo(1f, tween(180, easing = SlideEase))
            pulse.animateTo(0f, tween(240, easing = SlideEase))
            delay(3_800)
        }
    }
    return pulse.asState()
}

@Composable
private fun ActiveLessonRing(idle: State<Float>) {
    val palette = MaterialTheme.colorScheme
    Canvas(Modifier.size(86.dp, 78.dp).padding(2.dp)) {
        val radius = CornerRadius(31.dp.toPx())
        drawRoundRect(palette.background, cornerRadius = radius)
        drawRoundRect(palette.primary.copy(alpha = .42f), cornerRadius = radius, style = Stroke(3.dp.toPx()))
    }
    Canvas(Modifier.size(86.dp, 78.dp).graphicsLayer {
        val lift = idle.value
        scaleX = 1f + .055f * lift
        scaleY = scaleX
        alpha = .52f * lift
    }.padding(2.dp)) {
        drawRoundRect(palette.primary, cornerRadius = CornerRadius(31.dp.toPx()), style = Stroke(2.dp.toPx()))
    }
}

@Composable
private fun DisclosureArrow(expanded: Boolean, color: Color) {
    val still = LocalPrepSettings.current.reducedMotion
    val turn by animateFloatAsState(if (expanded) 180f else 0f,
        if (still) snap() else tween(160, easing = SlideEase), label = "Disclosure")
    Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = turn }) {
        val arrow = Path().apply {
            moveTo(size.width * .24f, size.height * .4f)
            lineTo(center.x, size.height * .64f)
            lineTo(size.width * .76f, size.height * .4f)
        }
        drawPath(arrow, color, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private const val JOURNEY_PHASE = kotlin.math.PI / 4
private fun journeyOffset(position: Double) = -kotlin.math.sin((position % 8) * JOURNEY_PHASE).toFloat()

@Composable
private fun JourneyConnector(
    amplitude: Dp, hasPrevious: Boolean, hasNext: Boolean, index: Int, previousDone: Boolean, done: Boolean
) {
    val palette = MaterialTheme.colorScheme
    val pending = palette.outline.copy(alpha = .5f)
    val reached = palette.primary.copy(alpha = .66f)
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val sign = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
        val scale = sign * amplitude.toPx()
        val half = size.height / 2
        val line = Stroke(2.5.dp.toPx())
        fun segment(start: Double, top: Float): Path {
            val end = start + .5
            fun x(position: Double) = size.width / 2 + scale * journeyOffset(position)
            fun handle(position: Double) = (-scale * JOURNEY_PHASE *
                kotlin.math.cos((position % 8) * JOURNEY_PHASE) / 6).toFloat()
            return Path().apply {
                moveTo(x(start), top)
                cubicTo(x(start) + handle(start), top + half / 3,
                    x(end) - handle(end), top + 2 * half / 3, x(end), top + half)
            }
        }
        val incoming = if (hasPrevious) segment(index - .5, 0f) else null
        val outgoing = if (hasNext) segment(index.toDouble(), half) else null
        onDrawBehind {
            incoming?.let { drawPath(it, if (previousDone) reached else pending, style = line) }
            outgoing?.let { drawPath(it, if (done) reached else pending, style = line) }
        }
    })
}

@Composable
private fun LessonPopup(width: Dp, face: Color, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    var pivot by remember { mutableStateOf(TransformOrigin(.5f, 0f)) }
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(gap, maxX)
                val below = anchorBounds.bottom - gap
                val above = anchorBounds.top - popupContentSize.height + gap
                val showBelow = below + popupContentSize.height + gap <= windowSize.height
                val y = (if (showBelow) below else above).coerceAtLeast(gap)
                val anchorX = (anchorBounds.center.x - x).toFloat() / popupContentSize.width.coerceAtLeast(1)
                val corner = (6f * gap / popupContentSize.width.coerceAtLeast(1)).coerceAtMost(.5f)
                pivot = TransformOrigin(anchorX.coerceIn(corner, 1f - corner), if (showBelow) 0f else 1f)
                return IntOffset(x, y)
            }
        }
    }
    val still = LocalPrepSettings.current.reducedMotion
    val enter = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(still) {
        if (still) enter.snapTo(1f) else enter.animateTo(1f, tween(160, easing = SlideEase))
    }
    Popup(position, dismiss, PopupProperties(focusable = true)) {
        Box(Modifier.width(width).graphicsLayer {
            alpha = enter.value
            transformOrigin = pivot
            scaleX = .96f + .04f * enter.value
            scaleY = scaleX
        }) {
            val below = pivot.pivotFractionY == 0f
            Surface(Modifier.fillMaxWidth().padding(top = if (below) 9.dp else 0.dp, bottom = if (below) 0.dp else 9.dp),
                color = face, shape = RoundedCornerShape(16.dp), shadowElevation = 5.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            }
            Canvas(Modifier.matchParentSize()) {
                val x = size.width * pivot.pivotFractionX
                val y = if (below) 9.dp.toPx() else size.height - 9.dp.toPx()
                val tip = if (below) 0f else size.height
                drawPath(Path().apply {
                    moveTo(x - 10.dp.toPx(), y)
                    lineTo(x, tip)
                    lineTo(x + 10.dp.toPx(), y)
                    close()
                }, face)
            }
        }
    }
}
