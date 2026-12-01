package id.movio.app.ui.components

import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors

/**
 * Ikon navigasi & putar digambar sebagai vektor geometris sederhana
 * (viewport 24) — tanpa dependensi ikon eksternal.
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

/** Koleksi — pita penanda (bookmark), mengikuti set desain. */
val BookmarkIcon: ImageVector = ImageVector.Builder(
    name = "Koleksi", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(6f, 3f)
        lineTo(18f, 3f)
        quadTo(19f, 3f, 19f, 4f)
        lineTo(19f, 21f)
        lineTo(12f, 16.5f)
        lineTo(5f, 21f)
        lineTo(5f, 4f)
        quadTo(5f, 3f, 6f, 3f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Provider — lapisan bertumpuk, mengikuti set desain. */
val LayersIcon: ImageVector = ImageVector.Builder(
    name = "Provider", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 3f)
        lineTo(22f, 8f)
        lineTo(12f, 13f)
        lineTo(2f, 8f)
        close()
        moveTo(4.2f, 12.1f)
        lineTo(12f, 16f)
        lineTo(19.8f, 12.1f)
        lineTo(22f, 13.2f)
        lineTo(12f, 18.2f)
        lineTo(2f, 13.2f)
        close()
        moveTo(4.2f, 16.6f)
        lineTo(12f, 20.5f)
        lineTo(19.8f, 16.6f)
        lineTo(22f, 17.7f)
        lineTo(12f, 22.7f)
        lineTo(2f, 17.7f)
        close()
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

/** Jeda — dua batang. */
val PauseIcon: ImageVector = ImageVector.Builder(
    name = "Jeda", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(6.5f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(6.5f, 19f); close()
        moveTo(14f, 5f); lineTo(17.5f, 5f); lineTo(17.5f, 19f); lineTo(14f, 19f); close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Episode sebelumnya — batang + segitiga ke kiri. */
val PrevIcon: ImageVector = ImageVector.Builder(
    name = "Sebelumnya", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(6f, 5f); lineTo(8.5f, 5f); lineTo(8.5f, 19f); lineTo(6f, 19f); close()
        moveTo(19f, 5f); lineTo(10.5f, 12f); lineTo(19f, 19f); close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Episode berikutnya — segitiga ke kanan + batang. */
val NextIcon: ImageVector = ImageVector.Builder(
    name = "Berikutnya", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(5f, 5f); lineTo(13.5f, 12f); lineTo(5f, 19f); close()
        moveTo(15.5f, 5f); lineTo(18f, 5f); lineTo(18f, 19f); lineTo(15.5f, 19f); close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Kunci layar — gembok (badan + busur belenggu, EvenOdd). */
val LockIcon: ImageVector = ImageVector.Builder(
    name = "Kunci", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 2f)
        arcTo(5f, 5f, 0f, true, true, 12f, 12f)
        arcTo(5f, 5f, 0f, true, true, 12f, 2f)
        close()
        moveTo(12f, 4.4f)
        arcTo(2.6f, 2.6f, 0f, true, false, 12f, 9.6f)
        arcTo(2.6f, 2.6f, 0f, true, false, 12f, 4.4f)
        close()
        moveTo(5f, 10f)
        lineTo(19f, 10f)
        quadTo(20f, 10f, 20f, 11f)
        lineTo(20f, 21f)
        quadTo(20f, 22f, 19f, 22f)
        lineTo(5f, 22f)
        quadTo(4f, 22f, 4f, 21f)
        lineTo(4f, 11f)
        quadTo(4f, 10f, 5f, 10f)
        close()
        moveTo(12f, 14f)
        arcTo(1.8f, 1.8f, 0f, true, true, 12f, 17.6f)
        arcTo(1.8f, 1.8f, 0f, true, true, 12f, 14f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Gambar-dalam-gambar — bingkai + jendela kecil. */
val PipIcon: ImageVector = ImageVector.Builder(
    name = "Gambar dalam gambar", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(3f, 5f)
        quadTo(3f, 3f, 5f, 3f)
        lineTo(19f, 3f)
        quadTo(21f, 3f, 21f, 5f)
        lineTo(21f, 19f)
        quadTo(21f, 21f, 19f, 21f)
        lineTo(5f, 21f)
        quadTo(3f, 21f, 3f, 19f)
        close()
        moveTo(5.4f, 5.4f)
        lineTo(5.4f, 18.6f)
        lineTo(18.6f, 18.6f)
        lineTo(18.6f, 5.4f)
        close()
        moveTo(12f, 12.5f)
        lineTo(19.5f, 12.5f)
        lineTo(19.5f, 19.5f)
        lineTo(12f, 19.5f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Kembali — chevron kiri. */
val ChevronLeftIcon: ImageVector = ImageVector.Builder(
    name = "Kembali", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(15.5f, 4.5f)
        lineTo(17f, 6f)
        lineTo(10.5f, 12f)
        lineTo(17f, 18f)
        lineTo(15.5f, 19.5f)
        lineTo(7.5f, 12f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Lanjut — chevron kanan. */
val ChevronRightIcon: ImageVector = ImageVector.Builder(
    name = "Lanjut", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(8.5f, 4.5f)
        lineTo(7f, 6f)
        lineTo(13.5f, 12f)
        lineTo(7f, 18f)
        lineTo(8.5f, 19.5f)
        lineTo(16.5f, 12f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Segarkan — panah melingkar. */
val RefreshIcon: ImageVector = ImageVector.Builder(
    name = "Segarkan", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 4f)
        arcTo(8f, 8f, 0f, true, true, 20f, 12f)
        arcTo(8f, 8f, 0f, true, true, 12f, 4f)
        close()
        moveTo(12f, 6.6f)
        arcTo(5.4f, 5.4f, 0f, true, false, 17.4f, 12f)
        arcTo(5.4f, 5.4f, 0f, true, false, 12f, 6.6f)
        close()
        moveTo(21.5f, 3.5f)
        lineTo(21.8f, 9.8f)
        lineTo(15.8f, 7.6f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Penyetelan — tiga garis dengan kenop (untuk tombol Pengaturan). */
val TuneIcon: ImageVector = ImageVector.Builder(
    name = "Penyetelan", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(3f, 6f); lineTo(21f, 6f); lineTo(21f, 8f); lineTo(3f, 8f); close()
        moveTo(3f, 11f); lineTo(21f, 11f); lineTo(21f, 13f); lineTo(3f, 13f); close()
        moveTo(3f, 16f); lineTo(21f, 16f); lineTo(21f, 18f); lineTo(3f, 18f); close()
        moveTo(15.5f, 4.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 15.5f, 9.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 15.5f, 4.5f)
        close()
        moveTo(8.5f, 9.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 8.5f, 14.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 8.5f, 9.5f)
        close()
        moveTo(17.5f, 14.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 19.5f)
        arcTo(2.5f, 2.5f, 0f, true, true, 17.5f, 14.5f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Riwayat — jam dengan jarum (untuk pencarian terakhir). */
val HistoryIcon: ImageVector = ImageVector.Builder(
    name = "Riwayat", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 3f)
        arcTo(9f, 9f, 0f, true, true, 12f, 21f)
        arcTo(9f, 9f, 0f, true, true, 12f, 3f)
        close()
        moveTo(12f, 5.6f)
        arcTo(6.4f, 6.4f, 0f, true, false, 12f, 18.4f)
        arcTo(6.4f, 6.4f, 0f, true, false, 12f, 5.6f)
        close()
        moveTo(11f, 7f)
        lineTo(13f, 7f)
        lineTo(13f, 11.2f)
        lineTo(16.2f, 13.2f)
        lineTo(15.2f, 14.9f)
        lineTo(11f, 12.6f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Terverifikasi — tanda centang dalam lingkaran (EvenOdd). */
val CheckCircleIcon: ImageVector = ImageVector.Builder(
    name = "Terverifikasi", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 2.5f)
        arcTo(9.5f, 9.5f, 0f, true, true, 12f, 21.5f)
        arcTo(9.5f, 9.5f, 0f, true, true, 12f, 2.5f)
        close()
        moveTo(12f, 5.1f)
        arcTo(6.9f, 6.9f, 0f, true, false, 12f, 18.9f)
        arcTo(6.9f, 6.9f, 0f, true, false, 12f, 5.1f)
        close()
        moveTo(10.6f, 15.8f)
        lineTo(6.9f, 12.1f)
        lineTo(8.6f, 10.4f)
        lineTo(10.6f, 12.4f)
        lineTo(15.2f, 7.8f)
        lineTo(16.9f, 9.5f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Perhatian — segitiga dengan tanda seru (EvenOdd). */
val AlertIcon: ImageVector = ImageVector.Builder(
    name = "Perhatian", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 3f)
        lineTo(22f, 20f)
        lineTo(2f, 20f)
        close()
        moveTo(11f, 9.5f)
        lineTo(13f, 9.5f)
        lineTo(13f, 14.5f)
        lineTo(11f, 14.5f)
        close()
        moveTo(12f, 15.8f)
        arcTo(1.2f, 1.2f, 0f, true, true, 12f, 18.2f)
        arcTo(1.2f, 1.2f, 0f, true, true, 12f, 15.8f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()

/** Tutup — tanda silang. */
val CloseIcon: ImageVector = ImageVector.Builder(
    name = "Tutup", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(6.4f, 5f)
        lineTo(12f, 10.6f)
        lineTo(17.6f, 5f)
        lineTo(19f, 6.4f)
        lineTo(13.4f, 12f)
        lineTo(19f, 17.6f)
        lineTo(17.6f, 19f)
        lineTo(12f, 13.4f)
        lineTo(6.4f, 19f)
        lineTo(5f, 17.6f)
        lineTo(10.6f, 12f)
        lineTo(5f, 6.4f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()


/** Tambah — tanda plus sederhana (untuk aksi Tambah Repository). */
val PlusIcon: ImageVector = ImageVector.Builder(
    name = "Tambah", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(11f, 5f); lineTo(13f, 5f); lineTo(13f, 11f); lineTo(19f, 11f)
        lineTo(19f, 13f); lineTo(13f, 13f); lineTo(13f, 19f); lineTo(11f, 19f)
        lineTo(11f, 13f); lineTo(5f, 13f); lineTo(5f, 11f); lineTo(11f, 11f)
        close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
).build()

/** Info — huruf i di dalam lingkaran (untuk Dialog Info Otorisasi). */
val InfoIcon: ImageVector = ImageVector.Builder(
    name = "Info", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = androidx.compose.ui.graphics.vector.PathData {
        moveTo(12f, 2f)
        arcTo(10f, 10f, 0f, true, true, 12f, 22f)
        arcTo(10f, 10f, 0f, true, true, 12f, 2f)
        close()
        moveTo(12f, 4f)
        arcTo(8f, 8f, 0f, true, false, 12f, 20f)
        arcTo(8f, 8f, 0f, true, false, 12f, 4f)
        close()
        moveTo(11f, 10f); lineTo(13f, 10f); lineTo(13f, 17f); lineTo(11f, 17f); close()
        moveTo(11f, 6.5f); lineTo(13f, 6.5f); lineTo(13f, 8.5f); lineTo(11f, 8.5f); close()
    },
    fill = SolidColor(MovioColors.TextPrimary),
    pathFillType = PathFillType.EvenOdd,
).build()
