package id.movio.app.ui.components

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors

/**
 * Ikon navigasi & putar digambar sebagai vektor geometris sederhana
 * (viewport 24) — tanpa dependensi ikon eksternal di WP0.
 */

/** Beranda — rumah. */
val HomeIcon: ImageVector = ImageVector.Builder(
    name = "Beranda", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(4f, 11f)
        lineTo(12f, 4f)
        lineTo(20f, 11f)
        lineTo(20f, 20f)
        lineTo(14.5f, 20f)
        lineTo(14.5f, 14.5f)
        lineTo(9.5f, 14.5f)
        lineTo(9.5f, 20f)
        lineTo(4f, 20f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Cari — kaca pembesar (dua lingkaran EvenOdd + gagang). */
val SearchIcon: ImageVector = ImageVector.Builder(
    name = "Cari", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(3f, 9.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 16f, 9.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 3f, 9.5f)
        close()
        moveTo(5f, 9.5f)
        arcTo(4.5f, 4.5f, 0f, true, false, 14f, 9.5f)
        arcTo(4.5f, 4.5f, 0f, true, false, 5f, 9.5f)
        close()
        moveTo(14.2f, 15.9f)
        lineTo(15.9f, 14.2f)
        lineTo(21.6f, 19.9f)
        lineTo(19.9f, 21.6f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Koleksi — map. */
val FolderIcon: ImageVector = ImageVector.Builder(
    name = "Koleksi", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(2f, 6f)
        quadTo(2f, 4f, 4f, 4f)
        lineTo(10f, 4f)
        lineTo(12f, 6f)
        lineTo(20f, 6f)
        quadTo(22f, 6f, 22f, 8f)
        lineTo(22f, 18f)
        quadTo(22f, 20f, 20f, 20f)
        lineTo(4f, 20f)
        quadTo(2f, 20f, 2f, 18f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Provider — kisi modul 2x2. */
val GridIcon: ImageVector = ImageVector.Builder(
    name = "Provider", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(4f, 4f); lineTo(11f, 4f); lineTo(11f, 11f); lineTo(4f, 11f); close()
        moveTo(13f, 4f); lineTo(20f, 4f); lineTo(20f, 11f); lineTo(13f, 11f); close()
        moveTo(4f, 13f); lineTo(11f, 13f); lineTo(11f, 20f); lineTo(4f, 20f); close()
        moveTo(13f, 13f); lineTo(20f, 13f); lineTo(20f, 20f); lineTo(13f, 20f); close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Putar — segitiga. */
val PlayIcon: ImageVector = ImageVector.Builder(
    name = "Putar", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(8f, 5f)
        lineTo(19f, 12f)
        lineTo(8f, 19f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Berikutnya — segitiga + batang. */
val NextIcon: ImageVector = ImageVector.Builder(
    name = "Berikutnya", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(6f, 6f)
        lineTo(15f, 12f)
        lineTo(6f, 18f)
        close()
        moveTo(16.8f, 6f)
        lineTo(19f, 6f)
        lineTo(19f, 18f)
        lineTo(16.8f, 18f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()
