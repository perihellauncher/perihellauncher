// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.text.Normalizer
import java.util.Locale

/** Makes text comparable regardless of case and accents ("Étoile" matches "etoile"). */
object TextNormalizer {
    private val combiningMarks = Regex("\\p{Mn}+")

    fun normalize(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .lowercase(Locale.ROOT)
}
