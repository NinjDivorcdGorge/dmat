package org.dmatprep.practice.ai

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.dmatprep.practice.data.PrepDatabase
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionCacheTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun searchesReuseSnippetsAndStopAtTheProviderBudget() {
        val preferences = context.getSharedPreferences("search-grounding-test", Context.MODE_PRIVATE)
        val isolatedContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
        preferences.edit().clear().commit()
        try {
            withCache { db ->
                var calls = 0
                val search = SearchGrounding(isolatedContext, db.store()) { config, _ ->
                    calls++
                    val tavily = config.provider == SearchProvider.TAVILY
                    JSONArray().put(JSONObject().put("title", "Open textbook")
                        .put(if (tavily) "url" else "link", "https://example.org/textbook")
                        .put(if (tavily) "content" else "snippet", "An academic reference excerpt."))
                }
                val tavily = SearchCredentials(SearchProvider.TAVILY, "test-key")
                repeat(2) { assertEquals(1, search.find(tavily, GeneralTopic.MATHEMATICS).size) }
                search.find(tavily, GeneralTopic.BUSINESS)
                search.find(tavily, GeneralTopic.CHEMISTRY)
                assertTrue(search.find(tavily, GeneralTopic.ECONOMICS).isEmpty())
                assertEquals(3, calls)
                assertEquals(1, search.find(tavily, GeneralTopic.MATHEMATICS).size)
                assertEquals(3, calls)
                assertEquals(1, search.find(SearchCredentials(SearchProvider.SERPAPI, "test-key"), GeneralTopic.ECONOMICS).size)
                assertEquals(4, calls)
            }
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test fun aProviderQuotaResponsePausesOnlyThatProvider() {
        val preferences = context.getSharedPreferences("search-cooldown-test", Context.MODE_PRIVATE)
        val isolatedContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
        preferences.edit().clear().commit()
        try {
            withCache { db ->
                val called = mutableListOf<SearchProvider>()
                val retryAt = System.currentTimeMillis() + 48 * 60 * 60_000L
                val search = SearchGrounding(isolatedContext, db.store()) { config, _ ->
                    called += config.provider
                    if (config.provider == SearchProvider.TAVILY) throw SearchFailure(432, retryAt)
                    JSONArray()
                }
                val tavily = SearchCredentials(SearchProvider.TAVILY, "test-key")
                assertTrue(search.find(tavily, GeneralTopic.MATHEMATICS).isEmpty())
                assertTrue(search.find(tavily, GeneralTopic.CHEMISTRY).isEmpty())
                search.find(SearchCredentials(SearchProvider.SERPAPI, "test-key"), GeneralTopic.CHEMISTRY)
                assertEquals(listOf(SearchProvider.TAVILY, SearchProvider.SERPAPI), called)
                assertEquals(retryAt, preferences.getLong("retry-TAVILY", 0L))
            }
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test fun cachedLessonsMixTopicsAndReusePreviouslyServedQuestions() = runBlocking {
        withCache { db ->
            val cache = listOf(
                question("math-one", GeneralTopic.MATHEMATICS, 1),
                question("math-two", GeneralTopic.MATHEMATICS, 2),
                question("chemistry", GeneralTopic.CHEMISTRY, 3)
            )
            db.store().addQuestions(cache)
            val client = QuestionClient(context, db, CredentialStore(context))
            val first = client.takeCached(2)
            assertEquals(listOf("math-one", "chemistry"), first.map { it.id })
            assertTrue(first.all { it.accepts(listOf("B")) })
            val replay = client.takeCached(2)
            assertEquals(listOf("math-two", "chemistry"), replay.map { it.id })
            assertEquals(3, db.store().topicCounts().sumOf { it.count })
        }
    }

    private inline fun withCache(test: (PrepDatabase) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(context, PrepDatabase::class.java).build()
        try { test(db) } finally { db.close() }
    }

    private fun question(id: String, topic: GeneralTopic, generated: Long) = PrepDatabase.CachedQuestion().also {
        it.id = id
        it.topic = topic.title
        it.generatedAt = generated
        it.payload = JSONObject().put("topic", topic.title)
            .put("passage", "A passage with enough context to answer.")
            .put("prompt", "Which of the options follows?")
            .put("choices", JSONArray(listOf("First", "Second", "Third", "Fourth")))
            .put("answerIndex", 1).put("explanation", "The second option follows from the passage.").toString()
    }
}
