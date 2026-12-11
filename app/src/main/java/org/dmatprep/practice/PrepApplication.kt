package org.dmatprep.practice

import android.app.Application
import androidx.room.Room
import org.dmatprep.practice.ai.ChatStore
import org.dmatprep.practice.ai.CredentialStore
import org.dmatprep.practice.ai.QuestionClient
import org.dmatprep.practice.data.AppSettings
import org.dmatprep.practice.data.ExamStore
import org.dmatprep.practice.data.PdfBank
import org.dmatprep.practice.data.PrepDatabase
import org.dmatprep.practice.data.Progress
import org.dmatprep.practice.data.PracticeStore
import org.dmatprep.practice.data.questionArchiveMigration

class PrepApplication : Application() {
    private val db by lazy {
        Room.databaseBuilder(this, PrepDatabase::class.java, "study.db").addMigrations(questionArchiveMigration).build()
    }
    val settings by lazy { AppSettings(this) }
    internal val chats by lazy { ChatStore(this) }
    val credentials by lazy { CredentialStore(this) }
    val bank by lazy { PdfBank(this) }
    val exams by lazy { ExamStore(this) }
    internal val lessons by lazy { PracticeStore(this) }
    val progress by lazy { Progress(db) }
    val ai by lazy { QuestionClient(this, db, credentials) }
}
