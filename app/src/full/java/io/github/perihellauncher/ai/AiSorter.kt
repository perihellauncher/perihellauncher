// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Sorts app names into drawer tabs with the AI service the user picked, using their own
 * API key. Only the numbered app names are sent; the answer names tabs and lists app numbers.
 */
object AiSorter {
    const val AVAILABLE = true

    suspend fun sort(settings: AiSettings, names: List<String>, language: String): List<SuggestedTab> = withContext(Dispatchers.IO) {
        val prompt = prompt(names, language)
        val text = if (settings.provider == AiProvider.CLAUDE) claude(settings, prompt) else openAiCompatible(settings, prompt)
        parse(text, names.size)
    }

    private fun prompt(names: List<String>, language: String): String {
        val list = names.mapIndexed { i, name -> "$i. $name" }.joinToString("\n")
        return """
            These are the apps on someone's phone, by number. Group them into drawer tabs
            for their home screen: 3 to 8 tabs of apps that belong together, each with a
            short name of one or two words in this language: $language. Put every app in
            the one tab that fits it best; leave out an app only if no tab fits at all.
            Answer with JSON only, in this form: {"tabs": [{"name": "Games", "apps": [0, 4]}]}

            $list
        """.trimIndent()
    }

    /** Claude through Anthropic's SDK, with structured output and refusal fallbacks. */
    private fun claude(settings: AiSettings, prompt: String): String {
        val client = AnthropicOkHttpClient.builder().apiKey(settings.key).build()
        try {
            val params = MessageCreateParams.builder()
                .model(settings.modelOrDefault)
                .maxTokens(16000L)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .outputConfig(
                    BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.LOW)
                        .format(BetaJsonOutputFormat.builder().schema(schema()).build())
                        .build(),
                )
                .addUserMessage(prompt)
                .build()
            val response = client.beta().messages().create(params)
            val stop = response.stopReason().orElse(null)
            if (stop != BetaStopReason.END_TURN) throw AiSortException("stop: $stop")
            return response.content().mapNotNull { block -> block.text().orElse(null)?.text() }.lastOrNull()
                ?: throw AiSortException("no answer")
        } finally {
            client.close()
        }
    }

    /** ChatGPT, Gemini, Mistral or a server of the user's own, all in the OpenAI chat format. */
    private fun openAiCompatible(settings: AiSettings, prompt: String): String {
        val body = JSONObject()
            .put("model", settings.modelOrDefault)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("response_format", JSONObject().put("type", "json_object"))
        val connection = URL("${settings.urlOrDefault}/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 30_000
            connection.readTimeout = 180_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (settings.key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${settings.key}")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            if (connection.responseCode !in 200..299) throw AiSortException("http ${connection.responseCode}")
            val answer = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            return answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } finally {
            connection.disconnect()
        }
    }

    private fun schema(): BetaJsonOutputFormat.Schema {
        val tab = mapOf(
            "type" to "object",
            "properties" to mapOf(
                "name" to mapOf("type" to "string"),
                "apps" to mapOf("type" to "array", "items" to mapOf("type" to "integer")),
            ),
            "required" to listOf("name", "apps"),
            "additionalProperties" to false,
        )
        return BetaJsonOutputFormat.Schema.builder()
            .putAdditionalProperty("type", JsonValue.from("object"))
            .putAdditionalProperty("properties", JsonValue.from(mapOf("tabs" to mapOf("type" to "array", "items" to tab))))
            .putAdditionalProperty("required", JsonValue.from(listOf("tabs")))
            .putAdditionalProperty("additionalProperties", JsonValue.from(false))
            .build()
    }

    /** Reads the answer; app numbers out of range, repeats and empty tabs are dropped. */
    internal fun parse(text: String, count: Int): List<SuggestedTab> {
        // Some models wrap the JSON in a code block or a sentence; read from the first brace.
        val json = text.substring(text.indexOf('{').coerceAtLeast(0), text.lastIndexOf('}') + 1)
        val tabs = JSONObject(json).getJSONArray("tabs")
        val used = mutableSetOf<Int>()
        return (0 until tabs.length()).mapNotNull { i ->
            val tab = tabs.getJSONObject(i)
            val name = tab.optString("name").trim()
            val apps = tab.getJSONArray("apps")
            val members = (0 until apps.length()).map { apps.optInt(it, -1) }.filter { it in 0 until count && used.add(it) }
            if (name.isEmpty() || members.isEmpty()) null else SuggestedTab(name, members)
        }
    }
}
