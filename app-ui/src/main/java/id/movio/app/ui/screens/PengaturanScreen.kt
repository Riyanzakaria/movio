package id.movio.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState

/**
 * Pengaturan katalog: saklar konten dewasa (bawaan tersembunyi, dibuka
 * hanya oleh pilihan pengguna sendiri) dan ringkasan filter Beranda/Cari.
 */
@Composable
fun PengaturanScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(MovioSpacing.ScreenPadding),
    ) {
        TextButton(onClick = onBack) {
            Text(text = "‹ Kembali", style = MovioType.Label, color = MovioColors.TextPrimary)
        }
        Text(text = "Pengaturan", style = MovioType.Display, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))

        Text(text = "Konten", style = MovioType.Headline, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tampilkan konten dewasa",
                    style = MovioType.Body,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = "Judul yang ditandai dewasa oleh sumbernya disembunyikan dari Beranda dan Cari selama saklar ini mati.",
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
            }
            Switch(
                checked = filter.showAdult,
                onCheckedChange = { onFilterChange(filter.copy(showAdult = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MovioColors.OnAccent,
                    checkedTrackColor = MovioColors.Accent,
                    uncheckedThumbColor = MovioColors.TextSecondary,
                    uncheckedTrackColor = MovioColors.SurfaceRaised,
                ),
            )
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Text(
            text = "Saringan ini mengikuti label dari sumbernya dan tidak selalu sempurna.",
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
        )

        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Text(text = "Filter katalog", style = MovioType.Headline, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        val kindText = filter.kind?.let { id.movio.app.ui.components.kindLabel(it) } ?: "Semua jenis"
        val langText = filter.language?.let { languageLabel(it) } ?: "Semua bahasa"
        Text(
            text = "Berlaku sekarang: $kindText · $langText. Filter diubah dari tombol Filter di Beranda dan Cari, dan bertahan antar sesi.",
            style = MovioType.Body,
            color = MovioColors.TextSecondary,
        )
        if (filter.kind != null || filter.language != null) {
            TextButton(onClick = { onFilterChange(filter.copy(kind = null, language = null)) }) {
                Text(text = "Reset filter", style = MovioType.Label, color = MovioColors.Accent)
            }
        }
    }
}
