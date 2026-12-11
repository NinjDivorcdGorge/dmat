package org.dmatprep.practice

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings.Global
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dmatprep.practice.ai.ChatAttachment
import org.dmatprep.practice.ai.ChatMessage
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
import org.dmatprep.practice.domain.QuestionRef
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

enum class Screen { NAME, KEY, HOME, STATS, SETTINGS, CHAT, BANK, PRACTICE, DRAFT, EXAM, REVIEW }

class PrepViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PrepApplication
    val bank = app.bank

    var settings by mutableStateOf(app.settings.read())
        private set
    var screen by mutableStateOf(if (settings.onboarded) Screen.HOME else if (settings.name.isBlank()) Screen.NAME else Screen.KEY)
        private set
    var savedModels by mutableStateOf<List<Credentials>>(emptyList())
        private set
    val credential get() = savedModels.firstOrNull()
    internal var chatMessages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var chatBusy by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var chatInput by mutableStateOf("")
    internal var chatAttachments by mutableStateOf<List<ChatAttachment>>(emptyList())
        private set
    var readingAttachment by mutableStateOf(false)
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
    var savedLessons by mutableStateOf(app.lessons.saved(settings.course))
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
    private var chatOrigin = Screen.HOME
    private var openChatAfterOnboarding = false
    private var navigationVersion = 0L
    private var lastDay = LocalDate.now()
    private var examQuestionCache = emptyList<List<Question>>()
    private var cachedExamId: String? = null

    init {
        viewModelScope.launch {
            val (models, searchKey, history) = withContext(Dispatchers.IO) {
                Triple(app.credentials.readModels(), app.credentials.readSearch(), app.chats.read())
            }
            chatMessages = history
            savedModels = models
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
            practice?.let { app.lessons.save(it, elapsed) }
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

    fun openChat() {
        if (!settings.onboarded) {
            openChatAfterOnboarding = true
            return
        }
        if (screen != Screen.CHAT) {
            chatOrigin = if (screen == Screen.SETTINGS || screen == Screen.PRACTICE || screen == Screen.EXAM) Screen.HOME else screen
            show(Screen.CHAT)
        }
    }

    fun closeChat() = show(chatOrigin)

    fun attachToChat(uris: List<Uri>) {
        val available = 3 - chatAttachments.size
        if (chatBusy || readingAttachment || available == 0 || uris.isEmpty()) return
        readingAttachment = true
        chatError = if (uris.size > available) "Up to three attachments per message." else null
        viewModelScope.launch {
            try {
                for (uri in uris.take(available)) {
                    try {
                        chatAttachments = chatAttachments + ChatAttachment.read(app, uri)
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (failure: Exception) {
                        chatError = if (failure is IllegalArgumentException) failure.message else "Could not read the attachment."
                    }
                }
            } finally {
                readingAttachment = false
            }
        }
    }

    internal fun removeChatAttachment(attachment: ChatAttachment) {
        if (!chatBusy) chatAttachments = chatAttachments - attachment
    }

    fun sendChat() {
        val config = credential ?: return
        val text = chatInput.trim().take(4000)
        val files = chatAttachments
        if (chatBusy || readingAttachment || (text.isEmpty() && files.isEmpty())) return
        chatBusy = true
        chatError = null
        val question = text.ifEmpty { "Help me understand the attached material." }
        val sent = chatMessages + ChatMessage(question, files = files.map { it.name })
        chatMessages = sent
        chatInput = ""
        viewModelScope.launch {
            try {
                val reply = app.ai.chat(config, sent, files)
                chatMessages = (sent + ChatMessage(reply, config.model)).takeLast(60)
                chatAttachments = emptyList()
                app.chats.save(chatMessages)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                chatMessages = sent.dropLast(1)
                chatInput = text
                chatError = when {
                    files.any { it.image } && QuestionClient.message(failure) == "The provider could not complete the request." ->
                        "This model may not accept images. Switch models or remove the image."
                    failure is org.json.JSONException || failure.message == "Empty chat reply" -> "The model returned no chat reply."
                    else -> QuestionClient.message(failure)
                }
            } finally {
                chatBusy = false
                if (credential?.provider == config.provider) usage = app.ai.usage(config.provider)
            }
        }
    }

    fun clearChat() {
        if (chatBusy || readingAttachment) return
        chatMessages = emptyList()
        chatAttachments = emptyList()
        chatError = null
        chatInput = ""
        app.chats.save(chatMessages)
    }

    fun chooseCourse(course: Course) {
        updateSettings { it.copy(course = course) }
        savedLessons = app.lessons.saved(course)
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
        if (openChatAfterOnboarding) {
            openChatAfterOnboarding = false
            openChat()
        }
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

    fun selectModel(config: Credentials) {
        if (config != credential) updateModels(config, resetCooldown = false) {}
    }

    fun saveKey(config: Credentials?, after: () -> Unit) = updateModels(config, resetCooldown = true, after)

    private fun updateModels(config: Credentials?, resetCooldown: Boolean, after: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                savedModels = withContext(Dispatchers.IO) {
                    val models = app.credentials.save(config)
                    if (config != null && resetCooldown) app.ai.resetCooldown(config.provider)
                    models
                }
                usage = credential?.let { app.ai.usage(it.provider) } ?: Usage(0, 0)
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

    fun jumpToSection(course: Course, section: Int) {
        if (busy || screen != Screen.HOME || settings.course != course) return
        if (course == Course.GENERAL && credential == null) return
        val progress = snapshot.progress(course)
        if (section !in JourneyPlan.sectionIndex(progress.nextLesson) + 1 until JourneyPlan.visibleSections(progress.nextLesson)) return
        val target = section * JourneyPlan.LESSONS_PER_SECTION
        app.lessons.jump(course, target)
        snapshot = snapshot.copy(courses = snapshot.courses + (course to progress.copy(sectionStart = target)))
    }

    fun startLesson(pathIndex: Int, official: List<Question>? = null) {
        if (busy) return
        val course = official?.firstOrNull()?.course ?: settings.course
        if (official == null && course == Course.GENERAL && credential == null) return
        val courseProgress = snapshot.progress(course)
        if (official == null && pathIndex !in 0..courseProgress.nextLesson) return
        val origin = navigationVersion
        busy = true
        viewModelScope.launch {
            try {
                val restored = if (official == null) withContext(Dispatchers.Default) {
                    app.lessons.restore(course, pathIndex) { ref -> practiceQuestion(course, ref) }
                } else null
                val (lesson, savedTime) = restored ?: (
                    createPractice(course, pathIndex, official, pathIndex !in courseProgress.completed) to 0L
                )
                if (navigationVersion != origin) return@launch
                if (lesson.checked) {
                    recordPractice(lesson)
                    refresh()
                }
                if (navigationVersion != origin) return@launch
                if (screen != Screen.PRACTICE) practiceOrigin = screen
                practice = lesson
                restartClock()
                elapsed = savedTime
                app.lessons.save(lesson, elapsed)
                savedLessons = app.lessons.saved(settings.course)
                show(Screen.PRACTICE)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                if (navigationVersion == origin) error = "Could not open this lesson."
            } finally {
                busy = false
            }
        }
    }

    private suspend fun createPractice(
        course: Course, pathIndex: Int, official: List<Question>?, firstCompletion: Boolean
    ): PracticeSession {
        var fallback: String? = null
        val refs: List<QuestionRef>
        val questions = when {
            official != null -> {
                refs = emptyList()
                official
            }
            course == Course.GENERAL -> {
                val cached = app.ai.takeCached(2)
                val unavailable = credential?.provider?.let(app.ai::fallbackMessage)
                if (unavailable != null || cached.size < 2) {
                    val source = if (cached.isEmpty()) "Using the PDF bank." else "Using cached questions and the PDF bank."
                    fallback = listOfNotNull(unavailable, source).joinToString(" ")
                }
                val bankQuestions = JourneyPlan.generalBookletQuestions(
                    pathIndex, bank.questions(course), JourneyPlan.QUESTIONS_PER_LESSON - cached.size)
                (bankQuestions + cached).also { refs = it.map { question -> QuestionRef(question.id) } }
            }
            else -> {
                refs = JourneyPlan.coreQuestions(course, pathIndex, app.progress.difficulty(course)).map {
                    QuestionRef("generated", it.difficulty, Random.nextLong(), it.lessonIndex)
                }
                withContext(Dispatchers.Default) { refs.map { practiceQuestion(course, it) } }
            }
        }
        return PracticeSession(course, questions, pathIndex, official != null,
            snapshot.progress(course).level, snapshot.streak, sourceMessage = fallback,
            firstCompletion = firstCompletion, questionRefs = refs)
    }

    private suspend fun practiceQuestion(course: Course, ref: QuestionRef): Question = when {
        ref.source == "generated" -> Generators.question(course, ref.difficulty, ref.seed, ref.lesson)
        ref.source.startsWith("ai-") -> app.ai.cachedQuestion(ref.source)
        else -> bank.get(ref.source)
    }

    private suspend fun recordPractice(lesson: PracticeSession) {
        val response = lesson.answers[lesson.index]
        app.progress.record("${lesson.id}:${lesson.index}", lesson.question,
            if (lesson.fromBank) "pdf" else "practice", response.time, lesson.question.accepts(response.values))
    }

    fun practiceAnswer(values: List<String>) {
        val lesson = practice ?: return
        if (busy || lesson.checked || lesson.current == values) return
        val updated = lesson.copy(current = values)
        practice = updated
        if (!updated.question.requiresNumericInput && updated.hasCompleteAnswer) checkPractice()
        else app.lessons.save(updated, timeSpent())
    }

    fun checkPractice() {
        val lesson = practice ?: return
        if (busy || lesson.checked || !lesson.hasCompleteAnswer) return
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
        val checked = result.copy(comboBonus = lesson.comboBonus + (result.multiplier - 1) * 5)
        practice = checked
        app.lessons.save(checked, response.time)
        viewModelScope.launch {
            try {
                recordPractice(checked)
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
            val next = lesson.copy(index = lesson.index + 1, current = emptyList(), warning = null, lostCombo = false)
            practice = next
            restartClock()
            app.lessons.save(next, 0)
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                if (!lesson.fromBank) app.progress.finishLesson(lesson.id, lesson.course, lesson.xp, lesson.pathIndex)
                refresh()
                app.lessons.clear(lesson)
                savedLessons = app.lessons.saved(settings.course)
                practice = lesson.copy(finished = true)
            } finally {
                busy = false
            }
        }
    }

    fun continuePractice() {
        val lesson = practice ?: return
        if (!busy && lesson.finished && !lesson.fromBank) startLesson(snapshot.progress(lesson.course).nextLesson)
    }

    fun exitPractice() {
        if (busy) return
        practice?.let { app.lessons.save(it, timeSpent()) }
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
                            ExamSection(key, bank.questions(key).map { QuestionRef(it.id) }, 90 * 60_000L)
                        } else {
                            val minimum = if (key == Course.LATIN) 1 else 0
                            val exercises = bank.sets(key).filterNot { it.title.contains("example", ignoreCase = true) }
                                .flatMap { it.questions }.map { QuestionRef(it.id) }.take(20)
                            val additional = List(20 - exercises.size) { index ->
                                QuestionRef("generated", (index / 3).coerceAtLeast(minimum), Random.nextLong())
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
        val progress = app.progress.snapshot()
        val starts = app.lessons.starts()
        snapshot = progress.copy(courses = progress.courses.mapValues { (course, state) ->
            state.copy(sectionStart = starts.getValue(course))
        })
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
