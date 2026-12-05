package id.movio.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.movio.app.ui.theme.InterFamily
import id.movio.app.ui.theme.InterTightFamily
import id.movio.app.ui.theme.MovioRadius
import id.movio.domain.PosterMachine

/**
 * Penggambar Poster Mesin di Compose — mengikuti komposisi posters.js pada
 * kanvas desain 300x450 (poster 2:3): gradasi palet diagonal, dua cincin
 * busur terpotong di sudut benih, pita cahaya diagonal 4.5%, scrim bawah,
 * label genre·tahun + judul Inter Tight 800.
 *
 * Catatan pemetaan: grain feTurbulence 5% TIDAK digambar — Compose tidak
 * punya padanan langsungnya; cincin busur digambar sebagai 3 busur eksplisit
 * (padanan dasharray SVG).
 */
@Composable
fun PosterMachineView(
    spec: PosterMachine.PosterSpec,
    modifier: Modifier = Modifier,
    showText: Boolean = true,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(MovioRadius.Poster)),
    ) {
        val widthDp = maxWidth
        val scale = widthDp.value / 300f
        val top = Color(spec.paletteTop.removePrefix("#").toLong(16) or 0xFF000000)
        val bottom = Color(spec.paletteBottom.removePrefix("#").toLong(16) or 0xFF000000)
        val tint = Color(
            red = spec.tint.r,
            green = spec.tint.g,
            blue = spec.tint.b,
        )

        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Gradasi palet (JS: linearGradient 0,0 -> 0.35,1).
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(top, bottom),
                    start = Offset(0f, 0f),
                    end = Offset(0.35f * w, h),
                ),
            )
            // Dua cincin busur di sudut benih.
            val cx = spec.centerXFraction * w
            val cy = spec.centerYFraction * h
            fun ring(radius: Float, strokeW: Float, alpha: Float, rotOffset: Float) {
                for (i in 0 until 3) {
                    drawArc(
                        color = tint.copy(alpha = alpha),
                        startAngle = spec.rotationDeg + rotOffset + i * 120f,
                        sweepAngle = 100f,
                        useCenter = false,
                        topLeft = Offset(cx - radius, cy - radius),
                        size = Size(2f * radius, 2f * radius),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                }
            }
            val rOuter = 0.78f * w
            ring(rOuter, 27f / 300f * w, 0.55f, 0f)
            ring(rOuter * 0.68f, 16f / 300f * w, 0.40f, 40f)
            // Pita cahaya diagonal (JS: rect diputar -14 derajat, putih 4.5%).
            withTransform({ rotate(-14f, center) }) {
                drawRect(
                    color = Color.White.copy(alpha = 0.045f),
                    topLeft = Offset(-0.2f * h, 0.52f * h),
                    size = Size(1.5f * w, 0.16f * h),
                )
            }
            // Scrim bawah (JS: hitam 0 -> 0.62 mulai 45%).
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.62f),
                    ),
                    startY = 0f,
                    endY = h,
                ),
            )
        }

        val metaLabel = listOfNotNull(
            spec.genre.trim().takeIf { it.isNotEmpty() }?.uppercase(),
            spec.year.takeIf { it > 0 }?.toString(),
        ).joinToString(" · ")

        if (showText) Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = (18f * scale).dp, end = (12f * scale).dp, bottom = (20f * scale).dp),
        ) {
            if (metaLabel.isNotEmpty()) {
                Text(
                    text = metaLabel,
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.W600,
                    fontSize = (10.5f * scale).sp,
                    letterSpacing = (2.6f * scale).sp,
                    color = Color(0xFFC9C9D2),
                )
                Spacer(modifier = Modifier.height((8f * scale).dp))
            }
            for (line in spec.titleLines) {
                Text(
                    text = line,
                    fontFamily = InterTightFamily,
                    fontWeight = FontWeight.W800,
                    fontSize = (29f * scale).sp,
                    lineHeight = (29f * 1.04f * scale).sp,
                    letterSpacing = (0.5f * scale).sp,
                    color = Color(0xFFFAFAF8),
                )
            }
        }
    }
}
