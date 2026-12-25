// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui.theme

import android.content.Context
import android.net.Uri
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.perihellauncher.R
import io.github.perihellauncher.core.FontChoice
import io.github.perihellauncher.core.FontFiles
import io.github.perihellauncher.core.FontSetup
import io.github.perihellauncher.core.FontWeightChoice
import java.io.File

/** A font that ships with Perihel. */
data class BundledFont(val id: String, val name: String, val resource: Int)

/** The clock's font and weight; the rest of the text follows the theme's typography. */
data class ClockFont(val family: FontFamily = FontFamily.Default, val weight: FontWeight = FontWeight.Light)

val LocalClockFont = staticCompositionLocalOf { ClockFont() }

/**
 * Finds the fonts Perihel can use: the phone's own, the ones that ship with Perihel and font files
 * in its own storage (picked by the user or fetched from the catalogue).
 */
object Fonts {
    /** The fonts that ship with Perihel. */
    val bundled: List<BundledFont> = listOf(
        BundledFont("inter", "Inter", R.font.inter),
        BundledFont("nunito", "Nunito", R.font.nunito),
        BundledFont("space_grotesk", "Space Grotesk", R.font.space_grotesk),
    )

    /** A variable font file with the weights Perihel uses. */
    private fun variable(resource: Int): FontFamily = FontFamily(
        listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.Bold).map { weight ->
            Font(resource, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
        },
    )

    private fun folder(context: Context) = File(context.filesDir, "fonts")

    /** The font files in Perihel's storage, by name. */
    fun files(context: Context): List<String> =
        folder(context).listFiles()?.map { it.name }?.filter(FontFiles::isSafeName)?.sorted().orEmpty()

    /** The font for [choice]; the phone's own font when it is missing or broken. */
    fun family(context: Context, choice: FontChoice): FontFamily = when (choice) {
        FontChoice.System -> FontFamily.Default
        is FontChoice.Bundled -> bundled.firstOrNull { it.id == choice.id }?.let { variable(it.resource) }
            ?: FontFamily.Default
        is FontChoice.File -> {
            val file = File(folder(context), choice.name)
            if (file.isFile && readable(file)) FontFamily(Font(file)) else FontFamily.Default
        }
    }

    /**
     * Copies a font file the user picked into Perihel's storage. Returns its name, or null when it
     * is not a font Android can read.
     */
    fun import(context: Context, uri: Uri, displayName: String?): String? {
        val dir = folder(context).apply { mkdirs() }
        val name = FontFiles.nameFor(displayName)
        val target = File(dir, name)
        val temp = File(dir, "$name.part")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { input.copyLimited(it, MAX_BYTES) }
            } ?: return null
            if (!readable(temp)) {
                temp.delete()
                return null
            }
            temp.renameTo(target)
            name
        }.getOrElse {
            temp.delete()
            null
        }
    }

    /** Copies a font file (one fetched from the catalogue) into Perihel's storage, as [name]. */
    fun importFile(context: Context, file: File, name: String): String? {
        val safe = FontFiles.nameFor(name)
        if (!readable(file)) return null
        val dir = folder(context).apply { mkdirs() }
        return runCatching { file.copyTo(File(dir, safe), overwrite = true); safe }.getOrNull()
    }

    /** True when Android can read [file] as a font. */
    fun isFont(file: File): Boolean = readable(file)

    /** Removes a font file from Perihel's storage. */
    fun delete(context: Context, name: String) {
        if (FontFiles.isSafeName(name)) File(folder(context), name).delete()
    }

    /** True when Android can read [file] as a font. */
    private fun readable(file: File): Boolean = runCatching {
        // Throws when the file is not a font.
        android.graphics.fonts.Font.Builder(file).build()
        true
    }.getOrDefault(false)

    /** Material's text styles in [family], with the labels at [FontSetup.labelSize] and weight. */
    fun typography(family: FontFamily, setup: FontSetup): Typography {
        val base = Typography()
        val labelScale = setup.labelSize / 100f
        val labelWeight = weight(setup.labelWeight, FontWeight.Medium)
        fun TextStyle.f() = copy(fontFamily = family)
        fun TextStyle.label() = copy(
            fontFamily = family,
            fontSize = fontSize * labelScale,
            lineHeight = lineHeight * labelScale,
            fontWeight = labelWeight,
        )
        return base.copy(
            displayLarge = base.displayLarge.f(),
            displayMedium = base.displayMedium.f(),
            displaySmall = base.displaySmall.f(),
            headlineLarge = base.headlineLarge.f(),
            headlineMedium = base.headlineMedium.f(),
            headlineSmall = base.headlineSmall.f(),
            titleLarge = base.titleLarge.f(),
            titleMedium = base.titleMedium.f(),
            titleSmall = base.titleSmall.f(),
            bodyLarge = base.bodyLarge.f(),
            bodyMedium = base.bodyMedium.f(),
            bodySmall = base.bodySmall.f(),
            labelLarge = base.labelLarge.f(),
            labelMedium = base.labelMedium.label(),
            labelSmall = base.labelSmall.f(),
        )
    }

    /** The weight for a choice; [normal] is what "normal" means for that text. */
    fun weight(choice: FontWeightChoice, normal: FontWeight = FontWeight.Normal): FontWeight = when (choice) {
        FontWeightChoice.LIGHT -> FontWeight.Light
        FontWeightChoice.NORMAL -> normal
        FontWeightChoice.BOLD -> FontWeight.Bold
    }

    private const val MAX_BYTES = 8L * 1024 * 1024
}

/** Copies at most [limit] bytes; a bigger file is not a font we want. */
private fun java.io.InputStream.copyLimited(out: java.io.OutputStream, limit: Long) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        require(total <= limit) { "Font file too big" }
        out.write(buffer, 0, read)
    }
}
