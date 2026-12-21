package love.xiaomu.radesign.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil

/// Cartesian dB pattern plot (Apple-style: hairline grid, single accent line).
@Composable
fun PatternPlot(
    angles: List<Double>,
    gainsDb: List<Double>,
    modifier: Modifier = Modifier,
) {
    if (angles.isEmpty() || gainsDb.isEmpty()) return
    val minGain = gainsDb.minOrNull() ?: -40.0
    // Window: at least down to -20 dB, follow data deeper (clamped at -60).
    val yMin = minGain.coerceAtLeast(-60.0).coerceAtMost(-20.0)
    val yMax = 2.0
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        fontFamily = MaterialTheme.typography.bodySmall.fontFamily,
        fontSize = 10.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val curveColor = MaterialTheme.colorScheme.primary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .padding(horizontal = 4.dp),
    ) {
        val left = 36.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val aMin = angles.first()
        val aMax = angles.last()

        fun px(a: Double): Float = left + ((a - aMin) / (aMax - aMin) * (right - left)).toFloat()
        fun py(db: Double): Float = (bottom - ((db - yMin) / (yMax - yMin) * (bottom - top))).toFloat()

        // Horizontal grid every 10 dB with labels.
        var db = ceil(yMin / 10.0) * 10.0
        while (db <= yMax) {
            val y = py(db)
            drawLine(gridColor, Offset(left, y), Offset(right, y), 1f)
            drawText(
                measurer,
                db.toInt().toString(),
                topLeft = Offset(2.dp.toPx(), y - 6.dp.toPx() / 2),
                style = labelStyle,
            )
            db += 10.0
        }
        // Vertical grid: 45° steps on the full-circle azimuth cut (labels
        // would otherwise overlap), 30° on the elevation cut. Tick labels
        // are centered on the tick and clamped inside the plot area.
        val stepDeg = if (aMax - aMin > 200.0) 45.0 else 30.0
        var a = ceil(aMin / stepDeg) * stepDeg
        while (a <= aMax + 1e-9) {
            val x = px(a)
            drawLine(gridColor, Offset(x, top), Offset(x, bottom), 1f)
            val label = "${a.toInt()}°"
            val layout = measurer.measure(
                androidx.compose.ui.text.AnnotatedString(label),
                labelStyle,
            )
            val lx = (x - layout.size.width / 2f)
                .coerceIn(left, right - layout.size.width)
            drawText(
                layout,
                topLeft = Offset(lx, bottom + 4.dp.toPx()),
                color = labelStyle.color,
            )
            a += stepDeg
        }
        // Curve.
        val path = Path()
        var started = false
        for (i in angles.indices) {
            val g = gainsDb[i].coerceIn(yMin, yMax)
            val x = px(angles[i])
            val y = py(g)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
        drawPath(path, curveColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}
