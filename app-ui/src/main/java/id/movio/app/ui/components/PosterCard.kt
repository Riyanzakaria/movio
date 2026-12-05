@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package id.movio.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import id.movio.app.data.PosterRequests
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.GroupedTitle
import id.movio.domain.HomeBadge
import id.movio.domain.HomeCardItem
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.PosterMachine
import id.movio.domain.SourceTitle
import id.movio.domain.TitleKind
import kotlinx.coroutines.delay
import java.io.File

private const val MAX_RETRY_ATTEMPTS = 2
private const val RETRY_DELAY_MS = 1_200L

fun kindLabel(kind: TitleKind): String = when (kind) {
    TitleKind.MOVIE -> "Film"
    TitleKind.SERIES -> "Serial"
    TitleKind.ANIME -> "Anime"
    TitleKind.ASIAN_DRAMA -> "Drama Asia"
    TitleKind.LIVE -> "Siaran Langsung"
    TitleKind.CARTOON -> "Kartun"
    TitleKind.TORRENT -> "Torrent"
    TitleKind.ADULT -> "Dewasa"
    TitleKind.OTHER -> ""
}

fun choosePortraitPosterUrl(
    tmdbPosterUrl: String?,
    providerPosterUrl: String?,
    providerWidthPx: Int? = null,
    providerHeightPx: Int? = null,
): String? {
    if (!tmdbPosterUrl.isNullOrBlank()) return tmdbPosterUrl
    if (providerPosterUrl.isNullOrBlank()) return null
    if (providerWidthPx != null && providerHeightPx != null && providerWidthPx > providerHeightPx) {
        return null
    }
    return providerPosterUrl
}

/**
 * Penampil sampul tanpa SubcomposeLayout dan tanpa SharedElement:
 * mencegah poster hitam akibat duplikasi key di LazyRow/LazyColumn, serta
 * memakai PosterMachineView di lapisan dasar selama memuat atau bila gagal/kosong.
 */
@Composable
fun PosterImage(
    title: String,
    posterUrl: String?,
    year: Int?,
    modifier: Modifier = Modifier,
    showMachineText: Boolean = true,
    forceCrop: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    localFilePath: String? = null,
    cornerRadius: androidx.compose.ui.unit.Dp = MovioRadius.Poster,
    onImageDimensions: ((widthPx: Int, heightPx: Int) -> Unit)? = null,
    onLoadFailed: (() -> Unit)? = null,
) {
    var attempt by remember(posterUrl, localFilePath) { mutableIntStateOf(0) }
    var gaveUp by remember(posterUrl, localFilePath) { mutableStateOf(false) }

    // Laporkan sekali saat unduhan URL menyerah setelah semua percobaan
    // ulang, agar pemanggil bisa turun ke sumber seni berikutnya.
    LaunchedEffect(gaveUp) {
        if (gaveUp) onLoadFailed?.invoke()
    }

    val spec = remember(title, year) { PosterMachine.spec(title = title, genre = "", year = year ?: 0) }
    val context = LocalContext.current

    val cleanUrl = remember(posterUrl) {
        posterUrl?.takeIf { it.isNotBlank() }?.let { raw ->
            PosterRequests.upgradedUrl(raw) ?: raw
        }
    }

    val modelData: Any? = remember(localFilePath, cleanUrl, attempt) {
        when {
            !localFilePath.isNullOrBlank() -> File(localFilePath)
            cleanUrl != null && !gaveUp -> cleanUrl
            else -> null
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(MovioColors.Surface),
    ) {
        PosterMachineView(
            spec = spec,
            showText = showMachineText,
            modifier = Modifier.fillMaxSize(),
        )

        if (modelData != null) {
            val request = remember(modelData, attempt, context) {
                when (modelData) {
                    is File -> ImageRequest.Builder(context)
                        .data(modelData)
                        .crossfade(160)
                        .build()
                    is String -> PosterRequests.builder(context, modelData)
                        .crossfade(160)
                        .build()
                    else -> ImageRequest.Builder(context).data(modelData).build()
                }
            }
            val painter = rememberAsyncImagePainter(model = request)
            val painterState by painter.state.collectAsState()

            LaunchedEffect(painterState) {
                if (painterState is AsyncImagePainter.State.Success) {
                    val img = (painterState as AsyncImagePainter.State.Success).result.image
                    onImageDimensions?.invoke(img.width, img.height)
                } else if (painterState is AsyncImagePainter.State.Error && modelData is String) {
                    if (attempt < MAX_RETRY_ATTEMPTS) {
                        delay(RETRY_DELAY_MS * (attempt + 1))
                        attempt += 1
                    } else {
                        gaveUp = true
                    }
                }
            }

            if (painterState is AsyncImagePainter.State.Success) {
                val scale = if (forceCrop) ContentScale.Crop else contentScale
                Image(
                    painter = painter,
                    contentDescription = title,
                    contentScale = scale,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Lencana sampul maks 2 per kartu (d.2): Ep. N kiri atas, SUB/DUB kanan atas. */
@Composable
fun PosterCoverBadges(
    badge: HomeBadge,
    modifier: Modifier = Modifier,
) {
    val leftLabel = badge.leftLabel
    val rightLabel = badge.rightLabel
    Box(modifier = modifier.fillMaxSize()) {
        if (!leftLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MovioScrim.BadgeGlass)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = leftLabel,
                    style = MovioType.BadgeLabel,
                    color = MovioColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
        if (!rightLabel.isNullOrBlank()) {
            val bg = if (badge.rightIsWhiteSub) MovioColors.Accent else MovioScrim.BadgeGlass
            val fg = if (badge.rightIsWhiteSub) MovioColors.OnAccent else MovioColors.TextPrimary
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .let {
                        if (badge.rightIsWhiteSub) it
                        else it.border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = rightLabel,
                    style = MovioType.BadgeLabel,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Kartu potret Beranda 2:3 (112×168) bebas keterangan tambahan di bawah judul. */
@Composable
fun HomePortraitCard(
    card: HomeCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    widthDp: androidx.compose.ui.unit.Dp = 112.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    var providerImageDimensions by remember(card.titleKey, card.primary.posterUrl, card.tmdbPosterUrl) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }
    var tmdbPosterFailed by remember(card.titleKey, card.tmdbPosterUrl) { mutableStateOf(false) }
    val posterUrl = choosePortraitPosterUrl(
        tmdbPosterUrl = card.tmdbPosterUrl.takeUnless { tmdbPosterFailed },
        providerPosterUrl = card.primary.posterUrl,
        providerWidthPx = providerImageDimensions?.first,
        providerHeightPx = providerImageDimensions?.second,
    )
    Column(
        modifier = modifier
            .width(widthDp)
            .movioPressScale(interaction)
            .clickable(interactionSource = interaction, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = card.cleanTitle,
                posterUrl = posterUrl,
                year = card.primary.year,
                showMachineText = true,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
                onImageDimensions = { width, height ->
                    if (card.tmdbPosterUrl.isNullOrBlank() || tmdbPosterFailed) {
                        providerImageDimensions = width to height
                    }
                },
                onLoadFailed = {
                    if (!card.tmdbPosterUrl.isNullOrBlank() && !tmdbPosterFailed) {
                        tmdbPosterFailed = true
                    }
                },
            )
            PosterCoverBadges(badge = card.badge)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = card.cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Kartu Top 10 Hari Ini: angka berongga Monument 96sp (#43434F) di belakang poster 96×144. */
@Composable
fun Top10PosterCard(
    rank: Int,
    card: HomeCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val strokePx = with(LocalDensity.current) { 2.4.dp.toPx() }
    var providerImageDimensions by remember(card.titleKey, card.primary.posterUrl, card.tmdbPosterUrl) {
        mutableStateOf<Pair<Int, Int>?>(null)
    }
    var tmdbPosterFailed by remember(card.titleKey, card.tmdbPosterUrl) { mutableStateOf(false) }
    val posterUrl = choosePortraitPosterUrl(
        tmdbPosterUrl = card.tmdbPosterUrl.takeUnless { tmdbPosterFailed },
        providerPosterUrl = card.primary.posterUrl,
        providerWidthPx = providerImageDimensions?.first,
        providerHeightPx = providerImageDimensions?.second,
    )
    Column(
        modifier = modifier
            .movioPressScale(interaction)
            .clickable(interactionSource = interaction, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = rank.toString(),
                style = MovioType.Top10Numeral.copy(
                    drawStyle = Stroke(
                        width = strokePx,
                        miter = 4f,
                        join = StrokeJoin.Miter,
                    ),
                ),
                color = MovioColors.Top10Stroke,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .zIndex(0f)
                    .offset(y = 6.dp),
            )
            Box(
                modifier = Modifier
                    .offset(x = (-13).dp)
                    .zIndex(1f)
                    .width(96.dp)
                    .height(144.dp)
                    .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
            ) {
                PosterImage(
                    title = card.cleanTitle,
                    posterUrl = posterUrl,
                    year = card.primary.year,
                    showMachineText = true,
                    forceCrop = true,
                    cornerRadius = MovioRadius.Poster,
                    modifier = Modifier.fillMaxSize(),
                    onImageDimensions = { width, height ->
                        if (card.tmdbPosterUrl.isNullOrBlank() || tmdbPosterFailed) {
                            providerImageDimensions = width to height
                        }
                    },
                    onLoadFailed = {
                        if (!card.tmdbPosterUrl.isNullOrBlank() && !tmdbPosterFailed) {
                            tmdbPosterFailed = true
                        }
                    },
                )
                PosterCoverBadges(badge = card.badge)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = card.cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 18.dp)
                .width(96.dp),
        )
    }
}

/** Kartu lanskap Episode Terbaru 16:9 (248×139): ketuk langsung memutar, tanpa angka episode pada teks judul. */
@Composable
fun LandscapeEpisodeCard(
    card: HomeCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(248.dp)
            .movioPressScale(interaction)
            .clickable(interactionSource = interaction, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .width(248.dp)
                .height(139.dp)
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = card.cleanTitle,
                posterUrl = card.backdropUrl ?: card.primary.posterUrl,
                year = card.primary.year,
                showMachineText = false,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x660A0A0E)))),
            )
            PosterCoverBadges(badge = card.badge)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = card.cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Kartu Lanjutkan Menonton 16:9 (248×139) dengan bilah progres putih #F4F4F6 dan keterangan status putar. */
@Composable
fun ContinueWatchingCard(
    title: String,
    stateText: String,
    posterUrl: String?,
    localFramePath: String? = null,
    year: Int?,
    progressFraction: Float,
    episodeBadge: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(248.dp)
            .movioPressScale(interaction)
            .let { mod ->
                if (onLongClick != null) {
                    mod.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    mod.clickable(interactionSource = interaction, onClick = onClick)
                }
            },
    ) {
        Box(
            modifier = Modifier
                .width(248.dp)
                .height(139.dp)
                .clip(RoundedCornerShape(MovioRadius.Poster))
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = title,
                posterUrl = posterUrl,
                localFilePath = localFramePath,
                year = year,
                showMachineText = false,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
            )
            if (!episodeBadge.isNullOrBlank()) {
                PosterCoverBadges(badge = HomeBadge(leftLabel = episodeBadge))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .background(MovioColors.Accent),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stateText,
            style = MovioType.CardState,
            color = MovioColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Kartu hasil grid / Cari / Koleksi Tersimpan (kompatibel penuh dengan pemanggil lama & baru). */
@Composable
fun TitleCard(
    item: SourceTitle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    leftBadge: String? = null,
    rightBadge: String? = null,
    rightIsWhiteSub: Boolean = false,
) {
    val parsed = remember(item.name, item.providerLang) {
        HomeTitleNormalizer.parse(item.name, item.providerLang)
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .movioPressScale(interaction)
            .clickable(interactionSource = interaction, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(if (landscape) 16f / 9f else 2f / 3f)
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = parsed.cleanTitle,
                posterUrl = item.posterUrl,
                year = item.year,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
            )
            PosterCoverBadges(
                badge = HomeBadge(
                    leftLabel = leftBadge ?: parsed.episodeBadge,
                    rightLabel = rightBadge ?: when {
                        parsed.isDub -> "DUB"
                        parsed.isSub -> "SUB"
                        else -> null
                    },
                    rightIsWhiteSub = if (rightBadge != null) rightIsWhiteSub else parsed.isSub && !parsed.isDub,
                ),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = parsed.cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Kartu hasil Cari tergabung lintas-provider: bebas label teks tambahan di bawah judul. */
@Composable
fun GroupedTitleCard(group: GroupedTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val item = group.primary
    val parsed = remember(item.name, item.providerLang) {
        HomeTitleNormalizer.parse(item.name, item.providerLang)
    }
    val badge = HomeBadge(
        leftLabel = parsed.episodeBadge,
        rightLabel = when {
            parsed.isDub -> "DUB"
            parsed.isSub -> "SUB"
            else -> null
        },
        rightIsWhiteSub = parsed.isSub && !parsed.isDub,
    )
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .movioPressScale(interaction)
            .clickable(interactionSource = interaction, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .border(0.5.dp, MovioColors.Line, RoundedCornerShape(MovioRadius.Poster)),
        ) {
            PosterImage(
                title = parsed.cleanTitle,
                posterUrl = item.posterUrl,
                year = item.year,
                forceCrop = true,
                cornerRadius = MovioRadius.Poster,
                modifier = Modifier.fillMaxSize(),
            )
            PosterCoverBadges(badge = badge)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = parsed.cleanTitle,
            style = MovioType.CardTitle,
            color = MovioColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PosterSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(MovioRadius.Poster))
                .background(MovioColors.Surface),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MovioColors.SurfaceRaised),
        )
    }
}
