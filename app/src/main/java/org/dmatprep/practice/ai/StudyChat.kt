package org.dmatprep.practice.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.dmatprep.practice.data.strings
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject

internal data class ChatMessage(
    val text: String, val model: String? = null, val files: List<String> = emptyList()
)

internal data class ChatAttachment(val name: String, val mime: String, val content: String) {
    val image get() = mime.startsWith("image/")

    companion object {
        suspend fun read(context: Context, uri: Uri): ChatAttachment = withContext(Dispatchers.IO) {
            require(uri.scheme == "content")
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty()
            val image = mime in setOf("image/jpeg", "image/png", "image/webp")
            require(image || mime in setOf("text/plain", "text/markdown", "text/csv")) {
                "Choose a JPG, PNG, WebP, TXT, Markdown, or CSV file."
            }
            val limit = if (image) 4 * 1024 * 1024 else 20_000
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }?.take(120) ?: "Attachment"
            val bytes = requireNotNull(resolver.openInputStream(uri)).use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    require(output.size() + count <= limit) {
                        if (image) "Images can be up to 4 MB." else "Text files can be up to 20 KB."
                    }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.isNotEmpty()) { "The selected file is empty." }
            ChatAttachment(name, mime, if (image) Base64.encodeToString(bytes, Base64.NO_WRAP) else bytes.decodeToString())
        }
    }
}

internal class ChatStore(context: Context) {
    private val preferences = context.getSharedPreferences("study-chat", Context.MODE_PRIVATE)

    fun read(): List<ChatMessage> = runCatching {
        val messages = JSONArray(preferences.getString("messages", "[]"))
        List(messages.length()) { index ->
            val message = messages.getJSONObject(index)
            ChatMessage(message.getString("text"), message.optString("model").ifBlank { null },
                message.optJSONArray("files")?.strings().orEmpty())
        }
    }.getOrDefault(emptyList())

    fun save(messages: List<ChatMessage>) {
        val json = JSONArray(messages.map { JSONObject().put("text", it.text).put("model", it.model).put("files", JSONArray(it.files)) })
        preferences.edit().putString("messages", json.toString()).apply()
    }
}
