// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.settings

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.perihellauncher.BuildConfig
import io.github.perihellauncher.R
import io.github.perihellauncher.core.FontChoice
import io.github.perihellauncher.core.FontSetup
import io.github.perihellauncher.core.FontWeightChoice
import io.github.perihellauncher.ui.theme.CatalogEntry
import io.github.perihellauncher.ui.theme.CatalogFont
import io.github.perihellauncher.ui.theme.FontCatalog
import io.github.perihellauncher.ui.theme.Fonts
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fonts: the main font, the clock's font, label size and weight, and own font files. */
@Composable
internal fun FontsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val setup by viewModel.fontSetup.collectAsStateWithLifecycle()
    var files by remember { mutableStateOf(Fonts.files(context)) }
    val scope = rememberCoroutineScope()
    val notAFont = stringResource(R.string.fonts_not_a_font)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) { Fonts.import(context, uri, displayName(context, uri)) }
            if (name == null) {
                Toast.makeText(context, notAFont, Toast.LENGTH_LONG).show()
            } else {
                files = Fonts.files(context)
                // A new font is used straight away; it can be picked for the clock too.
                viewModel.setMainFont(FontChoice.File(name))
            }
        }
    }
    var browsing by remember { mutableStateOf(false) }
    if (browsing) {
        FontCatalogDialog(
            onUse = { font ->
                browsing = false
                val name = Fonts.importFile(context, font.file, font.name.replace(' ', '_') + ".ttf")
                if (name == null) {
                    Toast.makeText(context, notAFont, Toast.LENGTH_LONG).show()
                } else {
                    files = Fonts.files(context)
                    viewModel.setMainFont(FontChoice.File(name))
                }
            },
            onDismiss = { browsing = false },
        )
    }
    val choices: List<Pair<FontChoice, String>> = buildList {
        add(FontChoice.System to stringResource(R.string.fonts_system))
        Fonts.bundled.forEach { add(FontChoice.Bundled(it.id) to it.name) }
        files.forEach { add(FontChoice.File(it) to it.substringBeforeLast('.')) }
    }
    // The families for the previews, built once per list.
    val families = remember(choices.map { it.first }) { choices.associate { (c, _) -> c to Fonts.family(context, c) } }

    TopBar(stringResource(R.string.settings_fonts), onBack)
    LazyColumn(Modifier.testTag("fonts_screen")) {
        item { SubTitle(stringResource(R.string.fonts_main)) }
        choices.forEach { (choice, name) ->
            item {
                FontRow(
                    name = name,
                    family = families[choice] ?: FontFamily.Default,
                    selected = setup.main == choice,
                    onClick = { viewModel.setMainFont(choice) },
                    onDelete = (choice as? FontChoice.File)?.let { file ->
                        {
                            Fonts.delete(context, file.name)
                            files = Fonts.files(context)
                            if (setup.main == file) viewModel.setMainFont(FontChoice.System)
                            if (setup.clock == file) viewModel.setClockFont(null)
                        }
                    },
                )
            }
        }
        item {
            OutlinedButton(
                onClick = { picker.launch(FONT_TYPES) },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).testTag("font_import"),
            ) { Text(stringResource(R.string.fonts_import)) }
        }
        if (BuildConfig.FULL_EDITION) {
            item {
                OutlinedButton(
                    onClick = { browsing = true },
                    modifier = Modifier.padding(horizontal = 24.dp).testTag("font_catalogue"),
                ) { Text(stringResource(R.string.fonts_catalogue)) }
            }
        }
        item {
            val guide = stringResource(R.string.fonts_guide_url)
            TextButton(
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(guide))) },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text(stringResource(R.string.fonts_where)) }
        }

        item { SubTitle(stringResource(R.string.fonts_clock)) }
        item {
            FontRow(
                name = stringResource(R.string.fonts_clock_same),
                family = families[setup.main] ?: FontFamily.Default,
                selected = setup.clock == null,
                onClick = { viewModel.setClockFont(null) },
            )
        }
        choices.forEach { (choice, name) ->
            item {
                FontRow(
                    name = name,
                    family = families[choice] ?: FontFamily.Default,
                    selected = setup.clock == choice,
                    onClick = { viewModel.setClockFont(choice) },
                )
            }
        }
        item {
            WeightRow(stringResource(R.string.fonts_clock_weight), setup.clockWeight, viewModel::setClockWeight)
        }

        item { SubTitle(stringResource(R.string.fonts_labels)) }
        item { LabelSizeRow(setup.labelSize, viewModel::setLabelSize) }
        item { WeightRow(stringResource(R.string.fonts_label_weight), setup.labelWeight, viewModel::setLabelWeight) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** One font to pick, with its name written in that font. */
@Composable
private fun FontRow(name: String, family: FontFamily, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = family), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = PREVIEW,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = family),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun WeightRow(title: String, value: FontWeightChoice, onChange: (FontWeightChoice) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontWeightChoice.entries.forEach { weight ->
                FilterChip(
                    selected = value == weight,
                    onClick = { onChange(weight) },
                    label = { Text(stringResource(weightName(weight)), fontWeight = Fonts.weight(weight)) },
                )
            }
        }
    }
}

@Composable
private fun LabelSizeRow(value: Int, onChange: (Int) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.fonts_label_size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${current.roundToInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val base = MaterialTheme.typography.labelMedium
        Text(
            text = stringResource(R.string.fonts_label_preview),
            style = base.copy(fontSize = base.fontSize * (current / value.coerceAtLeast(1))),
            modifier = Modifier.padding(vertical = 4.dp),
        )
        Slider(
            value = current,
            onValueChange = { current = (it / 5f).roundToInt() * 5f },
            onValueChangeFinished = { onChange(current.roundToInt()) },
            valueRange = FontSetup.MIN_SIZE.toFloat()..FontSetup.MAX_SIZE.toFloat(),
        )
    }
}

private fun weightName(weight: FontWeightChoice): Int = when (weight) {
    FontWeightChoice.LIGHT -> R.string.fonts_weight_light
    FontWeightChoice.NORMAL -> R.string.fonts_weight_normal
    FontWeightChoice.BOLD -> R.string.fonts_weight_bold
}

/** The name of a picked file, as the file picker shows it. */
private fun displayName(context: android.content.Context, uri: Uri): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }

private const val PREVIEW = "12:34 · Aa Bb Cc"

/** Font files come with several types, and some file pickers know none of them. */
private val FONT_TYPES = arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")

/** The online catalogue (full edition): search a family, tap it for a preview, then use it. */
@Composable
private fun FontCatalogDialog(onUse: (CatalogFont) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var families by remember { mutableStateOf<List<CatalogEntry>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf<CatalogEntry?>(null) }
    var preview by remember { mutableStateOf<CatalogFont?>(null) }
    LaunchedEffect(Unit) {
        families = runCatching { FontCatalog.families(context) }.getOrElse {
            failed = true
            emptyList()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fonts_catalogue)) },
        text = {
            Column {
                val shown = preview
                if (shown != null) {
                    val family = remember(shown) { FontFamily(Font(shown.file)) }
                    Text(shown.name, style = MaterialTheme.typography.titleLarge.copy(fontFamily = family))
                    Text(
                        text = "12:34",
                        style = MaterialTheme.typography.displayMedium.copy(fontFamily = family),
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    Text(stringResource(R.string.fonts_label_preview), style = MaterialTheme.typography.bodyLarge.copy(fontFamily = family))
                    Text(PREVIEW_SENTENCE, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = family))
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.fonts_catalogue_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("font_catalogue_search"),
                    )
                    when {
                        failed -> Text(stringResource(R.string.fonts_catalogue_failed), modifier = Modifier.padding(top = 12.dp))
                        families == null -> CircularProgressIndicator(Modifier.padding(16.dp))
                        else -> {
                            val needle = query.lowercase().replace(" ", "")
                            val matches = families.orEmpty().filter { needle in it.folder || needle in it.name.lowercase().replace(" ", "") }
                            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                                items(matches.take(MAX_SHOWN), key = { it.folder }) { family ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = loading == null) {
                                                loading = family
                                                scope.launch {
                                                    val font = runCatching { FontCatalog.fetch(context, family) }.getOrNull()
                                                    loading = null
                                                    if (font == null) failed = true else preview = font
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                    ) {
                                        Text(family.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                        if (loading == family) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val shown = preview
            if (shown != null) {
                TextButton(onClick = { onUse(shown) }, modifier = Modifier.testTag("font_catalogue_use")) {
                    Text(stringResource(R.string.fonts_catalogue_use))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (preview != null) preview = null else onDismiss() }) {
                Text(stringResource(if (preview != null) R.string.back else R.string.cancel))
            }
        },
    )
}

private const val MAX_SHOWN = 200
private const val PREVIEW_SENTENCE = "The quick brown fox jumps over the lazy dog"
