package id.movio.app.player

import id.movio.domain.EpisodeData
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
    val detailUrl: String = "",
) {
    val positionKeySeed: Int? get() = if (episodeIndex >= 0) episodeIndex else null
}

/** Putar langsung satu URL — hanya untuk bangku uji build debug. */
data class FixturePlayRequest(val title: String, val url: String)

object PlayerSession {
    @Volatile var request: PlayerRequest? = null
    @Volatile var fixture: FixturePlayRequest? = null

    /** Posisi tonton sesi ini, milik judul+episode lintas sumber. */
    val positions = SessionPositionStore()

    /** True selama layar Player memutar — dipakai keputusan masuk PiP. */
    @Volatile var playbackActive: Boolean = false
}
