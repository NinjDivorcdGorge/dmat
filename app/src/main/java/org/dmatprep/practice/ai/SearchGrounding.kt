package org.dmatprep.practice.ai

import android.content.Context
import android.net.Uri
import org.dmatprep.practice.data.PrepDatabase
import org.dmatprep.practice.domain.QuestionSource
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

internal data class SearchExcerpt(val source: QuestionSource, val text: String)
internal class SearchFailure(val status: Int, val retryAt: Long? = null) : Exception()

internal class SearchGrounding(
    context: Context,
    private val store: PrepDatabase.Store,
    private val request: (SearchCredentials, String) -> JSONArray = ::searchRequest
) {
    private val state = context.getSharedPreferences("search-grounding", Context.MODE_PRIVATE)

    fun find(config: SearchCredentials, topic: GeneralTopic, query: String = topic.searchTerms): List<SearchExcerpt> {
        val now = System.currentTimeMillis()
        val cacheKey = "${config.provider.name}-${topic.name}"
        val retryKey = "retry-${config.provider.name}"
        val usageKey = "search-${config.provider.name}"
        val cached = state.getString(cacheKey, null)
        val queryMatches = topic != GeneralTopic.OTHER || state.getString("$cacheKey-query", null) == query
        if (cached != null && queryMatches && now - state.getLong("$cacheKey-time", 0L) in 0 until CACHE_MILLIS) {
            val excerpts = runCatching { parse(JSONArray(cached), config.provider) }.getOrDefault(emptyList())
            if (excerpts.isNotEmpty()) return excerpts
        }
        val today = LocalDate.now()
        if (state.getLong(retryKey, 0L) > now || store.requestCount(usageKey, today.toEpochDay()) >= DAILY_LIMIT) {
            return emptyList()
        }
        store.addCall(PrepDatabase.ApiCall().apply {
            id = UUID.randomUUID().toString()
            provider = usageKey
            day = today.toEpochDay()
        })
        return runCatching {
            val items = request(config, query)
            parse(items, config.provider).also { excerpts ->
                if (excerpts.isNotEmpty()) {
                    val compact = JSONArray()
                    excerpts.forEach { excerpt ->
                        compact.put(JSONObject().put("title", excerpt.source.title)
                            .put(linkField(config.provider), excerpt.source.url)
                            .put(textField(config.provider), excerpt.text))
                    }
                    state.edit().putString(cacheKey, compact.toString()).putLong("$cacheKey-time", now)
                        .putString("$cacheKey-query", query).apply()
                }
            }
        }.getOrElse { failure ->
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            val tomorrow = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val fallback = when ((failure as? SearchFailure)?.status) {
                401, 402, 403, 432, 433, 434 -> tomorrow - now
                429 -> if (config.provider == SearchProvider.SERPAPI) tomorrow - now else 60 * 60_000L
                else -> 15 * 60_000L
            }
            val retryAt = (failure as? SearchFailure)?.retryAt ?: 0L
            state.edit().putLong(retryKey, maxOf(now + fallback, retryAt)).apply()
            emptyList()
        }
    }

    companion object {
        const val DAILY_LIMIT = 3
        private const val CACHE_MILLIS = 7 * 24 * 60 * 60_000L

        internal fun isSourceUrl(value: String): Boolean = runCatching {
            val uri = URI(value)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
        }.getOrDefault(false)

        private fun searchRequest(config: SearchCredentials, query: String): JSONArray {
            val tavily = config.provider == SearchProvider.TAVILY
            val url = if (tavily) "https://api.tavily.com/search" else Uri.parse("https://serpapi.com/search.json")
                .buildUpon().appendQueryParameter("engine", "google").appendQueryParameter("q", query)
                .appendQueryParameter("hl", "en").appendQueryParameter("json_restrictor", "organic_results")
                .appendQueryParameter("api_key", config.key).build().toString()
            val connection = URL(url).openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 5_000
                connection.readTimeout = 6_000
                connection.setRequestProperty("Accept", "application/json")
                if (tavily) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Authorization", "Bearer ${config.key}")
                    connection.setRequestProperty("Content-Type", "application/json")
                    val body = JSONObject().put("query", query).put("search_depth", "basic").put("max_results", 3)
                        .put("include_answer", false).put("include_raw_content", false)
                    connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
                }
                val status = connection.responseCode
                if (status !in 200..299) throw SearchFailure(status, retryAt(connection.getHeaderField("Retry-After")))
                val response = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
                if (response.has("error")) throw SearchFailure(400, null)
                return response.optJSONArray(if (tavily) "results" else "organic_results") ?: JSONArray()
            } finally {
                connection.disconnect()
            }
        }

        private fun retryAt(value: String?): Long? = value?.let {
            it.trim().toLongOrNull()?.coerceIn(0, 604_800)?.let { seconds -> System.currentTimeMillis() + seconds * 1_000 }
                ?: runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
        }
    }

    private fun parse(items: JSONArray, provider: SearchProvider): List<SearchExcerpt> =
        (0 until minOf(items.length(), 12)).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val url = item.optString(linkField(provider)).take(2_000)
            val title = item.optString("title").trim().take(180)
            val text = item.optString(textField(provider)).trim().take(550)
            if (title.isBlank() || text.isBlank() || !isSourceUrl(url)) null
            else SearchExcerpt(QuestionSource(title, url), text)
        }.distinctBy { it.source.url }.take(3)

    private fun linkField(provider: SearchProvider) = if (provider == SearchProvider.TAVILY) "url" else "link"
    private fun textField(provider: SearchProvider) = if (provider == SearchProvider.TAVILY) "content" else "snippet"

}
