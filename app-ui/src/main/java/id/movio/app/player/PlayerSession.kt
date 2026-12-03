package id.movio.app.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.movio.domain.EpisodeData
import id.movio.domain.HomeTitleNormalizer
import id.movio.domain.SessionPositionStore
import id.movio.domain.SourceTitle

/**
 * Permintaan putar yang diserahkan Detail ke layar Player. Dipegang di
 * memori (pola yang sama dengan keadaan katalog): data episode/sumber
 * terlalu kaya untuk dijejalkan ke argumen rute.
 */
data class PlayerRequest(
    val title: String,
    val providerId: String,
    val providerName: String,
    val data: String,
    val episodeLabel: String?,
    val episodes: List<EpisodeData> = emptyList(),
    val episodeIndex: Int = -1,
    val siblings: List<SourceTitle> = emptyList(),
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val detailUrl: String = "",
    // Identitas judul untuk perpustakaan lokal: kunci judul & serial,
    // jenis, tahun, dan nomor episode hasil normalisasi per indeks.
    val titleKey: String = "",
    val seriesKey: String = "",
    val kind: id.movio.domain.TitleKind = id.movio.domain.TitleKind.OTHER,
    val year: Int? = null,
    val episodeNumbers: List<Int?> = emptyList(),
) {
    val positionKeySeed: Int? get() = if (episodeIndex >= 0) episodeIndex else null

    /** Nomor episode hasil normalisasi pada indeks ini, bila terbaca. */
    fun episodeNumberAt(index: Int): Int? = episodeNumbers.getOrNull(index)
}

/** Putar langsung satu URL — hanya untuk bangku uji build debug. */
data class FixturePlayRequest(
    val title: String,
    val url: String,
    /** Kandidat kedua untuk jalur uji dua tautan (extra debug "playUrl2"). */
    val url2: String? = null,
    /** Subtitle lunak terpisah untuk jalur uji (extra debug "subUrl"). */
    val subtitleUrl: String? = null,
    val subtitleLang: String = "Indonesia",
)

object PlayerSession {
    @Volatile var request: PlayerRequest? = null
    @Volatile var fixture: FixturePlayRequest? = null

    /** Posisi tonton sesi ini, milik judul+episode lintas sumber. */
    val positions = SessionPositionStore()

    /** True selama layar Player memutar — dipakai keputusan masuk PiP. */
    @Volatile var playbackActive: Boolean = false

    // Judul sesi yang sedang berjalan atau terjeda; null berarti tidak ada
    // sesi, dan bar mini-player tidak ditampilkan sama sekali.
    var sessionTitle: String? by mutableStateOf(null)
        private set

    fun beginSession(title: String) {
        // Judul sesi dinormalkan di titik masuk ini, bukan di UI mini-player,
        // supaya tidak ada jalur putar yang bisa membocorkan judul mentah
        // provider ke bar mini-player.
        sessionTitle = HomeTitleNormalizer.parse(title).cleanTitle
    }

    fun closeSession() {
        sessionTitle = null
        request = null
        fixture = null
        playbackActive = false
    }

    // Putar berakhir total: bar hilang, tetapi permintaan putar dipertahankan
    // selama layar Player masih tampil supaya overlay selesai tetap utuh.
    fun endSession() {
        sessionTitle = null
        playbackActive = false
    }
}
