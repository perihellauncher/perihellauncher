// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ai

import org.json.JSONObject

/**
 * The question for AI sorting and the reading of its answer. Shared by the AI services of
 * the full edition and by sorting through an AI chat of your own, which works in both
 * editions: Perihel copies the question, the user pastes the answer.
 */
object AiPrompt {
    private const val MAX_TABS = 8

    fun prompt(names: List<String>, language: String): String {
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
        """.trimIndent() + "\n\n" + list
    }

    /** Reads the answer; app numbers out of range, repeats and empty tabs are dropped. */
    fun parse(text: String, count: Int): List<SuggestedTab> {
        // Some models think aloud first (<think>…</think>) or wrap the JSON in a code block or
        // a sentence; text copied from a chat app can carry Markdown escapes such as \[ or \" and
        // HTML entities. Drop all that and read from the first brace before "tabs".
        val clean = text.replace(Regex("(?s)<think>.*?</think>"), "")
            .replace(Regex("""\\([\[\]_*{}"])"""), "$1")
            .replace("&quot;", "\"").replace("&#34;", "\"").replace("&amp;", "&").replace("&#39;", "'")
            .replace('“', '"').replace('”', '"')
        val tabsAt = clean.indexOf("\"tabs\"")
        val start = if (tabsAt >= 0) clean.lastIndexOf('{', tabsAt) else clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiSortException("no JSON in the answer: ${clean.take(200)}")
        val tabs = JSONObject(clean.substring(start, end + 1)).getJSONArray("tabs")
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
    fun tidy(tabs: List<SuggestedTab>): List<SuggestedTab> {
        val kept = tabs.filter { it.apps.size >= 2 }
        return if (kept.size <= MAX_TABS) kept else kept.sortedByDescending { it.apps.size }.take(MAX_TABS)
    }
}
