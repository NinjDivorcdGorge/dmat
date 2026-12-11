package org.dmatprep.practice.data

import android.content.Context
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.PracticeSession
import org.dmatprep.practice.domain.Question
import org.dmatprep.practice.domain.QuestionRef
import org.dmatprep.practice.domain.Response
import org.json.JSONArray
import org.json.JSONObject

internal class PracticeStore(context: Context) {
    private val store = context.getSharedPreferences("practice", Context.MODE_PRIVATE)

    private fun key(course: Course, index: Int) = "lesson:${course.name}:$index"

    fun starts() = Course.entries.associateWith { store.getInt("start:${it.name}", 0) }

    fun jump(course: Course, index: Int) {
        store.edit().putInt("start:${course.name}", index).apply()
    }

    fun saved(course: Course): Set<Int> {
        val prefix = key(course, 0).substringBeforeLast(":") + ":"
        return store.all.keys.filter { it.startsWith(prefix) }
            .mapNotNull { it.removePrefix(prefix).toIntOrNull() }.toSet()
    }

    fun save(lesson: PracticeSession, elapsed: Long) {
        if (lesson.fromBank || lesson.finished) return
        val refs = lesson.questionRefs.map { ref ->
            JSONObject().put("source", ref.source).put("difficulty", ref.difficulty).put("seed", ref.seed)
                .put("lesson", ref.lesson)
        }
        val answers = lesson.answers.map { JSONObject().put("values", JSONArray(it.values)).put("time", it.time) }
        val json = JSONObject().put("id", lesson.id).put("questions", JSONArray(refs))
            .put("index", lesson.index).put("current", JSONArray(lesson.current)).put("answers", JSONArray(answers))
            .put("previousLevel", lesson.previousLevel).put("previousStreak", lesson.previousStreak)
            .put("firstCompletion", lesson.firstCompletion).put("elapsed", elapsed)
            .put("combo", lesson.combo).put("bestCombo", lesson.bestCombo).put("comboBonus", lesson.comboBonus)
            .put("lostCombo", lesson.lostCombo).put("warning", lesson.warning).put("sourceMessage", lesson.sourceMessage)
        store.edit().putString(key(lesson.course, lesson.pathIndex), json.toString()).apply()
    }

    suspend fun restore(course: Course, pathIndex: Int, question: suspend (QuestionRef) -> Question): Pair<PracticeSession, Long>? {
        val raw = store.getString(key(course, pathIndex), null) ?: return null
        val json = JSONObject(raw)
        val refs = json.getJSONArray("questions").mapObjects {
            QuestionRef(getString("source"), getInt("difficulty"), getLong("seed"), getInt("lesson"))
        }
        val answers = json.getJSONArray("answers").mapObjects {
            Response(getJSONArray("values").strings(), getLong("time"))
        }
        val index = json.getInt("index")
        require(index in refs.indices && answers.size in index..(index + 1))
        val session = PracticeSession(
            course, refs.map { question(it) }, pathIndex, false, json.getInt("previousLevel"), json.getInt("previousStreak"),
            id = json.getString("id"), index = index, current = json.getJSONArray("current").strings(), answers = answers,
            combo = json.getInt("combo"), bestCombo = json.getInt("bestCombo"), comboBonus = json.getInt("comboBonus"),
            lostCombo = json.getBoolean("lostCombo"), warning = json.optString("warning").ifBlank { null },
            sourceMessage = json.optString("sourceMessage").ifBlank { null }, firstCompletion = json.getBoolean("firstCompletion"),
            questionRefs = refs
        )
        return session to json.getLong("elapsed")
    }

    fun clear(lesson: PracticeSession) {
        if (!lesson.fromBank) store.edit().remove(key(lesson.course, lesson.pathIndex)).apply()
    }

    private fun <T> JSONArray.mapObjects(transform: JSONObject.() -> T) = List(length()) { getJSONObject(it).transform() }
}
