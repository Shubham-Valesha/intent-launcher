package com.intentlauncher.app.voice

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

class Router(private val context: Context) {
    private val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    val enabled get() = prefs.contains("credential")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "intent.openrouter"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }

    fun save(token: String) {
        require(token.matches(Regex("sk-or-[A-Za-z0-9_-]{12,240}")))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == 12)
        val encrypted = cipher.iv + cipher.doFinal(token.toByteArray())
        check(prefs.edit().putString("credential", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }

    fun remove() {
        check(prefs.edit().remove("credential").commit())
    }

    private fun credential(): String {
        val bytes = Base64.decode(checkNotNull(prefs.getString("credential", null)), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    fun plan(input: String): AgentCommand? {
        require(input.length in 1..500)
        val instructions = """
            Translate a phone request into exactly one plain text line. Never say it was completed.
            Allowed lines:
            brightness N (1-100 percent, manual)
            volume N (0-100 percent media)
            rotation N (auto rotate 1 on, 0 off)
            timeout N (screen seconds, one of 15 30 60 120 300 600 1800)
            panel NAME (open Android settings for one of: ${CommandProtocol.panels.joinToString()})
            launcher QUERY (one short English command: open APP, search for QUERY, calculate EXPR,
            set a timer, set an alarm, navigate to PLACE, take a note, remind me to TASK)
            Use panel for protected toggles. Preserve user names, times and numbers. Do not invent
            values. For ambiguous, unrelated, multiple or unsupported requests return unsupported.
        """.trimIndent()
        fun message(role: String, text: String) = JSONObject().put("role", role).put("content", text)
        val body = JSONObject().put("model", "openai/gpt-4.1-nano")
            .put("temperature", 0).put("max_tokens", 160)
            .put("messages", JSONArray().put(message("system", instructions)).put(message("user", input)))
        val conn = URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 15000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "Bearer ${credential()}")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            check(conn.responseCode == 200)
            val response = conn.inputStream.bufferedReader().use { reader ->
                buildString {
                    while (length < 32768) {
                        val c = reader.read()
                        if (c == -1) break
                        append(c.toChar())
                    }
                }
            }
            val choice = JSONObject(response).getJSONArray("choices").getJSONObject(0)
            if (choice.optString("finish_reason") != "stop") return null
            return CommandProtocol.parse(choice.getJSONObject("message").getString("content").trim())
        } finally {
            conn.disconnect()
        }
    }
}
