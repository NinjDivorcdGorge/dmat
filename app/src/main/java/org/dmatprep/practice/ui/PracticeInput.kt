package org.dmatprep.practice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun PracticeNumberSlots(
    labels: List<String>, values: List<String>, active: Int, enabled: Boolean, select: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (enabled) Text("Enter a whole number from 1 to 20.", style = MaterialTheme.typography.bodyMedium)
        labels.indices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index ->
                    val value = values.getOrNull(index).orEmpty()
                    val picked = enabled && active == index
                    NumberControl({ select(index) }, Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                        selected = picked
                        contentDescription = "${labels[index]}, ${value.ifBlank { "empty" }}"
                    }, enabled = enabled, selected = picked) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[index], color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge)
                            Text(value.ifBlank { "—" }, color = if (picked) colors.onPrimaryContainer else colors.onSurface,
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun PracticeNumberPad(digit: (String) -> Unit, erase: () -> Unit, next: (() -> Unit)?) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 350.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            (1..9).chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { number ->
                        NumberControl({ digit(number.toString()) }, Modifier.weight(1f).height(48.dp)) {
                            Text(number.toString(), color = ink, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NumberControl(erase, Modifier.weight(1f).height(48.dp).semantics { contentDescription = "Delete digit" }) {
                    Text("⌫", color = ink, style = MaterialTheme.typography.titleMedium)
                }
                NumberControl({ digit("0") }, Modifier.weight(1f).height(48.dp)) {
                    Text("0", color = ink, style = MaterialTheme.typography.titleMedium)
                }
                if (next == null) Spacer(Modifier.weight(1f))
                else NumberControl(next, Modifier.weight(1f).height(48.dp).semantics { contentDescription = "Next answer" }) {
                    Text("→", color = ink, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
internal fun PracticeKeyboardToggle(native: Boolean, modifier: Modifier = Modifier, toggle: () -> Unit) {
    val ink = MaterialTheme.colorScheme.primary
    NumberControl(toggle, modifier.size(width = 58.dp, height = 54.dp).semantics {
        contentDescription = if (native) "Use number pad" else "Use keyboard"
    }) {
        Canvas(Modifier.size(24.dp)) {
            val unit = size.width / 24
            if (native) {
                for (row in 0..2) for (column in 0..2) {
                    drawRoundRect(ink, Offset((4 + column * 6) * unit, (4 + row * 6) * unit),
                        Size(4 * unit, 4 * unit), CornerRadius(unit))
                }
            } else {
                drawRoundRect(ink, Offset(2 * unit, 5 * unit), Size(20 * unit, 14 * unit),
                    CornerRadius(3 * unit), style = Stroke(1.7f * unit))
                for (row in 0..1) for (column in 0..4) {
                    drawCircle(ink, unit, Offset((6 + column * 3) * unit, (8.6f + row * 3) * unit))
                }
                drawRoundRect(ink, Offset(7f * unit, 14f * unit), Size(10 * unit, 1.7f * unit), CornerRadius(unit))
            }
        }
    }
}

@Composable
private fun NumberControl(
    action: () -> Unit, modifier: Modifier, enabled: Boolean = true, selected: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val face = if (selected) palette.primaryContainer else palette.surface
    val edge = if (selected) palette.primary else palette.outlineVariant
    RaisedControl(action, modifier.border(2.dp, edge, shape), enabled, face, edge, shape, 4.dp) { content() }
}
