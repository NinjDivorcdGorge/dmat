package org.dmatprep.practice.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun LightningFlash(event: Any, color: Color, modifier: Modifier = Modifier) {
    val still = LocalPrepSettings.current.reducedMotion
    if (still) return
    var played by rememberSaveable(event) { mutableStateOf(false) }
    val progress = remember(event) { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(event) {
        if (!played) {
            played = true
            progress.animateTo(1f, tween(280, easing = LinearEasing))
        }
    }
    Spacer(modifier.drawWithCache {
        val center = Offset(size.width / 2, size.height / 2)
        val branches = listOf(-1, 1).map { side ->
            val edge = side * center.x
            val rise = side * size.height
            val trace = Path().apply {
                moveTo(center.x + edge * .32f, center.y - rise * .08f)
                lineTo(center.x + edge * .5f, center.y + rise * .19f)
                lineTo(center.x + edge * .58f, center.y - rise * .05f)
                lineTo(center.x + edge * .78f, center.y + rise * .08f)
                lineTo(center.x + edge * .94f, center.y + rise * .35f)
            }
            val measure = PathMeasure()
            measure.setPath(trace, false)
            measure to (center + Offset(edge * .84f, -rise * .22f))
        }
        val visible = Path()
        val glow = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val line = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawBehind {
            val frame = progress.value
            if (frame >= 1f) return@onDrawBehind
            val reach = (frame / .46f).coerceIn(0f, 1f)
            val opacity = 1f - ((frame - .32f) / .68f).coerceIn(0f, 1f)
            branches.forEach { (measure, spark) ->
                visible.reset()
                measure.getSegment(0f, measure.length * reach, visible, true)
                drawPath(visible, color.copy(alpha = opacity * .26f), style = glow)
                drawPath(visible, color.copy(alpha = opacity), style = line)
                if (reach > .75f) drawCircle(color.copy(alpha = opacity), 1.4.dp.toPx(), spark)
            }
        }
    })
}
