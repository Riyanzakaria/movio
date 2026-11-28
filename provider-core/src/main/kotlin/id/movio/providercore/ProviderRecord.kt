package id.movio.providercore

/**
 * Record provider pada registry — porting `record` di src/universal/registry.js
 * (Node). Setiap provider DICATAT apa pun formatnya; tidak ada persetujuan
 * manual per-provider sebagai syarat pencatatan (dok. 17).
 *
 * [ProviderInput] adalah bentuk masukan pendaftaran (padanan objek bebas Node);
 * [ProviderRecord] adalah record tersimpan setelah nilai bawaan + turunan
 * ADR-007 diterapkan oleh [ProviderRegistry.register].
 */
data class ProviderInput(
    val name: String,
    val format: String? = null,
    val technical: TechnicalClass? = null,
    /** Kelas otorisasi lama (dok. 17); bila null diturunkan dari [license]. */
    val authorization: LegacyAuthorizationClass? = null,
    /** Nilai lisensi mentah lama ("verified" -> Verified; selain itu Unknown). */
    val license: String? = null,
    val security: SecurityStatus = SecurityStatus.PendingReview,
    val codeLicense: String = "unknown",
    val repoLicense: String = "unknown",
    val contractMap: Map<String, String?> = emptyMap(),
    val missingDeps: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    /** Status Hak Konten eksplisit; bila null diturunkan dari kelas otorisasi. */
    val contentRights: ContentRights? = null,
    /** Keadaan Kontrol Akses eksplisit; bila null diturunkan (restricted lama -> Restricted, selain itu Public). */
    val access: AccessControl? = null,
    val rightsOrigin: LegacyAuthorizationClass? = null,
    val proofStage: ProofStage? = null,
    val id: String? = null,
)

class ProviderRecord internal constructor(
    val id: String,
    var name: String,
    var format: String?,
    var technical: TechnicalClass?,
    var security: SecurityStatus,
    var authorization: LegacyAuthorizationClass,
    /** Cermin kompatibilitas Node: "verified" bila otorisasi Verified, selain itu "unverified". */
    var license: String,
    var codeLicense: String,
    var repoLicense: String,
    var contractMap: Map<String, String?>,
    var missingDeps: List<String>,
    var notes: List<String>,
    /** Hak Konten tersimpan (eksplisit atau hasil turunan saat pendaftaran). */
    var contentRights: ContentRights?,
    var access: AccessControl?,
    var rightsOrigin: LegacyAuthorizationClass?,
    var proofStage: ProofStage?,
)
