package id.movio.providercore

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Paritas klasifikasi teknis terhadap uji registry di tests/universal.test.js
 * (Node) + cabang-cabang classifyTechnical yang tidak terjangkau uji Node,
 * dan kriteria Fully Compatible (dok. 18).
 */
class ClassificationParityTest {

    // Padanan "registry: klasifikasi teknis per format" (universal.test.js).
    @Test
    fun classifyTechnicalMatchesNodeCases() {
        val rt = listOf("android-dex")
        assertEquals(
            TechnicalClass.Compatible,
            classifyTechnical(format = "cloudstream-repo", availableRuntimes = rt),
        )
        assertEquals(
            TechnicalClass.CompatibleWithAdapter,
            classifyTechnical(
                format = "stremio-addon",
                analysis = TechnicalAnalysis(
                    contractMap = mapOf(
                        "home" to "catalog", "search" to "catalog?extra=search",
                        "detail" to "meta", "playback" to "stream",
                    ),
                ),
            ),
        )
        assertEquals(
            TechnicalClass.CompatibleWithAdapter,
            classifyTechnical(
                format = "movio-descriptor",
                analysis = TechnicalAnalysis(
                    contractMap = mapOf(
                        "search" to "descriptor.search", "detail" to "descriptor.detail",
                        "playback" to "descriptor.links",
                    ),
                ),
            ),
        )
        assertEquals(TechnicalClass.Unsupported, classifyTechnical(format = "unknown"))
        assertEquals(
            TechnicalClass.RequiresRuntime,
            classifyTechnical(
                artifactKind = "javascript",
                analysis = TechnicalAnalysis(runtime = "javascript", dependencies = emptyList()),
                availableRuntimes = rt,
            ),
        )
        assertEquals(
            TechnicalClass.RequiresDependencies,
            classifyTechnical(
                format = "movio-descriptor",
                analysis = TechnicalAnalysis(contractMap = emptyMap(), dependencies = listOf("dep:x")),
            ),
        )
    }

    // Cabang lain classifyTechnical (semantik Node, di luar kasus uji Node).
    @Test
    fun classifyTechnicalRemainingBranches() {
        // .cs3 tanpa runtime android-dex -> Requires Runtime
        assertEquals(
            TechnicalClass.RequiresRuntime,
            classifyTechnical(artifactKind = "cs3-dex", format = "cloudstream-plugin-list"),
        )
        // format HTTP tanpa kontrak inti -> Metadata Only
        assertEquals(
            TechnicalClass.MetadataOnly,
            classifyTechnical(format = "openapi", analysis = TechnicalAnalysis(contractMap = emptyMap())),
        )
        // dependensi hilang pada format HTTP didahulukan dari kontrak kosong
        assertEquals(
            TechnicalClass.RequiresDependencies,
            classifyTechnical(
                format = "stremio-addon",
                analysis = TechnicalAnalysis(dependencies = listOf("dep:y")),
            ),
        )
        // javascript dengan runtime tersedia + tanpa dependensi hilang -> Compatible
        assertEquals(
            TechnicalClass.Compatible,
            classifyTechnical(
                artifactKind = "javascript",
                analysis = TechnicalAnalysis(runtime = "javascript"),
                availableRuntimes = listOf("javascript"),
            ),
        )
        // python/jar selalu butuh runtime; format tak dikenal -> Metadata Only
        assertEquals(TechnicalClass.RequiresRuntime, classifyTechnical(artifactKind = "python"))
        assertEquals(TechnicalClass.RequiresRuntime, classifyTechnical(artifactKind = "jar"))
        assertEquals(TechnicalClass.MetadataOnly, classifyTechnical(format = "format-aneh"))
    }

    // Kriteria Fully Compatible (dok. 18): semua lulus -> klaim sah; satu hilang -> parsial.
    @Test
    fun compatibilityCriteria() {
        val all = ACCEPTANCE_CRITERIA.associateWith { true }
        val full = evaluateCompatibility(all)
        assertEquals("Fully Compatible", full.status)
        assertEquals(10, full.passed)
        assertEquals(10, full.total)
        assertEquals(emptyList<String>(), full.missing)

        val partial = evaluateCompatibility(all - "playbackChain" - "search")
        assertEquals("Partially Compatible", partial.status)
        assertEquals(8, partial.passed)
        assertEquals(listOf("search", "playbackChain"), partial.missing) // urut kriteria

        val none = evaluateCompatibility()
        assertEquals("Partially Compatible", none.status)
        assertEquals(0, none.passed)
        assertEquals(ACCEPTANCE_CRITERIA, none.missing)
    }
}
