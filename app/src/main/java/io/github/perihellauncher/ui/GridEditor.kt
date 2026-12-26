// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.perihellauncher.R
import io.github.perihellauncher.core.GridAlign
import io.github.perihellauncher.core.ScreenPosition

/** What a [GridEditorDialog] changes. A null range leaves that size out of the dialog. */
data class GridChoice(val columns: Int, val rows: Int, val subgrid: Boolean = false, val align: GridAlign = GridAlign.FILL)

/**
 * A grid per screen position: the dialog shows Portrait, Landscape and Unfolded at the top,
 * starting at [initial], and saves every position that was changed.
 */
class PositionChoices(
    val initial: ScreenPosition,
    val choices: Map<ScreenPosition, GridChoice>,
    val onConfirm: (ScreenPosition, GridChoice) -> Unit,
    val rowRange: (ScreenPosition) -> IntRange? = { null },
    val showAlign: Boolean = false,
    /** What the preview shows for a choice, when that differs from the choice itself (the dock sideways). */
    val preview: (ScreenPosition, GridChoice) -> GridChoice = { _, c -> c },
)

/**
 * A grid size picker with a live preview: + and − for the columns below the preview and
 * for the rows beside it, and optionally a switch for subgrid positioning.
 *
 * [columnRange] null: one fixed column (the dock). [rowRange] null: the rows only show
 * in the preview (the drawer scrolls, so only its columns count).
 */
@Composable
fun GridEditorDialog(
    title: String,
    initial: GridChoice,
    columnRange: IntRange?,
    rowRange: IntRange?,
    showSubgrid: Boolean,
    onConfirm: (GridChoice) -> Unit,
    onDismiss: () -> Unit,
    rowsLabel: String = stringResource(R.string.settings_rows),
    positions: PositionChoices? = null,
) {
    var position by remember { mutableStateOf(positions?.initial ?: ScreenPosition.PORTRAIT) }
    val edited = remember { mutableStateMapOf<ScreenPosition, GridChoice>() }
    fun choiceOf(p: ScreenPosition): GridChoice = edited[p] ?: positions?.choices?.get(p) ?: initial
    var columns by remember { mutableIntStateOf(choiceOf(position).columns) }
    var rows by remember { mutableIntStateOf(choiceOf(position).rows) }
    var subgrid by remember { mutableStateOf(choiceOf(position).subgrid) }
    var align by remember { mutableStateOf(choiceOf(position).align) }
    // Every change is kept per position, so switching back and forth loses nothing.
    fun keep() {
        if (positions != null) edited[position] = GridChoice(columns, rows, subgrid, align)
    }
    val config = LocalConfiguration.current
    val sideways = config.screenWidthDp > config.screenHeightDp
    // Sideways: the height left for the dialog's content, after its title, buttons and margins.
    val sideBudget = (config.screenHeightDp.dp - 190.dp).coerceIn(140.dp, PREVIEW_HEIGHT)
    val shownRowRange = if (positions != null) positions.rowRange(position) ?: rowRange else rowRange
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !sideways),
        modifier = if (sideways) Modifier.widthIn(max = 760.dp).padding(horizontal = 24.dp) else Modifier,
        title = { Text(title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().then(if (sideways) Modifier else Modifier.verticalScroll(rememberScrollState())),
            ) {
                val chipsPart = @Composable {
                    if (positions != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState()).testTag("grid_positions")) {
                            ScreenPosition.entries.forEach { p ->
                                FilterChip(
                                    selected = p == position,
                                    onClick = {
                                        keep()
                                        position = p
                                        val c = choiceOf(p)
                                        columns = c.columns
                                        rows = c.rows
                                        subgrid = c.subgrid
                                        align = c.align
                                    },
                                    label = { Text(stringResource(positionLabel(p)), maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("grid_position_${p.name.lowercase()}"),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                // Held sideways the dialog has little height: preview and settings stand side by side.
                val previewPart = @Composable {
                    val previewHeight = if (sideways) sideBudget else PREVIEW_HEIGHT
                    val shown = positions?.preview?.invoke(position, GridChoice(columns, rows, subgrid)) ?: GridChoice(columns, rows, subgrid)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GridPreview(shown.columns, shown.rows, subgrid, Modifier.weight(1f).height(previewHeight))
                        if (shownRowRange != null) {
                            Spacer(Modifier.width(8.dp))
                            Stepper(
                                value = rows.coerceIn(shownRowRange),
                                range = shownRowRange,
                                label = rowsLabel,
                                vertical = true,
                                onChange = { rows = it },
                                tag = "grid_rows",
                            )
                        }
                    }
                }
                val controlsPart = @Composable {
                    if (columnRange != null) {
                        Spacer(Modifier.height(8.dp))
                        Stepper(
                            value = columns,
                            range = columnRange,
                            label = stringResource(R.string.settings_columns),
                            vertical = false,
                            onChange = { columns = it },
                            tag = "grid_columns",
                        )
                    }
                    if (positions?.showAlign == true) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.grid_align), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
                        Text(
                            stringResource(R.string.grid_align_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        // Two rows of two, so every choice fits, also in the narrow side column.
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("grid_align")) {
                            GridAlign.entries.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { a ->
                                        FilterChip(
                                            selected = a == align,
                                            onClick = { align = a },
                                            label = { Text(stringResource(alignLabel(a)), maxLines = 1, softWrap = false) },
                                            modifier = Modifier.testTag("grid_align_${a.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (showSubgrid) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { subgrid = !subgrid }
                                .testTag("grid_subgrid"),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.grid_subgrid), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    stringResource(R.string.grid_subgrid_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Checkbox(checked = subgrid, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
                if (sideways) {
                    // The preview takes the height there is; the settings beside it scroll on their own.
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) { previewPart() }
                        Spacer(Modifier.width(16.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f).height(sideBudget).verticalScroll(rememberScrollState()),
                        ) {
                            chipsPart()
                            controlsPart()
                        }
                    }
                } else {
                    chipsPart()
                    previewPart()
                    controlsPart()
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (positions != null) {
                        keep()
                        edited.forEach { (p, c) -> positions.onConfirm(p, c) }
                    } else {
                        onConfirm(GridChoice(columns, rows, subgrid))
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("grid_ok"),
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

fun positionLabel(position: ScreenPosition): Int = when (position) {
    ScreenPosition.PORTRAIT -> R.string.position_portrait
    ScreenPosition.LANDSCAPE -> R.string.position_landscape
    ScreenPosition.UNFOLDED -> R.string.position_unfolded
}

private fun alignLabel(align: GridAlign): Int = when (align) {
    GridAlign.FILL -> R.string.align_fill
    GridAlign.START -> R.string.align_start
    GridAlign.CENTER -> R.string.align_center
    GridAlign.END -> R.string.align_end
}

/** Rounded squares in the chosen grid, as large as the room allows. */
@Composable
private fun GridPreview(columns: Int, rows: Int, subgrid: Boolean, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    val line = MaterialTheme.colorScheme.outlineVariant
    BoxWithConstraints(modifier.testTag("grid_preview"), contentAlignment = Alignment.Center) {
        val cell: Dp = minOf(maxWidth / columns, maxHeight / rows)
        Box(Modifier.size(cell * columns, cell * rows)) {
            for (row in 0 until rows) for (column in 0 until columns) {
                Box(
                    Modifier
                        .padding(start = cell * column, top = cell * row)
                        .size(cell)
                        .padding(cell / 10)
                        .background(color, RoundedCornerShape(cell / 4)),
                )
            }
            if (subgrid) {
                // Thin lines through the middle of the cells: the half steps icons can snap to.
                for (column in 0 until columns) {
                    Box(Modifier.padding(start = cell * column + cell / 2).width(1.dp).height(cell * rows).background(line))
                }
                for (row in 0 until rows) {
                    Box(Modifier.padding(top = cell * row + cell / 2).height(1.dp).width(cell * columns).background(line))
                }
            }
        }
    }
}

/** − value + in a row, or + value − stacked, as in the grid editor. */
@Composable
private fun Stepper(value: Int, range: IntRange, label: String, vertical: Boolean, onChange: (Int) -> Unit, tag: String) {
    val minus = @Composable {
        IconButton(
            onClick = { onChange((value - 1).coerceIn(range)) },
            enabled = value > range.first,
            modifier = Modifier.testTag("${tag}_minus"),
        ) { Icon(painterResource(R.drawable.ic_remove), contentDescription = "$label −") }
    }
    val plus = @Composable {
        IconButton(
            onClick = { onChange((value + 1).coerceIn(range)) },
            enabled = value < range.last,
            modifier = Modifier.testTag("${tag}_plus"),
        ) { Icon(painterResource(R.drawable.ic_add), contentDescription = "$label +") }
    }
    val number = @Composable {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(32.dp).semantics { contentDescription = "$label $value" }.testTag("${tag}_value"),
        )
    }
    if (vertical) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            plus()
            number()
            minus()
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            minus()
            Spacer(Modifier.width(24.dp))
            number()
            Spacer(Modifier.width(24.dp))
            plus()
        }
    }
}

private val PREVIEW_HEIGHT = 280.dp
