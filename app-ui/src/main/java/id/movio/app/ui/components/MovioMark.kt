package id.movio.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/**
 * Marka Monumen: huruf M gambar-sendiri pada kanvas 256 — batang
 * ekstra-tebal, lembah dalam yang turun sampai dekat garis dasar,
 * tanpa ornamen. Tersedia dua potongan geometri: master untuk
 * ukuran 24 dp ke atas, dan potongan kecil (batang lebih tebal,
 * lembah terangkat) untuk di bawah 24 dp supaya lubang huruf
 * tidak menutup saat marka tampil sangat kecil. SVG aslinya
 * tersimpan di assets/mark.svg.
 */
@Composable
fun MovioMark(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
) {
    Canvas(modifier = modifier) {
        val scale = size.minDimension / 256f
        val dx = (size.width - 256f * scale) / 2f
        val dy = (size.height - 256f * scale) / 2f
        val points = if (size.minDimension / density < 24f) MARK_SMALL else MARK_MASTER
        val path = Path().apply {
            points.forEachIndexed { index, point ->
                val x = dx + point.first * scale
                val y = dy + point.second * scale
                if (index == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(path, color = tint)
    }
}

private val MARK_MASTER = listOf(
    28f to 208f, 28f to 48f, 84f to 48f, 128f to 152f, 172f to 48f, 228f to 48f,
    228f to 208f, 172f to 208f, 172f to 98f, 128f to 202f, 84f to 98f, 84f to 208f,
)

private val MARK_SMALL = listOf(
    25f to 208f, 25f to 48f, 87f to 48f, 128f to 140f, 169f to 48f, 231f to 48f,
    231f to 208f, 169f to 208f, 169f to 94f, 128f to 186f, 87f to 94f, 87f to 208f,
)
