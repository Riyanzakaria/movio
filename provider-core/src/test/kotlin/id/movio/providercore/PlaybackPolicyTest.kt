package id.movio.providercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Padanan awal enam skenario wajib ADR-007 (dok. 35) untuk porting Kotlin.
 * Suite padanan penuh Node 39/39 adalah gerbang WP1; enam ini menjaga model
 * gerbang WP0 tidak menyimpang sejak fondasi.
 */
class PlaybackPolicyTest {

    // (2) Unknown + teknis & keamanan lulus + stream publik -> layak, berlabel, tidak berlisensi.
    @Test
    fun unknownPublicEligibleWithLabel() {
        val e = PlaybackPolicy.evaluate(
            TechnicalClass.Compatible, SecurityStatus.Passed,
            AccessControl.Public, ContentRights.Unknown,
            LegacyAuthorizationClass.Unknown,
        )
        assertTrue(e.playbackEligible)
        assertEquals(PlaybackPolicy.UNVERIFIED_LABEL, e.unverifiedLabel)
        assertFalse(e.licensed)
        assertTrue(e.blockedBy.isEmpty())
    }

    // (3) Pola Budi: tertahan HANYA oleh gerbang akses; bukan kegagalan provider.
    @Test
    fun authenticationRequiredBlockedByAccessOnly() {
        val e = PlaybackPolicy.evaluate(
            TechnicalClass.Compatible, SecurityStatus.Passed,
            AccessControl.AuthenticationRequired, ContentRights.Unknown,
        )
        assertFalse(e.playbackEligible)
        assertEquals(listOf("access"), e.blockedBy)
    }

    // (4) DRM & paywall tercatat sebagai keadaan akses, tanpa percobaan lewati.
    @Test
    fun drmAndPaywallBlockedByAccess() {
        for (access in listOf(AccessControl.Drm, AccessControl.Paywall)) {
            val e = PlaybackPolicy.evaluate(
                TechnicalClass.CompatibleWithAdapter, SecurityStatus.Passed,
                access, ContentRights.Verified,
            )
            assertEquals(listOf("access"), e.blockedBy)
        }
    }

    // (6a) Verified tidak pernah tertahan hak konten dan berstatus berlisensi.
    @Test
    fun verifiedIsLicensedAndEligible() {
        val e = PlaybackPolicy.evaluate(
            TechnicalClass.Compatible, SecurityStatus.Passed,
            AccessControl.Public, ContentRights.Verified,
        )
        assertTrue(e.playbackEligible)
        assertTrue(e.licensed)
        assertNull(e.unverifiedLabel)
    }

    // (6b) Prohibited tertahan HANYA oleh gerbang hak konten saat tiga gerbang lain lulus.
    @Test
    fun prohibitedBlockedByContentRightsOnly() {
        val e = PlaybackPolicy.evaluate(
            TechnicalClass.Compatible, SecurityStatus.Passed,
            AccessControl.Public, ContentRights.Prohibited,
        )
        assertFalse(e.playbackEligible)
        assertEquals(listOf("content-rights"), e.blockedBy)
    }

    // Pemetaan kelas lama -> hak konten (ADR-007), asal tersimpan.
    @Test
    fun legacyMapping() {
        assertEquals(ContentRights.Verified, PlaybackPolicy.mapLegacyRights(LegacyAuthorizationClass.Verified))
        assertEquals(ContentRights.Unknown, PlaybackPolicy.mapLegacyRights(LegacyAuthorizationClass.Declared))
        assertEquals(ContentRights.Unknown, PlaybackPolicy.mapLegacyRights(LegacyAuthorizationClass.PublicRepository))
        assertEquals(ContentRights.Unknown, PlaybackPolicy.mapLegacyRights(LegacyAuthorizationClass.Unknown))
        assertEquals(ContentRights.Restricted, PlaybackPolicy.mapLegacyRights(LegacyAuthorizationClass.Restricted))
    }

    // Keamanan belum lulus menahan walau semua sumbu lain bersih.
    @Test
    fun pendingSecurityBlocks() {
        val e = PlaybackPolicy.evaluate(
            TechnicalClass.Compatible, SecurityStatus.PendingReview,
            AccessControl.Public, ContentRights.Verified,
        )
        assertEquals(listOf("security"), e.blockedBy)
    }
}
