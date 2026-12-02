package id.movio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.TitleKind

fun languageLabel(code: String): String = when (code.lowercase()) {
    "id" -> "Indonesia"
    "en" -> "Inggris"
    "ja" -> "Jepang"
    "ko" -> "Korea"
    "zh" -> "Mandarin"
    else -> code.uppercase()
}

private val KIND_OPTIONS = listOf(
    TitleKind.MOVIE to "Film",
    TitleKind.SERIES to "Serial",
    TitleKind.ANIME to "Anime",
    TitleKind.ASIAN_DRAMA to "Drama Asia",
    TitleKind.CARTOON to "Kartun",
    TitleKind.LIVE to "Siaran Langsung",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(
    label: String,
    content: @Composable () -> Unit,
) {
    Text(text = label, style = MovioType.Label, color = MovioColors.TextSecondary)
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun FilterOptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(MovioRadius.Chip))
            .background(if (selected) MovioColors.ActivePill else MovioColors.SurfaceChip)
            .border(
                1.dp,
                if (selected) MovioColors.ActivePill else MovioColors.LineSheet,
                RoundedCornerShape(MovioRadius.Chip),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            style = MovioType.Label,
            color = if (selected) MovioColors.OnActivePill else MovioColors.TextValue,
        )
    }
}

/** Sheet Saring Beranda sesuai Sapuan v1.4 & spesimen-dialog.html. */
@Composable
fun FilterSheet(
    current: CatalogFilterState,
    languages: List<String>,
    onDismiss: () -> Unit,
    onApply: (CatalogFilterState) -> Unit,
) {
    var kind by remember { mutableStateOf(current.kind) }
    var language by remember { mutableStateOf(current.language) }

    SapuanSheet(onDismissRequest = onDismiss, title = "Saring Tontonan") {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Pilih jenis dan bahasa sumber",
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        kind = null
                        language = null
                    },
                ) {
                    Text(text = "Reset", style = MovioType.Label, color = MovioColors.TextPrimary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            FilterGroup(label = "JENIS") {
                FilterOptionChip(
                    text = "Semua",
                    selected = kind == null,
                    onClick = { kind = null },
                )
                for ((k, label) in KIND_OPTIONS) {
                    FilterOptionChip(
                        text = label,
                        selected = kind == k,
                        onClick = { kind = if (kind == k) null else k },
                    )
                }
            }

            if (languages.size > 1) {
                Spacer(modifier = Modifier.height(18.dp))
                FilterGroup(label = "BAHASA SUMBER") {
                    FilterOptionChip(
                        text = "Semua",
                        selected = language == null,
                        onClick = { language = null },
                    )
                    for (lang in languages) {
                        FilterOptionChip(
                            text = languageLabel(lang),
                            selected = language == lang,
                            onClick = { language = if (language == lang) null else lang },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SapuanSecondaryButton(
                    text = "Tutup",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                SapuanPrimaryButton(
                    text = "Terapkan",
                    onClick = {
                        onApply(current.copy(kind = kind, language = language))
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Pemilih genre langsung dari chip "Genre ›" pada Beranda. */
@Composable
fun GenrePickerSheet(
    genres: List<String>,
    activeGenre: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    SapuanSheet(onDismissRequest = onDismiss, title = "Pilih Genre") {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (genres.isEmpty()) {
                Text(
                    text = "Genre akan bertambah otomatis saat sumber memuat rincian judul atau setelah TMDB tersedia.",
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                )
                Spacer(modifier = Modifier.height(18.dp))
                SapuanPrimaryButton(
                    text = "Tutup",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
                return@Column
            }

            val ordered = listOf<String?>(null) + genres
            for (g in ordered) {
                val active = (g == null && activeGenre == null) || (g != null && g.equals(activeGenre, ignoreCase = true))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(MovioRadius.Button))
                        .background(if (active) MovioColors.SurfaceChip else MovioColors.SurfaceRaised)
                        .clickable {
                            onSelect(g)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = g ?: "Semua genre",
                        style = MovioType.ActionLabel,
                        color = if (active) MovioColors.TextPrimary else MovioColors.TextValue,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) {
                        Icon(
                            imageVector = CheckIcon,
                            contentDescription = "Aktif",
                            tint = MovioColors.TextPrimary,
                            modifier = Modifier.width(18.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}
