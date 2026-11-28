package id.movio.providercore

/**
 * Model empat gerbang ADR-007 (dok. 35) — porting awal untuk WP0.
 *
 * Registry penuh diporting pada WP1; di sini hidup model status + satu-satunya
 * fungsi keputusan kelayakan playback, supaya tidak ada modul lain yang
 * menumbuhkan aturan "satu label gabungan" sendiri.
 *
 * Empat gerbang independen:
 * 1. Teknis   — kelas teknis + tangga bukti (Analyzed..Executed).
 * 2. Keamanan — PendingReview -> Passed.
 * 3. Kontrol Akses — Public / AuthenticationRequired / Paywall / Drm / Restricted.
 *    Selain Public, playback TIDAK dijalankan dan TIDAK dicoba lewati.
 * 4. Hak Konten — Verified / Unknown / Restricted / Prohibited.
 *    Hanya Prohibited yang memblokir dari sumbu ini.
 */

enum class TechnicalClass {
    Compatible,
    CompatibleWithAdapter,
    RequiresRuntime,
    RequiresDependencies,
    MetadataOnly,
    Unsupported,
}

/**
 * Tangga bukti penuh (aturan pembuktian pemilik): ANALYZED / IMPORTED / LOADED /
 * EXECUTED / RESOLVED / PLAYBACK VERIFIED. WP0 memakai empat anak tangga pertama;
 * WP1 melengkapi dua anak tangga resolusi/playback.
 */
enum class ProofStage { Analyzed, Imported, Loaded, Executed, Resolved, PlaybackVerified }

enum class SecurityStatus { PendingReview, Passed }

enum class AccessControl { Public, AuthenticationRequired, Paywall, Drm, Restricted }

enum class ContentRights { Verified, Unknown, Restricted, Prohibited }

/** Kelas otorisasi lama (dok. 17) sebelum pemetaan ADR-007. */
enum class LegacyAuthorizationClass { Verified, Declared, PublicRepository, Unknown, Restricted }

data class GateEvaluation(
    val technicalPassed: Boolean,
    val securityPassed: Boolean,
    val access: AccessControl,
    val rights: ContentRights,
    /** Asal kelas lama untuk hak konten hasil pemetaan (transparansi, dok. 35). */
    val rightsOrigin: LegacyAuthorizationClass?,
    val playbackEligible: Boolean,
    /** Sumbu yang menahan: "technical" / "security" / "access" / "content-rights". */
    val blockedBy: List<String>,
    /** Wajib menempel pada hasil dari sumber Unknown; null selain itu. */
    val unverifiedLabel: String?,
    /** Hanya true untuk Verified. Unknown tidak pernah boleh disebut berlisensi. */
    val licensed: Boolean,
)

object PlaybackPolicy {

    const val UNVERIFIED_LABEL = "Hak Konten Belum Terverifikasi"

    /**
     * Pemetaan kelas lama -> sumbu hak konten (ADR-007):
     * Verified->Verified; Declared/PublicRepository/Unknown->Unknown (asal disimpan);
     * Restricted->Restricted (pembatasannya sendiri hidup di sumbu akses).
     */
    fun mapLegacyRights(legacy: LegacyAuthorizationClass): ContentRights = when (legacy) {
        LegacyAuthorizationClass.Verified -> ContentRights.Verified
        LegacyAuthorizationClass.Declared,
        LegacyAuthorizationClass.PublicRepository,
        LegacyAuthorizationClass.Unknown,
        -> ContentRights.Unknown
        LegacyAuthorizationClass.Restricted -> ContentRights.Restricted
    }

    /**
     * Aturan kelayakan uji resolusi/playback (ADR-007):
     * layak = teknis lulus DAN keamanan lulus DAN akses Public DAN hak konten != Prohibited.
     */
    fun evaluate(
        technical: TechnicalClass,
        security: SecurityStatus,
        access: AccessControl,
        rights: ContentRights,
        rightsOrigin: LegacyAuthorizationClass? = null,
    ): GateEvaluation {
        val technicalPassed =
            technical == TechnicalClass.Compatible || technical == TechnicalClass.CompatibleWithAdapter
        val securityPassed = security == SecurityStatus.Passed
        val blockedBy = buildList {
            if (!technicalPassed) add("technical")
            if (!securityPassed) add("security")
            if (access != AccessControl.Public) add("access")
            if (rights == ContentRights.Prohibited) add("content-rights")
        }
        return GateEvaluation(
            technicalPassed = technicalPassed,
            securityPassed = securityPassed,
            access = access,
            rights = rights,
            rightsOrigin = rightsOrigin,
            playbackEligible = blockedBy.isEmpty(),
            blockedBy = blockedBy,
            unverifiedLabel = if (rights == ContentRights.Unknown) UNVERIFIED_LABEL else null,
            licensed = rights == ContentRights.Verified,
        )
    }
}
