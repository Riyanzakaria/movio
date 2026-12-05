package id.movio.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Seluruh ikon Movio digambar sendiri di grid 24×24: garis tegas 3.0–3.2u,
 * ujung kotak (Square), sudut siku tajam (Miter), potongan siluet padat + cutout,
 * dan kemiringan puncak khas monogram M — nol ikon template lunak bawaan.
 */
private fun iconBuilder(name: String): ImageVector.Builder =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )

private val SolidInk = SolidColor(Color.White)

val HomeIcon: ImageVector = iconBuilder("MovioHome").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.0f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(3.5f, 10.2f)
        lineTo(12f, 3.2f)
        lineTo(20.5f, 10.2f)
        lineTo(20.5f, 20.5f)
        lineTo(14.8f, 20.5f)
        lineTo(14.8f, 14.2f)
        lineTo(9.2f, 14.2f)
        lineTo(9.2f, 20.5f)
        lineTo(3.5f, 20.5f)
        close()
    }
}.build()

val HomeFilledIcon: ImageVector = iconBuilder("MovioHomeFilled").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        // Siluet rumah dengan pintu potong negatif di tengah bawah.
        moveTo(2.8f, 9.8f)
        lineTo(12f, 2.5f)
        lineTo(21.2f, 9.8f)
        lineTo(21.2f, 21f)
        lineTo(14.6f, 21f)
        lineTo(14.6f, 13.8f)
        lineTo(9.4f, 13.8f)
        lineTo(9.4f, 21f)
        lineTo(2.8f, 21f)
        close()
    }
}.build()

val SearchIcon: ImageVector = iconBuilder("MovioSearch").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(10.5f, 3.8f)
        arcTo(6.7f, 6.7f, 0f, isMoreThanHalf = true, isPositiveArc = false, 10.5f, 17.2f)
        arcTo(6.7f, 6.7f, 0f, isMoreThanHalf = true, isPositiveArc = false, 10.5f, 3.8f)
        close()
        moveTo(15.6f, 15.6f)
        lineTo(20.6f, 20.6f)
    }
}.build()

val BookmarkIcon: ImageVector = iconBuilder("MovioBookmark").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.0f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(5.5f, 3.5f)
        lineTo(18.5f, 3.5f)
        lineTo(18.5f, 20.5f)
        lineTo(12f, 15.8f)
        lineTo(5.5f, 20.5f)
        close()
    }
}.build()

val BookmarkFilledIcon: ImageVector = iconBuilder("MovioBookmarkFilled").apply {
    path(fill = SolidInk) {
        moveTo(5f, 3f)
        lineTo(19f, 3f)
        lineTo(19f, 21f)
        lineTo(12f, 16f)
        lineTo(5f, 21f)
        close()
    }
}.build()

/** Tiga atap-M bertumpuk sesuai ikon Provider pada pil navigasi Movio. */
val LayersIcon: ImageVector = iconBuilder("MovioLayers").apply {
    path(fill = SolidInk) {
        moveTo(12f, 1.8f)
        lineTo(21.8f, 7.2f)
        lineTo(19.7f, 9.4f)
        lineTo(12f, 6.1f)
        lineTo(4.3f, 9.4f)
        lineTo(2.2f, 7.2f)
        close()
    }
    path(fill = SolidInk) {
        moveTo(12f, 8.3f)
        lineTo(21.8f, 13.7f)
        lineTo(19.7f, 15.9f)
        lineTo(12f, 12.6f)
        lineTo(4.3f, 15.9f)
        lineTo(2.2f, 13.7f)
        close()
    }
    path(fill = SolidInk) {
        moveTo(12f, 14.8f)
        lineTo(21.8f, 20.2f)
        lineTo(19.7f, 22.4f)
        lineTo(12f, 19.1f)
        lineTo(4.3f, 22.4f)
        lineTo(2.2f, 20.2f)
        close()
    }
}.build()

/** Roda gigi 6-gigi kustom simetris sesuai spesimen header Movio (grid 24×24, stroke tegas). */
val SettingsIcon: ImageVector = iconBuilder("MovioSettings").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(9.4f, 4.86f); lineTo(9.68f, 1.96f); lineTo(14.32f, 1.96f); lineTo(14.6f, 4.86f)
        lineTo(16.89f, 6.18f); lineTo(19.53f, 4.98f); lineTo(21.85f, 8.99f); lineTo(19.48f, 10.68f)
        lineTo(19.48f, 13.32f); lineTo(21.85f, 15.01f); lineTo(19.53f, 19.02f); lineTo(16.89f, 17.82f)
        lineTo(14.6f, 19.14f); lineTo(14.32f, 22.04f); lineTo(9.68f, 22.04f); lineTo(9.4f, 19.14f)
        lineTo(7.11f, 17.82f); lineTo(4.47f, 19.02f); lineTo(2.15f, 15.01f); lineTo(4.52f, 13.32f)
        lineTo(4.52f, 10.68f); lineTo(2.15f, 8.99f); lineTo(4.47f, 4.98f); lineTo(7.11f, 6.18f)
        close()
        // Lubang cincin tengah simetris r = 3.1 (EvenOdd cutout).
        moveTo(12f, 8.9f)
        arcTo(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 15.1f)
        arcTo(3.1f, 3.1f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 8.9f)
        close()
    }
}.build()

/** Ikon saring: dua batang horizontal + dua kotak berongga (transparan di tengah, nol blok solid). */
val TuneIcon: ImageVector = iconBuilder("MovioTune").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        // Batang atas kiri & kanan mengapit kotak geser x=11..17.
        moveTo(3f, 7.5f)
        lineTo(10.5f, 7.5f)
        moveTo(17.5f, 7.5f)
        lineTo(21f, 7.5f)
        // Batang bawah kiri & kanan mengapit kotak geser x=7..13.
        moveTo(3f, 16.5f)
        lineTo(6.5f, 16.5f)
        moveTo(13.5f, 16.5f)
        lineTo(21f, 16.5f)
    }
    // Kotak atas berlubang EvenOdd (terluar 10.5..17.5 × 4..11, lubang dalam 12.6..15.4 × 6.1..8.9).
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(10.5f, 4.0f); lineTo(17.5f, 4.0f); lineTo(17.5f, 11.0f); lineTo(10.5f, 11.0f); close()
        moveTo(12.6f, 6.1f); lineTo(15.4f, 6.1f); lineTo(15.4f, 8.9f); lineTo(12.6f, 8.9f); close()
    }
    // Kotak bawah berlubang EvenOdd (terluar 6.5..13.5 × 13..20, lubang dalam 8.6..11.4 × 15.1..17.9).
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(6.5f, 13.0f); lineTo(13.5f, 13.0f); lineTo(13.5f, 20.0f); lineTo(6.5f, 20.0f); close()
        moveTo(8.6f, 15.1f); lineTo(11.4f, 15.1f); lineTo(11.4f, 17.9f); lineTo(8.6f, 17.9f); close()
    }
}.build()

val PlayIcon: ImageVector = iconBuilder("MovioPlay").apply {
    path(fill = SolidInk) {
        moveTo(6.5f, 4f)
        lineTo(19.5f, 12f)
        lineTo(6.5f, 20f)
        close()
    }
}.build()

val PauseIcon: ImageVector = iconBuilder("MovioPause").apply {
    path(fill = SolidInk) {
        moveTo(5.8f, 4.2f); lineTo(10.2f, 4.2f); lineTo(10.2f, 19.8f); lineTo(5.8f, 19.8f); close()
        moveTo(13.8f, 4.2f); lineTo(18.2f, 4.2f); lineTo(18.2f, 19.8f); lineTo(13.8f, 19.8f); close()
    }
}.build()

val PrevIcon: ImageVector = iconBuilder("MovioPrev").apply {
    path(fill = SolidInk) {
        moveTo(5f, 5f); lineTo(8f, 5f); lineTo(8f, 19f); lineTo(5f, 19f); close()
        moveTo(19f, 5f); lineTo(19f, 19f); lineTo(9f, 12f); close()
    }
}.build()

val NextIcon: ImageVector = iconBuilder("MovioNext").apply {
    path(fill = SolidInk) {
        moveTo(16f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(16f, 19f); close()
        moveTo(5f, 5f); lineTo(5f, 19f); lineTo(15f, 12f); close()
    }
}.build()

val MoreDotsIcon: ImageVector = iconBuilder("MovioMoreVert").apply {
    path(fill = SolidInk) {
        moveTo(10.2f, 3.6f); lineTo(13.8f, 3.6f); lineTo(13.8f, 7.2f); lineTo(10.2f, 7.2f); close()
        moveTo(10.2f, 10.2f); lineTo(13.8f, 10.2f); lineTo(13.8f, 13.8f); lineTo(10.2f, 13.8f); close()
        moveTo(10.2f, 16.8f); lineTo(13.8f, 16.8f); lineTo(13.8f, 20.4f); lineTo(10.2f, 20.4f); close()
    }
}.build()

val MoreHorizIcon: ImageVector = iconBuilder("MovioMoreHoriz").apply {
    path(fill = SolidInk) {
        moveTo(3.6f, 10.2f); lineTo(7.2f, 10.2f); lineTo(7.2f, 13.8f); lineTo(3.6f, 13.8f); close()
        moveTo(10.2f, 10.2f); lineTo(13.8f, 10.2f); lineTo(13.8f, 13.8f); lineTo(10.2f, 13.8f); close()
        moveTo(16.8f, 10.2f); lineTo(20.4f, 10.2f); lineTo(20.4f, 13.8f); lineTo(16.8f, 13.8f); close()
    }
}.build()

val StarIcon: ImageVector = iconBuilder("MovioStar").apply {
    path(fill = SolidInk) {
        moveTo(12f, 2.2f)
        lineTo(14.9f, 8.4f)
        lineTo(21.7f, 9.2f)
        lineTo(16.7f, 13.9f)
        lineTo(18.0f, 20.6f)
        lineTo(12f, 17.3f)
        lineTo(6.0f, 20.6f)
        lineTo(7.3f, 13.9f)
        lineTo(2.3f, 9.2f)
        lineTo(9.1f, 8.4f)
        close()
    }
}.build()

val ChevronLeftIcon: ImageVector = iconBuilder("MovioChevronLeft").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(15.2f, 4.5f)
        lineTo(7.6f, 12f)
        lineTo(15.2f, 19.5f)
    }
}.build()

val ChevronRightIcon: ImageVector = iconBuilder("MovioChevronRight").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(8.8f, 4.5f)
        lineTo(16.4f, 12f)
        lineTo(8.8f, 19.5f)
    }
}.build()

val RefreshIcon: ImageVector = iconBuilder("MovioRefresh").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.0f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(19.5f, 12f)
        arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.8f, 6.2f)
        moveTo(14f, 6.8f)
        lineTo(19.5f, 6.8f)
        lineTo(19.5f, 2.5f)
    }
}.build()

val HistoryIcon: ImageVector = iconBuilder("MovioHistory").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(12f, 4.2f)
        arcTo(7.8f, 7.8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 19.8f, 12f)
        arcTo(7.8f, 7.8f, 0f, isMoreThanHalf = false, isPositiveArc = false, 12f, 4.2f)
        moveTo(12f, 7.5f)
        lineTo(12f, 12.2f)
        lineTo(15.6f, 14.5f)
    }
}.build()

val CheckIcon: ImageVector = iconBuilder("MovioCheck").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(4.5f, 12.5f)
        lineTo(9.5f, 17.5f)
        lineTo(19.5f, 6.5f)
    }
}.build()

val CheckCircleIcon: ImageVector = iconBuilder("MovioCheckCircle").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(12f, 3.2f)
        arcTo(8.8f, 8.8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 20.8f)
        arcTo(8.8f, 8.8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 3.2f)
        moveTo(8.2f, 12.3f)
        lineTo(11f, 15.1f)
        lineTo(16.2f, 9.4f)
    }
}.build()

val AlertIcon: ImageVector = iconBuilder("MovioAlert").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(12f, 2.5f)
        lineTo(22.2f, 20.5f)
        lineTo(1.8f, 20.5f)
        close()
        // Batang seru & titik sebagai potongan negatif.
        moveTo(10.6f, 8.8f); lineTo(13.4f, 8.8f); lineTo(13.1f, 14.8f); lineTo(10.9f, 14.8f); close()
        moveTo(10.6f, 16.4f); lineTo(13.4f, 16.4f); lineTo(13.4f, 18.6f); lineTo(10.6f, 18.6f); close()
    }
}.build()

val CloseIcon: ImageVector = iconBuilder("MovioClose").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(5.5f, 5.5f); lineTo(18.5f, 18.5f)
        moveTo(18.5f, 5.5f); lineTo(5.5f, 18.5f)
    }
}.build()

val PlusIcon: ImageVector = iconBuilder("MovioPlus").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.2f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(12f, 4.5f); lineTo(12f, 19.5f)
        moveTo(4.5f, 12f); lineTo(19.5f, 12f)
    }
}.build()

val ShareIcon: ImageVector = iconBuilder("MovioShare").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(12f, 3.8f); lineTo(12f, 14.5f)
        moveTo(7.5f, 8.2f); lineTo(12f, 3.5f); lineTo(16.5f, 8.2f)
        moveTo(4.5f, 14.5f); lineTo(4.5f, 19.8f); lineTo(19.5f, 19.8f); lineTo(19.5f, 14.5f)
    }
}.build()

val DownloadIcon: ImageVector = iconBuilder("MovioDownload").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(12f, 3.8f); lineTo(12f, 14.5f)
        moveTo(7.2f, 10.2f); lineTo(12f, 15.2f); lineTo(16.8f, 10.2f)
        moveTo(4.5f, 19.5f); lineTo(19.5f, 19.5f)
    }
}.build()

val TrashIcon: ImageVector = iconBuilder("MovioTrash").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(4f, 6.5f); lineTo(20f, 6.5f)
        moveTo(9f, 3.8f); lineTo(15f, 3.8f)
        moveTo(6.2f, 6.5f); lineTo(7.2f, 20.2f); lineTo(16.8f, 20.2f); lineTo(17.8f, 6.5f)
        moveTo(10.2f, 10.5f); lineTo(10.5f, 16.5f)
        moveTo(13.8f, 10.5f); lineTo(13.5f, 16.5f)
    }
}.build()

val BackupCodeIcon: ImageVector = iconBuilder("MovioBackupCode").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(8.5f, 5.5f); lineTo(4f, 5.5f); lineTo(4f, 18.5f); lineTo(8.5f, 18.5f)
        moveTo(15.5f, 5.5f); lineTo(20f, 5.5f); lineTo(20f, 18.5f); lineTo(15.5f, 18.5f)
        moveTo(9.8f, 16f); lineTo(14.2f, 8f)
    }
}.build()

val SubtitleIcon: ImageVector = iconBuilder("MovioSubtitle").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(2.5f, 4.8f); lineTo(21.5f, 4.8f); lineTo(21.5f, 19.2f); lineTo(2.5f, 19.2f); close()
        moveTo(5.8f, 11.2f); lineTo(11.4f, 11.2f); lineTo(11.4f, 13.4f); lineTo(5.8f, 13.4f); close()
        moveTo(13.0f, 11.2f); lineTo(18.2f, 11.2f); lineTo(18.2f, 13.4f); lineTo(13.0f, 13.4f); close()
        moveTo(5.8f, 14.8f); lineTo(18.2f, 14.8f); lineTo(18.2f, 16.8f); lineTo(5.8f, 16.8f); close()
    }
}.build()

val InfoIcon: ImageVector = iconBuilder("MovioInfo").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(12f, 2.8f)
        arcTo(9.2f, 9.2f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 21.2f)
        arcTo(9.2f, 9.2f, 0f, isMoreThanHalf = true, isPositiveArc = false, 12f, 2.8f)
        close()
        moveTo(10.6f, 7f); lineTo(13.4f, 7f); lineTo(13.4f, 9.4f); lineTo(10.6f, 9.4f); close()
        moveTo(10.6f, 11f); lineTo(13.4f, 11f); lineTo(13.4f, 17f); lineTo(10.6f, 17f); close()
    }
}.build()

val LockIcon: ImageVector = iconBuilder("MovioLock").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(7.5f, 10.5f)
        lineTo(7.5f, 7.2f)
        arcTo(4.5f, 4.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 16.5f, 7.2f)
        lineTo(16.5f, 10.5f)
        moveTo(4.8f, 10.5f); lineTo(19.2f, 10.5f); lineTo(19.2f, 20.2f); lineTo(4.8f, 20.2f); close()
    }
}.build()

val PipIcon: ImageVector = iconBuilder("MovioPip").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(3.2f, 4.5f); lineTo(20.8f, 4.5f); lineTo(20.8f, 19.5f); lineTo(3.2f, 19.5f); close()
    }
    path(fill = SolidInk) {
        moveTo(11.5f, 11.2f); lineTo(19f, 11.2f); lineTo(19f, 17.5f); lineTo(11.5f, 17.5f); close()
    }
}.build()

val ArrowUpRightIcon: ImageVector = iconBuilder("MovioArrowUpRight").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 3.0f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(6.5f, 17.5f); lineTo(17.5f, 6.5f)
        moveTo(8.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 15.5f)
    }
}.build()

val QualityIcon: ImageVector = iconBuilder("MovioQuality").apply {
    path(fill = SolidInk, pathFillType = PathFillType.EvenOdd) {
        moveTo(2.4f, 4.8f); lineTo(21.6f, 4.8f); lineTo(21.6f, 19.2f); lineTo(2.4f, 19.2f); close()
        moveTo(4.8f, 7.2f); lineTo(19.2f, 7.2f); lineTo(19.2f, 16.8f); lineTo(4.8f, 16.8f); close()
    }
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.6f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(7.6f, 9.2f); lineTo(7.6f, 14.8f)
        moveTo(10.8f, 9.2f); lineTo(10.8f, 14.8f)
        moveTo(7.6f, 12.0f); lineTo(10.8f, 12.0f)
        moveTo(14.0f, 9.2f); lineTo(16.4f, 12.0f); lineTo(14.0f, 14.8f)
    }
}.build()

val SpeedIcon: ImageVector = iconBuilder("MovioSpeed").apply {
    path(
        fill = null,
        stroke = SolidInk,
        strokeLineWidth = 2.8f,
        strokeLineCap = StrokeCap.Square,
        strokeLineJoin = StrokeJoin.Miter,
    ) {
        moveTo(3.6f, 16.4f)
        arcTo(8.8f, 8.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.4f, 16.4f)
        moveTo(12f, 15.8f); lineTo(16.8f, 10.2f)
    }
    path(fill = SolidInk) {
        moveTo(10.4f, 14.4f); lineTo(13.6f, 14.4f); lineTo(13.6f, 17.6f); lineTo(10.4f, 17.6f); close()
    }
}.build()
