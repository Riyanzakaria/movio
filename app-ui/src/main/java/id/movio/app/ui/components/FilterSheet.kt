package id.movio.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioTouch
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.TitleKind

/** Label bahasa dari kode bahasa provider. */
fun languageLabel(code: String): String = when (code.lowercase()) {
    "id", "in" -> "Indonesia"
    "en" -> "Inggris"
    "ja" -> "Jepang"
    "ko" -> "Korea"
    "zh", "cn" -> "Tionghoa"
    "ms" -> "Melayu"
    else -> code.uppercase()
}

private val kindOptions: List<Pair<TitleKind?, String>> = listOf(
    null to "Semua",
    TitleKind.MOVIE to "Film",
    TitleKind.SERIES to "Serial",
    TitleKind.ANIME to "Anime",
    TitleKind.ASIAN_DRAMA to "Drama Asia",
    TitleKind.LIVE to "Live",
    TitleKind.CARTOON to "Kartun",
)

/** Label seksi sheet: huruf besar mengikuti bahasa visual set desain. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MovioType.Label.copy(letterSpacing = 1.2.sp),
        color = MovioColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun FilterOptionChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, style = MovioType.BodySmall, maxLines = 1) },
        modifier = Modifier.heightIn(min = MovioTouch.MinTarget),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MovioColors.Accent,
            selectedLabelColor = MovioColors.OnAccent,
            containerColor = MovioColors.SurfaceRaised,
            labelColor = MovioColors.TextPrimary,
        ),
    )
}

/**
 * Sheet filter Beranda & Cari (keadaan filter yang sama untuk keduanya).
 * Sumbu filter hanya yang datanya nyata: Jenis dari tipe judul dan Bahasa
 * sumber dari bahasa provider. Pilihan diterapkan ke hasil yang sudah
 * dimuat dan disimpan antar sesi oleh pemanggil.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    current: CatalogFilterState,
    languages: List<String>,
    onDismiss: () -> Unit,
    onApply: (CatalogFilterState) -> Unit,
) {
    var kind by remember { mutableStateOf(current.kind) }
    var language by remember { mutableStateOf(current.language) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MovioColors.Surface,
    ) {
        Column(modifier = Modifier.padding(horizontal = MovioSpacing.ScreenPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Filter", style = MovioType.Title, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { kind = null; language = null }) {
                    Text(text = "Reset", style = MovioType.Label, color = MovioColors.Accent)
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            SectionLabel(text = "Jenis")
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(MovioSpacing.Sm),
            ) {
                for ((value, label) in kindOptions) {
                    FilterOptionChip(
                        selected = kind == value,
                        label = label,
                        onClick = { kind = value },
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            SectionLabel(text = "Bahasa sumber")
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(MovioSpacing.Sm),
            ) {
                FilterOptionChip(
                    selected = language == null,
                    label = "Semua",
                    onClick = { language = null },
                )
                for (code in languages) {
                    FilterOptionChip(
                        selected = language == code,
                        label = languageLabel(code),
                        onClick = { language = code },
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, MovioColors.Line),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MovioColors.TextPrimary,
                    ),
                    modifier = Modifier.heightIn(min = 52.dp),
                ) {
                    Text(text = "Batal", style = MovioType.Label)
                }
                Button(
                    onClick = { onApply(current.copy(kind = kind, language = language)) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.OnAccent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp),
                ) {
                    Text(text = "Terapkan Filter", style = MovioType.Label)
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        }
    }
}
