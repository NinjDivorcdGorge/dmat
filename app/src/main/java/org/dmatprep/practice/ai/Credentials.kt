package org.dmatprep.practice.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class Provider(val title: String, val base: String) {
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1"),
    NVIDIA("NVIDIA NIM", "https://integrate.api.nvidia.com/v1")
}

data class Model(val id: String, val label: String, val priority: Int = 0)
data class Credentials(val provider: Provider, val key: String, val model: String)
enum class SearchProvider(val title: String) { TAVILY("Tavily"), SERPAPI("SerpApi") }
data class SearchCredentials(val provider: SearchProvider, val key: String)

class CredentialStore(context: Context) {
    private val preferences = context.getSharedPreferences("provider", Context.MODE_PRIVATE)
    private val alias = "dmat-provider-credentials"

    @Synchronized
    fun read(): Credentials? = readModels().firstOrNull()

    @Synchronized
    fun readModels(): List<Credentials> {
        val json = readEncrypted("value") ?: return emptyList()
        val saved = json.optJSONArray("models")
        return if (saved == null) listOfNotNull(decode(json))
        else (0 until saved.length()).mapNotNull { saved.optJSONObject(it)?.let(::decode) }
    }

    private fun decode(json: JSONObject) = runCatching {
        Credentials(Provider.valueOf(json.getString("provider")), json.getString("key"), json.getString("model"))
    }.getOrNull()

    @Synchronized
    fun readSearch(): SearchCredentials? = readEncrypted("search")?.let { json ->
        runCatching { SearchCredentials(SearchProvider.valueOf(json.getString("provider")), json.getString("key")) }.getOrNull()
    }

    @Synchronized
    fun save(credentials: Credentials?): List<Credentials> {
        val models = readModels()
        val updated = if (credentials == null) models.drop(1) else listOf(credentials) +
            models.filterNot { it.provider == credentials.provider && it.model == credentials.model }
        val entries = JSONArray(updated.map {
            JSONObject().put("provider", it.provider.name).put("key", it.key).put("model", it.model)
        })
        writeEncrypted("value", if (updated.isEmpty()) null else JSONObject().put("models", entries))
        return updated
    }

    @Synchronized
    fun saveSearch(credentials: SearchCredentials?) = writeEncrypted("search", credentials?.let {
        JSONObject().put("provider", it.provider.name).put("key", it.key)
    })

    private fun readEncrypted(slot: String): JSONObject? {
        val encrypted = preferences.getString(slot, null) ?: return null
        return runCatching {
            val (iv, payload) = encrypted.split(".")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            JSONObject(cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP)).decodeToString())
        }.getOrNull()
    }

    private fun writeEncrypted(slot: String, json: JSONObject?) {
        if (json == null) {
            check(preferences.edit().remove(slot).commit())
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val payload = Base64.encodeToString(cipher.doFinal(json.toString().encodeToByteArray()), Base64.NO_WRAP)
        check(preferences.edit().putString(slot, "$iv.$payload").commit())
    }

    private fun getKey(): SecretKey {
        val vault = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (vault.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }
}
