package id.movio.providercore

/**
 * Kontrak provider Movio — pemetaan metode CloudStream yang wajib dipertahankan:
 * getMainPage() -> Beranda, search() -> pencarian, load() -> detail,
 * loadLinks() -> playback. Implementasi per ekosistem lahir lewat adapter /
 * bridge (dok. 14); WP0 hanya menetapkan bentuk kontraknya.
 */

@JvmInline
value class ProviderId(val value: String)

data class ProviderDescriptor(
    val id: ProviderId,
    val name: String,
    /** Ekosistem asal: "CloudStream", "Stremio", "HTTP", ... (bukan daftar tertutup). */
    val ecosystem: String,
    val technicalClass: TechnicalClass,
    val proofStage: ProofStage,
)

data class CatalogItem(
    val providerId: ProviderId,
    val title: String,
    val detailUrl: String,
    val posterUrl: String?,
    val year: Int?,
)

data class CatalogSection(
    val name: String,
    val items: List<CatalogItem>,
)

data class TitleDetail(
    val providerId: ProviderId,
    val title: String,
    val detailUrl: String,
    val synopsis: String?,
    val year: Int?,
    val episodeUrls: List<String>,
)

data class PlaybackLink(
    val url: String,
    val qualityLabel: String?,
    val headers: Map<String, String>,
)

/** Kontrak yang dijalankan adapter/bridge per provider. */
interface ProviderContract {
    val descriptor: ProviderDescriptor

    /** -> Beranda: rel/section katalog. */
    fun getMainPage(): List<CatalogSection>

    /** -> Pencarian lintas katalog provider ini. */
    fun search(query: String): List<CatalogItem>

    /** -> Detail satu judul (termasuk daftar episode untuk serial). */
    fun load(detailUrl: String): TitleDetail

    /** -> Playback: tautan putar untuk satu episode/film. */
    fun loadLinks(episodeUrl: String): List<PlaybackLink>
}
