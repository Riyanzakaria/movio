package id.movio.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import id.movio.app.ui.theme.MovioColors

/**
 * Marka Cincin Sumber (dok. 24) digambar prosedural — geometri persis
 * design/identity/mark.svg: lingkaran r16.5 pada kotak 48, tiga busur
 * 100 derajat berjeda 20 derajat diputar -35 derajat, ketebalan 4.4 ujung
 * membulat; segitiga putar koral di tengah (20.8,17.8)-(20.8,30.2)-(30.4,24),
 * garis tepi 2.4 sambungan membulat. SVG asli juga tersimpan di assets/mark.svg.
 */
@Composable
fun MovioMark(
    modifier: Modifier = Modifier,
    arcColor: Color = MovioColors.TextPrimary,
    coreColor: Color = MovioColors.Accent,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f
        val unit = s / 48f
        val stroke = 4.4f * unit
        val r = 16.5f * unit
        val arcTopLeft = Offset(center.x - r, center.y - r)
        val arcSize = Size(2f * r, 2f * r)
        for (i in 0 until 3) {
            drawArc(
                color = arcColor,
                startAngle = -35f + i * 120f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        val tri = Path().apply {
            moveTo(ox + 20.8f * unit, oy + 17.8f * unit)
            lineTo(ox + 20.8f * unit, oy + 30.2f * unit)
            lineTo(ox + 30.4f * unit, oy + 24f * unit)
            close()
        }
        drawPath(tri, color = coreColor)
        drawPath(
            tri,
            color = coreColor,
            style = Stroke(width = 2.4f * unit, join = StrokeJoin.Round),
        )
    }
}
