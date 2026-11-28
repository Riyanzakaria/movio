package id.movio.providercore

/**
 * Klasifikasi teknis + kriteria "Fully Compatible" — porting Kotlin dari
 * bagian klasifikasi src/universal/registry.js (Node). Keputusan murni,
 * tanpa efek samping.
 */

/** Hasil analisis format yang relevan untuk klasifikasi (padanan `analysis` Node). */
data class TechnicalAnalysis(
    val dependencies: List<String> = emptyList(),
    /** Peta kontrak: kunci "home"/"search"/"detail"/"playback"/... -> pemetaan atau null. */
    val contractMap: Map<String, String?> = emptyMap(),
    /** Runtime yang dinyatakan hasil analisis, mis. "javascript". */
    val runtime: String? = null,
)

/** Klasifikasi teknis dari hasil analisis format (padanan `classifyTechnical` Node). */
fun classifyTechnical(
    format: String? = null,
    analysis: TechnicalAnalysis? = null,
    artifactKind: String? = null,
    availableDeps: List<String> = emptyList(),
    availableRuntimes: List<String> = emptyList(),
): TechnicalClass {
    if (format == "unknown") return TechnicalClass.Unsupported
    val missingDeps = (analysis?.dependencies ?: emptyList()).filter { it !in availableDeps }
    if (artifactKind == "cs3-dex" || format == "cloudstream-repo" || format == "cloudstream-plugin-list") {
        return if ("android-dex" in availableRuntimes) {
            TechnicalClass.Compatible
        } else {
            TechnicalClass.RequiresRuntime
        }
    }
    if (format == "stremio-addon" || format == "movio-descriptor" || format == "openapi") {
        if (missingDeps.isNotEmpty()) return TechnicalClass.RequiresDependencies
        val caps = analysis?.contractMap ?: emptyMap()
        val hasCore = listOf("search", "detail", "home").any { !caps[it].isNullOrEmpty() }
        return if (hasCore) TechnicalClass.CompatibleWithAdapter else TechnicalClass.MetadataOnly
    }
    if (artifactKind == "javascript" || analysis?.runtime == "javascript") {
        if ("javascript" !in availableRuntimes) return TechnicalClass.RequiresRuntime
        if (missingDeps.isNotEmpty()) return TechnicalClass.RequiresDependencies
        return TechnicalClass.Compatible
    }
    if (artifactKind == "python" || artifactKind == "jar") return TechnicalClass.RequiresRuntime
    return TechnicalClass.MetadataOnly
}

/**
 * Kriteria status "Fully Compatible" untuk sebuah EKOSISTEM (dok. 18):
 * status itu hanya boleh diklaim bila SELURUH acceptance test lulus terhadap
 * runtime nyata. Keberhasilan import/parsing saja TIDAK PERNAH cukup.
 */
val ACCEPTANCE_CRITERIA: List<String> = listOf(
    "import", "manifest", "runtimeInit", "registered", "search",
    "catalog", "detail", "episodes", "extractorLinks", "playbackChain",
)

data class CompatibilityResult(
    val status: String,
    val passed: Int,
    val total: Int,
    val missing: List<String>,
)

/** Padanan `evaluateCompatibility` Node. */
fun evaluateCompatibility(checks: Map<String, Boolean> = emptyMap()): CompatibilityResult {
    val missing = ACCEPTANCE_CRITERIA.filter { checks[it] != true }
    return CompatibilityResult(
        status = if (missing.isEmpty()) "Fully Compatible" else "Partially Compatible",
        passed = ACCEPTANCE_CRITERIA.size - missing.size,
        total = ACCEPTANCE_CRITERIA.size,
        missing = missing,
    )
}
