package id.movio.httpadapters

import id.movio.providercore.ProviderContract

/**
 * Kerangka adapter HTTP (ADR-004): ekosistem HTTP tidak butuh runtime kode —
 * adapter dibangkitkan dari manifest/deskriptor dan berjalan sebagai klien
 * HTTP biasa. WP0 menetapkan bentuk deskriptornya; pembangkitan adapter
 * nyata (termasuk safe-fetch berpin IP) = WP1.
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
    /** URL sumber manifest/deskriptor apa adanya dari intake (dok. 14 tahap 1). */
    val sourceUrl: String,
    val name: String?,
)

/** Deteksi format dari bentuk data, bukan dari klaim nama (dok. 14 tahap 2). */
interface HttpAdapterFactory {
    fun describe(sourceUrl: String, manifestJson: String): HttpAdapterDescriptor

    fun create(descriptor: HttpAdapterDescriptor): ProviderContract
}
