package id.movio.httpadapters

import id.movio.providercore.ProviderContract

/**
 * Adapter HTTP: ekosistem HTTP tidak butuh runtime kode — adapter
 * dibangkitkan dari manifest/deskriptor dan berjalan sebagai klien HTTP
 * biasa. Berkas ini menetapkan bentuk deskriptornya; pembangkitan adapter
 * berjalan di atas safe-fetch berpin IP (lihat SafeFetch.kt).
 */
enum class HttpAdapterKind {
    /** Stremio: manifest.json + endpoint catalog/meta/stream. */
    StremioManifest,

    /** JSON Descriptor deklaratif: endpoint + pemetaan field. */
    JsonDescriptor,

    /** HTTP API umum (OpenAPI/REST terdokumentasi) dipetakan ke descriptor. */
    OpenApi,
}

data class HttpAdapterDescriptor(
    val kind: HttpAdapterKind,
    /** URL sumber manifest/deskriptor apa adanya dari intake. */
    val sourceUrl: String,
    val name: String?,
)

/** Deteksi format dari bentuk data, bukan dari klaim nama. */
interface HttpAdapterFactory {
    fun describe(sourceUrl: String, manifestJson: String): HttpAdapterDescriptor

    fun create(descriptor: HttpAdapterDescriptor): ProviderContract
}
