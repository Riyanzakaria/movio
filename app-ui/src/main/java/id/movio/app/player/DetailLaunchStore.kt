package id.movio.app.player

import id.movio.domain.TitleKind

/**
 * Snapshot peluncuran Detail dari perpustakaan lokal (Koleksi/Lanjutkan):
 * identitas judul + petunjuk sumber terakhirnya. Rute Detail hanya
 * membawa providerId + url; snapshot ini yang memberi Detail konteks
 * judul (jenis, tahun, kunci) untuk keadaan sumber nonaktif dan tawaran
 * sumber lain — pola yang sama dengan [PlayerSession].
 */
data class DetailLaunchSnapshot(
    val titleKey: String,
    val titleName: String,
    val kind: TitleKind,
    val year: Int?,
    val posterUrl: String?,
    val providerId: String?,
    val titleUrl: String?,
)

object DetailLaunchStore {
    @Volatile
    var pending: DetailLaunchSnapshot? = null

    /** Snapshot yang cocok dengan rute Detail yang sedang dibuka, bila peluncurannya dari perpustakaan. */
    fun matching(providerId: String, url: String): DetailLaunchSnapshot? =
        pending?.takeIf { it.providerId == providerId && it.titleUrl == url }
}
