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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

/** What a [GridEditorDialog] changes. A null range leaves that size out of the dialog. */
data class GridChoice(val columns: Int, val rows: Int, val subgrid: Boolean = false)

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
) {
    var columns by remember { mutableIntStateOf(initial.columns) }
    var rows by remember { mutableIntStateOf(initial.rows) }
    var subgrid by remember { mutableStateOf(initial.subgrid) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GridPreview(columns, rows, subgrid, Modifier.weight(1f).height(PREVIEW_HEIGHT))
                    if (rowRange != null) {
                        Spacer(Modifier.width(8.dp))
                        Stepper(
                            value = rows,
                            range = rowRange,
                            label = rowsLabel,
                            vertical = true,
                            onChange = { rows = it },
                            tag = "grid_rows",
                        )
                    }
                }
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
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(GridChoice(columns, rows, subgrid))
                    onDismiss()
                },
                modifier = Modifier.testTag("grid_ok"),
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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
