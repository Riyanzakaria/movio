package id.movio.domain

/**
 * Melipat halaman episode di hasil pencarian menjadi satu kartu seri.
 *
 * Tidak semua provider menjawab pencarian dengan kartu seri: Samehadaku
 * mengembalikan halaman episode satu per satu (20 kartu "Boruto Episode
 * 274" sampai "Boruto Episode 293" untuk satu kata kunci), sementara
 * Otakudesu mengembalikan kartu serinya. Menyajikan keduanya apa adanya
 * membuat kisi hasil pencarian kebanjiran kartu episode dari satu seri
 * yang sama — pengguna mencari seri, bukan daftar episode lepas.
 *
 * Lipatannya konservatif. Sebuah hasil hanya diakui halaman episode
 * bila jenisnya memang ber-episode dan namanya membawa penanda
 * "Episode <angka>" dengan nama seri yang tidak kosong di depannya.
 * Halaman episode hanya dilipat bila terbukti satu seri: provider sama,
 * jenis sama, dan nama seri bersihnya persis sama. Bila provider juga
 * mengembalikan kartu seri aslinya, kartu itulah wakilnya dan halaman
 * episode tidak tampil sendiri. Bila tidak ada kartu seri, wakilnya
 * adalah halaman episode pertama dengan nama diganti nama serinya —
 * membuka URL-nya memanggil load() seri itu juga di provider yang
 * mengembalikan halaman episode. Satu halaman episode yang sendirian
 * tanpa kartu seri dibiarkan apa adanya: belum terbukti ada seri yang
 * bisa diwakilinya.
 */
object EpisodePageCollapser {

    private val episodeWord = Regex("(?i)\\bepisode\\s*(\\d+)\\b")

    // Jenis yang memang ber-episode. Film dan jenis lain tidak dilipat:
    // "Episode" di judul film adalah bagian judul, bukan halaman episode.
    private val episodicKinds = setOf(
        TitleKind.SERIES, TitleKind.ANIME, TitleKind.ASIAN_DRAMA, TitleKind.CARTOON,
    )

    /**
     * Nama seri bersih dari satu hasil pencarian, atau null bila hasil
     * itu bukan halaman episode. Nama diambil dari bagian di depan
     * penanda episode, dibersihkan lewat pembersih nama yang sama
     * dengan yang menggambar judul.
     */
    fun seriesNameOf(item: SourceTitle): String? {
        if (item.kind !in episodicKinds) return null
        val match = episodeWord.find(item.name) ?: return null
        if (match.range.first == 0) return null
        val prefix = TitleNameCleaner.clean(item.name.substring(0, match.range.first)).name
        return prefix.ifBlank { null }
    }

    fun collapse(items: List<SourceTitle>): List<SourceTitle> {
        val groups = LinkedHashMap<String, MutableList<Int>>()
        val seriesByIndex = HashMap<Int, String>()
        items.forEachIndexed { index, item ->
            val series = seriesNameOf(item) ?: return@forEachIndexed
            seriesByIndex[index] = series
            val key = "${item.providerId}|${item.kind.name}|${TitleGrouper.normalizeTitle(series)}"
            groups.getOrPut(key) { mutableListOf() } += index
        }
        if (groups.isEmpty()) return items

        val dropped = HashSet<Int>()
        val replaced = HashMap<Int, SourceTitle>()
        for ((_, indices) in groups) {
            val first = items[indices.first()]
            val series = seriesByIndex.getValue(indices.first())
            val normalized = TitleGrouper.normalizeTitle(series)
            // Kartu seri asli dari provider yang sama menang sebagai
            // wakil; halaman episodenya dilipat ke kartu itu.
            val hasSeriesCard = items.indices.any { i ->
                i !in indices && items[i].providerId == first.providerId &&
                    items[i].kind == first.kind &&
                    TitleGrouper.normalizeTitle(items[i].name) == normalized
            }
            when {
                hasSeriesCard -> dropped += indices
                indices.size >= 2 -> {
                    val year = indices.firstNotNullOfOrNull { items[it].year } ?: first.year
                    replaced[indices.first()] = first.copy(name = series, year = year)
                    dropped += indices.drop(1)
                }
                // Satu halaman episode sendirian: tampil apa adanya.
            }
        }
        if (dropped.isEmpty() && replaced.isEmpty()) return items
        return items.mapIndexedNotNull { index, item ->
            when {
                index in dropped -> null
                replaced.containsKey(index) -> replaced.getValue(index)
                else -> item
            }
        }
    }
}
