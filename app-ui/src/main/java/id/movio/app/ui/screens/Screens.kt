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
 * Beranda WP0: wordmark + keadaan kosong katalog + bukti render Poster Mesin
 * (tiga judul contoh dari domain, BUKAN katalog). Katalog provider = WP3.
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
                "Belum ada provider aktif — katalog dibangun pada paket berikutnya.",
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
            text = "Poster prosedural dari hash judul + palet genre (data contoh WP0). " +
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

/** Cari WP0: kerangka kosong; pencarian lintas provider = WP3. */
@Composable
fun CariScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Cari",
        message = "Pencarian lintas provider belum aktif. Katalog dan pencarian dibangun pada paket WP3.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}

/** Koleksi WP0: kerangka kosong; watchlist & riwayat = WP5. */
@Composable
fun KoleksiScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Koleksi",
        message = "Daftar tontonan dan riwayatmu akan tinggal di sini. Koleksi dibangun pada paket WP5.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}

/**
 * Provider WP0: kerangka sudut pengelolaan — satu-satunya wilayah yang boleh
 * memakai kosakata sistem (dok. 24). Registry + gerbang empat sumbu ADR-007
 * hidup di provider-core; antarmuka pengelolaannya = WP7.
 */
@Composable
fun ProviderScreen(onOpenBeranda: () -> Unit) {
    EmptyState(
        title = "Provider",
        message = "Belum ada provider terpasang. Pengelolaan repository, status gerbang, " +
            "dan label hak konten tampil di sini pada paket WP7.",
        actionLabel = "Buka Beranda",
        onAction = onOpenBeranda,
    )
}
