package id.movio.companionclient

import id.movio.providercore.ProviderDescriptor
import id.movio.providercore.ProviderId

/**
 * Jembatan ke Android Companion: aplikasi utama TIDAK memuat DEX sendiri;
 * companion adalah satu-satunya pengeksekusi .cs3, dihubungi lewat HTTP
 * lokal bertoken. Berkas ini menetapkan kontrak + konstanta endpoint-nya.
 */
object CompanionEndpoints {
    const val BASE_URL = "http://127.0.0.1:17890"
    const val TOKEN_HEADER = "X-Companion-Token"

    const val PATH_HEALTH = "/health"
    const val PATH_IMPORT = "/import"
    const val PATH_PROVIDERS = "/providers"
    const val PATH_CALL = "/call"
    const val PATH_RESTORE = "/restore"
    const val PATH_DELETE = "/delete"
}

/** Companion belum terhubung — keadaan gagal harus tampil jujur, bukan diam. */
class CompanionNotConnectedException(
    message: String = "Companion belum terhubung.",
) : IllegalStateException(message)

data class CompanionHealth(
    val ok: Boolean,
    val version: String?,
)

interface CompanionClient {
    /** GET /health — companion hidup atau tidak. */
    fun health(): CompanionHealth

    /**
     * POST /import — impor artefak provider (mis. .cs3) ke companion.
     * Bila [repositoryId] diisi, companion memverifikasi tanda tangan artefak
     * terhadap kunci publik repository tersebut; repository yang kuncinya
     * belum dikenal companion ditolak. Tanpa [repositoryId], verifikasi
     * memakai kunci bawaan companion atau pin hash hasil peninjauan.
     */
    fun importArtifact(artifactName: String, bytes: ByteArray, repositoryId: String? = null): ProviderId

    /** GET /providers — provider yang terdaftar di companion. */
    fun providers(): List<ProviderDescriptor>

    /** POST /call — dispatch metode kontrak provider (getMainPage/search/load/loadLinks). */
    fun call(providerId: ProviderId, method: String, args: Map<String, String>): String
}
