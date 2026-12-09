package org.dmatprep.practice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.dmatprep.practice.domain.FigureKind
import org.dmatprep.practice.domain.GeneralFigure

@Composable
internal fun GeneralQuestionFigure(figure: GeneralFigure) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Panel {
        Text(figure.caption, Modifier.semantics { heading() }, style = typography.titleMedium)
        FigureCells(figure.labelHeader, figure.valueHeader, header = true)
        HorizontalDivider(color = colors.outlineVariant)
        val maximum = if (figure.kind == FigureKind.BAR_CHART) figure.rows.maxOf { it.value.toDouble() } else null
        figure.rows.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                FigureCells(row.label, row.value)
                if (maximum != null) {
                    val fraction = (row.value.toDouble() / maximum).toFloat()
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.outlineVariant)) {
                        Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(colors.primary))
                    }
                }
            }
        }
    }
}

@Composable
private fun FigureCells(label: String, value: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = style)
        Text(value, Modifier.weight(1f), style = style)
    }
}
