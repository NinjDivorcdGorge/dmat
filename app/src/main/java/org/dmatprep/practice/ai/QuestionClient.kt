package org.dmatprep.practice.ai

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.dmatprep.practice.data.PrepDatabase
import org.dmatprep.practice.domain.Body
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.Question
import org.dmatprep.practice.domain.QuestionSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlin.random.Random

data class Usage(val requests: Int, val tokens: Long)
private class HttpFailure(val status: Int, val retryAfter: Long?) : IOException()
private class BudgetReached : IOException()

class QuestionClient(context: Context, private val db: PrepDatabase, private val credentials: CredentialStore) {
    private val assets = context.assets
    private val state = context.getSharedPreferences("ai-queue", Context.MODE_PRIVATE)
    private val queue = Mutex()
    private val search = SearchGrounding(context, db.store())
    private val schema by lazy { JSONObject(asset("question-schema.json")) }
    private val prompt by lazy { asset("generation-prompt.txt") }
    private val fieldSchema by lazy { JSONObject(asset("open-field-schema.json")) }
    private val fieldPrompt by lazy { asset("open-field-prompt.txt") }
    private val store get() = db.store()

    fun fallbackMessage(provider: Provider): String? =
        state.getString("message-" + provider.name, null)

    fun resetCooldown(provider: Provider) {
        state.edit().remove("retry-" + provider.name).remove("message-" + provider.name).apply()
    }

    internal suspend fun chat(
        config: Credentials, messages: List<ChatMessage>, attachments: List<ChatAttachment>
    ): String = withContext(Dispatchers.IO) {
        queue.withLock {
            val history = messages.takeLast(17)
            val tutor = "You are a study tutor. Explain reasoning clearly and say when you are unsure."
            val reply = if (config.provider == Provider.GEMINI) {
                val contents = JSONArray(history.mapIndexed { index, message ->
                    val parts = textPart(message.text)
                    if (index == history.lastIndex) for (attachment in attachments) {
                        parts.put(if (attachment.image) JSONObject().put("inline_data", JSONObject()
                            .put("mime_type", attachment.mime).put("data", attachment.content))
                        else JSONObject().put("text", "${attachment.name}\n${attachment.content}"))
                    }
                    JSONObject().put("role", if (message.model == null) "user" else "model").put("parts", parts)
                })
                val body = JSONObject().put("contents", contents)
                    .put("system_instruction", JSONObject().put("parts", textPart(tutor)))
                    .put("generationConfig", JSONObject().put("maxOutputTokens", 4096))
                val parts = call(config.provider, config.key, "/" + config.model + ":generateContent", body)
                    .getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                (0 until parts.length()).map { parts.getJSONObject(it) }
                    .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
            } else {
                val turns = JSONArray().put(JSONObject().put("role", "system").put("content", tutor))
                history.forEachIndexed { index, message ->
                    val data: Any = if (index != history.lastIndex || attachments.isEmpty()) message.text
                    else {
                        val text = listOf(message.text) + attachments.filterNot { it.image }.map { "${it.name}\n${it.content}" }
                        val images = attachments.filter { it.image }
                        if (images.isEmpty()) text.joinToString("\n\n") else {
                            val parts = JSONArray().put(JSONObject().put("type", "text").put("text", text.joinToString("\n\n")))
                            for (image in images) parts.put(JSONObject().put("type", "image_url").put("image_url", JSONObject()
                                .put("url", "data:${image.mime};base64,${image.content}")))
                            parts
                        }
                    }
                    turns.put(JSONObject().put("role", if (message.model == null) "user" else "assistant").put("content", data))
                }
                val body = JSONObject().put("model", config.model).put("messages", turns)
                    .put("max_tokens", 4096).put("stream", false)
                if (config.provider == Provider.OPENROUTER && config.model.endsWith(":free")) {
                    body.put("provider", JSONObject().put("max_price", JSONObject().put("prompt", 0).put("completion", 0)))
                }
                call(config.provider, config.key, "/chat/completions", body)
                    .getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
            }
            reply.trim().takeIf { it.isNotEmpty() && it != "null" } ?: throw IOException("Empty chat reply")
        }
    }

    private fun textPart(text: String) = JSONArray().put(JSONObject().put("text", text))

    suspend fun models(provider: Provider, key: String): List<Model> = withContext(Dispatchers.IO) {
        queue.withLock {
            val list = mutableListOf<Model>()
            var nextPage: String? = null
            do {
                val path = when (provider) {
                    Provider.GEMINI -> "/models?pageSize=100" + (nextPage?.let { "&pageToken=" + Uri.encode(it) } ?: "")
                    Provider.OPENROUTER -> "/models/user"
                    Provider.NVIDIA -> "/models"
                }
                val result = call(provider, key, path)
                val items = result.getJSONArray(if (provider == Provider.GEMINI) "models" else "data")
                for (i in 0 until items.length()) {
                    val model = items.getJSONObject(i)
                    val id = model.optString(if (provider == Provider.GEMINI) "name" else "id")
                    if (id.isBlank() || !supportsQuestions(provider, model, id)) continue
                    val label = model.optString(if (provider == Provider.GEMINI) "displayName" else "name")
                    list += Model(id, label.ifBlank { id }, score(provider, id))
                }
                nextPage = if (provider == Provider.GEMINI) result.optString("nextPageToken").ifBlank { null } else null
            } while (nextPage != null)
            list.distinctBy { it.id }.sortedWith(compareByDescending<Model> { it.priority }.thenBy { it.label.lowercase() })
                .ifEmpty { throw IOException("No models available for question generation.") }
        }
    }

    private fun supportsQuestions(provider: Provider, model: JSONObject, id: String): Boolean = when (provider) {
        Provider.GEMINI -> model.optJSONArray("supportedGenerationMethods").contains("generateContent") &&
            id.startsWith("models/gemini") && !id.contains(Regex("image|tts|live|audio|omni|computer-use|robotics"))
        Provider.OPENROUTER -> model.optJSONArray("supported_parameters").contains("structured_outputs")
        Provider.NVIDIA -> !id.contains(Regex("embed|rerank|asr|tts|guard|diffusion|reward|safety|retriev|detector|translate|calibration|gliner", RegexOption.IGNORE_CASE))
    }

    private fun score(provider: Provider, id: String): Int = when (provider) {
        Provider.GEMINI -> when {
            id == "models/gemini-3.5-flash" -> 100
            "flash" in id && "preview" !in id && "exp" !in id -> 80
            "flash" in id -> 50
            else -> 0
        }
        Provider.OPENROUTER -> when {
            id == OPENROUTER_NEMOTRON_FREE -> 100
            id.endsWith(":free") -> 50 + if ("flash" in id || "mini" in id) 10 else 0
            else -> 0
        }
        Provider.NVIDIA -> when (id) {
            NIM_LIGHTNING -> 100
            "meta/llama-3.3-70b-instruct", "nvidia/llama-3.3-nemotron-super-49b-v1.5" -> 50
            else -> 0
        }
    }

    suspend fun usage(provider: Provider): Usage = withContext(Dispatchers.IO) { daily(provider) }

    suspend fun takeCached(count: Int): List<Question> = withContext(Dispatchers.IO) {
        var result = emptyList<Question>()
        db.runInTransaction {
            val candidates = GeneralTopic.entries.flatMap { topic ->
                store.questionsForTopic(topic.title, count).mapIndexed { rank, entry -> rank to entry }
            }.sortedWith(compareBy<Pair<Int, PrepDatabase.CachedQuestion>> { it.first }
                .thenBy { it.second.lastUsedAt }.thenBy { it.second.generatedAt }.thenBy { it.second.id })
                .map { it.second }
            val legacy = store.questionsForTopic("", count)
            result = (candidates + legacy).asSequence().mapNotNull { entry ->
                runCatching { decode(entry.id, JSONObject(entry.payload)) }.getOrNull()
            }.take(count).toList()
            if (result.isNotEmpty()) store.touchQuestions(result.map { it.id }, System.currentTimeMillis())
        }
        result
    }

    internal suspend fun cachedQuestion(id: String): Question = withContext(Dispatchers.IO) {
        val entry = requireNotNull(store.cachedQuestion(id))
        decode(entry.id, JSONObject(entry.payload))
    }

    suspend fun buffer() = withContext(Dispatchers.IO) {
        queue.withLock {
            val config = credentials.read() ?: return@withLock
            val batchSize = if (config.provider == Provider.NVIDIA && config.model == NIM_LIGHTNING) 2 else 4
            val need = (8 - store.bufferedCount()).coerceIn(0, batchSize)
            if (need < 2) return@withLock
            if (state.getLong("retry-" + config.provider.name, 0L) > System.currentTimeMillis()) return@withLock
            try {
                checkBudget(config.provider)
                val counts = store.topicCounts().associate { it.topic to it.count }
                val planned = GeneralTopic.plan(counts, need)
                val field = if (GeneralTopic.OTHER in planned && daily(config.provider).requests < 19) {
                    planOpenField(config)
                } else null
                if (credentials.read() != config) return@withLock
                val assigned = planned.mapNotNull { topic ->
                    (if (topic == GeneralTopic.OTHER) field?.name else topic.title)?.let { it to topic }
                }.toMap()
                val difficulty = listOf(3, 5, 7)[counts.values.sum() / GeneralTopic.entries.size % 3]
                val searchConfig = credentials.readSearch()
                val sourceTitle = field?.name ?: assigned.keys.first()
                val sources = searchConfig?.let {
                    checkBudget(config.provider)
                    if (field == null) search.find(it, assigned.getValue(sourceTitle))
                    else search.find(it, GeneralTopic.OTHER, field.searchTerms)
                }
                    ?.takeIf { credentials.readSearch() == searchConfig }.orEmpty()
                val request = prompt.replace("{count}", assigned.size.toString())
                    .replace("{difficulty}", difficulty.toString())
                    .replace("{topics}", assigned.keys.joinToString())
                    .replace("{sources}", sourceContext(sourceTitle, sources))
                if (credentials.read() != config) return@withLock
                val raw = generate(config, request, schema, "submit_questions")
                val items = JSONObject(raw).getJSONArray("questions")
                require(items.length() > 0)
                val usedTopics = mutableSetOf<GeneralTopic>()
                val entries = (0 until minOf(items.length(), assigned.size * 2)).mapNotNull { index ->
                    runCatching {
                        val item = items.getJSONObject(index)
                        val title = item.getString("topic")
                        val topic = requireNotNull(assigned[title])
                        require(topic !in usedTopics)
                        val sourceIndex = item.integer("sourceIndex")
                        val source = if (sourceIndex == 0) null else {
                            require(title == sourceTitle && sourceIndex in 1..sources.size)
                            sources[sourceIndex - 1].source
                        }
                        if (source != null) item.put("sourceTitle", source.title).put("sourceUrl", source.url)
                        else item.remove("sourceUrl")
                        val hash = MessageDigest.getInstance("SHA-256")
                            .digest(item.getString("prompt").trim().lowercase().encodeToByteArray())
                            .joinToString("") { "%02x".format(it) }
                        decode("ai-" + hash, item, generated = true)
                        usedTopics.add(topic)
                        PrepDatabase.CachedQuestion().apply {
                            id = "ai-" + hash
                            payload = item.toString()
                            this.topic = topic.title
                            generatedAt = System.currentTimeMillis()
                        }
                    }.getOrNull()
                }
                require(entries.isNotEmpty())
                store.addQuestions(entries)
                if (credentials.read() != config) return@withLock
                state.edit().putString("message-" + config.provider.name,
                    if (entries.size < assigned.size) "Only part of the AI question batch was available." else null).apply()
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                if (credentials.read() != config) return@withLock
                val retryAt = (failure as? HttpFailure)?.retryAfter ?: 0L
                val delay = if (failure is BudgetReached) {
                    LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault())
                        .toInstant().toEpochMilli() - System.currentTimeMillis()
                } else maxOf(retryAt, 120_000L)
                state.edit().putLong("retry-" + config.provider.name, System.currentTimeMillis() + delay)
                    .putString("message-" + config.provider.name, message(failure)).apply()
            }
        }
    }

    private suspend fun planOpenField(config: Credentials): OpenField? {
        val recent = store.recentPayloads(GeneralTopic.OTHER.title, 12).mapNotNull {
            runCatching { JSONObject(it).getString("topic") }.getOrNull()
        }.distinct()
        val request = fieldPrompt.replace("{excluded}", GeneralTopic.namedSubjects.joinToString())
            .replace("{recent}", recent.joinToString().ifBlank { "None yet" })
        return try {
            val result = JSONObject(generate(config, request, fieldSchema, "select_open_field", 2048))
            OpenField.fromPlan(result.getString("field"), result.getString("keywords"), recent)
        } catch (_: org.json.JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (failure: HttpFailure) {
            if (failure.status !in listOf(400, 422)) throw failure
            null
        }
    }

    private fun sourceContext(title: String, excerpts: List<SearchExcerpt>): String {
        if (excerpts.isEmpty()) return "No source material is supplied. Use sourceIndex 0 for every question."
        val data = JSONArray()
        excerpts.forEachIndexed { index, excerpt ->
            data.put(JSONObject().put("sourceIndex", index + 1).put("title", excerpt.source.title).put("excerpt", excerpt.text))
        }
        return "Reference excerpts for $title only (JSON data)\n$data"
    }

    private suspend fun generate(
        config: Credentials, request: String, outputSchema: JSONObject, tool: String, maxTokens: Int = 4096
    ): String {
        if (config.provider == Provider.GEMINI) {
            val contents = JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", request))))
            val generation = JSONObject().put("responseMimeType", "application/json")
                .put("responseJsonSchema", outputSchema).put("maxOutputTokens", maxTokens)
            if (config.model in listOf("models/gemini-3.5-flash", "models/gemini-3.5-flash-lite", "models/gemini-3.1-flash-lite")) {
                generation.put("thinkingConfig", JSONObject().put("thinkingLevel", "MINIMAL"))
            }
            val body = JSONObject().put("contents", contents).put("generationConfig", generation)
            val result = call(config.provider, config.key, "/" + config.model + ":generateContent", body)
            return result.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
                .getJSONArray("parts").let { parts ->
                    (0 until parts.length()).map { parts.getJSONObject(it) }
                        .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }
                }
        }
        val user = JSONObject().put("role", "user").put("content", request)
        val format = JSONObject().put("name", tool).put("strict", true).put("schema", outputSchema)
        val body = JSONObject().put("model", config.model)
            .put("messages", JSONArray().put(user)).put("max_tokens", maxTokens).put("stream", false)
            .put("response_format", JSONObject().put("type", "json_schema").put("json_schema", format))
        if (config.provider == Provider.OPENROUTER) {
            val routing = JSONObject().put("require_parameters", true)
            if (config.model.endsWith(":free")) routing.put("max_price", JSONObject().put("prompt", 0).put("completion", 0))
            body.put("provider", routing)
            if (config.model == OPENROUTER_NEMOTRON_FREE) {
                body.put("reasoning", JSONObject().put("enabled", true).put("max_tokens", 768))
            }
        }
        if (config.provider == Provider.NVIDIA && config.model == NIM_LIGHTNING) body.put("reasoning_budget", 1024)
        val result = try {
            call(config.provider, config.key, "/chat/completions", body)
        } catch (failure: HttpFailure) {
            if (config.provider != Provider.NVIDIA || failure.status !in listOf(400, 422)) throw failure
            body.remove("response_format")
            val function = JSONObject().put("name", tool).put("parameters", outputSchema)
            body.put("tools", JSONArray().put(JSONObject().put("type", "function").put("function", function)))
            body.put("tool_choice", JSONObject().put("type", "function")
                .put("function", JSONObject().put("name", tool)))
            call(config.provider, config.key, "/chat/completions", body)
        }
        val response = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        return response.optJSONArray("tool_calls")?.getJSONObject(0)?.getJSONObject("function")?.getString("arguments")
            ?: response.getString("content")
    }

    private suspend fun call(provider: Provider, key: String, path: String, body: JSONObject? = null): JSONObject {
        repeat(3) { attempt ->
            if (body != null) checkBudget(provider)
            val id = UUID.randomUUID().toString()
            store.addCall(PrepDatabase.ApiCall().apply {
                this.id = id
                this.provider = provider.name
                day = LocalDate.now().toEpochDay()
            })
            try {
                val result = exchange(provider, key, path, body)
                val tokens = if (provider == Provider.GEMINI) result.optJSONObject("usageMetadata")?.optInt("totalTokenCount")
                    else result.optJSONObject("usage")?.optInt("total_tokens")
                if (tokens != null) store.addTokens(id, tokens)
                return result
            } catch (failure: HttpFailure) {
                if (attempt == 2 || (failure.status != 429 && failure.status !in 500..599)) throw failure
                val backoff = maxOf(failure.retryAfter ?: 0L, (900L shl attempt) + Random.nextLong(250, 850))
                if (backoff > 12_000L) throw failure
                delay(backoff)
            }
        }
        error("Request attempts exhausted")
    }

    private fun exchange(provider: Provider, key: String, path: String, body: JSONObject?): JSONObject {
        val connection = URL(provider.base + path).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "application/json")
            if (provider == Provider.GEMINI) connection.setRequestProperty("x-goog-api-key", key)
            else connection.setRequestProperty("Authorization", "Bearer " + key)
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw HttpFailure(status, retryAfter(connection.getHeaderField("Retry-After")))
            val response = connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use { JSONObject(it.readText()) }
            val routedStatus = response.optJSONObject("error")?.optInt("code")
            if (provider == Provider.OPENROUTER && routedStatus != null && routedStatus in 400..599) {
                throw HttpFailure(routedStatus, retryAfter(connection.getHeaderField("Retry-After")))
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun daily(provider: Provider): Usage {
        val day = LocalDate.now().toEpochDay()
        return Usage(store.requestCount(provider.name, day), store.tokenCount(provider.name, day))
    }

    private fun checkBudget(provider: Provider) {
        val usage = daily(provider)
        if (usage.requests >= 20 || usage.tokens >= 40_000) throw BudgetReached()
    }

    private fun retryAfter(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        return header.toLongOrNull()?.coerceIn(0, 86_400)?.times(1000)
            ?: runCatching {
                (ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() -
                    System.currentTimeMillis()).coerceIn(0L, 86_400_000L)
            }.getOrNull()
    }

    internal fun decode(id: String, item: JSONObject, generated: Boolean = false): Question {
        val passage = item.getString("passage").trim().also { require(it.length in 20..2400) }
        val question = item.getString("prompt").trim().also { require(it.length in 8..600) }
        val explanation = item.getString("explanation").trim().also { require(it.length in 12..2000) }
        val options = item.getJSONArray("choices")
        require(options.length() == 4)
        val choices = List(4) { options.getString(it).trim().also { value -> require(value.length in 1..250) } }
        require(choices.distinctBy(String::lowercase).size == 4)
        val answer = item.integer("answerIndex").also { require(it in choices.indices) }
        val rawTopic = item.getString("topic")
        val sourceUrl = item.optString("sourceUrl")
        val sourceTitle = item.optString("sourceTitle")
        val source = if (sourceTitle.isNotBlank() && SearchGrounding.isSourceUrl(sourceUrl)) QuestionSource(sourceTitle, sourceUrl) else null
        return Question(
            id, Course.GENERAL, GeneralTopic.fromTitle(rawTopic)?.title ?: rawTopic,
            Body.Text(passage, question, choices, decodeGeneralFigure(item, generated)),
            listOf(('A' + answer).toString()), explanation, source
        )
    }

    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    companion object {
        private const val NIM_LIGHTNING = "nvidia/nemotron-3.5-lightning-30b-a3b"
        private const val OPENROUTER_NEMOTRON_FREE = "nvidia/nemotron-3.5-super-vl:free"

        fun message(failure: Throwable): String = when (failure) {
            is BudgetReached -> "Today’s generation limit was reached."
            is HttpFailure -> when (failure.status) {
                401, 403 -> "The provider rejected this key."
                429 -> "The provider’s request limit was reached."
                in 500..599 -> "The provider is temporarily unavailable."
                else -> "The provider could not complete the request."
            }
            is java.net.UnknownHostException, is java.net.ConnectException -> "Cannot reach the provider. Check your connection."
            is java.net.SocketTimeoutException -> "The provider took too long to respond."
            is org.json.JSONException, is IllegalArgumentException -> "The model returned an invalid question set."
            else -> failure.message.orEmpty().let {
                if (it == "No models available for question generation.") it else "Could not connect to the provider."
            }
        }
    }
}

private fun JSONArray?.contains(value: String): Boolean =
    this != null && (0 until length()).any { optString(it) == value }

private fun JSONObject.integer(name: String): Int {
    val number = get(name) as? Number ?: throw IllegalArgumentException("Expected an integer")
    return number.toInt().also { require(it.toDouble() == number.toDouble()) }
}
