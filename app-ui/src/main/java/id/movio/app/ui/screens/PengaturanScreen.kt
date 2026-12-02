package id.movio.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.ChevronRightIcon
import id.movio.app.ui.components.languageLabel
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState

/** Label seksi huruf besar sesuai bahasa visual desain. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MovioType.Label,
        color = MovioColors.TextSecondary,
    )
}

/** Baris nilai di seksi Tentang: nama di kiri, nilai nyata di kanan. */
@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MovioSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MovioType.Body,
            color = MovioColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MovioType.BodySmall,
            color = MovioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Baris ketuk berchevron untuk tujuan yang benar-benar ada. */
@Composable
private fun NavRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = MovioTouch.MinTarget)
            .padding(vertical = MovioSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MovioType.Body,
            color = MovioColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = ChevronRightIcon,
            contentDescription = null,
            tint = MovioColors.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Pengaturan: bar kembali chevron + judul, label seksi huruf besar, baris
 * berpenyekat. Hanya baris yang fiturnya nyata yang dibangun — saklar
 * konten dewasa, ringkasan filter katalog, seksi Data & cadangan
 * (ekspor/impor kode cadangan profil lokal), seksi Bantuan (log insiden
 * lokal), dan seksi Tentang (versi dari PackageManager, lisensi proyek).
 * Baris kualitas/subtitle bawaan belum tersedia, jadi tidak ditampilkan
 * di sini.
 */
@Composable
fun PengaturanScreen(
    filter: CatalogFilterState,
    onFilterChange: (CatalogFilterState) -> Unit,
    onBack: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenIncidentLog: () -> Unit,
) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
        } catch (e: Exception) {
            "—"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(MovioSpacing.ScreenPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = ChevronLeftIcon,
                    contentDescription = "Kembali",
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(text = "Pengaturan", style = MovioType.Title, color = MovioColors.TextPrimary)
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))

        SectionLabel("Konten")
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MovioSpacing.Md),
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
        Text(
            text = "Saringan ini mengikuti label dari sumbernya dan tidak selalu sempurna.",
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
        )

        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        SectionLabel("Filter katalog")
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        HorizontalDivider(color = MovioColors.Line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MovioSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Filter Beranda & Cari",
                    style = MovioType.Body,
                    color = MovioColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                val kindText = filter.kind?.let { id.movio.app.ui.components.kindLabel(it) } ?: "Semua jenis"
                val langText = filter.language?.let { languageLabel(it) } ?: "Semua bahasa"
                Text(
                    text = "Berlaku sekarang: $kindText · $langText. Filter diubah dari Beranda dan Cari, dan bertahan antar sesi.",
                    style = MovioType.BodySmall,
                    color = MovioColors.TextSecondary,
                )
            }
            if (filter.kind != null || filter.language != null) {
                TextButton(onClick = { onFilterChange(filter.copy(kind = null, language = null)) }) {
                    Text(text = "Reset", style = MovioType.Label, color = MovioColors.Accent)
                }
            }
        }
        HorizontalDivider(color = MovioColors.Line)

        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        SectionLabel("Data & cadangan")
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        HorizontalDivider(color = MovioColors.Line)
        NavRow(label = "Ekspor Kode Cadangan", onClick = onOpenExport)
        HorizontalDivider(color = MovioColors.Line)
        NavRow(label = "Impor Kode Cadangan", onClick = onOpenImport)
        HorizontalDivider(color = MovioColors.Line)

        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        SectionLabel("Bantuan")
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        HorizontalDivider(color = MovioColors.Line)
        NavRow(label = "Log insiden", onClick = onOpenIncidentLog)
        HorizontalDivider(color = MovioColors.Line)
        Text(
            text = "Catatan kejadian penting di perangkat ini — aplikasi berhenti, pemulihan data — tersimpan hanya di perangkat dan tidak pernah dikirim ke mana pun.",
            style = MovioType.Caption,
            color = MovioColors.TextSecondary,
        )

        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        SectionLabel("Tentang")
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        HorizontalDivider(color = MovioColors.Line)
        AboutRow(label = "Versi aplikasi", value = versionName)
        HorizontalDivider(color = MovioColors.Line)
        AboutRow(label = "Lisensi", value = "GPL-3.0")
        HorizontalDivider(color = MovioColors.Line)
    }
}
