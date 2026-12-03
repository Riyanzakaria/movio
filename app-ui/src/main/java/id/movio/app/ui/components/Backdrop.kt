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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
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

private const val MIN_SHARP_BACKDROP_WIDTH_PX = 640

// Slot hero Beranda dikunci per bagian supaya setiap slide carousel memakai
// ukuran yang persis sama: seni 287 + judul 84 + meta 26 + jarak 18 +
// tombol 50 + bantalan vertikal halaman 4 = 469. Slot judul diberi ruang di
// atas dua baris teks persis (2 x 39dp) karena bantalan font bawaan ikut
// terukur; 78dp persis membuat judul dua baris terpotong menjadi satu.
private val HERO_ART_SLOT_HEIGHT = 287.dp
private val HERO_TITLE_SLOT_HEIGHT = 84.dp
private val HERO_META_SLOT_HEIGHT = 26.dp
private val HERO_PAGE_HEIGHT = 469.dp

/**
 * Penampil latar besar bersama untuk Hero Beranda, Backdrop Detail, dan latar Pemutar:
 * menampilkan gambar tajam full-bleed hanya jika merupakan backdrop lanskap beresolusi layak;
 * gambar potret atau beresolusi kecil otomatis mendapat perlakuan blur-fill agar tidak pecah.
 */
@Composable
fun SmartBackdropImage(
    title: String,
    backdropUrl: String?,
    fallbackPosterUrl: String?,
    year: Int?,
    isKnownLandscape: Boolean,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 28.dp,
    onResolvedSharpFullBleed: ((Boolean) -> Unit)? = null,
) {
    val displayUrl = backdropUrl?.takeIf { it.isNotBlank() } ?: fallbackPosterUrl
    var imageDims by remember(displayUrl) { mutableStateOf<Pair<Int, Int>?>(null) }

    val sharpFullBleed = when {
        displayUrl.isNullOrBlank() -> false
        imageDims != null -> {
            val (w, h) = imageDims!!
            w >= MIN_SHARP_BACKDROP_WIDTH_PX && w >= h
        }
        else -> isKnownLandscape && !backdropUrl.isNullOrBlank()
    }

    LaunchedEffect(sharpFullBleed) {
        onResolvedSharpFullBleed?.invoke(sharpFullBleed)
    }

    PosterImage(
        title = title,
        posterUrl = displayUrl,
        year = year,
        showMachineText = false,
        forceCrop = true,
        contentScale = ContentScale.Crop,
        cornerRadius = 0.dp,
        onImageDimensions = { w, h -> imageDims = w to h },
        modifier = if (sharpFullBleed) modifier else modifier.blur(blurRadius),
    )
}

/**
 * Panggung atas Beranda (Referensi B):
 * - Bila backdrop TMDB tersedia: tampil penuh tepi (full-bleed) tajam tanpa kartu poster tengah.
 * - Bila backdrop belum/tidak ada: latar blur-fill dari poster + poster tengah tajam 178×267.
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
    val activeTmdbBackdrop = activeSlide.card.backdropUrl?.takeIf { activeSlide.isTmdbBackdrop && it.isNotBlank() }
    var activeSharpBackdrop by remember(activeSlide.card.titleKey, activeTmdbBackdrop) {
        mutableStateOf(activeTmdbBackdrop != null)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MovioColors.Bg),
    ) {
        SmartBackdropImage(
            title = activeSlide.card.cleanTitle,
            backdropUrl = activeTmdbBackdrop,
            fallbackPosterUrl = activeSlide.card.primary.posterUrl,
            year = activeSlide.card.primary.year,
            isKnownLandscape = activeTmdbBackdrop != null,
            blurRadius = 30.dp,
            onResolvedSharpFullBleed = { activeSharpBackdrop = it },
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(MovioScrim.Hero)),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .movioTopInsetPadding()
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HERO_PAGE_HEIGHT),
            ) { pageIndex ->
                val slide = slides[pageIndex]
                val card = slide.card
                val saved = isSaved(card.titleKey)
                val showFullBleedPage = slide.isTmdbBackdrop && !card.backdropUrl.isNullOrBlank() &&
                    (pageIndex != pagerState.currentPage || activeSharpBackdrop)
                val cardInteraction = remember { MutableInteractionSource() }
                val playInteraction = remember { MutableInteractionSource() }
                val saveInteraction = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HERO_PAGE_HEIGHT)
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Slot seni tetap 287dp untuk semua slide: poster tengah
                    // 267dp + jarak 20dp, atau ruang backdrop penuh tepi
                    // dengan tinggi yang persis sama.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HERO_ART_SLOT_HEIGHT),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                    if (!showFullBleedPage) {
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

                    } else {
                        // Ruang seni penuh tepi untuk backdrop TMDB: mengisi
                        // slot yang sama persis dengan mode poster di atas.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(interactionSource = cardInteraction, indication = null) {
                                    onOpenDetailSlide(slide)
                                },
                        )
                    }
                    }

                    // Slot judul tetap dua baris untuk semua slide, supaya
                    // judul satu baris tidak menarik tombol ke atas.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HERO_TITLE_SLOT_HEIGHT),
                        contentAlignment = Alignment.Center,
                    ) {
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
                    }

                    val metaDisplay = buildList {
                        if (slide.genreLine.isNotBlank()) add(slide.genreLine)
                        if (slide.metaLine.isNotBlank()) add(slide.metaLine)
                    }.joinToString(" • ")
                    // Slot meta tetap satu baris untuk semua slide, termasuk
                    // slide yang garis metanya kosong.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HERO_META_SLOT_HEIGHT)
                            .padding(top = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (metaDisplay.isNotBlank()) {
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
