package org.dmatprep.practice

import android.app.Application
import android.os.SystemClock
import android.provider.Settings.Global
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dmatprep.practice.ai.Credentials
import org.dmatprep.practice.ai.Model
import org.dmatprep.practice.ai.Provider
import org.dmatprep.practice.ai.QuestionClient
import org.dmatprep.practice.ai.SearchCredentials
import org.dmatprep.practice.ai.Usage
import org.dmatprep.practice.data.Settings
import org.dmatprep.practice.data.Snapshot
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.Exam
import org.dmatprep.practice.domain.ExamItem
import org.dmatprep.practice.domain.ExamSection
import org.dmatprep.practice.domain.Generators
import org.dmatprep.practice.domain.JourneyPlan
import org.dmatprep.practice.domain.PracticeSession
import org.dmatprep.practice.domain.Question
import org.dmatprep.practice.domain.Response
import org.dmatprep.practice.engagement.BufferJob
import org.dmatprep.practice.engagement.LocalReminders
import org.dmatprep.practice.engagement.StudyWidget
import java.time.LocalDate
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

enum class Screen { NAME, KEY, HOME, STATS, SETTINGS, BANK, PRACTICE, DRAFT, EXAM, REVIEW }

class PrepViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PrepApplication
    val bank = app.bank

    var settings by mutableStateOf(app.settings.read())
        private set
    var screen by mutableStateOf(if (settings.onboarded) Screen.HOME else if (settings.name.isBlank()) Screen.NAME else Screen.KEY)
        private set
    var credential by mutableStateOf<Credentials?>(null)
        private set
    var searchCredential by mutableStateOf<SearchCredentials?>(null)
        private set
    var snapshot by mutableStateOf(Snapshot())
        private set
    var courseStats by mutableStateOf(Snapshot())
        private set
    var usage by mutableStateOf(Usage(0, 0))
        private set
    var bankCourse by mutableStateOf(Course.GENERAL)
        private set
    var practice by mutableStateOf<PracticeSession?>(null)
        private set
    var exam by mutableStateOf(app.exams.read())
        private set
    var seconds by mutableStateOf(0L)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var modelJob: Job? = null
    private var idleJob: Job? = null
    private var active = false
    private var enteredAt = 0L
    private var elapsed = 0L
    private var practiceOrigin = Screen.HOME
    private var settingsOrigin = Screen.HOME
    private var navigationVersion = 0L
    private var lastDay = LocalDate.now()
    private var examQuestionCache = emptyList<List<Question>>()
    private var cachedExamId: String? = null

    init {
        viewModelScope.launch {
            val (modelKey, searchKey) = withContext(Dispatchers.IO) { app.credentials.read() to app.credentials.readSearch() }
            credential = modelKey
            searchCredential = searchKey
            refresh()
            if (settings.onboarded) scheduleBackground()
        }
        viewModelScope.launch {
            while (true) {
                tick()
                if (active && lastDay != LocalDate.now()) {
                    lastDay = LocalDate.now()
                    refresh()
                }
                delay(250)
            }
        }
    }

    fun foreground(value: Boolean) {
        active = value
        if (value) {
            enteredAt = SystemClock.elapsedRealtime()
            queueIdle()
        } else {
            if (screen == Screen.EXAM) saveExamTime()
            elapsed = timeSpent()
            enteredAt = 0
            idleJob?.cancel()
        }
    }

    fun show(target: Screen) {
        if (screen == Screen.EXAM && target != Screen.EXAM) saveExamTime()
        if (target == Screen.SETTINGS && screen != Screen.SETTINGS) settingsOrigin = screen
        error = null
        navigationVersion++
        screen = target
        if (target == Screen.STATS || target == Screen.SETTINGS) viewModelScope.launch { refresh() }
        queueIdle()
    }

    fun closeSettings() = show(settingsOrigin)

    fun chooseCourse(course: Course) {
        updateSettings { it.copy(course = course) }
        show(Screen.HOME)
    }

    fun openBank(course: Course = Course.GENERAL) {
        bankCourse = course
        show(Screen.BANK)
    }

    fun name(value: String) {
        val name = value.trim().take(40)
        if (name.isBlank()) return
        updateSettings { it.copy(name = name) }
        show(Screen.KEY)
    }

    fun finishOnboarding() {
        modelJob?.cancel()
        updateSettings { it.copy(onboarded = true) }
        show(Screen.HOME)
    }

    fun updateSettings(update: (Settings) -> Settings) {
        settings = update(settings)
        app.settings.save(settings)
        if (settings.onboarded) scheduleBackground()
    }

    fun listModels(provider: Provider, key: String, result: (List<Model>?, String?) -> Unit) {
        modelJob?.cancel()
        modelJob = viewModelScope.launch {
            val response = runCatching { app.ai.models(provider, key.trim()) }
            coroutineContext.ensureActive()
            result(response.getOrNull(), response.exceptionOrNull()?.let(QuestionClient::message))
            if (credential?.provider == provider) usage = app.ai.usage(provider)
        }
    }

    fun saveKey(config: Credentials?, after: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    app.credentials.save(config)
                    if (config != null) app.ai.resetCooldown(config.provider)
                }
                credential = config
                usage = config?.let { app.ai.usage(it.provider) } ?: Usage(0, 0)
                scheduleBackground()
                after()
                queueIdle()
            } catch (failure: Exception) {
                coroutineContext.ensureActive()
                error = "Could not save the key."
            } finally {
                busy = false
            }
        }
    }

    fun cancelModelLookup() = modelJob?.cancel()

    fun saveSearchKey(config: SearchCredentials?, after: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { app.credentials.saveSearch(config) }
                searchCredential = config
                after()
                queueIdle()
            } catch (failure: Exception) {
                coroutineContext.ensureActive()
                error = "Could not save the search key."
            } finally {
                busy = false
            }
        }
    }

    fun startLesson(pathIndex: Int, official: List<Question>? = null) {
        if (busy) return
        val course = official?.firstOrNull()?.course ?: settings.course
        if (official == null && course == Course.GENERAL && credential == null) return
        val origin = navigationVersion
        busy = true
        viewModelScope.launch {
            try {
                val index = pathIndex.coerceAtLeast(0)
                val difficulty = app.progress.difficulty(course)
                var fallback: String? = null
                val questions = official ?: if (course == Course.GENERAL) {
                    val aiQuestions = app.ai.takeCached(2)
                    val pdf = bank.questions(Course.GENERAL)
                    val unavailable = credential?.provider?.let(app.ai::fallbackMessage)
                    if (unavailable != null || aiQuestions.isEmpty()) {
                        val source = if (aiQuestions.isEmpty()) "Using the PDF bank." else "Using cached questions and the PDF bank."
                        fallback = listOfNotNull(unavailable, source).joinToString(" ")
                    }
                    JourneyPlan.generalBookletQuestions(index, pdf, JourneyPlan.QUESTIONS_PER_LESSON - aiQuestions.size) +
                        aiQuestions
                } else {
                    withContext(Dispatchers.Default) {
                        JourneyPlan.coreQuestions(course, index, difficulty).map { question ->
                            Generators.question(course, question.difficulty, Random.nextLong(), question.lessonIndex)
                        }
                    }
                }
                if (navigationVersion != origin) return@launch
                if (screen != Screen.PRACTICE) practiceOrigin = screen
                val courseProgress = snapshot.progress(course)
                practice = PracticeSession(
                    course, questions, pathIndex, official != null, courseProgress.level, snapshot.streak,
                    sourceMessage = fallback, previousLessons = courseProgress.lessons
                )
                restartClock()
                show(Screen.PRACTICE)
            } finally {
                busy = false
            }
        }
    }

    fun practiceAnswer(values: List<String>) {
        val lesson = practice ?: return
        if (!lesson.checked) practice = lesson.copy(current = values)
    }

    fun checkPractice() {
        val lesson = practice ?: return
        if (busy || lesson.checked || lesson.current.count { it.isNotBlank() } != lesson.question.correct.size) return
        busy = true
        val response = Response(lesson.current, timeSpent())
        val correct = lesson.question.accepts(response.values)
        val answers = lesson.answers + response
        val rushes = answers.indices.drop((answers.size - 5).coerceAtLeast(0)).count { index ->
            val answer = answers[index]
            answer.time < rushThreshold(lesson.course) && !lesson.questions[index].accepts(answer.values)
        }
        val warning = if (!correct && response.time < rushThreshold(lesson.course)) when {
            rushes >= 4 -> "Pause before choosing. Rule out one option or check a step first."
            rushes >= 3 -> "Take a moment to check the details before you answer."
            rushes >= 2 -> "Slow down and read the full question before answering."
            else -> null
        } else null
        val combo = if (correct) lesson.combo + 1 else 0
        val result = lesson.copy(
            answers = answers, warning = warning, combo = combo,
            bestCombo = maxOf(lesson.bestCombo, combo), lostCombo = !correct && lesson.combo >= 2
        )
        practice = result.copy(comboBonus = lesson.comboBonus + (result.multiplier - 1) * 5)
        viewModelScope.launch {
            try {
                app.progress.record("${lesson.id}:${lesson.index}", lesson.question,
                    if (lesson.fromBank) "pdf" else "practice", response.time, correct)
                refresh()
            } finally {
                busy = false
            }
        }
    }

    fun nextPractice() {
        val lesson = practice ?: return
        if (busy || !lesson.checked || lesson.finished) return
        if (lesson.index < lesson.questions.lastIndex) {
            practice = lesson.copy(index = lesson.index + 1, current = emptyList(), warning = null, lostCombo = false)
            restartClock()
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                if (!lesson.fromBank) app.progress.finishLesson(lesson.id, lesson.course, lesson.xp, lesson.pathIndex)
                refresh()
                practice = lesson.copy(finished = true)
            } finally {
                busy = false
            }
        }
    }

    fun continuePractice() {
        val lesson = practice ?: return
        if (!busy && lesson.finished && !lesson.fromBank) startLesson(snapshot.progress(lesson.course).lessons)
    }

    fun exitPractice() {
        if (busy) return
        practice = null
        show(practiceOrigin)
    }

    fun startExam(course: Course?) {
        if (busy) return
        val origin = navigationVersion
        busy = true
        viewModelScope.launch {
            try {
                val draft = withContext(Dispatchers.Default) {
                    val courses = course?.let(::listOf) ?: listOf(Course.FIGURES, Course.MATH, Course.LATIN, Course.GENERAL)
                    Exam(courses.map { key ->
                        if (key == Course.GENERAL) {
                            ExamSection(key, bank.questions(key).map { ExamItem(it.id) }, 90 * 60_000L)
                        } else {
                            val minimum = if (key == Course.LATIN) 1 else 0
                            val exercises = bank.sets(key).filterNot { it.title.contains("example", ignoreCase = true) }
                                .flatMap { it.questions }.map { ExamItem(it.id) }.take(20)
                            val additional = List(20 - exercises.size) { index ->
                                ExamItem("generated", (index / 3).coerceAtLeast(minimum), Random.nextLong())
                            }
                            ExamSection(key, exercises + additional, 25 * 60_000L)
                        }
                    })
                }
                if (navigationVersion != origin) return@launch
                prepareExamQuestions(draft)
                if (navigationVersion != origin) return@launch
                persistExam(withDeadline(draft))
                restartClock()
                show(Screen.EXAM)
            } finally {
                busy = false
            }
        }
    }

    fun resumeExam() {
        if (busy) return
        val existing = exam ?: return
        if (existing.shouldAutoSubmit(existing.remaining())) {
            submitSection()
            return
        }
        val origin = navigationVersion
        busy = true
        viewModelScope.launch {
            try {
                prepareExamQuestions(existing)
                if (navigationVersion != origin) return@launch
                restartClock()
                show(if (existing.finished) Screen.REVIEW else Screen.EXAM)
            } finally {
                busy = false
            }
            tick()
        }
    }

    fun examAnswer(values: List<String>) {
        val current = exam ?: return
        if (busy || current.finished || current.onBreak || current.remaining() <= 0L) return
        val previous = current.responses[current.key()]?.time ?: 0
        persistExam(current.copy(responses = current.responses + (current.key() to Response(values, previous))))
    }

    fun examMove(index: Int) {
        val current = exam ?: return
        if (busy || current.finished || current.onBreak || current.remaining() <= 0L || index !in current.current.items.indices) return
        saveExamTime()
        persistExam(checkNotNull(exam).copy(index = index))
        restartClock()
    }

    fun submitSection() {
        val before = exam ?: return
        if (busy || before.finished || before.onBreak || before.awaitingSection) return
        val inExam = screen == Screen.EXAM
        if (inExam) saveExamTime()
        val current = checkNotNull(exam)
        busy = true
        viewModelScope.launch {
            try {
                prepareExamQuestions(current)
                examQuestions(current.section).forEachIndexed { index, question ->
                    val response = current.responses[current.key(current.section, index)] ?: return@forEachIndexed
                    if (response.values.none { it.isNotBlank() }) return@forEachIndexed
                    app.progress.record("${current.id}:${current.key(current.section, index)}",
                        question, "draft", response.time, question.accepts(response.values))
                }
                val next = current.sections.getOrNull(current.section + 1)
                when {
                    next == null -> {
                        persistExam(current.copy(finished = true))
                        if (screen == Screen.EXAM) show(Screen.REVIEW)
                    }
                    next.course == Course.GENERAL -> {
                        val start = System.currentTimeMillis()
                        persistExam(current.copy(section = current.section + 1, index = 0,
                            breakStart = start, breakEnd = start + 30 * 60_000L))
                    }
                    else -> persistExam(current.copy(section = current.section + 1, index = 0, deadline = 0, monotonicDeadline = 0))
                }
                restartClock()
                refresh()
            } finally {
                busy = false
            }
        }
    }

    fun finishBreak() {
        val current = exam ?: return
        if (!current.onBreak || System.currentTimeMillis() < current.breakEnd) return
        persistExam(withDeadline(current.copy(breakStart = 0, breakEnd = 0)))
        restartClock()
    }

    fun startNextSection() {
        val current = exam ?: return
        if (!current.awaitingSection) return
        persistExam(withDeadline(current))
        restartClock()
    }

    fun examQuestions(section: Int): List<Question> = examQuestionCache[section]

    private suspend fun prepareExamQuestions(exam: Exam) {
        if (cachedExamId == exam.id) return
        examQuestionCache = withContext(Dispatchers.Default) {
            exam.sections.map { section ->
                section.items.map { item ->
                    if (item.source == "generated") Generators.question(section.course, item.difficulty, item.seed)
                    else bank.get(item.source)
                }
            }
        }
        cachedExamId = exam.id
    }

    private fun persistExam(value: Exam) {
        exam = value
        app.exams.save(value)
        seconds = (value.remaining() + 999) / 1000
    }

    private fun saveExamTime() {
        val current = exam ?: return
        if (current.finished || current.onBreak || current.awaitingSection) return
        val response = current.responses[current.key()] ?: Response(emptyList(), 0)
        persistExam(current.copy(responses = current.responses + (current.key() to response.copy(time = response.time + timeSpent()))))
        restartClock()
    }

    private fun withDeadline(exam: Exam): Exam = exam.copy(
        deadline = System.currentTimeMillis() + exam.current.duration,
        monotonicDeadline = SystemClock.elapsedRealtime() + exam.current.duration,
        bootCount = bootCount()
    )

    private fun bootCount() = Global.getInt(app.contentResolver, Global.BOOT_COUNT, -1)

    private fun Exam.remaining(): Long = remaining(System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount())

    private fun tick() {
        val current = exam ?: return
        val remaining = current.remaining()
        seconds = (remaining + 999) / 1000
        if (current.shouldAutoSubmit(remaining)) submitSection()
    }

    private fun restartClock() {
        elapsed = 0L
        enteredAt = if (active) SystemClock.elapsedRealtime() else 0L
    }

    private fun timeSpent(): Long = elapsed + if (enteredAt == 0L) 0L else SystemClock.elapsedRealtime() - enteredAt

    private fun rushThreshold(course: Course): Long = when (course) {
        Course.FIGURES, Course.LATIN -> 2_400L
        Course.MATH -> 3_400L
        Course.GENERAL -> 4_500L
    }

    private suspend fun refresh() {
        snapshot = app.progress.snapshot()
        courseStats = app.progress.snapshot(settings.course)
        credential?.let { usage = app.ai.usage(it.provider) }
        StudyWidget.publish(app, snapshot)
    }

    private fun scheduleBackground() {
        LocalReminders.schedule(app, settings)
        BufferJob.schedule(app, credential != null)
    }

    private fun queueIdle() {
        idleJob?.cancel()
        if (!active || credential == null || screen !in listOf(Screen.HOME, Screen.BANK, Screen.STATS)) return
        idleJob = viewModelScope.launch {
            delay(12_000)
            app.ai.buffer()
            credential?.let { usage = app.ai.usage(it.provider) }
        }
    }
}
