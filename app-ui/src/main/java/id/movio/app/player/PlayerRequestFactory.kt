package id.movio.app.player

import id.movio.domain.EpisodeData
import id.movio.domain.SourceTitle
import id.movio.domain.TitleDetailData

/**
 * Membangun [PlayerRequest] dari data detail yang sudah dimuat, supaya
 * layar Detail tinggal menyerahkan hasilnya ke pemutar tanpa membawa
 * logika resolusi pilihan putar sendiri.
 *
 * Perilaku resolusi sama seperti yang sebelumnya hidup di layar Detail:
 * indeks episode dicari dari data terpilih di daftar episode judul itu;
 * ketemu -> label episode dihitung dari episode tersebut, tidak ketemu
 * (data judul langsung) -> tanpa label dan indeks -1.
 */
object PlayerRequestFactory {

    fun build(
        detail: TitleDetailData,
        providerId: String,
        providerName: String,
        data: String,
        siblings: List<SourceTitle>,
        posterUrl: String?,
        detailUrl: String,
    ): PlayerRequest {
        val epIndex = detail.episodes.indexOfFirst { it.data == data }
        val cleanedName = id.movio.domain.TitleNameCleaner.clean(detail.name).name
        return PlayerRequest(
            title = cleanedName,
            providerId = providerId,
            providerName = providerName,
            data = data,
            titleKey = id.movio.domain.TitleGrouper.keyFor(detail.name, detail.kind, detail.year),
            seriesKey = id.movio.domain.TitleGrouper.seriesKeyFor(detail.name, detail.kind),
            kind = detail.kind,
            year = detail.year,
            episodeNumbers = detail.episodes.mapIndexed { index, ep ->
                id.movio.domain.EpisodeNormalizer.display(
                    seriesName = detail.name,
                    episode = ep,
                    fallbackNumber = index + 1,
                ).number
            },
            episodeLabel = if (epIndex >= 0) {
                // Label lewat normalizer yang sama dengan daftar episode di
                // Detail: nomor diekstrak, pengulangan nama seri dan sufiks
                // subtitle dibuang — label tidak mengulang judul seri penuh.
                val display = id.movio.domain.EpisodeNormalizer.display(
                    seriesName = detail.name,
                    episode = detail.episodes[epIndex],
                    fallbackNumber = epIndex + 1,
                )
                if (display.title.isNullOrBlank()) {
                    "Episode ${display.number}"
                } else {
                    "Episode ${display.number} — ${display.title}"
                }
            } else {
                null
            },
            episodes = detail.episodes,
            episodeIndex = epIndex,
            siblings = siblings,
            posterUrl = posterUrl,
            detailUrl = detailUrl,
        )
    }

    /** Label episode untuk permintaan putar: "S1 · E2 — Nama" / "Episode 2 — Nama" / nama saja. */
    fun episodeLabel(ep: EpisodeData): String {
        val name = ep.name?.takeIf { it.isNotBlank() }
        return when {
            ep.season != null && ep.episode != null -> "S${ep.season} · E${ep.episode}" + (name?.let { " — $it" } ?: "")
            ep.episode != null -> "Episode ${ep.episode}" + (name?.let { " — $it" } ?: "")
            name != null -> name
            else -> "Episode"
        }
    }
}
