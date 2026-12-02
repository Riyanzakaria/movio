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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.HomeChipSelection
import id.movio.domain.TitleKind

fun languageLabel(code: String): String = when (code.lowercase()) {
    "id" -> "Indonesia"
    "en" -> "Inggris"
    "ja" -> "Jepang"
    "ko" -> "Korea"
    "zh" -> "Mandarin"
    else -> code.uppercase()
}

private val FILTER_CHIP_OPTIONS = listOf(
    HomeChipSelection.ALL to "Semua",
    HomeChipSelection.ANIME to "Anime",
    HomeChipSelection.DONGHUA to "Donghua",
    HomeChipSelection.FILM to "Film",
    HomeChipSelection.SERIES to "Serial",
)

private fun filterChipToKind(chip: HomeChipSelection): TitleKind? = when (chip) {
    HomeChipSelection.FILM -> TitleKind.MOVIE
    HomeChipSelection.SERIES -> TitleKind.SERIES
    HomeChipSelection.ANIME -> TitleKind.ANIME
    else -> null
}

private fun filterKindToChip(kind: TitleKind?, currentChip: HomeChipSelection): HomeChipSelection = when {
    currentChip != HomeChipSelection.ALL -> currentChip
    kind == TitleKind.MOVIE -> HomeChipSelection.FILM
    kind == TitleKind.SERIES -> HomeChipSelection.SERIES
    kind == TitleKind.ANIME -> HomeChipSelection.ANIME
    else -> HomeChipSelection.ALL
}

@Composable
private fun FilterGroupLabel(label: String) {
    Text(
        text = label.uppercase(),
        style = MovioType.BadgeLabel,
        color = MovioColors.TextMuted,
    )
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

@Composable
private fun ProviderFilterRow(
    providerName: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = providerName,
            style = MovioType.CardTitle.copy(fontWeight = FontWeight.SemiBold),
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(if (checked) MovioColors.Accent else MovioColors.SurfaceChip)
                .border(
                    1.5.dp,
                    if (checked) MovioColors.Accent else MovioColors.LineSheet,
                    RoundedCornerShape(7.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = CheckIcon,
                    contentDescription = "Aktif",
                    tint = MovioColors.OnAccent,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

/** Sheet Saring Beranda sesuai Sapuan v1.4 & spesimen-dialog.html (b). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    current: CatalogFilterState,
    languages: List<String>,
    providers: List<Pair<String, String>> = emptyList(),
    selectedChip: HomeChipSelection = HomeChipSelection.ALL,
    onDismiss: () -> Unit,
    onApply: (CatalogFilterState, HomeChipSelection) -> Unit,
) {
    var hiddenProviders by remember(current) { mutableStateOf(current.hiddenHomeProviderIds) }
    var chip by remember(current, selectedChip) {
        mutableStateOf(filterKindToChip(current.kind, selectedChip))
    }
    var language by remember(current) { mutableStateOf(current.language) }

    SapuanSheet(onDismissRequest = onDismiss, title = "Saring Beranda", scrollable = true) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            if (providers.isNotEmpty()) {
                FilterGroupLabel(label = "Provider yang ditampilkan")
                Spacer(modifier = Modifier.height(6.dp))
                providers.forEachIndexed { idx, (providerId, providerName) ->
                    val isShown = providerId !in hiddenProviders
                    ProviderFilterRow(
                        providerName = providerName,
                        checked = isShown,
                        onToggle = {
                            hiddenProviders = if (isShown) {
                                // Pertahankan minimal satu sumber terpilih agar Beranda tidak mendadak kosong seluruhnya.
                                val nextHidden = hiddenProviders + providerId
                                val remaining = providers.count { it.first !in nextHidden }
                                if (remaining >= 1) nextHidden else hiddenProviders
                            } else {
                                hiddenProviders - providerId
                            }
                        },
                    )
                    if (idx < providers.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.06f)),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            FilterGroupLabel(label = "Jenis")
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((option, label) in FILTER_CHIP_OPTIONS) {
                    FilterOptionChip(
                        text = label,
                        selected = chip == option,
                        onClick = { chip = option },
                    )
                }
            }

            if (languages.size > 1) {
                Spacer(modifier = Modifier.height(18.dp))
                FilterGroupLabel(label = "Bahasa sumber")
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                    text = "Atur Ulang",
                    onClick = {
                        hiddenProviders = emptySet()
                        chip = HomeChipSelection.ALL
                        language = null
                    },
                    modifier = Modifier.weight(1f),
                )
                SapuanPrimaryButton(
                    text = "Terapkan",
                    onClick = {
                        val nextKind = if (chip == HomeChipSelection.DONGHUA) null else filterChipToKind(chip)
                        onApply(
                            current.copy(
                                kind = nextKind,
                                language = language,
                                hiddenHomeProviderIds = hiddenProviders,
                            ),
                            chip,
                        )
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
            } else {
                FlowRowCompat(genres = genres, activeGenre = activeGenre) { chosen ->
                    onSelect(chosen)
                    onDismiss()
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            SapuanSecondaryButton(
                text = "Tutup",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowCompat(
    genres: List<String>,
    activeGenre: String?,
    onPick: (String?) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterOptionChip(
            text = "Semua Genre",
            selected = activeGenre == null,
            onClick = { onPick(null) },
        )
        for (g in genres) {
            FilterOptionChip(
                text = g,
                selected = activeGenre.equals(g, ignoreCase = true),
                onClick = { onPick(if (activeGenre.equals(g, ignoreCase = true)) null else g) },
            )
        }
    }
}
