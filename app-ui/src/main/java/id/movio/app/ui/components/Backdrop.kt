package id.movio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioType
import id.movio.domain.HomeChipSelection
import id.movio.domain.HomeHeroSlide

/**
 * Panggung atas Beranda (Referensi B):
 * Latar full-bleed blur-fill (atau backdrop TMDB HD) + header & chip bar di atasnya +
 * poster tengah tajam 178×267 + judul 36sp maks 2 baris di bawah poster (tidak pernah
 * menutup wajah poster) + meta "•" + CTA Putar/Simpan + titik halaman HANYA jika slide > 1.
 * Geser hero murni oleh gestur pengguna (tanpa auto-scroll timer).
 */
@Composable
fun HeroStage(
    slides: List<HomeHeroSlide>,
    selectedChip: HomeChipSelection,
    availableChips: List<Pair<HomeChipSelection, String>>,
    activeGenre: String?,
    hasMoreFilter: Boolean,
    isSaved: (titleKey: String) -> Boolean,
    onSelectChip: (HomeChipSelection) -> Unit,
    onOpenGenrePicker: () -> Unit,
    onClearGenre: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onPlaySlide: (HomeHeroSlide) -> Unit,
    onToggleSaveSlide: (HomeHeroSlide) -> Unit,
    onOpenDetailSlide: (HomeHeroSlide) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (slides.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val activeSlide = slides.getOrElse(pagerState.currentPage) { slides.first() }
    val backdropUrl = activeSlide.card.backdropUrl ?: activeSlide.card.primary.posterUrl

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MovioColors.Bg),
    ) {
        // Lapis latar belakang penuh tepi: blur dari poster (atau backdrop TMDB HD halus).
        PosterImage(
            title = activeSlide.card.cleanTitle,
            posterUrl = backdropUrl,
            year = activeSlide.card.primary.year,
            showMachineText = false,
            forceCrop = true,
            contentScale = ContentScale.Crop,
            cornerRadius = 0.dp,
            modifier = Modifier
                .matchParentSize()
                .blur(if (activeSlide.isTmdbBackdrop) 18.dp else 30.dp),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(MovioScrim.Hero)),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 56.dp),
        ) {
            HomeChipBar(
                selectedChip = selectedChip,
                availableChips = availableChips,
                activeGenre = activeGenre,
                hasMoreFilter = hasMoreFilter,
                onSelectChip = onSelectChip,
                onOpenGenrePicker = onOpenGenrePicker,
                onClearGenre = onClearGenre,
                onOpenFilterSheet = onOpenFilterSheet,
                transparentSurface = true,
            )

            Spacer(modifier = Modifier.height(14.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { pageIndex ->
                val slide = slides[pageIndex]
                val card = slide.card
                val saved = isSaved(card.titleKey)
                val cardInteraction = remember { MutableInteractionSource() }
                val playInteraction = remember { MutableInteractionSource() }
                val saveInteraction = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 178.dp, height = 267.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(MovioRadius.Card),
                                ambientColor = Color.Black,
                                spotColor = Color.Black,
                            )
                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(MovioRadius.Card))
                            .movioPressScale(cardInteraction)
                            .clickable(interactionSource = cardInteraction) { onOpenDetailSlide(slide) },
                    ) {
                        PosterImage(
                            title = card.cleanTitle,
                            posterUrl = card.primary.posterUrl,
                            year = card.primary.year,
                            showMachineText = true,
                            forceCrop = true,
                            cornerRadius = MovioRadius.Card,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = card.cleanTitle,
                        style = MovioType.DisplayHero,
                        color = MovioColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetailSlide(slide) },
                    )

                    val metaDisplay = buildList {
                        if (slide.genreLine.isNotBlank()) add(slide.genreLine)
                        if (slide.metaLine.isNotBlank()) add(slide.metaLine)
                    }.joinToString(" • ")
                    if (metaDisplay.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = metaDisplay,
                            style = MovioType.HeroMeta,
                            color = MovioColors.TextValue,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onPlaySlide(slide) },
                            interactionSource = playInteraction,
                            shape = RoundedCornerShape(MovioRadius.Chip),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MovioColors.Accent,
                                contentColor = MovioColors.OnAccent,
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .movioPressScale(playInteraction),
                        ) {
                            Icon(
                                imageVector = PlayIcon,
                                contentDescription = null,
                                tint = MovioColors.OnAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Putar", style = MovioType.ActionLabel)
                        }

                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(0xC717171F))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .movioPressScale(saveInteraction)
                                .clickable(interactionSource = saveInteraction) { onToggleSaveSlide(slide) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (saved) BookmarkFilledIcon else BookmarkIcon,
                                contentDescription = if (saved) "Tersimpan" else "Simpan ke Koleksi",
                                tint = MovioColors.TextPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (slides.size > 1) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(slides.size) { index ->
                        val active = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 18.dp else 6.dp)
                                .clip(RoundedCornerShape(MovioRadius.Chip))
                                .background(
                                    if (active) MovioColors.Accent else Color.White.copy(alpha = 0.28f),
                                ),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/** Baris chip kategori + tombol Genre › + tombol saring berongga Ø36. */
@Composable
fun HomeChipBar(
    selectedChip: HomeChipSelection,
    availableChips: List<Pair<HomeChipSelection, String>>,
    activeGenre: String?,
    hasMoreFilter: Boolean,
    onSelectChip: (HomeChipSelection) -> Unit,
    onOpenGenrePicker: () -> Unit,
    onClearGenre: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    modifier: Modifier = Modifier,
    transparentSurface: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 6.dp, start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val fadePx = 20.dp.toPx()
                    if (size.width > fadePx) {
                        val startFade = (size.width - fadePx) / size.width
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black,
                                    startFade to Color.Black,
                                    1f to Color.Transparent,
                                ),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
            contentPadding = PaddingValues(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(availableChips, key = { it.first.name }) { (chip, label) ->
                val active = selectedChip == chip && activeGenre == null
                val chipBg = when {
                    active -> MovioColors.ActivePill
                    transparentSurface -> Color(0xD117171F)
                    else -> MovioColors.SurfaceRaised
                }
                val chipFg = if (active) MovioColors.OnActivePill else Color(0xFFD8D8DE)
                val chipBorder = if (active) MovioColors.ActivePill else Color.White.copy(alpha = 0.13f)

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(MovioRadius.Chip))
                        .background(chipBg)
                        .border(1.dp, chipBorder, RoundedCornerShape(MovioRadius.Chip))
                        .clickable { onSelectChip(chip) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MovioType.Label,
                        color = chipFg,
                        maxLines = 1,
                    )
                }
            }

            if (!activeGenre.isNullOrBlank()) {
                item(key = "active_genre") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(MovioColors.ActivePill)
                            .border(1.dp, MovioColors.ActivePill, RoundedCornerShape(MovioRadius.Chip))
                            .clickable(onClick = onClearGenre)
                            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = activeGenre,
                            style = MovioType.Label,
                            color = MovioColors.OnActivePill,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = CloseIcon,
                            contentDescription = "Hapus filter genre",
                            tint = MovioColors.OnActivePill,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            } else {
                item(key = "genre_picker") {
                    val chipBg = if (transparentSurface) Color(0xD117171F) else MovioColors.SurfaceRaised
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(chipBg)
                            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(MovioRadius.Chip))
                            .clickable(onClick = onOpenGenrePicker)
                            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Genre",
                            style = MovioType.Label,
                            color = Color(0xFFD8D8DE),
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = ChevronRightIcon,
                            contentDescription = null,
                            tint = Color(0xFFD8D8DE),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    when {
                        hasMoreFilter -> MovioColors.ActivePill
                        transparentSurface -> Color(0xE017171F)
                        else -> MovioColors.SurfaceRaised
                    },
                )
                .border(
                    1.dp,
                    if (hasMoreFilter) MovioColors.ActivePill else Color.White.copy(alpha = 0.14f),
                    CircleShape,
                )
                .clickable(onClick = onOpenFilterSheet),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TuneIcon,
                contentDescription = "Saring bahasa dan jenis",
                tint = if (hasMoreFilter) MovioColors.OnActivePill else MovioColors.TextPrimary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
