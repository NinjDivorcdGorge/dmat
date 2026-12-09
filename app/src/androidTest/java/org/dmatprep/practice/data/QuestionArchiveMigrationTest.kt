package org.dmatprep.practice.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionArchiveMigrationTest {
    @Test fun migrationPreservesUsedQuestionsAndBackfillsTopics() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE cached_questions (id TEXT NOT NULL PRIMARY KEY, payload TEXT NOT NULL, generatedAt INTEGER NOT NULL, lastUsedAt INTEGER NOT NULL)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(configuration).use { helper ->
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO cached_questions VALUES (?, ?, 10, 20)", arrayOf("saved", """{"topic":"Computational science"}"""))
            db.execSQL("INSERT INTO cached_questions VALUES (?, ?, 30, 0)", arrayOf("legacy", """{"topic":"Engineering"}"""))
            questionArchiveMigration.migrate(db)

            db.query("SELECT id, payload, topic, lastUsedAt FROM cached_questions ORDER BY id").use { rows ->
                assertEquals(2, rows.count)
                rows.moveToNext()
                assertEquals("legacy", rows.getString(0))
                assertEquals("", rows.getString(2))
                rows.moveToNext()
                assertEquals("saved", rows.getString(0))
                assertEquals("""{"topic":"Computational science"}""", rows.getString(1))
                assertEquals("Computer Science", rows.getString(2))
                assertEquals(20L, rows.getLong(3))
            }
        }
    }
}
