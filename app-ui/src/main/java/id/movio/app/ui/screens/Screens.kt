package id.movio.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.movio.app.ui.components.EmptyState
import id.movio.app.ui.components.MovioMark
import id.movio.app.ui.components.PosterMachineView
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.DemoTitles
import id.movio.domain.PosterMachine

/**
 * Beranda: wordmark + keadaan kosong katalog + contoh render Poster Mesin
 * (tiga judul contoh dari domain, bukan katalog).
 */
@Composable
fun BerandaScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MovioMark(modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.size(MovioSpacing.Sm))
            Text(
                text = "movio",
                style = MovioType.Wordmark,
                color = MovioColors.TextPrimary,
            )
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Text(
            text = "Beranda",
            style = MovioType.Display,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Katalog dari provider yang kamu pasang akan tampil di sini. " +
                "Pasang provider pertamamu untuk mulai menjelajah.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Huge))
        Text(
            text = "Poster Mesin — contoh render",
            style = MovioType.Headline,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Poster prosedural dari hash judul + palet genre, digambar dari judul contoh. " +
                "Judul yang sama selalu menghasilkan poster yang sama.",
            style = MovioType.BodySmall,
            color = MovioColors.TextSecondary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        Row(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap)) {
            for ((title, genre, year) in DemoTitles.samples) {
                PosterMachineView(
                    spec = PosterMachine.spec(title, genre, year),
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f),
                )
            }
        }
    }
}

/** Cari: pencarian satu pintu lintas semua provider yang terpasang. */
@Composable
fun CariScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Cari",
        message = "Cari film dan serial di semua provider yang kamu pasang, dari satu tempat. Hasil pencarian akan tampil di sini.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}

/** Koleksi: rumah bagi daftar tontonan dan riwayat putar pengguna. */
@Composable
fun KoleksiScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Koleksi",
        message = "Daftar tontonan dan riwayatmu akan tinggal di sini, siap dilanjutkan kapan pun.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}

/**
 * Provider: sudut pengelolaan — satu-satunya wilayah yang memakai kosakata
 * sistem. Di sinilah repository ditambah, status tiap provider dibaca, dan
 * label hak kontennya ditampilkan apa adanya.
 */
@Composable
fun ProviderScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Provider",
        message = "Belum ada provider terpasang. Tambahkan repository untuk mulai " +
            "mengisi katalogmu — status dan label hak konten tiap provider tampil di sini.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}
