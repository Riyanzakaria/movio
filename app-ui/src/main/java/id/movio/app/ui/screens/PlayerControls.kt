package id.movio.app.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.LockIcon
import id.movio.app.ui.components.NextIcon
import id.movio.app.ui.components.PauseIcon
import id.movio.app.ui.components.PipIcon
import id.movio.app.ui.components.PlayIcon
import id.movio.app.ui.components.PrevIcon
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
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
    val controlsVisible: Boolean,
    val locked: Boolean,
    val hud: HudInfo?,
    val coachVisible: Boolean,
    val ambient: Color,
    /** Label kualitas kandidat yang sedang diputar, mis. "1080p" — dari data tautan nyata. */
    val qualityLabel: String,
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

/**
 * Permukaan putar: video Media3 + lapisan gesture + kontrol.
 * Zona tegas dok. 26: geser vertikal mulai dari area dalam (bukan 24dp tepi),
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
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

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
            // Di atas titik tengah: titik tengah persis ditempati tombol
            // jeda/putar besar saat kontrol tampil, pil di sana tertutup.
            HudPill(
                info = info,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-112).dp),
            )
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
@Composable
private fun LockedOverlay(onUnlock: () -> Unit) {
    var holding by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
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
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(MovioSpacing.Lg),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = "Layar terkunci — tekan dan tahan gembok untuk membuka",
                style = MovioType.Caption,
                color = MovioColors.TextPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.Scrim)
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
                                val released = withTimeoutOrNull(UNLOCK_HOLD_MS) {
                                    var up = false
                                    while (!up) {
                                        val e = awaitPointerEvent()
                                        up = e.changes.none { it.pressed }
                                    }
                                    true
                                }
                                holding = false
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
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
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.episodeLabel != null) {
                        Text(
                            text = state.episodeLabel,
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(MovioSpacing.Sm))
                    }
                    // Chip sumber menampilkan nama sumber saja, tanpa angka tambahan.
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(MovioRadius.Chip))
                            .background(MovioColors.SurfaceRaised.copy(alpha = 0.85f))
                            .padding(horizontal = MovioSpacing.Sm, vertical = MovioSpacing.Xs),
                    ) {
                        Text(
                            text = state.sourceName,
                            style = MovioType.Caption,
                            color = MovioColors.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Klaster tengah: petunjuk ketuk dua kali mengapit lingkaran koral
        // putar/jeda; episode sebelumnya/berikutnya tombol ikon kecil di luarnya.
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
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Text(
                text = "−10 dtk · ketuk dua kali",
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
            )
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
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
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Text(
                text = "+10 dtk · ketuk dua kali",
                style = MovioType.Caption,
                color = MovioColors.TextSecondary,
            )
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            IconButton(onClick = { actions.nextEpisode() }, enabled = hasNext) {
                Icon(
                    imageVector = NextIcon,
                    contentDescription = "Episode berikutnya",
                    tint = if (hasNext) MovioColors.TextPrimary else MovioColors.TextDisabled,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Bilah bawah: seekbar lebar penuh, waktu di bawah kedua ujungnya,
        // lalu pil aksi di kanan bawah.
        Slider(
            value = scrubbing ?: if (state.durationMs > 0) {
                (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
            } else {
                0f
            },
            onValueChange = { scrubbing = it },
            onValueChangeFinished = {
                scrubbing?.let { actions.seekTo((it * state.durationMs).toLong()) }
                scrubbing = null
            },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = MovioColors.Accent,
                activeTrackColor = MovioColors.Accent,
                inactiveTrackColor = MovioColors.SurfaceRaised,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime((scrubbing?.times(state.durationMs.coerceAtLeast(0)))?.toLong() ?: state.positionMs),
                style = MovioType.Caption,
                color = MovioColors.TextPrimary,
            )
            Text(
                text = formatTime(state.durationMs),
                style = MovioType.Caption,
                color = MovioColors.TextPrimary,
            )
        }
        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(
                label = if (state.qualityLabel.isNotBlank()) "Kualitas ${state.qualityLabel}" else "Kualitas",
            ) { actions.openSheet(PlayerSheet.Quality) }
            PillButton(label = "Audio & Subtitle") { actions.openSheet(PlayerSheet.AudioSubtitle) }
            PillButton(label = "Kecepatan") { actions.openSheet(PlayerSheet.Speed) }
            PillButton(label = "Kunci layar", icon = LockIcon) { actions.lock() }
            IconButton(
                onClick = { actions.pip() },
                modifier = Modifier
                    .padding(start = MovioSpacing.Sm)
                    .clip(RoundedCornerShape(MovioRadius.Chip))
                    .background(MovioColors.SurfaceRaised.copy(alpha = 0.85f)),
            ) {
                Icon(
                    imageVector = PipIcon,
                    contentDescription = "Gambar dalam gambar",
                    tint = MovioColors.TextPrimary,
                )
            }
        }
    }
}

@Composable
private fun PillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MovioColors.SurfaceRaised.copy(alpha = 0.85f),
            contentColor = MovioColors.TextPrimary,
        ),
        shape = RoundedCornerShape(MovioRadius.Chip),
        modifier = Modifier.padding(start = MovioSpacing.Sm),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(MovioSpacing.Xs))
        }
        Text(text = label, style = MovioType.Caption)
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
