package id.movio.providercore

/**
 * Pipa enam tahap Movio — porting Kotlin dari src/universal/pipeline.js.
 *
 * Empat tahap pertama TIDAK PERNAH disaring status apa pun. Dua tahap terakhir
 * memakai klasifikasi proporsional + dua sumbu ADR-007:
 * - Hak Konten "prohibited" menahan Network & Playback (satu-satunya penahan
 *   dari sumbu hak konten); Unknown tidak menahan.
 * - Kontrol Akses selain Public menahan tahap Playback SAJA — dicatat sebagai
 *   keadaan akses, TIDAK pernah dicoba lewati. Katalog (Network Execution)
 *   provider berpola Budi tetap berjalan.
 * Mode "demo" untuk Unknown = uji resolusi/playback yang diizinkan dengan
 * label "Hak Konten Belum Terverifikasi" (keputusan otoritatif:
 * [playbackEligibility]).
 */
enum class Stage(val wire: String) {
    Discovery("Repository Discovery"),
    Import("Provider Import"),
    Metadata("Metadata Processing"),
    Analysis("Compatibility Analysis"),
    Network("Network Execution"),
    Playback("Content Playback"),
}

private val UNGATED = setOf(Stage.Discovery, Stage.Import, Stage.Metadata, Stage.Analysis)

data class StageDecision(val allowed: Boolean, val blockedBy: String?, val mode: String)

/** Gerbang tahap (padanan `stageAllowed` Node). */
fun stageAllowed(record: ProviderRecord, stage: Stage): StageDecision {
    if (stage in UNGATED) return StageDecision(allowed = true, blockedBy = null, mode = "full")
    if (record.security != SecurityStatus.Passed) {
        return StageDecision(false, "Pending Security Review", "blocked")
    }
    if (record.authorization == LegacyAuthorizationClass.Restricted) {
        return StageDecision(false, "Authorization Restricted", "blocked")
    }
    // Sumbu Hak Konten: hanya "prohibited" yang menahan (ADR-007). Unknown tidak menahan.
    if (contentRightsOf(record) == ContentRights.Prohibited) {
        return StageDecision(false, "Content Rights Prohibited", "blocked")
    }
    // Sumbu Kontrol Akses: hanya menahan tahap Playback; keadaan dicatat, tidak dilewati.
    if (stage == Stage.Playback) {
        val access = accessOf(record)
        if (access != AccessControl.Public) {
            return StageDecision(false, accessLabel(access), "blocked")
        }
    }
    if (stage == Stage.Network || stage == Stage.Playback) {
        return if (record.authorization == LegacyAuthorizationClass.Verified ||
            record.authorization == LegacyAuthorizationClass.Declared
        ) {
            StageDecision(true, null, "full")
        } else {
            StageDecision(true, null, "demo")
        }
    }
    return StageDecision(false, "Unknown Stage", "blocked")
}

/** Label transparan klasifikasi otorisasi untuk UI (Bahasa Indonesia). */
fun authorizationLabel(record: ProviderRecord): String = when (record.authorization) {
    LegacyAuthorizationClass.PublicRepository -> "Repository Publik"
    LegacyAuthorizationClass.Declared -> "Otorisasi Dideklarasikan Sumber"
    LegacyAuthorizationClass.Unknown -> "Otorisasi Belum Diketahui"
    LegacyAuthorizationClass.Verified -> "Otorisasi Terverifikasi"
    LegacyAuthorizationClass.Restricted -> "Otorisasi Dibatasi Sumber"
}
