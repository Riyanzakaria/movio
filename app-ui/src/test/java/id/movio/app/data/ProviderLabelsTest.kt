package id.movio.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kosakata sudut Provider: label persis + tangga tingkat bukti. */
class ProviderLabelsTest {

    @Test
    fun authorizationLabelsMatchRegistryVocabulary() {
        assertEquals("Repository Publik", ProviderLabels.authorizationLabel("public-repository"))
        assertEquals("Otorisasi Dideklarasikan Sumber", ProviderLabels.authorizationLabel("declared"))
        assertEquals("Otorisasi Belum Diketahui", ProviderLabels.authorizationLabel("unknown"))
        assertEquals("Otorisasi Terverifikasi", ProviderLabels.authorizationLabel("verified"))
        assertEquals("Otorisasi Dibatasi Sumber", ProviderLabels.authorizationLabel("restricted"))
        assertEquals("Otorisasi Belum Diketahui", ProviderLabels.authorizationLabel(null))
        assertEquals("Otorisasi Belum Diketahui", ProviderLabels.authorizationLabel("kelas-asing"))
    }

    @Test
    fun allFiveClassesHaveDescriptions() {
        for (cls in ProviderLabels.authorizationClasses) {
            assertEquals(5, ProviderLabels.authorizationClasses.size)
            assertTrue(ProviderLabels.authorizationDescription(cls).length > 20)
        }
    }

    @Test
    fun accessAndRightsLabels() {
        assertEquals("Perlu Masuk", ProviderLabels.accessLabel("authentication-required"))
        assertEquals("Publik", ProviderLabels.accessLabel("public"))
        assertEquals("Publik", ProviderLabels.accessLabel(null))
        assertEquals("Hak konten belum terverifikasi", ProviderLabels.rightsLabel("unknown"))
        assertEquals("Hak konten terverifikasi", ProviderLabels.rightsLabel("verified"))
    }

    @Test
    fun proofStageLadderPicksTheHigher() {
        assertEquals("resolved", ProviderLabels.higherProofStage("loaded", "resolved"))
        assertEquals("executed", ProviderLabels.higherProofStage("executed", "loaded"))
        assertEquals("playback-verified", ProviderLabels.higherProofStage(null, "playback-verified"))
        assertNull(ProviderLabels.higherProofStage(null, null))
    }

    @Test
    fun importErrorReasonsNeverLeakRawCodes() {
        for (code in listOf("SIGNATURE_INVALID", "UNTRUSTED", "REPO_KEY_UNKNOWN", "BAD_PACKAGE")) {
            val reason = ProviderLabels.importErrorReason(code)
            assertTrue(reason.isNotBlank())
            assertTrue(!reason.contains(code))
        }
    }
}
