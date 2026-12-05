package id.movio.domain

import id.movio.providercore.AccessControl
import id.movio.providercore.ContentRights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTest {

    private fun link(
        name: String = "L",
        url: String = "https://x.test/v.mp4",
        quality: Int = 0,
        type: String = StreamLink.TYPE_VIDEO,
    ) = StreamLink(name = name, source = "S", url = url, quality = quality, type = type)

    @Test
    fun `tautan torrent dan magnet tidak pernah masuk daftar putar`() {
        val ordered = LinkOrdering.playableInOrder(
            listOf(
                link(name = "t", type = "TORRENT"),
                link(name = "m", type = "MAGNET"),
                link(name = "v"),
            ),
        )
        assertEquals(listOf("v"), ordered.map { it.name })
    }

    @Test
    fun `urutan coba - HLS dulu lalu DASH lalu berkas, kualitas tertinggi dulu`() {
        val ordered = LinkOrdering.playableInOrder(
            listOf(
                link(name = "mp4-360", quality = 360),
                link(name = "hls", type = StreamLink.TYPE_M3U8),
                link(name = "mp4-720", quality = 720),
                link(name = "dash", type = StreamLink.TYPE_DASH),
            ),
        )
        assertEquals(listOf("hls", "dash", "mp4-720", "mp4-360"), ordered.map { it.name })
    }

    @Test
    fun `label kualitas mengikuti angka piksel vertikal`() {
        assertEquals("1080p", qualityLabelOf(1080))
        assertEquals("4K", qualityLabelOf(2160))
        assertEquals("480p", qualityLabelOf(480))
        assertEquals("Tidak tertera", qualityLabelOf(0))
        assertEquals("Tidak tertera", qualityLabelOf(400))
    }

    @Test
    fun `lisensi belum terverifikasi tetap layak putar dan wajib berlabel`() {
        val e = PlaybackEligibility.evaluate("unverified")
        assertTrue(e.playbackEligible)
        assertEquals(ContentRights.Unknown, e.rights)
        assertEquals("Hak Konten Belum Terverifikasi", e.unverifiedLabel)
        assertFalse(e.licensed)
    }

    @Test
    fun `lisensi terverifikasi layak dan boleh disebut berlisensi`() {
        val e = PlaybackEligibility.evaluate("verified")
        assertTrue(e.playbackEligible)
        assertTrue(e.licensed)
        assertEquals(null, e.unverifiedLabel)
    }

    @Test
    fun `lisensi restricted memetakan ke hak Restricted dan tetap layak`() {
        // Pembatasan Restricted hidup di sumbu akses, bukan sumbu hak;
        // jalur Prohibited yang menahan putar diuji di provider-core.
        val e = PlaybackEligibility.evaluate("restricted")
        assertEquals(ContentRights.Restricted, e.rights)
        assertTrue(e.playbackEligible)
    }

    @Test
    fun `akses selain publik menahan putar dan tidak dilewati`() {
        val auth = PlaybackEligibility.evaluate("unverified", AccessControl.AuthenticationRequired)
        assertFalse(auth.playbackEligible)
        assertTrue("access" in auth.blockedBy)
        assertTrue(PlaybackEligibility.blockedMessage(auth).contains("meminta masuk"))

        val paywall = PlaybackEligibility.evaluate("unverified", AccessControl.Paywall)
        assertFalse(paywall.playbackEligible)

        val drm = PlaybackEligibility.evaluate("verified", AccessControl.Drm)
        assertFalse(drm.playbackEligible)
    }

    @Test
    fun `posisi sesi milik judul dan episode, bukan provider`() {
        val store = SessionPositionStore()
        val key = store.key("Boruto: Naruto Next Generations", 4, "data-dari-provider-a")
        store.save(key, 95_000)
        // Kunci yang sama lahir dari data provider lain untuk judul+episode sama.
        val keyLain = store.key("Boruto: Naruto Next Generations", 4, "data-dari-provider-b")
        assertEquals(95_000L, store.get(keyLain))
        assertEquals(0L, store.get(store.key("Judul Lain", 4, "x")))
        store.clear(key)
        assertEquals(0L, store.get(key))
    }

    @Test
    fun `posisi nol atau negatif tidak disimpan`() {
        val store = SessionPositionStore()
        val key = store.key("Film", null, "d")
        store.save(key, 0)
        store.save(key, -5)
        assertEquals(0L, store.get(key))
    }

    @Test
    fun `janji putar dihitung dari definisi terkunci, bukan kesan`() {
        val data = listOf(
            StartMeasurement("A", 1_200, stableFor3Seconds = true),
            StartMeasurement("A", 2_900, stableFor3Seconds = true),
            StartMeasurement("B", 2_500, stableFor3Seconds = false), // frame cepat tapi buffering
            StartMeasurement("B", 4_100, stableFor3Seconds = true),  // stabil tapi lambat
            StartMeasurement("C", 800, stableFor3Seconds = true),
        )
        assertEquals(0.6, StartBudget.shareMeeting(data), 0.001)
        assertEquals(2_500L, StartBudget.medianFirstFrameMs(data))
        assertFalse(data[2].meetsPromise)
        assertFalse(data[3].meetsPromise)
    }
}
