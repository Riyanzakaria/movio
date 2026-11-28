package id.movio.companionclient

import id.movio.providercore.ProviderDescriptor
import id.movio.providercore.ProviderId

/**
 * Kerangka jembatan ke Android Companion (ADR-002): aplikasi utama TIDAK
 * memuat DEX sendiri; companion adalah satu-satunya pengeksekusi .cs3,
 * dihubungi lewat HTTP lokal bertoken.
 *
 * WP0 menetapkan kontrak + konstanta endpoint yang sudah terbukti di
 * workstream companion (dok. 31–33). Implementasi HTTP nyata = WP2.
 */
object CompanionEndpoints {
    const val BASE_URL = "http://127.0.0.1:17890"
    const val TOKEN_HEADER = "X-Companion-Token"

    const val PATH_HEALTH = "/health"
    const val PATH_IMPORT = "/import"
    const val PATH_PROVIDERS = "/providers"
    const val PATH_CALL = "/call"
}

/** Companion belum terhubung — keadaan gagal harus tampil jujur, bukan diam. */
class CompanionNotConnectedException(
    message: String = "Companion belum terhubung — jembatan HTTP dibangun pada WP2.",
) : IllegalStateException(message)

data class CompanionHealth(
    val ok: Boolean,
    val version: String?,
)

interface CompanionClient {
    /** GET /health — companion hidup atau tidak. */
    fun health(): CompanionHealth

    /** POST /import — impor artefak provider (mis. .cs3) ke companion. */
    fun importArtifact(artifactName: String, bytes: ByteArray): ProviderId

    /** GET /providers — provider yang terdaftar di companion. */
    fun providers(): List<ProviderDescriptor>

    /** POST /call — dispatch metode kontrak provider (getMainPage/search/load/loadLinks). */
    fun call(providerId: ProviderId, method: String, args: Map<String, String>): String
}
