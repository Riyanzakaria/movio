package id.movio.providercore

/**
 * Provider Registry universal — porting Kotlin dari src/universal/registry.js
 * (Node kanonik), termasuk model EMPAT GERBANG ADR-007 (dok. 35).
 *
 * Keputusan kelayakan playback yang otoritatif adalah [playbackEligibility]:
 *   layak = teknis lulus DAN keamanan lulus DAN akses publik DAN hak konten != Prohibited.
 * Hak konten Unknown TIDAK memblokir; hasilnya wajib berlabel
 * "Hak Konten Belum Terverifikasi" dan tidak pernah berlisensi.
 * [ProviderRegistry.executionMode] dipertahankan sebagai permukaan
 * kompatibilitas lama, sama seperti Node.
 */

private val ACTIVATABLE = setOf(TechnicalClass.Compatible, TechnicalClass.CompatibleWithAdapter)
private val FULL_AUTH = setOf(LegacyAuthorizationClass.Verified, LegacyAuthorizationClass.Declared)

/** Petakan nilai lisensi lama (verified/pending/unknown) ke klasifikasi otorisasi baru. */
fun toAuthorization(license: String?): LegacyAuthorizationClass =
    if (license == "verified") LegacyAuthorizationClass.Verified else LegacyAuthorizationClass.Unknown

/**
 * Petakan kelas otorisasi lama ke sumbu Hak Konten (ADR-007):
 * Verified->Verified; Restricted->Restricted; Declared/PublicRepository/Unknown->Unknown
 * (kelas asal disimpan sebagai rightsOrigin).
 */
fun toContentRights(authorization: LegacyAuthorizationClass): ContentRights =
    PlaybackPolicy.mapLegacyRights(authorization)

/** Status hak konten efektif sebuah record (field eksplisit menang atas peta kelas lama). */
fun contentRightsOf(record: ProviderRecord): ContentRights =
    record.contentRights ?: toContentRights(record.authorization)

/** Asal kelas lama untuk status hak konten UNKNOWN (declared / public-repository), bila ada. */
fun rightsOriginOf(record: ProviderRecord): LegacyAuthorizationClass? {
    record.rightsOrigin?.let { return it }
    val a = record.authorization
    return if (a == LegacyAuthorizationClass.Declared || a == LegacyAuthorizationClass.PublicRepository) a else null
}

/**
 * Keadaan akses efektif: field eksplisit menang; kelas lama "restricted"
 * menurunkan keadaan akses Restricted; selain itu Public.
 */
fun accessOf(record: ProviderRecord): AccessControl {
    record.access?.let { return it }
    return if (record.authorization == LegacyAuthorizationClass.Restricted) {
        AccessControl.Restricted
    } else {
        AccessControl.Public
    }
}

/** Alasan/keadaan akses untuk permukaan status (Bahasa Inggris, konsisten dgn blockedBy Node). */
fun accessLabel(access: AccessControl): String = when (access) {
    AccessControl.AuthenticationRequired -> "Authentication Required"
    AccessControl.Paywall -> "Paywall Required"
    AccessControl.Drm -> "DRM Protected"
    AccessControl.Restricted -> "Authorization Restricted"
    AccessControl.Public -> "Access Restricted"
}

/** Label hak konten untuk UI (Bahasa Indonesia, konsisten label DS). */
fun contentRightsLabel(record: ProviderRecord): String = when (contentRightsOf(record)) {
    ContentRights.Verified -> "Hak Konten Terverifikasi"
    ContentRights.Unknown -> "Hak Konten Belum Terverifikasi"
    ContentRights.Restricted -> "Hak Konten Dibatasi Sumber"
    ContentRights.Prohibited -> "Hak Konten Dilarang"
}

// ---------------------------------------------------------------------------
// Empat gerbang independen (ADR-007): setiap gerbang berstatus + beralasan
// sendiri; tidak ada satu status gabungan yang menutupi semuanya.
// ---------------------------------------------------------------------------

data class TechnicalGate(
    val status: TechnicalClass?,
    val proofStage: ProofStage?,
    val passed: Boolean,
    val reason: String?,
)

data class SecurityGate(
    val status: SecurityStatus,
    val passed: Boolean,
    val reason: String?,
)

data class AccessGate(
    val status: AccessControl,
    val playable: Boolean,
    val reason: String?,
)

data class ContentRightsGate(
    val status: ContentRights,
    val origin: LegacyAuthorizationClass?,
    val label: String,
    val blocksPlayback: Boolean,
    val reason: String?,
)

data class GateSet(
    val technical: TechnicalGate,
    val security: SecurityGate,
    val access: AccessGate,
    val contentRights: ContentRightsGate,
) {
    /** Nama keempat gerbang — permukaan status wajib menampilkannya terpisah. */
    val names: Set<String> = setOf("technical", "security", "access", "contentRights")
}

/** Evaluasi EMPAT GERBANG secara independen (padanan `evaluateGates` Node). */
fun evaluateGates(record: ProviderRecord): GateSet {
    val rights = contentRightsOf(record)
    val access = accessOf(record)
    val technicalPassed = record.technical in ACTIVATABLE
    val securityPassed = record.security == SecurityStatus.Passed
    return GateSet(
        technical = TechnicalGate(
            status = record.technical,
            proofStage = record.proofStage,
            passed = technicalPassed,
            reason = if (technicalPassed) {
                null
            } else {
                "Kelas teknis \"${record.technical?.wire ?: "undefined"}\" belum dapat dieksekusi"
            },
        ),
        security = SecurityGate(
            status = record.security,
            passed = securityPassed,
            reason = if (securityPassed) null else "Pending Security Review",
        ),
        access = AccessGate(
            status = access,
            playable = access == AccessControl.Public,
            reason = if (access == AccessControl.Public) null else accessLabel(access),
        ),
        contentRights = ContentRightsGate(
            status = rights,
            origin = rightsOriginOf(record),
            label = contentRightsLabel(record),
            blocksPlayback = rights == ContentRights.Prohibited,
            reason = if (rights == ContentRights.Prohibited) "Content Rights Prohibited" else null,
        ),
    )
}

data class PlaybackEligibility(
    val eligible: Boolean,
    /** Gerbang penahan, urut: "technical" / "security" / "access" / "content-rights". */
    val blockedBy: List<String>,
    val gates: GateSet,
    val contentRights: ContentRights,
    val rightsLabel: String,
    /** Hanya true untuk Verified. */
    val licensed: Boolean,
    /** Wajib menempel pada hasil dari sumber Unknown; null selain itu. */
    val unverifiedLabel: String?,
)

/** Kelayakan uji resolusi/playback (padanan `playbackEligibility` Node, ADR-007). */
fun playbackEligibility(record: ProviderRecord): PlaybackEligibility {
    val gates = evaluateGates(record)
    val blockedBy = buildList {
        if (!gates.technical.passed) add("technical")
        if (!gates.security.passed) add("security")
        if (!gates.access.playable) add("access")
        if (gates.contentRights.blocksPlayback) add("content-rights")
    }
    val rights = gates.contentRights.status
    return PlaybackEligibility(
        eligible = blockedBy.isEmpty(),
        blockedBy = blockedBy,
        gates = gates,
        contentRights = rights,
        rightsLabel = gates.contentRights.label,
        licensed = rights == ContentRights.Verified,
        unverifiedLabel = if (rights == ContentRights.Unknown) PlaybackPolicy.UNVERIFIED_LABEL else null,
    )
}

data class ExecutionMode(val mode: String, val reason: String?)

data class StatusReport(
    val id: String,
    val name: String,
    val displayStatus: String,
    val technical: TechnicalClass?,
    val security: SecurityStatus,
    val access: AccessControl,
    val contentRights: ContentRights,
    val rightsOrigin: LegacyAuthorizationClass?,
    val contentRightsLabel: String,
    val playbackEligible: Boolean,
    val blockedBy: List<String>,
    val gates: GateSet,
)

class ProviderRegistry {
    private val records = LinkedHashMap<String, ProviderRecord>()

    fun register(input: ProviderInput): ProviderRecord {
        val authorization = input.authorization ?: toAuthorization(input.license)
        val r = ProviderRecord(
            id = input.id?.takeIf { it.isNotEmpty() } ?: slug(input.name.ifEmpty { "provider" }),
            name = input.name,
            format = input.format,
            technical = input.technical,
            security = input.security,
            authorization = authorization,
            license = if (authorization == LegacyAuthorizationClass.Verified) "verified" else "unverified",
            codeLicense = input.codeLicense,
            repoLicense = input.repoLicense,
            contractMap = input.contractMap,
            missingDeps = input.missingDeps,
            notes = input.notes,
            contentRights = input.contentRights ?: toContentRights(authorization),
            access = input.access,
            rightsOrigin = input.rightsOrigin
                ?: if (authorization == LegacyAuthorizationClass.Declared ||
                    authorization == LegacyAuthorizationClass.PublicRepository
                ) {
                    authorization
                } else {
                    null
                },
            proofStage = input.proofStage,
        )
        records[r.id] = r
        return r
    }

    fun get(id: String): ProviderRecord? = records[id]

    fun list(): List<ProviderRecord> = records.values.toList()

    private fun mustGet(id: String): ProviderRecord =
        checkNotNull(records[id]) { "Provider tidak terdaftar: $id" }

    fun setSecurity(id: String, v: SecurityStatus) {
        mustGet(id).security = v
    }

    fun setAuthorization(id: String, v: LegacyAuthorizationClass) {
        val r = mustGet(id)
        r.authorization = v
        r.contentRights = toContentRights(v)
        r.license = if (v == LegacyAuthorizationClass.Verified) "verified" else "unverified"
    }

    fun setLicense(id: String, v: String?) = setAuthorization(id, toAuthorization(v))

    /** Tetapkan status Hak Konten langsung (mis. Prohibited saat larangan jelas ditemukan). */
    fun setContentRights(id: String, v: ContentRights) {
        mustGet(id).contentRights = v
    }

    /** Tetapkan keadaan Kontrol Akses (mis. AuthenticationRequired untuk pola Budi). */
    fun setAccess(id: String, v: AccessControl) {
        mustGet(id).access = v
    }

    /** Status tampil: kelas teknis, ditutupi hanya oleh gerbang keamanan / restricted / prohibited. */
    fun displayStatus(r: ProviderRecord): String {
        if (r.technical == TechnicalClass.Unsupported) return "Unsupported"
        if (r.security != SecurityStatus.Passed) return "Pending Security Review"
        if (r.authorization == LegacyAuthorizationClass.Restricted) return "Authorization Restricted"
        if (contentRightsOf(r) == ContentRights.Prohibited) return "Content Rights Prohibited"
        return r.technical?.wire ?: "undefined"
    }

    /**
     * Laporan status terstruktur per gerbang (permukaan status provider, ADR-007):
     * keempat sumbu terlihat sendiri-sendiri — termasuk label hak konten untuk
     * Unknown — tanpa ditutupi satu status gabungan.
     */
    fun statusReport(r: ProviderRecord): StatusReport {
        val elig = playbackEligibility(r)
        return StatusReport(
            id = r.id,
            name = r.name,
            displayStatus = displayStatus(r),
            technical = r.technical,
            security = r.security,
            access = accessOf(r),
            contentRights = contentRightsOf(r),
            rightsOrigin = rightsOriginOf(r),
            contentRightsLabel = contentRightsLabel(r),
            playbackEligible = elig.eligible,
            blockedBy = elig.blockedBy,
            gates = elig.gates,
        )
    }

    /**
     * Mode eksekusi proporsional: "full" | "demo" | "blocked" + alasan spesifik.
     * Permukaan kompatibilitas lama; keputusan kelayakan playback yang
     * otoritatif = [playbackEligibility].
     */
    fun executionMode(r: ProviderRecord): ExecutionMode {
        if (r.technical !in ACTIVATABLE) return ExecutionMode("blocked", r.technical?.wire ?: "undefined")
        if (r.security != SecurityStatus.Passed) return ExecutionMode("blocked", "Pending Security Review")
        if (r.authorization == LegacyAuthorizationClass.Restricted) {
            return ExecutionMode("blocked", "Authorization Restricted")
        }
        if (contentRightsOf(r) == ContentRights.Prohibited) {
            return ExecutionMode("blocked", "Content Rights Prohibited")
        }
        if (r.authorization in FULL_AUTH) return ExecutionMode("full", null)
        return ExecutionMode(
            "demo",
            "Hak konten belum terverifikasi: uji resolusi/playback diizinkan dengan label belum terverifikasi (ADR-007)",
        )
    }

    /** Boleh dieksekusi sama sekali (penuh atau demo)? */
    fun canActivate(r: ProviderRecord): Boolean = executionMode(r).mode != "blocked"

    private fun slug(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-")
}
