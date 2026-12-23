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
            for their home screen: between 3 and 8 tabs in total, never more. Each tab is a
            broad kind of app with at least 3 apps, such as communication, media, tools,
            system, travel or shopping, with a short name of one or two words in this
            language: $language. A tab per app is wrong: put every app in the broad tab that
            fits it best, and leave out an app only if no tab fits at all. Only call a tab
            Games if its apps really are games.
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
    private fun openAiCompatible(settings: AiSettings, prompt: String): String =
        try {
            post(settings, prompt, jsonMode = true)
        } catch (e: HttpFailure) {
            // Not every server knows the JSON mode (some only take a full schema); ask again
            // without it, the prompt already asks for JSON only.
            if (e.code in 400..499 && e.code != 401 && e.code != 403) post(settings, prompt, jsonMode = false) else throw e
        }

    private class HttpFailure(val code: Int, detail: String) : AiSortException("HTTP $code: $detail")

    private fun post(settings: AiSettings, prompt: String, jsonMode: Boolean): String {
        val body = JSONObject()
            .put("model", settings.modelOrDefault)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        if (jsonMode) body.put("response_format", JSONObject().put("type", "json_object"))
        val connection = URL("${settings.urlOrDefault}/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 30_000
            // A model on a home computer can take minutes for a long list of apps.
            connection.readTimeout = 600_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (settings.key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${settings.key}")
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw HttpFailure(code, detail.take(300))
            }
            val answer = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val choice = answer.getJSONArray("choices").getJSONObject(0)
            if (choice.optString("finish_reason") == "length") {
                throw AiSortException("the answer was cut off: the model kept writing until its limit")
            }
            val message = choice.getJSONObject("message")
            // Some reasoning models leave content empty and answer in reasoning_content.
            return message.optString("content").takeIf { it.isNotBlank() && it != "null" }
                ?: message.optString("reasoning_content").takeIf { it.isNotBlank() }
                ?: throw AiSortException("empty answer")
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
        // Some models think aloud first (<think>…</think>) or wrap the JSON in a code block or
        // a sentence: drop the thinking and read from the first brace before "tabs".
        val clean = text.replace(Regex("(?s)<think>.*?</think>"), "")
        val tabsAt = clean.indexOf("\"tabs\"")
        val start = if (tabsAt >= 0) clean.lastIndexOf('{', tabsAt) else clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiSortException("no JSON in the answer: ${clean.take(200)}")
        val json = clean.substring(start, end + 1)
        val tabs = JSONObject(json).getJSONArray("tabs")
        val used = mutableSetOf<Int>()
        return (0 until tabs.length()).mapNotNull { i ->
            val tab = tabs.getJSONObject(i)
            val name = tab.optString("name").trim()
            val apps = tab.getJSONArray("apps")
            val members = (0 until apps.length()).map { apps.optInt(it, -1) }.filter { it in 0 until count && used.add(it) }
            if (name.isEmpty() || members.isEmpty()) null else SuggestedTab(name, members)
        }.let(::tidy)
    }

    /**
     * Small models often ignore the limits and make a tab per app. Tabs with one app are
     * dropped (those apps stay in Unsorted), and of more than [MAX_TABS] only the biggest stay.
     */
    internal fun tidy(tabs: List<SuggestedTab>): List<SuggestedTab> {
        val kept = tabs.filter { it.apps.size >= 2 }
        return if (kept.size <= MAX_TABS) kept else kept.sortedByDescending { it.apps.size }.take(MAX_TABS)
    }

    private const val MAX_TABS = 8
}
