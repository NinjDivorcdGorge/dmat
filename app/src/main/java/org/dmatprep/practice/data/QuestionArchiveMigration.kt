package org.dmatprep.practice.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.dmatprep.practice.ai.GeneralTopic
import org.json.JSONObject

internal val questionArchiveMigration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE cached_questions ADD COLUMN topic TEXT NOT NULL DEFAULT ''")
        db.query("SELECT id, payload FROM cached_questions").use { rows ->
            while (rows.moveToNext()) {
                val topic = runCatching { GeneralTopic.fromTitle(JSONObject(rows.getString(1)).optString("topic")) }
                    .getOrNull() ?: continue
                db.execSQL("UPDATE cached_questions SET topic = ? WHERE id = ?", arrayOf(topic.title, rows.getString(0)))
            }
        }
        db.execSQL("CREATE INDEX index_cached_questions_topic_lastUsedAt_generatedAt ON cached_questions (topic, lastUsedAt, generatedAt)")
    }
}
