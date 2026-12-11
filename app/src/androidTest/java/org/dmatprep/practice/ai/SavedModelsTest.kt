package org.dmatprep.practice.ai

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SavedModelsTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefix = "profile-test-${UUID.randomUUID()}"
    private val context = object : ContextWrapper(target) {
        override fun getSharedPreferences(name: String, mode: Int) =
            target.getSharedPreferences("$prefix-$name", mode)
    }

    @Test fun profilesSurviveReopeningAndSwitchWithoutDuplicates() {
        val first = Credentials(Provider.GEMINI, "test-key", "models/first")
        val second = first.copy(model = "models/second")
        val third = Credentials(Provider.NVIDIA, "test-key-2", "example/third")
        try {
            val store = CredentialStore(context)
            store.save(first)
            store.save(second)
            store.save(third)
            val reopened = CredentialStore(context)
            assertEquals(listOf(third, second, first), reopened.readModels())
            reopened.save(first)
            assertEquals(listOf(first, third, second), store.readModels())
            reopened.save(null)
            assertEquals(third, store.read())
        } finally {
            target.deleteSharedPreferences("$prefix-provider")
        }
    }

    @Test fun conversationCanBeReopenedAndCleared() {
        val messages = listOf(ChatMessage("How do I eliminate a variable?", files = listOf("equations.png")), ChatMessage("Subtract the equations.", "model"))
        try {
            ChatStore(context).save(messages)
            assertEquals(messages, ChatStore(context).read())
            ChatStore(context).save(emptyList())
            assertEquals(emptyList<ChatMessage>(), ChatStore(context).read())
        } finally {
            target.deleteSharedPreferences("$prefix-study-chat")
        }
    }
}
