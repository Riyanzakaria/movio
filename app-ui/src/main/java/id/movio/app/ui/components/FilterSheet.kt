package id.movio.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioSpacing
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

/**
 * Sheet filter Beranda & Cari (keadaan filter yang sama untuk keduanya):
 * jenis dari tipe judul, bahasa dari bahasa provider. Pilihan diterapkan
 * ke hasil yang sudah dimuat dan disimpan antar sesi oleh pemanggil.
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
            Text(text = "Filter", style = MovioType.Title, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Text(text = "Jenis", style = MovioType.Label, color = MovioColors.TextSecondary)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
                for ((value, label) in kindOptions) {
                    FilterChip(
                        selected = kind == value,
                        onClick = { kind = value },
                        label = { Text(text = label, style = MovioType.Label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MovioColors.Accent,
                            selectedLabelColor = MovioColors.OnAccent,
                            containerColor = MovioColors.SurfaceRaised,
                            labelColor = MovioColors.TextPrimary,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            Text(text = "Bahasa sumber", style = MovioType.Label, color = MovioColors.TextSecondary)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.Sm)) {
                FilterChip(
                    selected = language == null,
                    onClick = { language = null },
                    label = { Text(text = "Semua", style = MovioType.Label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MovioColors.Accent,
                        selectedLabelColor = MovioColors.OnAccent,
                        containerColor = MovioColors.SurfaceRaised,
                        labelColor = MovioColors.TextPrimary,
                    ),
                )
                for (code in languages) {
                    FilterChip(
                        selected = language == code,
                        onClick = { language = code },
                        label = { Text(text = languageLabel(code), style = MovioType.Label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MovioColors.Accent,
                            selectedLabelColor = MovioColors.OnAccent,
                            containerColor = MovioColors.SurfaceRaised,
                            labelColor = MovioColors.TextPrimary,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { kind = null; language = null }) {
                    Text(text = "Reset", style = MovioType.Label, color = MovioColors.TextSecondary)
                }
                Button(
                    onClick = { onApply(current.copy(kind = kind, language = language)) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.OnAccent,
                    ),
                ) {
                    Text(text = "Terapkan", style = MovioType.Label)
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        }
    }
}
