// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ai

/**
 * The AI services that can sort the drawer. All but Claude speak the OpenAI chat format;
 * [CUSTOM] is any server with that format at an address the user types (Ollama, LM Studio,
 * OpenRouter and so on).
 */
enum class AiProvider(val label: String, val defaultModel: String, val baseUrl: String, val needsKey: Boolean = true) {
    CLAUDE("Claude (Anthropic)", "claude-opus-5-6", "https://api.anthropic.com"),
    OPENAI("ChatGPT (OpenAI)", "gpt-6-luna", "https://api.openai.com/v1"),
    GEMINI("Gemini (Google)", "gemini-3.8-flash", "https://generativelanguage.googleapis.com/v1beta/openai"),
    MISTRAL("Mistral", "mistral-small-latest", "https://api.mistral.ai/v1"),
    CUSTOM("", "", "", needsKey = false),
    ;

    companion object {
        fun of(name: String?): AiProvider = entries.firstOrNull { it.name == name } ?: CLAUDE
    }
}

/** What the user set up for AI sorting. [model] and [url] fall back to the provider's own. */
data class AiSettings(
    val provider: AiProvider = AiProvider.CLAUDE,
    val key: String = "",
    val model: String = "",
    val url: String = "",
) {
    val modelOrDefault: String get() = model.ifBlank { provider.defaultModel }
    val urlOrDefault: String get() = url.ifBlank { provider.baseUrl }.trimEnd('/')
    val ready: Boolean get() = (key.isNotBlank() || !provider.needsKey) && modelOrDefault.isNotBlank() && urlOrDefault.isNotBlank()
}
