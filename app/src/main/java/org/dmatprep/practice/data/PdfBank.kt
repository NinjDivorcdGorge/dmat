package org.dmatprep.practice.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dmatprep.practice.domain.Body
import org.dmatprep.practice.domain.Clip
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.PdfInput
import org.dmatprep.practice.domain.Question
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class BankSet(val title: String, val questions: List<Question>)

class PdfBank(private val context: Context) {
    private val entries by lazy {
        val file = context.assets.open("pdf-bank.json").bufferedReader().use { JSONObject(it.readText()) }
        val questions = file.getJSONArray("questions")
        List(questions.length()) { index ->
            val entry = questions.getJSONObject(index)
            val course = Course.valueOf(entry.getString("course"))
            val correct = entry.getJSONArray("correct").strings()
            val input = when (entry.getString("input")) {
                "number" -> PdfInput.Numbers(entry.getJSONArray("variables").strings())
                "sequence" -> PdfInput.Sequence(List(correct.size) { entry.getInt("options") })
                else -> PdfInput.Choice(entry.getInt("options"))
            }
            val body = Body.Pdf(
                entry.getJSONArray("passage").clips(), entry.getJSONArray("prompt").clips(),
                entry.getJSONArray("solution").clips(), input
            )
            val question = Question(entry.getString("id"), course, entry.getString("topic"), body, correct, "")
            entry.getString("set") to question
        }
    }
    private val byId by lazy { entries.associate { it.second.id to it.second } }

    fun questions(course: Course): List<Question> = entries.map { it.second }.filter { it.course == course }

    fun sets(course: Course): List<BankSet> = entries.filter { it.second.course == course }
        .groupBy({ it.first }, { it.second })
        .map { (title, questions) ->
            BankSet(if (course == Course.GENERAL) "$title · ${questions.first().topic}" else title, questions)
        }

    fun get(id: String) = byId.getValue(id)

    private val cache = object : LruCache<Pair<Clip, Int>, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Pair<Clip, Int>, value: Bitmap) = value.allocationByteCount
    }
    private val renderLock = Any()

    suspend fun render(clip: Clip, width: Int): Bitmap = withContext(Dispatchers.IO) {
        val target = width.coerceIn(260, 2200)
        synchronized(renderLock) {
            cache[clip to target]?.let { return@synchronized it }
            renderCopy(clip, target).also { cache.put(clip to target, it) }
        }
    }

    private fun renderCopy(clip: Clip, target: Int): Bitmap {
        val document = java.io.File(context.cacheDir, "dmat-prep-20260902.pdf")
        if (!document.isFile) {
            val partial = java.io.File(context.cacheDir, "dmat-prep-pending.pdf")
            context.assets.open("dmat-prep.pdf").use { source -> partial.outputStream().use { source.copyTo(it) } }
            check(partial.renameTo(document))
        }
        val fd = android.os.ParcelFileDescriptor.open(document, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(fd).use { renderer ->
            renderer.openPage(clip.page - 1).use { page ->
                val scale = target / ((clip.right - clip.left) * page.width)
                val height = ((clip.bottom - clip.top) * page.height * scale).roundToInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(target, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                val matrix = Matrix().apply {
                    setScale(scale.toFloat(), scale.toFloat())
                    postTranslate((-clip.left * page.width * scale).toFloat(), (-clip.top * page.height * scale).toFloat())
                }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bitmap
            }
        }
    }
}

internal fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

private fun JSONArray.clips(): List<Clip> = List(length()) { index ->
    getJSONArray(index).run { Clip(getInt(0), getDouble(1), getDouble(2), getDouble(3), getDouble(4), optString(5)) }
}
