package id.movio.app.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.LibraryRepository
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.TmdbRepository
import id.movio.app.data.UserFacingError
import id.movio.app.data.PosterArt
import id.movio.app.player.LinkRacer
import id.movio.app.player.PlayerRequest
import id.movio.app.player.PlayerSession
import id.movio.app.player.StreamHttp
import id.movio.app.ui.components.ChevronLeftIcon
import id.movio.app.ui.components.SmartBackdropImage
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing
import id.movio.app.ui.theme.MovioType
import id.movio.domain.EpisodeMatcher
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.LinkOrdering
import id.movio.domain.PlaybackEligibility
import id.movio.domain.ResolvedStreams
import id.movio.domain.ResolvedTaste
import id.movio.domain.SourceTitle
import id.movio.domain.StreamLink
import id.movio.domain.SubtitleTrack
import id.movio.domain.TasteResolver
import id.movio.domain.TasteValues
import id.movio.domain.TitleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAG_START = "MovioStart"
private const val TAG_PLAYER = "MovioPlayer"

// Batas muat pemutar: pemuatan tidak boleh menggantung tanpa batas.
// Satu kandidat yang tidak menghasilkan frame pertama dalam batas ini
// dianggap gagal dan mesin beralih seperti pada galat putar biasa;
// seluruh rangkaian percobaan satu niat putar juga berbatas total.
private const val STALL_FIRST_FRAME_MS = 30_000L
private const val STALL_TOTAL_LOAD_MS = 120_000L
// Sesudah frame pertama, buffer yang membeku tanpa progres apa pun
// selama batas ini juga dianggap gagal, bukan ditunggu selamanya.
private const val STALL_REBUFFER_MS = 60_000L

private sealed interface PlayPhase {
    data object Resolving : PlayPhase
    data object Playing : PlayPhase
    data class Blocked(val message: String) : PlayPhase
    data class Failed(val reason: String) : PlayPhase
}

/** Bidang non-UI yang dibaca listener pemutar (semua di utas utama). */
private class EngineState {
    var candidates: List<StreamLink> = emptyList()
    var candidateIndex: Int = 0
    var triedSources: MutableSet<String> = mutableSetOf()
    var tapStartedAtMs: Long = 0L
    var candidateStartedAtMs: Long = 0L
    var sequenceStartedAtMs: Long = 0L
    var firstFrameAtMs: Long = 0L
    var rebufferedAfterFirstFrame: Boolean = false
    var stabilityLogged: Boolean = false
    var sourceName: String = ""
    var onFirstFrame: () -> Unit = {}
    var onError: (PlaybackException) -> Unit = {}
    var onStateChanged: (Int) -> Unit = {}
    var onEnded: () -> Unit = {}
}

private data class AudioOption(val label: String, val group: Tracks.Group, val trackIndex: Int)

/**
 * Layar Player: pratinjau potret (sesuai set desain) lalu putar layar penuh
 * landscape. Rantai: Detail -> resolusi loadLinks lewat runtime -> gerbang
 * empat sumbu -> Media3 memutar di dalam aplikasi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val scope = rememberCoroutineScope()
    val fixture = PlayerSession.fixture
    val request = PlayerSession.request

    if (request == null && fixture == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MovioSpacing.ScreenPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "Belum ada yang dipilih untuk diputar", style = MovioType.Headline, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Text(
                text = "Buka sebuah judul dari Beranda atau Cari, lalu ketuk Putar.",
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = MovioColors.Accent, contentColor = MovioColors.OnAccent),
            ) { Text(text = "Kembali", style = MovioType.Label) }
        }
        return
    }

    val title = request?.title ?: fixture!!.title
    var resolvedBackdropUrl by remember(request?.titleKey, request?.backdropUrl) {
        mutableStateOf(
            request?.backdropUrl ?: request?.let { req ->
                TmdbRepository.cachedBackdropFor(context, req.title, req.kind, req.year)
            },
        )
    }
    LaunchedEffect(request?.titleKey, resolvedBackdropUrl) {
        val req = request ?: return@LaunchedEffect
        if (resolvedBackdropUrl.isNullOrBlank() && TmdbRepository.isAvailable()) {
            val enriched = TmdbRepository.enrichDetail(
                context = context,
                title = req.title,
                year = req.year,
                kind = req.kind,
            )
            if (!enriched?.backdropUrl.isNullOrBlank()) {
                resolvedBackdropUrl = enriched.backdropUrl
            }
        }
    }
    var phase by remember { mutableStateOf<PlayPhase>(PlayPhase.Resolving) }
    var providerId by remember { mutableStateOf(request?.providerId ?: "") }
    var providerName by remember { mutableStateOf(request?.providerName ?: "Fixture lokal") }
    var currentData by remember { mutableStateOf(request?.data ?: "") }
    var episodeIndex by remember { mutableIntStateOf(request?.episodeIndex ?: -1) }
    var resolved by remember { mutableStateOf<ResolvedStreams?>(null) }
    var selectedSubtitle by remember { mutableStateOf<SubtitleTrack?>(null) }
    var subtitleTouched by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    var locked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var slowSource by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var ended by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var firstFrameTick by remember { mutableLongStateOf(0L) }
    var audioOptions by remember { mutableStateOf<List<AudioOption>>(emptyList()) }
    var audioOverride by remember { mutableStateOf<AudioOption?>(null) }
    var coachVisible by remember { mutableStateOf(false) }
    var ambient by remember { mutableStateOf(MovioColors.Bg) }
    var note by remember { mutableStateOf<String?>(null) }
    // Perpustakaan lokal: ingatan selera judul ini, posisi persisten
    // episode berjalan, dan nomor episode sumber yang sedang aktif
    // (berubah saat ganti sumber menyesuaikan penomoran sumber tujuan).
    var taste by remember { mutableStateOf<ResolvedTaste?>(null) }
    var qualityTouched by remember { mutableStateOf(false) }
    var saveNoteShown by remember { mutableStateOf(false) }
    var currentNumbers by remember { mutableStateOf(request?.episodeNumbers ?: emptyList()) }

    val engine = remember { EngineState() }
    val player = remember {
        // Ambang mulai rendah supaya frame pertama keluar secepat byte awal
        // mengizinkan; cadangan buffer penuh tetap besar untuk stabilitas.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_000, 2_500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        ExoPlayer.Builder(context).setLoadControl(loadControl).build()
    }

    val episodes = request?.episodes ?: emptyList()
    val hasNext = episodeIndex >= 0 && episodeIndex + 1 < episodes.size
    val hasPrev = episodeIndex > 0
    val positionKey = PlayerSession.positions.key(title, if (episodeIndex >= 0) episodeIndex else null, currentData)

    // Selera teringat episode ini, dibaca ulang tiap pindah episode:
    // keputusan perpustakaan, bukan tebakan UI. Posisi resume TIDAK
    // dibaca di sini — ia dibaca di dalam coroutine tepat sebelum
    // resolusi putar dimulai (lihat beginPlayback), karena bacaan
    // yang tiba sesudah putar terlanjur dimulai tidak pernah
    // diterapkan dan putar selalu mulai dari awal.
    LaunchedEffect(request?.titleKey, episodeIndex) {
        if (fixture != null || request == null) return@LaunchedEffect
        val req = request
        taste = LibraryRuntime.read(context) { it.resolveTaste(req.titleKey, req.seriesKey, req.kind) }
    }

    /**
     * Tulis posisi ke perpustakaan persisten. Kegagalan simpan tidak
     * menghentikan putar; penyimpanan penuh disampaikan sekali per
     * sesi dengan kalimat manusia lewat catatan layar.
     */
    fun persistPosition(forceFinished: Boolean = false) {
        if (fixture != null || request == null) return
        val req = request
        val record = LibraryRepository.PlayRecord(
            titleKey = req.titleKey,
            titleName = req.title,
            kind = req.kind,
            year = req.year,
            posterUrl = req.posterUrl,
            episodeIndex = if (episodeIndex >= 0) episodeIndex else 0,
            episodeNumber = currentNumbers.getOrNull(episodeIndex),
            episodeCount = req.episodes.size.takeIf { it > 0 },
            providerId = providerId,
            providerName = providerName,
            titleUrl = req.detailUrl.ifEmpty { null },
            episodeData = currentData,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.coerceAtLeast(0),
            forceFinished = forceFinished,
        )
        scope.launch(Dispatchers.IO) {
            try {
                LibraryRuntime.repository(context).recordPosition(record)
            } catch (e: android.database.sqlite.SQLiteFullException) {
                if (!saveNoteShown) {
                    saveNoteShown = true
                    note = "Posisi tontonan tidak tersimpan karena penyimpanan penuh."
                }
            } catch (e: Exception) {
                Log.w(TAG_PLAYER, "simpan posisi persisten gagal: ${e.message}")
            }
        }
    }

    /** Catat pilihan eksplisit pengguna ke ingatan selera (judul + serial bila serial). */
    fun recordTaste(subtitleLang: String? = null, quality: Int? = null, providerId: String? = null) {
        if (fixture != null || request == null) return
        val req = request
        val isSeries = req.kind == TitleKind.SERIES || req.kind == TitleKind.ANIME ||
            req.kind == TitleKind.ASIAN_DRAMA || req.kind == TitleKind.CARTOON
        scope.launch(Dispatchers.IO) {
            runCatching {
                LibraryRuntime.repository(context).recordTasteChoice(
                    titleKey = req.titleKey,
                    seriesKey = req.seriesKey,
                    isSeries = isSeries,
                    subtitleLang = subtitleLang,
                    quality = quality,
                    providerId = providerId,
                )
            }
        }
    }

    fun savePosition() {
        if (fixture == null && phase == PlayPhase.Playing) {
            PlayerSession.positions.save(positionKey, player.currentPosition)
            persistPosition()
        }
    }

    fun mediaItemFor(link: StreamLink, subtitle: SubtitleTrack?): MediaItem {
        val builder = MediaItem.Builder().setUri(link.url)
        when (link.type) {
            StreamLink.TYPE_M3U8 -> builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            StreamLink.TYPE_DASH -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        if (subtitle != null) {
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                        .setMimeType(subtitleMimeOf(subtitle.url))
                        .setLanguage(subtitleLangCode(subtitle.lang))
                        .setLabel(subtitle.lang)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    fun dataSourceFactoryFor(link: StreamLink): DataSource.Factory {
        val headers = mutableMapOf<String, String>()
        headers.putAll(link.headers)
        if (link.referer.isNotEmpty() && headers.keys.none { it.equals("Referer", ignoreCase = true) }) {
            headers["Referer"] = link.referer
        }
        val ua = headers.remove("User-Agent") ?: StreamHttp.DEFAULT_UA
        // Klien yang sama dengan pemanasan & balapan: koneksi yang sudah
        // terbuka ke host berkas dipakai ulang, bukan dibuka dari nol.
        return OkHttpDataSource.Factory(StreamHttp.client)
            .setUserAgent(ua)
            .setDefaultRequestProperties(headers)
    }

    fun playCandidate(index: Int, resume: Long) {
        val link = engine.candidates.getOrNull(index) ?: return
        engine.candidateIndex = index
        engine.candidateStartedAtMs = SystemClock.elapsedRealtime()
        engine.firstFrameAtMs = 0L
        engine.rebufferedAfterFirstFrame = false
        engine.stabilityLogged = false
        val subPrefs = AppSettings.subtitlePreferences(context)
        val subtitle = if (subtitleTouched) selectedSubtitle else defaultSubtitle(resolved, taste, subPrefs)
        if (!subtitleTouched) selectedSubtitle = subtitle
        val factory = DefaultMediaSourceFactory(context).setDataSourceFactory(dataSourceFactoryFor(link))
        player.setMediaSource(factory.createMediaSource(mediaItemFor(link, subtitle)))
        player.setPlaybackSpeed(speed)
        if (resume > 0) player.seekTo(resume)
        player.prepare()
        player.playWhenReady = true
        phase = PlayPhase.Playing
        Log.i(TAG_PLAYER, "putar kandidat $index/${engine.candidates.size} sumber=$providerName kualitas=${link.qualityLabel} tipe=${link.type}")
    }

    suspend fun startResolved(res: ResolvedStreams, resume: Long) {
        resolved = res
        engine.candidates = LinkOrdering.playableInOrder(res.links)
        if (engine.candidates.isEmpty()) {
            phase = PlayPhase.Failed("Sumber ini tidak mengembalikan tautan yang bisa diputar.")
            return
        }
        // Kandidat teratas dibalap byte-pertamanya: server yang menjawab
        // paling cepat yang diputar, bukan sekadar urutan daftar.
        if (engine.candidates.size > 1) {
            engine.candidates = LinkRacer.race(engine.candidates)
        }
        // Kualitas teringat menang atas urutan balapan — balapan tetap
        // memilih server di dalam kualitas itu, karena kandidat yang
        // dipindah ke depan adalah yang tercepat di kualitasnya.
        // Pilihan eksplisit sesi ini tidak ditimpa ingatan.
        val rememberedQuality = taste?.quality
        if (!qualityTouched && rememberedQuality != null) {
            val idx = engine.candidates.indexOfFirst { it.quality == rememberedQuality }
            if (idx > 0) {
                val reordered = engine.candidates.toMutableList()
                reordered.add(0, reordered.removeAt(idx))
                engine.candidates = reordered
            }
        }
        playCandidate(0, resume)
    }

    fun resolveAndPlay(pid: String, data: String, resume: Long) {
        phase = PlayPhase.Resolving
        scope.launch {
            try {
                val repo = CatalogRuntime.repository(context)
                val info = repo.providersInfo().firstOrNull { it.id == pid }
                val gate = PlaybackEligibility.evaluate(info?.license)
                if (!gate.playbackEligible) {
                    phase = PlayPhase.Blocked(PlaybackEligibility.blockedMessage(gate))
                    return@launch
                }
                val res = repo.resolvePlayback(pid, data)
                startResolved(res, resume)
            } catch (e: Exception) {
                phase = PlayPhase.Failed(UserFacingError.message(e, "Resolusi tautan gagal."))
            }
        }
    }

    /**
     * Ganti sumber dengan pencocokan nomor episode: episode yang sama
     * dicari di sumber tujuan lewat nomor hasil normalisasi, lalu
     * indeks, dan TIDAK PERNAH ditebak. Padanan tidak ada = untuk
     * pilihan eksplisit, putar lama dibiarkan berjalan dan pengguna
     * diberi tahu; untuk fallback otomatis (putar lama sudah gagal),
     * keadaannya gagal seperti sebelumnya. Pergantian keadaan hanya
     * dikomit sesudah padanan terbukti ada. Hanya pilihan eksplisit
     * yang dicatat ke ingatan selera.
     */
    fun switchToSibling(sibling: SourceTitle, resume: Long, explicit: Boolean) {
        // Pilihan eksplisit pengguna = niat putar baru: jam rangkaian
        // muat dimulai lagi. Peralihan otomatis dari jalur gagal tidak
        // menggeser batas total.
        if (explicit) engine.sequenceStartedAtMs = SystemClock.elapsedRealtime()
        scope.launch {
            try {
                val repo = CatalogRuntime.repository(context)
                val detail = repo.loadDetail(sibling.providerId, sibling.url)
                val targetNumbers = detail.episodes.mapIndexed { index, ep ->
                    EpisodeNormalizer.display(detail.name, ep, index + 1).number
                }
                val savedNumber = currentNumbers.getOrNull(episodeIndex)
                val matched = EpisodeMatcher.matchIndex(savedNumber, episodeIndex, targetNumbers)
                val data = when {
                    matched >= 0 -> detail.episodes[matched].data
                    detail.episodes.isEmpty() -> detail.dataUrl
                    else -> null
                }
                if (data == null) {
                    if (explicit) {
                        note = "Episode yang terakhir kamu tonton tidak ditemukan di sumber ini."
                    } else {
                        phase = PlayPhase.Failed("Sumber ${sibling.providerName} tidak punya episode yang sepadan.")
                    }
                    return@launch
                }
                engine.triedSources += sibling.providerId
                providerId = sibling.providerId
                providerName = sibling.providerName
                engine.sourceName = sibling.providerName
                if (matched >= 0) {
                    episodeIndex = matched
                    currentNumbers = targetNumbers
                }
                currentData = data
                if (explicit) recordTaste(providerId = sibling.providerId)
                phase = PlayPhase.Resolving
                val info = repo.providersInfo().firstOrNull { it.id == sibling.providerId }
                val gate = PlaybackEligibility.evaluate(info?.license)
                if (!gate.playbackEligible) {
                    phase = PlayPhase.Blocked(PlaybackEligibility.blockedMessage(gate))
                    return@launch
                }
                startResolved(repo.resolvePlayback(sibling.providerId, data), resume)
            } catch (e: Exception) {
                if (explicit) {
                    note = "Sumber ini belum bisa dibuka. Coba lagi sebentar lagi."
                } else {
                    phase = PlayPhase.Failed(UserFacingError.message(e, "Ganti sumber gagal."))
                }
            }
        }
    }

    fun advanceAfterFailure(slow: Boolean) {
        savePosition()
        val nextIndex = engine.candidateIndex + 1
        if (nextIndex < engine.candidates.size) {
            note = if (slow) {
                "Tautan terlalu lambat — mencoba tautan lain dari sumber yang sama."
            } else {
                "Tautan bermasalah — mencoba tautan lain dari sumber yang sama."
            }
            playCandidate(nextIndex, positionMs)
            return
        }
        val siblings = request?.siblings ?: emptyList()
        val nextSibling = siblings.firstOrNull {
            it.providerId != providerId && it.providerId !in engine.triedSources
        }
        if (nextSibling != null) {
            note = "Sumber ini gagal — beralih ke ${nextSibling.providerName}."
            switchToSibling(nextSibling, positionMs, explicit = false)
        } else if (slow) {
            phase = PlayPhase.Failed(
                "Sumber ini terlalu lambat untuk diputar. Coba lagi sebentar lagi, atau pilih sumber lain dari halaman detail.",
            )
        } else {
            phase = PlayPhase.Failed("Semua tautan dari sumber yang tersedia gagal diputar.")
        }
    }

    fun fallback(error: PlaybackException) {
        Log.w(TAG_PLAYER, "galat putar: ${error.errorCodeName} kandidat=${engine.candidateIndex}")
        advanceAfterFailure(slow = false)
    }

    /**
     * Batas waktu muat tercapai: kandidat ini tidak menghasilkan frame
     * atau progres apa pun dalam batasnya. Perlakuannya sama persis
     * dengan galat putar — beralih kandidat, lalu sumber, lalu gagal
     * terminal — supaya keadaan "memuat" selalu punya ujung.
     */
    fun stallTimeout() {
        Log.w(TAG_PLAYER, "batas waktu muat tercapai kandidat=${engine.candidateIndex}")
        advanceAfterFailure(slow = true)
    }


    fun playEpisodeAt(index: Int) {
        val ep = episodes.getOrNull(index) ?: return
        savePosition()
        episodeIndex = index
        currentData = ep.data
        ended = false
        countdown = null
        engine.tapStartedAtMs = SystemClock.elapsedRealtime()
        engine.sequenceStartedAtMs = engine.tapStartedAtMs
        // Episode tujuan bisa punya posisi persistennya sendiri (pernah
        // ditonton sebagian sebelumnya): mulai dari sana, bukan dari 0.
        scope.launch {
            val resume = if (fixture == null && request != null) {
                LibraryRuntime.read(context) {
                    it.resumePositionMs(request.titleKey, currentNumbers.getOrNull(index), index)
                }
            } else {
                0L
            }
            resolveAndPlay(providerId, ep.data, resume)
        }
    }

    fun beginPlayback() {
        engine.tapStartedAtMs = SystemClock.elapsedRealtime()
        engine.sequenceStartedAtMs = engine.tapStartedAtMs
        engine.triedSources = mutableSetOf(providerId)
        ended = false
        countdown = null
        if (!AppSettings.playerCoachSeen(context)) coachVisible = true
        if (fixture != null) {
            val link = StreamLink(name = "Fixture", source = "Fixture lokal", url = fixture.url)
            val link2 = fixture.url2?.let {
                StreamLink(name = "Fixture 2", source = "Fixture lokal", url = it)
            }
            engine.candidates = listOfNotNull(link, link2)
            engine.sourceName = "Fixture lokal"
            val fixtureSubs = fixture.subtitleUrl
                ?.let { listOf(SubtitleTrack(lang = fixture.subtitleLang, url = it)) }
                ?: emptyList()
            resolved = ResolvedStreams(listOf(link), fixtureSubs, providerOk = true)
            playCandidate(0, 0L)
            return
        }
        engine.sourceName = providerName
        // Posisi resume dibaca TEPAT SEBELUM resolusi, di dalam
        // coroutine: ingatan sesi berjalan lebih dulu (paling segar),
        // lalu posisi persisten perpustakaan yang selamat dari proses
        // mati. Membacanya sebagai nilai komposisi terbukti selalu
        // kalah balapan — putar dimulai sebelum bacaan basis data
        // tiba, dan posisi tersimpan tidak pernah diterapkan.
        val req = request ?: return
        scope.launch {
            val sessionMs = PlayerSession.positions.get(positionKey)
            val resume = if (sessionMs > 0L) {
                sessionMs
            } else {
                LibraryRuntime.read(context) {
                    it.resumePositionMs(req.titleKey, currentNumbers.getOrNull(episodeIndex), episodeIndex)
                }
            }
            resolveAndPlay(providerId, currentData, resume)
        }
    }

    // Masuk pemutar = langsung memutar: resolusi berjalan di dalam
    // pemutar, bukan di layar pemberhentian terpisah. Penjaga satu kali
    // supaya komposisi ulang tidak memicu resolusi kedua.
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            beginPlayback()
        }
    }

    engine.onFirstFrame = {
        engine.firstFrameAtMs = SystemClock.elapsedRealtime()
        firstFrameTick = engine.firstFrameAtMs
        val delta = engine.firstFrameAtMs - engine.tapStartedAtMs
        Log.i(TAG_START, "frame-pertama sumber=${engine.sourceName} ketukKeFrameMs=$delta")
    }
    engine.onError = { fallback(it) }
    engine.onStateChanged = { state ->
        isBuffering = state == Player.STATE_BUFFERING
        if (state == Player.STATE_BUFFERING && engine.firstFrameAtMs > 0 && !engine.stabilityLogged) {
            engine.rebufferedAfterFirstFrame = true
        }
        if (state == Player.STATE_ENDED) engine.onEnded()
    }
    engine.onEnded = {
        // Episode ini selesai, apa pun hitungan ambangnya: catat
        // selesai secara persisten sebelum hitung mundur/overlay.
        persistPosition(forceFinished = true)
        if (hasNext) {
            countdown = 10
        } else {
            ended = true
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = engine.onFirstFrame()
            override fun onPlayerError(error: PlaybackException) = engine.onError(error)
            override fun onPlaybackStateChanged(playbackState: Int) = engine.onStateChanged(playbackState)
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                PlayerSession.playbackActive = playing || phase == PlayPhase.Playing
            }
            override fun onTracksChanged(tracks: Tracks) {
                audioOptions = extractAudioOptions(tracks)
                // Catat trek audio yang BENAR-BENAR terpilih sesudah setiap
                // perubahan (termasuk sesudah pengguna mengganti trek) —
                // bukti efektif dari mesin pemutar, bukan dari sorotan UI.
                val aktif = audioOptions.firstOrNull { it.group.isTrackSelected(it.trackIndex) }
                Log.i(
                    TAG_PLAYER,
                    "trek-audio pilihan=${audioOptions.size} aktif=${aktif?.label ?: "bawaan"}",
                )
                var teksJumlah = 0
                var teksAktif: String? = null
                for (group in tracks.groups) {
                    if (group.type != C.TRACK_TYPE_TEXT) continue
                    for (i in 0 until group.length) {
                        teksJumlah++
                        if (group.isTrackSelected(i)) {
                            teksAktif = group.getTrackFormat(i).label ?: group.getTrackFormat(i).language ?: "tanpa label"
                        }
                    }
                }
                Log.i(TAG_PLAYER, "trek-teks jumlah=$teksJumlah aktif=${teksAktif ?: "tidak ada"}")
            }
        }
        player.addListener(listener)
        onDispose {
            savePosition()
            player.removeListener(listener)
            player.release()
            PlayerSession.playbackActive = false
        }
    }

    // Stabilitas awal: 3 detik sesudah frame pertama tanpa buffering ulang.
    LaunchedEffect(firstFrameTick, phase) {
        if (phase == PlayPhase.Playing && engine.firstFrameAtMs > 0 && !engine.stabilityLogged) {
            delay(3_000)
            if (!engine.stabilityLogged) {
                engine.stabilityLogged = true
                val delta = engine.firstFrameAtMs - engine.tapStartedAtMs
                val stable = !engine.rebufferedAfterFirstFrame
                val lulus = delta <= 3_000 && stable
                Log.i(
                    TAG_START,
                    "hasil sumber=${engine.sourceName} ketukKeFrameMs=$delta stabil3s=$stable definisiLulus=$lulus",
                )
            }
        }
    }

    // Pra-ambil episode berikutnya supaya perpindahan episode tidak menunggu resolusi.
    LaunchedEffect(phase, episodeIndex) {
        if (phase == PlayPhase.Playing && hasNext && fixture == null) {
            val next = episodes[episodeIndex + 1]
            try {
                CatalogRuntime.repository(context).resolvePlayback(providerId, next.data)
            } catch (e: Exception) {
                Log.i(TAG_PLAYER, "pra-ambil episode berikutnya gagal: ${e.message}")
            }
        }
    }

    // Penjaga buffer: >10 detik tanpa progres -> tawarkan ganti kualitas/sumber.
    LaunchedEffect(isBuffering, phase) {
        if (isBuffering && phase == PlayPhase.Playing) {
            delay(10_000)
            if (isBuffering) slowSource = true
        } else {
            slowSource = false
        }
    }

    // Penjaga batas muat: keadaan memuat tidak boleh menggantung tanpa
    // ujung. Sebelum frame pertama, kandidat yang melewati batasnya
    // diperlakukan sebagai gagal (beralih/gagal terminal lewat jalur
    // yang sama dengan galat putar), dan seluruh rangkaian satu niat
    // putar berbatas total. Sesudah frame pertama, buffer yang membeku
    // tanpa progres posisi/buffer apa pun melewati batasnya juga
    // diperlakukan sebagai gagal. Banner "Sumber lambat" tetap keadaan
    // antara yang muncul jauh sebelum batas-batas ini tercapai.
    LaunchedEffect(phase) {
        if (phase != PlayPhase.Playing) return@LaunchedEffect
        var lastPos = -1L
        var lastBuf = -1L
        var lastProgressAt = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000)
            if (phase != PlayPhase.Playing) break
            val now = SystemClock.elapsedRealtime()
            if (engine.firstFrameAtMs == 0L) {
                if (engine.sequenceStartedAtMs > 0 && now - engine.sequenceStartedAtMs > STALL_TOTAL_LOAD_MS) {
                    Log.w(TAG_PLAYER, "batas total muat tercapai")
                    phase = PlayPhase.Failed(
                        "Sumber ini terlalu lambat untuk diputar. Coba lagi sebentar lagi, atau pilih sumber lain dari halaman detail.",
                    )
                    break
                }
                if (engine.candidateStartedAtMs > 0 && now - engine.candidateStartedAtMs > STALL_FIRST_FRAME_MS) {
                    stallTimeout()
                }
            } else {
                val pos = player.currentPosition
                val buf = player.bufferedPosition
                if (pos != lastPos || buf != lastBuf) {
                    lastPos = pos
                    lastBuf = buf
                    lastProgressAt = now
                }
                if (isBuffering && now - lastProgressAt > STALL_REBUFFER_MS) {
                    stallTimeout()
                    lastProgressAt = now
                }
            }
        }
    }

    // Jajak posisi + simpan posisi sesi berkala.
    LaunchedEffect(phase) {
        if (phase == PlayPhase.Playing) {
            var ticks = 0
            while (true) {
                positionMs = player.currentPosition.coerceAtLeast(0)
                durationMs = player.duration.coerceAtLeast(0)
                bufferedMs = player.bufferedPosition.coerceAtLeast(0)
                if (ticks % 10 == 0) savePosition()
                ticks++
                delay(500)
            }
        }
    }

    // Sesi untuk mini-player: lahir saat putar benar-benar berjalan
    // (frame pertama sudah tampil), berakhir saat putar selesai total.
    // Percobaan putar yang gagal sebelum frame pertama tidak
    // meninggalkan sesi: belum ada tontonan apa pun untuk dilanjutkan,
    // jadi bar mini-player tidak boleh menawarkannya.
    LaunchedEffect(phase, firstFrameTick) {
        if (phase == PlayPhase.Playing && engine.firstFrameAtMs > 0) {
            PlayerSession.beginSession(title)
        }
    }
    LaunchedEffect(ended) {
        if (ended) PlayerSession.endSession()
    }

    // Kontrol sembunyi sendiri saat putar berjalan tenang.
    LaunchedEffect(controlsVisible, isPlaying, sheet, locked) {
        if (controlsVisible && isPlaying && sheet == null && !locked) {
            delay(4_000)
            controlsVisible = false
        }
    }

    // Hitung mundur episode berikutnya.
    LaunchedEffect(countdown) {
        var left = countdown ?: return@LaunchedEffect
        while (left > 0) {
            delay(1_000)
            left--
            countdown = left
            if (countdown == null) return@LaunchedEffect
        }
        if (countdown == 0) {
            countdown = null
            playEpisodeAt(episodeIndex + 1)
        }
    }

    // Ambient letterbox dari poster: rona ambient 8% di ruang letterbox.
    LaunchedEffect(request?.posterUrl) {
        val url = request?.posterUrl ?: return@LaunchedEffect
        val bmp: Bitmap? = PosterArt.loadBitmap(context, url)
        if (bmp != null) ambient = ambientFromBitmap(bmp)
    }

    // Seluruh keberadaan layar ini adalah "di dalam pemutar": menyiapkan,
    // memutar, terhalang, dan gagal semuanya mendatar layar penuh.
    val fullscreen = true
    DisposableEffect(fullscreen) {
        val window = activity?.window
        val originalOrientation = activity?.requestedOrientation
        val originalBrightness = window?.attributes?.screenBrightness ?: -1f
        if (fullscreen && activity != null && window != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (fullscreen && activity != null && window != null) {
                activity.requestedOrientation = originalOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                window.attributes = window.attributes.apply { screenBrightness = originalBrightness }
            }
        }
    }

    val actions = remember {
        object : PlayerActions {
            override fun back() = onBack()
            override fun togglePlay() {
                if (player.isPlaying) player.pause() else player.play()
            }
            override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
            override fun seekBy(deltaMs: Long) {
                player.seekTo((player.currentPosition + deltaMs).coerceAtLeast(0))
            }
            override fun prevEpisode() {
                if (episodeIndex > 0) {
                    savePosition()
                    playEpisodeAt(episodeIndex - 1)
                }
            }
            override fun nextEpisode() {
                if (hasNext) {
                    savePosition()
                    playEpisodeAt(episodeIndex + 1)
                }
            }
            override fun openSheet(s: PlayerSheet) {
                sheet = s
            }
            override fun pip() {
                val act = activity ?: return
                try {
                    act.enterPictureInPictureMode(
                        android.app.PictureInPictureParams.Builder()
                            .setAspectRatio(android.util.Rational(16, 9))
                            .build(),
                    )
                } catch (e: Exception) {
                    Log.i(TAG_PLAYER, "gambar-dalam-gambar tidak tersedia di perangkat ini: ${e.message}")
                }
            }
            override fun lock() {
                locked = true
                controlsVisible = false
            }
            override fun unlock() {
                locked = false
                controlsVisible = true
            }
            override fun dismissCoach() {
                coachVisible = false
                AppSettings.setPlayerCoachSeen(context)
            }
            override fun toggleControls() {
                controlsVisible = !controlsVisible
            }
            override fun slowSourceQuality() {
                slowSource = false
                sheet = PlayerSheet.Quality
            }
            override fun slowSourceSource() {
                slowSource = false
                sheet = PlayerSheet.Source
            }
        }
    }

    when (phase) {
        PlayPhase.Resolving -> {
            PreparingSurface(
                title = title,
                episodeLabel = request?.episodeLabel ?: episodeIndex.takeIf { it >= 0 }?.let { "Episode ${it + 1}" },
                backdropUrl = resolvedBackdropUrl,
                posterUrl = request?.posterUrl,
                year = request?.year,
                onBack = onBack,
            )
        }
        is PlayPhase.Blocked -> {
            PlayerMessageSurface(
                title = title,
                episodeLabel = request?.episodeLabel,
                backdropUrl = resolvedBackdropUrl,
                posterUrl = request?.posterUrl,
                year = request?.year,
                headline = "Belum bisa diputar",
                body = (phase as PlayPhase.Blocked).message,
                onBack = onBack,
            )
        }
        is PlayPhase.Failed -> {
            PlayerMessageSurface(
                title = title,
                episodeLabel = request?.episodeLabel ?: episodeIndex.takeIf { it >= 0 }?.let { "Episode ${it + 1}" },
                backdropUrl = resolvedBackdropUrl,
                posterUrl = request?.posterUrl,
                year = request?.year,
                headline = "Putar gagal",
                body = (phase as PlayPhase.Failed).reason,
                onBack = onBack,
                backLabel = "Kembali ke Detail",
                onRetry = { beginPlayback() },
                onSwitchSource = if ((request?.siblings?.size ?: 0) > 1) {
                    { sheet = PlayerSheet.Source }
                } else {
                    null
                },
            )
        }
        PlayPhase.Playing -> {
            Box(modifier = Modifier.fillMaxSize()) {
                PlayerSurface(
                    player = player,
                    state = PlayerUiState(
                        title = title,
                        episodeLabel = request?.episodeLabel ?: episodeIndex.takeIf { it >= 0 }?.let { "Episode ${it + 1}" },
                        sourceName = providerName,
                        isPlaying = isPlaying,
                        isBuffering = isBuffering,
                        slowSource = slowSource,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        bufferedMs = bufferedMs,
                        controlsVisible = controlsVisible,
                        locked = locked,
                        hud = null,
                        coachVisible = coachVisible,
                        ambient = ambient,
                        qualityLabel = engine.candidates.getOrNull(engine.candidateIndex)?.qualityLabel ?: "",
                        frameTitleKey = request?.titleKey?.ifEmpty { title } ?: title,
                        frameEpisodeNumber = request?.episodeNumberAt(episodeIndex),
                        frameEpisodeIndex = episodeIndex.coerceAtLeast(0),
                    ),
                    actions = actions,
                    hasPrev = hasPrev,
                    hasNext = hasNext,
                    gesturesEnabled = sheet == null,
                )
                note?.let { text ->
                    LaunchedEffect(text) {
                        delay(3_500)
                        note = null
                    }
                    Text(
                        text = text,
                        style = MovioType.Caption,
                        color = MovioColors.TextPrimary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = MovioSpacing.Lg)
                            .clip(RoundedCornerShape(MovioRadius.Button))
                            .background(MovioColors.SurfaceRaised.copy(alpha = 0.92f))
                            .padding(horizontal = MovioSpacing.Md, vertical = MovioSpacing.Sm),
                    )
                }
                countdown?.let { left ->
                    CountdownOverlay(
                        secondsLeft = left,
                        onPlayNow = {
                            countdown = null
                            playEpisodeAt(episodeIndex + 1)
                        },
                        onCancel = { countdown = null },
                    )
                }
                if (ended) {
                    EndedOverlay(onBack = onBack)
                }
            }
        }
    }

    if (sheet != null) {
        PlayerSheets(
            sheet = sheet!!,
            candidates = engine.candidates,
            candidateIndex = engine.candidateIndex,
            subtitles = resolved?.subtitles ?: emptyList(),
            selectedSubtitle = selectedSubtitle,
            audioOptions = audioOptions,
            audioOverride = audioOverride,
            speed = speed,
            siblings = request?.siblings ?: emptyList(),
            currentProviderId = providerId,
            rememberedProviderId = taste?.providerId,
            onDismiss = { sheet = null },
            onPickQuality = { index ->
                sheet = null
                qualityTouched = true
                engine.candidates.getOrNull(index)?.quality?.takeIf { it > 0 }?.let {
                    recordTaste(quality = it)
                }
                playCandidate(index, player.currentPosition)
            },
            onPickSubtitle = { track ->
                subtitleTouched = true
                selectedSubtitle = track
                recordTaste(subtitleLang = track?.lang ?: TasteValues.SUBTITLE_OFF)
                sheet = null
                playCandidate(engine.candidateIndex, player.currentPosition)
            },
            onPickAudio = { option ->
                audioOverride = option
                val params = player.trackSelectionParameters.buildUpon()
                if (option == null) {
                    params.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                } else {
                    params.setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, listOf(option.trackIndex)))
                }
                player.trackSelectionParameters = params.build()
                sheet = null
            },
            onPickSpeed = { value ->
                speed = value
                player.setPlaybackSpeed(value)
                sheet = null
            },
            onPickSource = { sibling ->
                sheet = null
                savePosition()
                switchToSibling(sibling, player.currentPosition, explicit = true)
            },
        )
    }
}

/**
 * Latar bersama keadaan-keadaan pemutar sebelum/sesudah putar: sampul
 * judul memenuhi bingkai di belakang scrim gradien, tombol kembali di
 * kiri atas selalu aktif. Memakai pola latar yang sama dengan hero
 * Beranda dan backdrop Detail (PosterImage + gradasi ke warna latar).
 */
@Composable
private fun PlayerBackdrop(
    title: String,
    backdropUrl: String?,
    posterUrl: String?,
    year: Int?,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg),
    ) {
        SmartBackdropImage(
            title = title,
            backdropUrl = backdropUrl,
            fallbackPosterUrl = posterUrl,
            year = year,
            isKnownLandscape = !backdropUrl.isNullOrBlank() && backdropUrl != posterUrl,
            blurRadius = 28.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MovioColors.Bg.copy(alpha = 0.45f),
                            MovioColors.Bg.copy(alpha = 0.78f),
                            MovioColors.Bg.copy(alpha = 0.94f),
                        ),
                    ),
                ),
        )
        content()
        TextButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(MovioSpacing.Sm),
        ) {
            Icon(
                imageVector = ChevronLeftIcon,
                contentDescription = null,
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(MovioSpacing.Xs))
            Text(text = "Kembali", style = MovioType.Label, color = MovioColors.TextPrimary)
        }
    }
}

/**
 * Keadaan menyiapkan di dalam pemutar: resolusi tautan sedang berjalan.
 * Yang ditampilkan adalah judul yang akan diputar — bukan layar tunggu
 * kosong — dengan penanda menyiapkan yang wajar.
 */
@Composable
private fun PreparingSurface(
    title: String,
    episodeLabel: String?,
    backdropUrl: String?,
    posterUrl: String?,
    year: Int?,
    onBack: () -> Unit,
) {
    PlayerBackdrop(
        title = title,
        backdropUrl = backdropUrl,
        posterUrl = posterUrl,
        year = year,
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MovioSpacing.ScreenPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MovioType.Title,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (episodeLabel != null) {
                Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                Text(
                    text = episodeLabel,
                    style = MovioType.Body,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            CircularProgressIndicator(color = MovioColors.Accent)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(text = "Menyiapkan…", style = MovioType.Label, color = MovioColors.TextPrimary)
        }
    }
}

/**
 * Keadaan pesan di dalam pemutar (terhalang / gagal): kalimat manusia,
 * jalan keluar yang benar-benar ada. Coba lagi menjalankan resolusi
 * ulang penuh dari awal, bukan memutar ulang tautan yang sudah mati.
 */
@Composable
private fun PlayerMessageSurface(
    title: String,
    episodeLabel: String?,
    backdropUrl: String?,
    posterUrl: String?,
    year: Int?,
    headline: String,
    body: String,
    onBack: () -> Unit,
    backLabel: String = "Kembali",
    onRetry: (() -> Unit)? = null,
    onSwitchSource: (() -> Unit)? = null,
) {
    PlayerBackdrop(
        title = title,
        backdropUrl = backdropUrl,
        posterUrl = posterUrl,
        year = year,
        onBack = onBack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(MovioSpacing.ScreenPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = headline, style = MovioType.Headline, color = MovioColors.TextPrimary)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            Text(
                text = title,
                style = MovioType.Label,
                color = MovioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (episodeLabel != null) {
                Text(
                    text = episodeLabel,
                    style = MovioType.Caption,
                    color = MovioColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Text(
                text = body,
                style = MovioType.Body,
                color = MovioColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = MovioColors.Accent, contentColor = MovioColors.OnAccent),
                ) { Text(text = "Coba lagi", style = MovioType.Label) }
            }
            if (onSwitchSource != null) {
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
                Button(
                    onClick = onSwitchSource,
                    colors = ButtonDefaults.buttonColors(containerColor = MovioColors.SurfaceRaised, contentColor = MovioColors.TextPrimary),
                ) { Text(text = "Ganti sumber", style = MovioType.Label) }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            TextButton(onClick = onBack) {
                Text(text = backLabel, style = MovioType.Label, color = MovioColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun CountdownOverlay(secondsLeft: Int, onPlayNow: () -> Unit, onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(MovioSpacing.ScreenPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Episode berikutnya dalam $secondsLeft detik",
            style = MovioType.Headline,
            color = MovioColors.TextPrimary,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        Row {
            Button(
                onClick = onPlayNow,
                colors = ButtonDefaults.buttonColors(containerColor = MovioColors.Accent, contentColor = MovioColors.OnAccent),
            ) { Text(text = "Putar sekarang", style = MovioType.Label) }
            Spacer(modifier = Modifier.width(MovioSpacing.Md))
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(containerColor = MovioColors.SurfaceRaised, contentColor = MovioColors.TextPrimary),
            ) { Text(text = "Batal", style = MovioType.Label) }
        }
    }
}

@Composable
private fun EndedOverlay(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(MovioSpacing.ScreenPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Selesai", style = MovioType.Headline, color = MovioColors.TextPrimary)
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = MovioColors.Accent, contentColor = MovioColors.OnAccent),
        ) { Text(text = "Kembali ke Detail", style = MovioType.Label) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSheets(
    sheet: PlayerSheet,
    candidates: List<StreamLink>,
    candidateIndex: Int,
    subtitles: List<SubtitleTrack>,
    selectedSubtitle: SubtitleTrack?,
    audioOptions: List<AudioOption>,
    audioOverride: AudioOption?,
    speed: Float,
    siblings: List<SourceTitle>,
    currentProviderId: String,
    rememberedProviderId: String?,
    onDismiss: () -> Unit,
    onPickQuality: (Int) -> Unit,
    onPickSubtitle: (SubtitleTrack?) -> Unit,
    onPickAudio: (AudioOption?) -> Unit,
    onPickSpeed: (Float) -> Unit,
    onPickSource: (SourceTitle) -> Unit,
) {
    val sheetTitle = when (sheet) {
        PlayerSheet.Quality -> "Pilih Kualitas"
        PlayerSheet.AudioSubtitle -> "Audio & Subtitle"
        PlayerSheet.Speed -> "Kecepatan Putar"
        PlayerSheet.Source -> "Pilih Sumber"
    }
    id.movio.app.ui.components.SapuanSheet(onDismissRequest = onDismiss, title = sheetTitle) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp),
        ) {
            when (sheet) {
                PlayerSheet.Quality -> {
                    candidates.forEachIndexed { index, link ->
                        SheetRow(
                            label = "${link.qualityLabel} · ${link.name}",
                            active = index == candidateIndex,
                            onClick = { onPickQuality(index) },
                        )
                    }
                }
                PlayerSheet.AudioSubtitle -> {
                    Text(text = "Audio", style = MovioType.Label, color = MovioColors.TextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    SheetRow(label = "Otomatis", active = audioOverride == null, onClick = { onPickAudio(null) })
                    for (option in audioOptions) {
                        SheetRow(
                            label = option.label,
                            active = audioOverride == option,
                            onClick = { onPickAudio(option) },
                        )
                    }
                    Spacer(modifier = Modifier.height(MovioSpacing.Lg))
                    Text(text = "Subtitle", style = MovioType.Label, color = MovioColors.TextSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    SheetRow(label = "Mati", active = selectedSubtitle == null, onClick = { onPickSubtitle(null) })
                    for (track in subtitles) {
                        SheetRow(
                            label = id.movio.domain.LanguageNames.displayName(track.lang),
                            active = selectedSubtitle?.url == track.url,
                            onClick = { onPickSubtitle(track) },
                        )
                    }
                    if (subtitles.isEmpty()) {
                        Text(
                            text = "Sumber ini tidak menyediakan subtitle terpisah.",
                            style = MovioType.Caption,
                            color = MovioColors.TextSecondary,
                        )
                    }
                }
                PlayerSheet.Speed -> {
                    for (value in listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)) {
                        SheetRow(
                            label = if (value == 1f) "Normal (1x)" else "${value}x",
                            active = speed == value,
                            onClick = { onPickSpeed(value) },
                        )
                    }
                }
                PlayerSheet.Source -> {
                    for (sib in siblings) {
                        SheetRow(
                            label = if (sib.providerId == rememberedProviderId && sib.providerId != currentProviderId) {
                                "${sib.providerName} · Terakhir dipakai"
                            } else {
                                sib.providerName
                            },
                            active = sib.providerId == currentProviderId,
                            onClick = { if (sib.providerId != currentProviderId) onPickSource(sib) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SheetRow(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(MovioRadius.Button))
            .background(if (active) MovioColors.SurfaceChip else MovioColors.SurfaceRaised)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MovioType.ActionLabel,
            color = MovioColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Icon(
                imageVector = id.movio.app.ui.components.CheckIcon,
                contentDescription = "Aktif",
                tint = MovioColors.TextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

private fun defaultSubtitle(
    resolved: ResolvedStreams?,
    taste: ResolvedTaste?,
    prefs: AppSettings.SubtitlePreferences = AppSettings.SubtitlePreferences(),
): SubtitleTrack? {
    val subs = resolved?.subtitles ?: return null
    val remembered = taste?.subtitleLang
    if (remembered != null) {
        if (remembered == TasteValues.SUBTITLE_OFF) return null
        subs.firstOrNull { TasteResolver.subtitleMatches(it.lang, remembered) }?.let { return it }
    }
    if (!prefs.enabled) return null
    val preferred = prefs.language
    if (preferred.equals("Inggris", ignoreCase = true)) {
        subs.firstOrNull { lang ->
            lang.lang.trim().lowercase() in setOf("en", "eng", "english", "inggris")
        }?.let { return it }
    } else if (preferred.equals("Indonesia", ignoreCase = true)) {
        subs.firstOrNull { lang ->
            id.movio.domain.SubtitleStateResolver.isIndonesian(lang.lang)
        }?.let { return it }
    }
    return subs.firstOrNull { lang ->
        id.movio.domain.SubtitleStateResolver.isIndonesian(lang.lang)
    } ?: subs.firstOrNull()
}

private fun subtitleMimeOf(url: String): String {
    val clean = url.substringBefore('?').lowercase()
    return when {
        clean.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

private fun subtitleLangCode(lang: String): String = when {
    id.movio.domain.SubtitleStateResolver.isIndonesian(lang) -> "id"
    lang.trim().lowercase() in setOf("english", "england") -> "en"
    lang.trim().length == 2 -> lang.trim().lowercase()
    lang.trim().length == 3 -> lang.trim().lowercase().take(2)
    else -> "und"
}

private fun extractAudioOptions(tracks: Tracks): List<AudioOption> {
    val out = mutableListOf<AudioOption>()
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val format = group.getTrackFormat(i)
            // Label trek untuk manusia: nama bahasa dari kode ISO mentah
            // berkas media ("und" bukan bahasa), bitrate apa adanya,
            // saluran dalam kata (stereo/mono), bukan singkatan "ch".
            val label = buildString {
                append(id.movio.domain.LanguageNames.displayName(format.language))
                format.bitrate.takeIf { it > 0 }?.let { append(" · ${it / 1000} kbps") }
                when (format.channelCount) {
                    1 -> append(" · mono")
                    2 -> append(" · stereo")
                    in 3..Int.MAX_VALUE -> append(" · ${format.channelCount} saluran")
                }
            }
            out += AudioOption(label, group, i)
        }
    }
    return out
}

/** Warna ambient dari poster: rona dijepit ke rentang aman, dicampur 8% ke latar. */
private fun ambientFromBitmap(bitmap: Bitmap): Color {
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0L
    val stepX = (bitmap.width / 16).coerceAtLeast(1)
    val stepY = (bitmap.height / 16).coerceAtLeast(1)
    var x = 0
    while (x < bitmap.width) {
        var y = 0
        while (y < bitmap.height) {
            val px = bitmap.getPixel(x, y)
            r += android.graphics.Color.red(px)
            g += android.graphics.Color.green(px)
            b += android.graphics.Color.blue(px)
            n++
            y += stepY
        }
        x += stepX
    }
    if (n == 0L) return MovioColors.Bg
    val avg = Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    // Jepit: warna ekstrem (nyaris monokrom/terlalu terang) dianggap netral.
    val lum = avg.luminance()
    if (lum < 0.02f || lum > 0.85f) return MovioColors.Bg
    return lerp(MovioColors.Bg, avg, 0.08f)
}
