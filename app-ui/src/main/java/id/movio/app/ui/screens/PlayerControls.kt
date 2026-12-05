package id.movio.app.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import id.movio.app.data.AppSettings
import id.movio.app.data.EpisodeFrameStore
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.LockIcon
import id.movio.app.ui.components.NextIcon
import id.movio.app.ui.components.PauseIcon
import id.movio.app.ui.components.PipIcon
import id.movio.app.ui.components.PlayIcon
import id.movio.app.ui.components.PrevIcon
import id.movio.app.ui.components.QualityIcon
import id.movio.app.ui.components.SpeedIcon
import id.movio.app.ui.components.SubtitleIcon
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioScrim
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.SeekMath
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

enum class HudKind { Brightness, Volume, SeekBack, SeekForward }

data class HudInfo(val kind: HudKind, val fraction: Float = 0f, val label: String = "")

enum class PlayerSheet { Quality, AudioSubtitle, Speed, Source }

/** Keadaan yang digambar lapisan kontrol di atas permukaan video. */
data class PlayerUiState(
    val title: String,
    val episodeLabel: String?,
    val sourceName: String,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val slowSource: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    /** Posisi yang sudah ter-buffer, untuk rel penanda di bilah seek. */
    val bufferedMs: Long,
    val controlsVisible: Boolean,
    val locked: Boolean,
    val hud: HudInfo?,
    val coachVisible: Boolean,
    val ambient: Color,
    /** Label kualitas kandidat yang sedang diputar, mis. "1080p" — dari data tautan nyata. */
    val qualityLabel: String,
    val frameTitleKey: String = "",
    val frameEpisodeNumber: Int? = null,
    val frameEpisodeIndex: Int = 0,
)

interface PlayerActions {
    fun back()
    fun togglePlay()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun prevEpisode()
    fun nextEpisode()
    fun openSheet(sheet: PlayerSheet)
    fun pip()
    fun lock()
    fun unlock()
    fun dismissCoach()
    fun toggleControls()
    fun slowSourceQuality()
    fun slowSourceSource()
}

private const val EDGE_GUARD_DP = 24f

/** Tinggi zona kendali bawah — subtitle diangkat sejauh ini saat kontrol tampil. */
private const val SUBTITLE_LIFT_DP = 136f

/**
 * Permukaan putar: video Media3 + lapisan gesture + kontrol.
 * Zona tegas gesture: geser vertikal mulai dari area dalam (bukan 24dp tepi),
 * separuh kiri = kecerahan jendela, separuh kanan = volume; ketuk dua kali
 * hanya di sepertiga kiri/kanan untuk loncatan ±10 detik; tengah = kontrol.
 */
@Composable
fun PlayerSurface(
    player: ExoPlayer,
    state: PlayerUiState,
    actions: PlayerActions,
    hasPrev: Boolean,
    hasNext: Boolean,
    gesturesEnabled: Boolean,
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val density = LocalDensity.current
    var hudLocal by remember { mutableStateOf<HudInfo?>(null) }
    val hud = state.hud ?: hudLocal
    LaunchedEffect(hudLocal) {
        if (hudLocal != null) {
            delay(1_200)
            hudLocal = null
        }
    }
    val actionsState = rememberUpdatedState(actions)
    var brightnessFraction by remember {
        mutableFloatStateOf(currentBrightnessFraction(activity))
    }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(state.ambient),
    ) {
        var playerView by remember { mutableStateOf<PlayerView?>(null) }
        val hostContext = LocalContext.current
        val settingsVersion by AppSettings.version.collectAsState()
        val subPrefs = remember(settingsVersion) { AppSettings.subtitlePreferences(hostContext) }

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    subtitleView?.setStyle(
                        androidx.media3.ui.CaptionStyleCompat(
                            android.graphics.Color.WHITE,
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK,
                            null,
                        ),
                    )
                    subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subPrefs.size.scale)
                    subtitleView?.setApplyEmbeddedStyles(false)
                    useController = false
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    playerView = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        LaunchedEffect(playerView, subPrefs) {
            playerView?.subtitleView?.setFractionalTextSize(
                SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subPrefs.size.scale,
            )
            playerView?.subtitleView?.setStyle(
                androidx.media3.ui.CaptionStyleCompat(
                    android.graphics.Color.WHITE,
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                    androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    android.graphics.Color.BLACK,
                    null,
                ),
            )
        }

        // Tangkap satu bingkai WebP 320×180 secara diam sesudah episode diputar >= 5 detik.
        val pastCaptureThreshold = state.isPlaying && state.positionMs >= 5_000L && state.frameTitleKey.isNotBlank()
        LaunchedEffect(pastCaptureThreshold, state.frameTitleKey, state.frameEpisodeNumber, state.frameEpisodeIndex) {
            if (!pastCaptureThreshold) return@LaunchedEffect
            val existing = EpisodeFrameStore.framePathFor(
                context = hostContext,
                titleKey = state.frameTitleKey,
                episodeNumber = state.frameEpisodeNumber,
                episodeIndex = state.frameEpisodeIndex,
            )
            if (existing == null) {
                val sv = playerView?.videoSurfaceView as? android.view.SurfaceView
                EpisodeFrameStore.captureFromSurface(
                    context = hostContext,
                    surfaceView = sv,
                    titleKey = state.frameTitleKey,
                    episodeNumber = state.frameEpisodeNumber,
                    episodeIndex = state.frameEpisodeIndex,
                )
            }
        }

        // Zona subtitle dilindungi: selama kontrol tampil, SubtitleView
        // diangkat setinggi zona kendali bawah (label waktu + seek + baris
        // kendali + bantalan) supaya teks tidak pernah tertutup kontrol.
        // Saat kontrol sembunyi atau layar terkunci, kembali ke dasar.
        LaunchedEffect(state.controlsVisible, state.locked) {
            val lift = if (state.controlsVisible && !state.locked) {
                with(density) { SUBTITLE_LIFT_DP.dp.toPx().toInt() }
            } else {
                0
            }
            playerView?.subtitleView?.setPadding(0, 0, 0, lift)
        }

        if (!state.locked && gesturesEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { actionsState.value.toggleControls() },
                            onDoubleTap = { offset ->
                                val third = size.width / 3f
                                when {
                                    offset.x < third -> {
                                        actionsState.value.seekBy(-10_000)
                                        hudLocal = HudInfo(HudKind.SeekBack, label = "−10 dtk")
                                    }
                                    offset.x > size.width - third -> {
                                        actionsState.value.seekBy(10_000)
                                        hudLocal = HudInfo(HudKind.SeekForward, label = "+10 dtk")
                                    }
                                    else -> actionsState.value.toggleControls()
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        val edgePx = with(density) { EDGE_GUARD_DP.dp.toPx() }
                        var mode: HudKind? = null
                        var startFraction = 0f
                        var accumulated = 0f
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                val inside = offset.x > edgePx && offset.x < size.width - edgePx &&
                                    offset.y > edgePx && offset.y < size.height - edgePx
                                mode = if (!inside) null else if (offset.x < size.width / 2f) {
                                    startFraction = brightnessFraction
                                    HudKind.Brightness
                                } else {
                                    startFraction = volumeFraction
                                    HudKind.Volume
                                }
                                accumulated = 0f
                            },
                            onDragEnd = { mode = null },
                            onDragCancel = { mode = null },
                            onVerticalDrag = { _, dragAmount ->
                                val m = mode ?: return@detectVerticalDragGestures
                                accumulated += dragAmount
                                val delta = -accumulated / (size.height * 0.8f)
                                val next = (startFraction + delta).coerceIn(0f, 1f)
                                when (m) {
                                    HudKind.Brightness -> {
                                        brightnessFraction = next
                                        activity?.window?.attributes = activity.window.attributes.apply {
                                            screenBrightness = next
                                        }
                                        hudLocal = HudInfo(HudKind.Brightness, next, "${(next * 100).roundToInt()}%")
                                    }
                                    HudKind.Volume -> {
                                        volumeFraction = next
                                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        audioManager.setStreamVolume(
                                            AudioManager.STREAM_MUSIC,
                                            (next * max).roundToInt(),
                                            0,
                                        )
                                        hudLocal = HudInfo(HudKind.Volume, next, "${(next * 100).roundToInt()}%")
                                    }
                                    else -> Unit
                                }
                            },
                        )
                    },
            )
        }

        if (state.isBuffering && !state.locked) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = MovioColors.Accent)
                Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                Text(text = "Memuat…", style = MovioType.Label, color = MovioColors.TextPrimary)
            }
        }

        hud?.let { info ->
            when (info.kind) {
                HudKind.Brightness, HudKind.Volume -> {
                    // Di atas titik tengah: titik tengah persis ditempati tombol
                    // jeda/putar besar saat kontrol tampil, pil di sana tertutup.
                    HudPill(
                        info = info,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (-112).dp),
                    )
                }
                // Umpan balik ketuk dua kali hidup di sisi yang diketuk,
                // sesaat saja — bukan teks yang tinggal di layar.
                HudKind.SeekBack -> SeekFeedback(
                    info = info,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 56.dp),
                )
                HudKind.SeekForward -> SeekFeedback(
                    info = info,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 56.dp),
                )
            }
        }

        if (state.slowSource && !state.locked) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp)
                    .clip(RoundedCornerShape(MovioRadius.Button))
                    .background(MovioColors.SurfaceRaised)
                    .padding(horizontal = MovioSpacing.Md, vertical = MovioSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Sumber lambat.", style = MovioType.Label, color = MovioColors.TextPrimary)
                Spacer(modifier = Modifier.width(MovioSpacing.Md))
                Button(
                    onClick = { actionsState.value.slowSourceQuality() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Accent,
                        contentColor = MovioColors.OnAccent,
                    ),
                ) { Text(text = "Ganti kualitas", style = MovioType.Label) }
                Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                Button(
                    onClick = { actionsState.value.slowSourceSource() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MovioColors.Surface,
                        contentColor = MovioColors.TextPrimary,
                    ),
                ) { Text(text = "Ganti sumber", style = MovioType.Label) }
            }
        }

        if (state.locked) {
            LockedOverlay(onUnlock = { actionsState.value.unlock() })
        } else if (state.controlsVisible) {
            ControlsOverlay(
                state = state,
                actions = actionsState.value,
                hasPrev = hasPrev,
                hasNext = hasNext,
            )
        }

        if (state.coachVisible && !state.locked) {
            CoachMark(onDismiss = { actionsState.value.dismissCoach() })
        }
    }
}

private fun currentBrightnessFraction(activity: Activity?): Float {
    val attr = activity?.window?.attributes?.screenBrightness ?: -1f
    if (attr >= 0f) return attr.coerceIn(0f, 1f)
    return 0.5f
}

@Composable
private fun HudPill(info: HudInfo, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(MovioRadius.Button))
            .background(MovioColors.SurfaceRaised.copy(alpha = 0.92f))
            .padding(horizontal = MovioSpacing.Lg, vertical = MovioSpacing.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = when (info.kind) {
                HudKind.Brightness -> "Kecerahan"
                HudKind.Volume -> "Volume"
                HudKind.SeekBack, HudKind.SeekForward -> info.label
            },
            style = MovioType.Label,
            color = MovioColors.TextPrimary,
        )
        if (info.kind == HudKind.Brightness || info.kind == HudKind.Volume) {
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            LinearProgressIndicator(
                progress = { info.fraction },
                modifier = Modifier.width(140.dp),
                color = MovioColors.Accent,
                trackColor = MovioColors.Surface,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            Text(text = info.label, style = MovioType.Caption, color = MovioColors.TextSecondary)
        }
    }
}

/**
 * Umpan balik ketuk dua kali: lingkaran cahaya membesar dan memudar di
 * sisi yang diketuk, ikon lompat + label detik di tengahnya. Muncul
 * sesaat lalu hilang bersama HudInfo-nya (±1,2 detik).
 */
@Composable
private fun SeekFeedback(info: HudInfo, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(info) {
        anim.snapTo(0f)
        anim.animateTo(1f, tween(durationMillis = 550))
    }
    val p = anim.value
    Box(
        modifier = modifier.size(128.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size((72 + 48 * p).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.20f * (1f - p))),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (info.kind == HudKind.SeekBack) PrevIcon else NextIcon,
                contentDescription = null,
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            Text(text = info.label, style = MovioType.Label, color = MovioColors.TextPrimary)
        }
    }
}

private const val UNLOCK_HOLD_MS = 600L

/**
 * Saat terkunci semua kontrol mati; membuka kunci = tekan-tahan pada
 * gembok sampai lingkaran progresnya penuh (600ms).
 *
 * Deteksinya memakai primitif standar — awaitFirstDown lalu menunggu
 * lepas dengan batas waktu — bukan pemindaian peristiwa mentah: jari
 * asli tidak pernah diam sempurna dan tidak selalu mulai tepat di
 * tengah target, jadi detektor harus toleran gerak kecil dan memberi
 * umpan balik selama ditahan. Lingkaran progres di sekeliling gembok
 * adalah umpan balik itu: tanpa respons visual, pengguna tidak tahu
 * tahanannya sedang terbaca atau tidak. Petunjuk duduk di kanan bawah
 * tepat di atas gembok dengan latar scrim — bukan di tengah bawah,
 * karena zona itu milik teks subtitle dan petunjuknya tertutup.
 */
private const val LOCK_FADE_TIMEOUT_MS = 3_000L

@Composable
private fun LockedOverlay(onUnlock: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    var hintVisible by remember { mutableStateOf(true) }
    var revealTick by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(hintVisible, holding, revealTick) {
        if (hintVisible && !holding) {
            delay(LOCK_FADE_TIMEOUT_MS)
            hintVisible = false
        }
    }

    LaunchedEffect(holding) {
        if (holding) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(UNLOCK_HOLD_MS.toInt(), easing = LinearEasing),
            )
        } else {
            progress.snapTo(0f)
        }
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (hintVisible || holding) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "lock_overlay_alpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    hintVisible = true
                    revealTick += 1
                }
            },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(MovioSpacing.Lg)
                .alpha(overlayAlpha),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = "Layar terkunci — tekan dan tahan gembok untuk membuka",
                style = MovioType.Caption,
                color = MovioColors.TextPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioScrim.Card)
                    .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .background(MovioColors.SurfaceRaised.copy(alpha = 0.85f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitFirstDown(requireUnconsumed = false)
                                holding = true
                                hintVisible = true
                                val released = withTimeoutOrNull(UNLOCK_HOLD_MS) {
                                    var up = false
                                    while (!up) {
                                        val e = awaitPointerEvent()
                                        up = e.changes.none { it.pressed }
                                    }
                                    true
                                }
                                holding = false
                                hintVisible = true
                                revealTick += 1
                                if (released == null) onUnlock()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress.value },
                    modifier = Modifier.size(64.dp),
                    color = MovioColors.Accent,
                    trackColor = Color.Transparent,
                    strokeWidth = 3.dp,
                )
                Icon(
                    imageVector = LockIcon,
                    contentDescription = "Layar terkunci — tekan dan tahan untuk membuka",
                    tint = MovioColors.TextPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun ControlsOverlay(
    state: PlayerUiState,
    actions: PlayerActions,
    hasPrev: Boolean,
    hasNext: Boolean,
) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val positionFraction = SeekMath.fraction(state.positionMs, state.durationMs)
    val bufferedFraction = SeekMath.fraction(state.bufferedMs, state.durationMs)
    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim gradien hanya di zona kontrol: atas untuk bar judul,
        // bawah untuk seek + baris kendali. Tengah dibiarkan bersih.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(104.dp)
                .background(
                    Brush.verticalGradient(
                        colors = MovioScrim.PlayerTop,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(176.dp)
                .background(
                    Brush.verticalGradient(
                        colors = MovioScrim.PlayerBottom,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = MovioSpacing.ScreenPadding, vertical = MovioSpacing.Md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { actions.back() }) {
                    Icon(
                        imageVector = ChevronLeftIcon,
                        contentDescription = "Kembali",
                        tint = MovioColors.TextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title,
                        style = MovioType.Label,
                        color = MovioColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.episodeLabel != null) {
                            Text(
                                text = state.episodeLabel,
                                style = MovioType.Caption,
                                color = MovioColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        }
                        // Sumber = keterangan senyap di baris yang sama,
                        // bukan pil: tidak ada permukaan kedua yang bisa
                        // menabrak teks episode.
                        Text(
                            text = state.sourceName,
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Transport tengah: hanya tiga tombol. Petunjuk gerakan tidak
            // tinggal di layar — ketuk dua kali membalas dengan umpan
            // balik sesaat di sisinya.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { actions.prevEpisode() }, enabled = hasPrev) {
                    Icon(
                        imageVector = PrevIcon,
                        contentDescription = "Episode sebelumnya",
                        tint = if (hasPrev) MovioColors.TextPrimary else MovioColors.TextDisabled,
                    )
                }
                Spacer(modifier = Modifier.width(MovioSpacing.Xl))
                IconButton(
                    onClick = { actions.togglePlay() },
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(36.dp))
                        .background(MovioColors.Accent),
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) PauseIcon else PlayIcon,
                        contentDescription = if (state.isPlaying) "Jeda" else "Putar",
                        tint = MovioColors.OnAccent,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(modifier = Modifier.width(MovioSpacing.Xl))
                IconButton(onClick = { actions.nextEpisode() }, enabled = hasNext) {
                    Icon(
                        imageVector = NextIcon,
                        contentDescription = "Episode berikutnya",
                        tint = if (hasNext) MovioColors.TextPrimary else MovioColors.TextDisabled,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Zona bawah: pratinjau waktu scrub melayang di atas seek;
            // waktu kini — seek — durasi satu baris; baris kendali di
            // bawahnya. Tinggi zona ini yang dipakai pengangkat subtitle.
            Box(modifier = Modifier.fillMaxWidth()) {
                if (scrubbing != null) {
                    Text(
                        text = formatTime(SeekMath.positionFor(scrubbing!!, state.durationMs)),
                        style = MovioType.Headline,
                        color = MovioColors.TextPrimary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-52).dp)
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = MovioSpacing.Md, vertical = MovioSpacing.Xs),
                    )
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatTime(
                                scrubbing?.let { SeekMath.positionFor(it, state.durationMs) }
                                    ?: state.positionMs,
                            ),
                            style = MovioType.Caption,
                            color = MovioColors.TextPrimary,
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        SeekBar(
                            fraction = scrubbing ?: positionFraction,
                            bufferedFraction = bufferedFraction,
                            scrubbing = scrubbing != null,
                            onScrubChange = { scrubbing = it },
                            onScrubFinished = { value ->
                                actions.seekTo(SeekMath.positionFor(value, state.durationMs))
                                scrubbing = null
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                        Text(
                            text = formatTime(state.durationMs),
                            style = MovioType.Caption,
                            color = MovioColors.TextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlButton(
                            label = if (state.qualityLabel.isNotBlank()) "Kualitas ${state.qualityLabel}" else "Kualitas",
                            icon = QualityIcon,
                            modifier = Modifier.weight(1f),
                        ) { actions.openSheet(PlayerSheet.Quality) }
                        ControlButton(
                            label = "Audio & Subtitle",
                            icon = SubtitleIcon,
                            modifier = Modifier.weight(1f),
                        ) { actions.openSheet(PlayerSheet.AudioSubtitle) }
                        ControlButton(
                            label = "Kecepatan",
                            icon = SpeedIcon,
                            modifier = Modifier.weight(1f),
                        ) { actions.openSheet(PlayerSheet.Speed) }
                        ControlButton(
                            label = "Kunci layar",
                            icon = LockIcon,
                            modifier = Modifier.weight(1f),
                        ) { actions.lock() }
                        ControlButton(
                            label = "PiP",
                            icon = PipIcon,
                            description = "Gambar dalam gambar",
                            modifier = Modifier.weight(1f),
                        ) { actions.pip() }
                    }
                }
            }
        }
    }
}

/**
 * Bilah seek gambar-sendiri: rel 4dp (6dp saat scrub), penanda buffer,
 * rel aktif putih terang DS v1.4, thumb lingkaran yang berpusat tepat di rel. Komponen
 * Slider bawaan Material3 digambar dengan rel aktif tebal bergaya pil
 * yang tidak bisa dikendalikan dari tema — itulah batang raksasa di
 * tangkapan HP riyan 1 Des; menggambar sendiri membuat bentuknya milik
 * kita sepenuhnya. Sentuhan ditelan di sini supaya lapisan gesture di
 * bawahnya tidak ikut menafsirkan ketukan pada bilah.
 */
@Composable
private fun SeekBar(
    fraction: Float,
    bufferedFraction: Float,
    scrubbing: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .height(32.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var current = if (size.width > 0) {
                            (down.position.x / size.width).coerceIn(0f, 1f)
                        } else {
                            fraction
                        }
                        onScrubChange(current)
                        var up = false
                        while (!up) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull()
                            if (change == null) {
                                up = true
                            } else {
                                change.consume()
                                if (size.width > 0) {
                                    current = (change.position.x / size.width).coerceIn(0f, 1f)
                                    onScrubChange(current)
                                }
                                up = event.changes.none { it.pressed }
                            }
                        }
                        onScrubFinished(current)
                    }
                }
            },
    ) {
        val trackHeight = if (scrubbing) 6.dp.toPx() else 4.dp.toPx()
        val trackY = size.height / 2f
        val radius = trackHeight / 2f
        // Rel dasar.
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(0f, trackY - radius),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(radius, radius),
        )
        // Penanda buffer.
        if (bufferedFraction > 0f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.38f),
                topLeft = Offset(0f, trackY - radius),
                size = Size(size.width * bufferedFraction.coerceIn(0f, 1f), trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
        // Rel aktif.
        val activeWidth = size.width * fraction.coerceIn(0f, 1f)
        if (activeWidth > 0f) {
            drawRoundRect(
                color = MovioColors.Accent,
                topLeft = Offset(0f, trackY - radius),
                size = Size(activeWidth, trackHeight),
                cornerRadius = CornerRadius(radius, radius),
            )
        }
        // Thumb berpusat tepat di rel.
        val thumbRadius = if (scrubbing) 9.dp.toPx() else 7.dp.toPx()
        drawCircle(
            color = MovioColors.Accent,
            radius = thumbRadius,
            center = Offset(activeWidth.coerceIn(thumbRadius, size.width - thumbRadius), trackY),
        )
    }
}

/**
 * Kendali senyap baris bawah: ikon + label ringkas tanpa latar pil,
 * lebar dibagi rata supaya tidak berdesakan di bingkai sempit.
 */
@Composable
private fun ControlButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    description: String? = null,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(MovioRadius.Chip))
            .clickable(onClick = onClick)
            .padding(vertical = MovioSpacing.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = description ?: label,
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
        }
        Text(
            text = label,
            style = MovioType.Caption,
            color = MovioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CoachMark(onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            // Semua ketuk ditelan lapisan ini: tanpa penangkap, ketukan di
            // luar tombol tembus ke lapisan gesture pemutar di bawahnya.
            // Tombol "Mengerti" tetap menerima ketuknya — penangan keturunannya
            // berjalan lebih dulu dari penangan leluhur ini.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
            .padding(MovioSpacing.ScreenPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Kenali gerakan pemutar", style = MovioType.Headline, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Md))
        Text(
            text = "Geser sisi kiri untuk kecerahan, sisi kanan untuk volume.\n" +
                "Ketuk dua kali di sisi kiri/kanan untuk mundur/maju 10 detik.\n" +
                "Tombol Kunci layar membekukan semua sentuhan sampai ditekan-tahan.",
            style = MovioType.Body,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(
                containerColor = MovioColors.Accent,
                contentColor = MovioColors.OnAccent,
            ),
        ) {
            Text(text = "Mengerti", style = MovioType.Label)
        }
    }
}

fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
