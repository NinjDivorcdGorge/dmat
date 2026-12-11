package org.dmatprep.practice.data

import android.content.Context
import org.dmatprep.practice.domain.Course
import org.dmatprep.practice.domain.Exam
import org.dmatprep.practice.domain.QuestionRef
import org.dmatprep.practice.domain.ExamSection
import org.dmatprep.practice.domain.Response
import org.json.JSONArray
import org.json.JSONObject

class ExamStore(context: Context) {
    private val store = context.getSharedPreferences("draft", Context.MODE_PRIVATE)

    fun save(exam: Exam?) {
        if (exam == null) {
            store.edit().remove("exam").apply()
            return
        }
        val sections = JSONArray(exam.sections.map { section ->
            JSONObject().put("course", section.course.name).put("duration", section.duration)
                .put("items", JSONArray(section.items.map { item ->
                    JSONObject().put("source", item.source).put("difficulty", item.difficulty).put("seed", item.seed)
                }))
        })
        val answers = JSONObject(exam.responses.mapValues { (_, response) ->
            JSONObject().put("values", JSONArray(response.values)).put("time", response.time)
        })
        val json = JSONObject().put("id", exam.id).put("section", exam.section).put("index", exam.index)
            .put("deadline", exam.deadline).put("monotonicDeadline", exam.monotonicDeadline).put("bootCount", exam.bootCount)
            .put("finished", exam.finished).put("breakStart", exam.breakStart).put("breakEnd", exam.breakEnd)
            .put("sections", sections).put("responses", answers)
        store.edit().putString("exam", json.toString()).apply()
    }

    fun read(): Exam? = runCatching {
        val json = JSONObject(store.getString("exam", null) ?: return null)
        val sections = json.getJSONArray("sections").objects().map { section ->
            ExamSection(Course.valueOf(section.getString("course")), section.getJSONArray("items").objects().map {
                QuestionRef(it.getString("source"), it.getInt("difficulty"), it.getLong("seed"))
            }, section.getLong("duration"))
        }
        val answers = json.getJSONObject("responses")
        Exam(
            sections = sections, id = json.getString("id"), section = json.getInt("section"), index = json.getInt("index"),
            deadline = json.getLong("deadline"), monotonicDeadline = json.getLong("monotonicDeadline"),
            bootCount = json.getInt("bootCount"),
            responses = answers.keys().asSequence().associateWith {
                val item = answers.getJSONObject(it)
                Response(item.getJSONArray("values").strings(), item.getLong("time"))
            },
            finished = json.getBoolean("finished"), breakStart = json.optLong("breakStart"), breakEnd = json.optLong("breakEnd")
        )
    }.getOrNull()
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
