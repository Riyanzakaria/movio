package id.movio.providercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paritas perilaku registry Kotlin terhadap suite Node kanonik:
 * tests/playback-policy.test.js (7 uji: 6 wajib ADR-007 + pemetaan kelas lama),
 * tests/pipeline.test.js (2 uji), dan uji registry di tests/universal.test.js.
 * Setiap fungsi menyebut padanan Node-nya. Suite Node tidak diubah.
 */
class RegistryParityTest {

    private fun regWith(input: ProviderInput): Pair<ProviderRegistry, ProviderRecord> {
        val reg = ProviderRegistry()
        return reg to reg.register(input)
    }

    // Padanan uji wajib 1 (playback-policy.test.js): provider Unknown tetap dianalisis penuh.
    @Test
    fun unknownProviderFullyAnalyzable() {
        val (_, r) = regWith(
            ProviderInput(
                name = "Unknown Dianalisis", format = "stremio-addon",
                technical = TechnicalClass.CompatibleWithAdapter,
                authorization = LegacyAuthorizationClass.Unknown,
                contractMap = mapOf(
                    "home" to "catalog", "search" to "catalog?extra=search",
                    "detail" to "meta", "playback" to "stream",
                ),
            ),
        )
        // empat tahap awal tidak pernah tertahan hak konten — bahkan sebelum review keamanan
        for (s in listOf(Stage.Discovery, Stage.Import, Stage.Metadata, Stage.Analysis)) {
            assertTrue("$s", stageAllowed(r, s).allowed)
        }
        assertEquals("stream", r.contractMap["playback"]) // hasil analisis utuh, tidak dipangkas
        val gates = evaluateGates(r)
        assertTrue(gates.technical.passed)
        assertEquals(ContentRights.Unknown, gates.contentRights.status)
        assertFalse(gates.contentRights.blocksPlayback) // hak konten tidak menahan analisis
    }

    // Padanan uji wajib 2 (playback-policy.test.js), sisi kelayakan + gerbang tahap.
    // Sisi resolusi fixture Node memakai DescriptorAdapter (belum diporting; lihat dok. 38).
    @Test
    fun unknownPublicEligibleWithLabel() {
        val (reg, r) = regWith(
            ProviderInput(
                name = "Fixture Publik Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Unknown,
            ),
        )
        reg.setSecurity(r.id, SecurityStatus.Passed)
        val elig = playbackEligibility(r)
        assertTrue(elig.eligible)
        assertEquals(emptyList<String>(), elig.blockedBy)
        assertEquals(ContentRights.Unknown, elig.contentRights)
        assertFalse(elig.licensed) // TIDAK pernah disebut berlisensi
        assertEquals("Hak Konten Belum Terverifikasi", elig.unverifiedLabel)
        assertEquals(StageDecision(true, null, "demo"), stageAllowed(r, Stage.Playback))
    }

    // Padanan uji wajib 3 (playback-policy.test.js): pola Budi.
    @Test
    fun budiPatternAccessBlockedCatalogIntact() {
        val (reg, r) = regWith(
            ProviderInput(
                name = "Budi (pola uji)", format = "cloudstream-plugin-list",
                technical = TechnicalClass.CompatibleWithAdapter,
                authorization = LegacyAuthorizationClass.Unknown,
                contractMap = mapOf(
                    "home" to "getMainPage", "search" to "search",
                    "detail" to "load", "playback" to "loadLinks",
                ),
            ),
        )
        reg.setSecurity(r.id, SecurityStatus.Passed)
        reg.setAccess(r.id, AccessControl.AuthenticationRequired)
        // katalog (Network Execution) tetap berjalan — yang ditahan hanya playback
        assertTrue(stageAllowed(r, Stage.Network).allowed)
        assertEquals(
            StageDecision(false, "Authentication Required", "blocked"),
            stageAllowed(r, Stage.Playback),
        )
        val elig = playbackEligibility(r)
        assertFalse(elig.eligible)
        assertEquals(listOf("access"), elig.blockedBy) // penahan tunggal = akses, BUKAN hak konten
        assertEquals(AccessControl.AuthenticationRequired, elig.gates.access.status)
        assertTrue(elig.gates.technical.passed)
        assertTrue(elig.gates.security.passed)
        assertFalse(elig.gates.contentRights.blocksPlayback)
        assertEquals("getMainPage", r.contractMap["home"]) // katalog terbukti tetap tercatat
    }

    // Padanan uji wajib 4 (playback-policy.test.js): DRM/paywall = keadaan akses.
    @Test
    fun drmAndPaywallAreAccessStates() {
        val (reg, r) = regWith(
            ProviderInput(
                name = "Ber-DRM Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Unknown,
            ),
        )
        reg.setSecurity(r.id, SecurityStatus.Passed)
        reg.setAccess(r.id, AccessControl.Drm)
        assertEquals(StageDecision(false, "DRM Protected", "blocked"), stageAllowed(r, Stage.Playback))
        val elig = playbackEligibility(r)
        assertFalse(elig.eligible) // tidak ada resolusi putar yang dijalankan
        assertEquals(listOf("access"), elig.blockedBy)
        assertEquals(AccessControl.Drm, elig.gates.access.status)

        val p = reg.register(
            ProviderInput(
                name = "Berbayar Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
            ),
        )
        reg.setSecurity(p.id, SecurityStatus.Passed)
        reg.setAccess(p.id, AccessControl.Paywall)
        assertEquals(StageDecision(false, "Paywall Required", "blocked"), stageAllowed(p, Stage.Playback))
        assertEquals(listOf("access"), playbackEligibility(p).blockedBy)
    }

    // Padanan uji wajib 5 (playback-policy.test.js): statusReport transparan per gerbang.
    @Test
    fun statusReportShowsUnknownAndLabel() {
        val (reg, r) = regWith(
            ProviderInput(
                name = "Tampil Transparan", format = "stremio-addon",
                technical = TechnicalClass.CompatibleWithAdapter,
                authorization = LegacyAuthorizationClass.Unknown,
            ),
        )
        reg.setSecurity(r.id, SecurityStatus.Passed)
        val report = reg.statusReport(r)
        assertEquals(ContentRights.Unknown, report.contentRights)
        assertEquals("Hak Konten Belum Terverifikasi", report.contentRightsLabel)
        assertTrue(report.playbackEligible) // Unknown tidak ditutupi status penahan
        assertEquals("Compatible with Adapter", report.displayStatus)
        // keempat gerbang terlihat sendiri-sendiri, bukan satu status gabungan
        assertEquals(setOf("access", "contentRights", "security", "technical"), report.gates.names)
    }

    // Padanan uji wajib 6 (playback-policy.test.js): Verified vs Prohibited tidak tertukar.
    @Test
    fun verifiedNeverRightsBlockedProhibitedOnlyRightsBlocked() {
        val (reg, v) = regWith(
            ProviderInput(
                name = "Terverifikasi Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Verified,
            ),
        )
        reg.setSecurity(v.id, SecurityStatus.Passed)
        val eligV = playbackEligibility(v)
        assertTrue(eligV.eligible)
        assertTrue(eligV.licensed)
        assertNull(eligV.unverifiedLabel)
        assertFalse(eligV.gates.contentRights.blocksPlayback)
        assertFalse(eligV.blockedBy.contains("content-rights"))
        assertEquals("full", stageAllowed(v, Stage.Playback).mode)

        val p = reg.register(
            ProviderInput(
                name = "Dilarang Jelas Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Unknown,
                contentRights = ContentRights.Prohibited,
            ),
        )
        reg.setSecurity(p.id, SecurityStatus.Passed)
        val eligP = playbackEligibility(p)
        assertTrue(eligP.gates.technical.passed)
        assertTrue(eligP.gates.security.passed)
        assertTrue(eligP.gates.access.playable)
        assertFalse(eligP.eligible)
        assertEquals(listOf("content-rights"), eligP.blockedBy) // HANYA gerbang hak konten
        assertEquals(
            StageDecision(false, "Content Rights Prohibited", "blocked"),
            stageAllowed(p, Stage.Playback),
        )
        assertEquals("Content Rights Prohibited", reg.displayStatus(p))

        // penetapan larangan belakangan pada provider verified membalik kelayakan lewat hak konten saja
        reg.setContentRights(v.id, ContentRights.Prohibited)
        assertEquals(listOf("content-rights"), playbackEligibility(v).blockedBy)
    }

    // Padanan uji pemetaan kelas lama (playback-policy.test.js, pendukung ADR-007).
    @Test
    fun legacyClassMappingToRightsAndAccess() {
        val (reg, d) = regWith(
            ProviderInput(
                name = "Declared Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Declared,
            ),
        )
        assertEquals(ContentRights.Unknown, contentRightsOf(d))
        assertEquals(LegacyAuthorizationClass.Declared, evaluateGates(d).contentRights.origin)
        val pub = reg.register(
            ProviderInput(
                name = "Repo Publik Uji", format = "cloudstream-repo",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.PublicRepository,
            ),
        )
        assertEquals(ContentRights.Unknown, contentRightsOf(pub))
        assertEquals(LegacyAuthorizationClass.PublicRepository, evaluateGates(pub).contentRights.origin)

        val rst = reg.register(
            ProviderInput(
                name = "Restricted Lama Uji", format = "movio-descriptor",
                technical = TechnicalClass.Compatible,
                authorization = LegacyAuthorizationClass.Restricted,
            ),
        )
        reg.setSecurity(rst.id, SecurityStatus.Passed)
        assertEquals(ContentRights.Restricted, contentRightsOf(rst))
        assertEquals(AccessControl.Restricted, accessOf(rst)) // pembatasan lama hidup di sumbu akses
        assertEquals(listOf("access"), playbackEligibility(rst).blockedBy)
    }

    // Padanan pipeline.test.js uji 1: lisensi tak diketahui tetap tercatat & transparan;
    // dua tahap akhir tertahan gerbang keamanan sebelum review lulus.
    @Test
    fun unknownLicenseRecordedTransparentSecurityGated() {
        val reg = ProviderRegistry()
        val r = reg.register(
            ProviderInput(
                name = "Provider Misterius", format = "stremio-addon",
                technical = TechnicalClass.CompatibleWithAdapter,
                license = "unknown",
                contractMap = mapOf(
                    "home" to "catalog", "search" to "catalog?extra=search",
                    "detail" to "meta", "playback" to "stream",
                ),
            ),
        )
        assertEquals(1, reg.list().size)
        assertEquals("stream", reg.get(r.id)?.contractMap?.get("playback"))
        assertEquals("Otorisasi Belum Diketahui", authorizationLabel(r))
        for (s in listOf(Stage.Discovery, Stage.Import, Stage.Metadata, Stage.Analysis)) {
            assertTrue("$s", stageAllowed(r, s).allowed)
        }
        assertEquals(
            StageDecision(false, "Pending Security Review", "blocked"),
            stageAllowed(r, Stage.Network),
        )
        assertEquals(
            StageDecision(false, "Pending Security Review", "blocked"),
            stageAllowed(r, Stage.Playback),
        )
    }

    // Padanan pipeline.test.js uji 2: proporsional — unknown=demo, verified=full, restricted=tertahan.
    @Test
    fun proportionalStageModes() {
        val reg = ProviderRegistry()
        val r = reg.register(
            ProviderInput(
                name = "Hampir Aktif", format = "movio-descriptor",
                technical = TechnicalClass.CompatibleWithAdapter,
            ),
        )
        reg.setSecurity(r.id, SecurityStatus.Passed)
        assertEquals("demo", stageAllowed(r, Stage.Network).mode)
        assertEquals("demo", stageAllowed(r, Stage.Playback).mode)
        assertTrue(stageAllowed(r, Stage.Analysis).allowed)
        reg.setAuthorization(r.id, LegacyAuthorizationClass.Verified)
        assertEquals("full", stageAllowed(r, Stage.Playback).mode)
        reg.setAuthorization(r.id, LegacyAuthorizationClass.Restricted)
        assertEquals(
            StageDecision(false, "Authorization Restricted", "blocked"),
            stageAllowed(r, Stage.Playback),
        )
        assertTrue(stageAllowed(r, Stage.Discovery).allowed) // restricted pun tetap boleh ditemukan
    }

    // Padanan uji registry di universal.test.js: keamanan gerbang keras;
    // otorisasi = mode proporsional, bukan persetujuan manual.
    @Test
    fun registrySecurityHardGateAuthorizationProportional() {
        val reg = ProviderRegistry()
        val r = reg.register(
            ProviderInput(
                name = "Stremio Uji", format = "stremio-addon",
                technical = TechnicalClass.CompatibleWithAdapter,
            ),
        )
        assertEquals("Pending Security Review", reg.displayStatus(r))
        assertFalse(reg.canActivate(r))
        reg.setSecurity(r.id, SecurityStatus.Passed)
        // otorisasi unknown TIDAK menutupi status teknis dan TIDAK memblokir eksekusi — mode demo
        assertEquals("Compatible with Adapter", reg.displayStatus(r))
        assertTrue(reg.canActivate(r))
        assertEquals("demo", reg.executionMode(r).mode)
        reg.setAuthorization(r.id, LegacyAuthorizationClass.Verified)
        assertEquals("full", reg.executionMode(r).mode)
        reg.setAuthorization(r.id, LegacyAuthorizationClass.Restricted)
        assertEquals("Authorization Restricted", reg.displayStatus(r))
        assertFalse(reg.canActivate(r))
        reg.setAuthorization(r.id, LegacyAuthorizationClass.Unknown)
        val bad = reg.register(
            ProviderInput(name = "Rusak", format = "unknown", technical = TechnicalClass.Unsupported),
        )
        assertEquals("Unsupported", reg.displayStatus(bad))
        assertFalse(reg.canActivate(bad))
    }

    // Penjaga konsistensi internal: model gerbang WP0 (PlaybackPolicy.evaluate)
    // tidak boleh menyimpang dari porting registry WP1 pada skenario yang sama.
    @Test
    fun wp0PolicyAndWp1RegistryAgree() {
        data class Scenario(
            val technical: TechnicalClass,
            val security: SecurityStatus,
            val access: AccessControl,
            val rights: ContentRights,
        )

        val scenarios = listOf(
            Scenario(TechnicalClass.Compatible, SecurityStatus.Passed, AccessControl.Public, ContentRights.Unknown),
            Scenario(TechnicalClass.Compatible, SecurityStatus.Passed, AccessControl.AuthenticationRequired, ContentRights.Unknown),
            Scenario(TechnicalClass.CompatibleWithAdapter, SecurityStatus.Passed, AccessControl.Drm, ContentRights.Verified),
            Scenario(TechnicalClass.Compatible, SecurityStatus.Passed, AccessControl.Public, ContentRights.Verified),
            Scenario(TechnicalClass.Compatible, SecurityStatus.Passed, AccessControl.Public, ContentRights.Prohibited),
            Scenario(TechnicalClass.Compatible, SecurityStatus.PendingReview, AccessControl.Public, ContentRights.Verified),
            Scenario(TechnicalClass.RequiresRuntime, SecurityStatus.Passed, AccessControl.Public, ContentRights.Unknown),
        )
        for (s in scenarios) {
            val viaWp0 = PlaybackPolicy.evaluate(s.technical, s.security, s.access, s.rights)
            val reg = ProviderRegistry()
            val rec = reg.register(
                ProviderInput(
                    name = "Skenario", format = "movio-descriptor",
                    technical = s.technical, security = s.security,
                    authorization = LegacyAuthorizationClass.Unknown,
                    contentRights = s.rights, access = s.access,
                ),
            )
            val viaWp1 = playbackEligibility(rec)
            assertEquals("$s blockedBy", viaWp0.blockedBy, viaWp1.blockedBy)
            assertEquals("$s eligible", viaWp0.playbackEligible, viaWp1.eligible)
            assertEquals("$s licensed", viaWp0.licensed, viaWp1.licensed)
            assertEquals("$s label", viaWp0.unverifiedLabel, viaWp1.unverifiedLabel)
        }
    }
}
