package org.lineageos.pcsmartpointer.assistant

import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * A server speaking the OpenAI chat completions protocol, which the local ones share (llama.cpp server,
 * Ollama, LocalAI, LM Studio, vLLM). The person types its address, for example http://127.0.0.1:8080/v1;
 * nothing leaves the computer unless that address points elsewhere. Pictures go only when allowed and as
 * base64 PNG, which vision models read.
 */
class OpenAiCompatibleAssistant(private val config: AssistantConfig) : AssistantBackend {

    override val isAvailable = true

    override fun suggest(request: AssistantRequest): List<String> =
        complete(request, SUGGEST_PROMPT)
            .lines()
            .map { it.trim().trimStart('-', '*', '1', '2', '3', '.', ' ') }
            .filter { it.isNotEmpty() && it.length <= MAX_SUGGESTION }
            .take(MAX_SUGGESTIONS)

    override fun ask(request: AssistantRequest, prompt: String): String = complete(request, prompt)

    private fun complete(request: AssistantRequest, prompt: String): String {
        val connection = URL(buildUrl()).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(buildBody(request, prompt).toString().toByteArray()) }
            val response = connection.inputStream.bufferedReader().use { it.readText() }
            return readAnswer(JSONObject(response))
        } finally {
            connection.disconnect()
        }
    }

    private fun buildUrl(): String = config.endpoint.trimEnd('/') + "/chat/completions"

    private fun buildBody(request: AssistantRequest, prompt: String): JSONObject {
        val system = JSONObject().put("role", "system").put("content", buildSystemPrompt())
        val user = JSONObject().put("role", "user").put("content", buildUserContent(request, prompt))
        return JSONObject()
            .put("model", config.model)
            .put("stream", false)
            .put("messages", JSONArray().put(system).put(user))
    }

    private fun buildUserContent(request: AssistantRequest, prompt: String): JSONArray {
        val parts = JSONArray()
        val picked = request.texts.joinToString("\n\n")
        parts.put(buildTextPart("What I picked on my screen:\n$picked\n\n$prompt"))
        request.images.takeIf { config.canSendImages }.orEmpty().forEach { parts.put(buildImagePart(it)) }
        return parts
    }

    private fun buildTextPart(text: String): JSONObject = JSONObject().put("type", "text").put("text", text)

    private fun buildImagePart(bitmap: Bitmap): JSONObject {
        val url = "data:image/png;base64," + encodePng(bitmap)
        return JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", url))
    }

    private fun encodePng(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        shrink(bitmap).compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** At most [MAX_IMAGE_SIDE] pixels on the long side: enough for a model, small enough to send. */
    private fun shrink(bitmap: Bitmap): Bitmap {
        val scale = MAX_IMAGE_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1f) return bitmap
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun buildSystemPrompt(): String =
        "You help a person with what they picked on their computer screen. Answer briefly, " +
            "in ${Locale.getDefault().getDisplayLanguage(Locale.ENGLISH)}."

    private fun readAnswer(response: JSONObject): String =
        response.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content").trim()

    companion object {
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 120_000
        private const val MAX_IMAGE_SIDE = 1024
        private const val MAX_SUGGESTIONS = 3
        private const val MAX_SUGGESTION = 45

        private const val SUGGEST_PROMPT =
            "Write up to 3 short requests I might make about this, one per line, each under 45 " +
                "characters, in my voice, without numbering. Only the lines."
    }
}
