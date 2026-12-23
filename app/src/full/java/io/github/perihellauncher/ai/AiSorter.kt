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
import org.json.JSONObject

/**
 * Sorts app names into drawer tabs with Claude, using the user's own API key. Only the
 * numbered app names are sent; the answer names tabs and lists app numbers.
 */
object AiSorter {
    const val AVAILABLE = true

    suspend fun sort(apiKey: String, names: List<String>, language: String): List<SuggestedTab> = withContext(Dispatchers.IO) {
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
        try {
            val list = names.mapIndexed { i, name -> "$i. $name" }.joinToString("\n")
            val params = MessageCreateParams.builder()
                .model("claude-opus-5-6")
                .maxTokens(16000L)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .outputConfig(
                    BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.LOW)
                        .format(BetaJsonOutputFormat.builder().schema(schema()).build())
                        .build(),
                )
                .addUserMessage(
                    """
                    These are the apps on someone's phone, by number. Group them into drawer tabs
                    for their home screen: 3 to 8 tabs of apps that belong together, each with a
                    short name of one or two words in this language: $language. Put every app in
                    the one tab that fits it best; leave out an app only if no tab fits at all.

                    $list
                    """.trimIndent(),
                )
                .build()
            val response = client.beta().messages().create(params)
            val stop = response.stopReason().orElse(null)
            if (stop != BetaStopReason.END_TURN) throw AiSortException("stop: $stop")
            val text = response.content().mapNotNull { block -> block.text().orElse(null)?.text() }.lastOrNull()
                ?: throw AiSortException("no answer")
            parse(text, names.size)
        } finally {
            client.close()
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
        val tabs = JSONObject(text).getJSONArray("tabs")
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
