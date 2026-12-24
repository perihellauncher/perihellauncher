// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ai

/** A tab the AI proposes: a name and the positions of its apps in the list that was sent. */
data class SuggestedTab(val name: String, val apps: List<Int>)

open class AiSortException(message: String) : Exception(message)
