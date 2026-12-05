package id.streamingmodular.companion

import com.lagradost.cloudstream3.SessionScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Potret allowlist untuk sesi WebView fallback: gabungan thread-local dan
 *  registry provider, dengan semantik sufiks yang sama seperti gerbang
 *  jaringan plugin — subdomain lolos, host asing tertolak, dan potret tidak
 *  berubah walau konteks thread asal sudah dibersihkan. */
class HostNetworkSnapshotTest {

    @Before
    fun setUp() {
        HostNetwork.register("ProviderPotret", setOf("embed.example.com", "cdn.example.net"))
        SessionScope.current = "ProviderPotret"
        HostNetwork.allowlist = setOf("static.example.org")
    }

    @After
    fun tearDown() {
        SessionScope.current = null
        HostNetwork.clearThreadAllowlist()
    }

    @Test
    fun `potret menggabungkan registry sesi dan thread local`() {
        val snap = HostNetwork.snapshotAllowlist()
        assertEquals(
            setOf("embed.example.com", "cdn.example.net", "static.example.org"),
            snap,
        )
    }

    @Test
    fun `host anak lolos sesuai semantik sufiks`() {
        val snap = HostNetwork.snapshotAllowlist()
        assertTrue(HostNetwork.isAllowedBySnapshot(snap, "https://player.embed.example.com/e/1"))
        assertTrue(HostNetwork.isAllowedBySnapshot(snap, "https://a.b.cdn.example.net/hls/x.m3u8"))
        assertTrue(HostNetwork.isAllowedBySnapshot(snap, "https://embed.example.com/e/1"))
    }

    @Test
    fun `host asing dan host mirip tertolak`() {
        val snap = HostNetwork.snapshotAllowlist()
        assertFalse(HostNetwork.isAllowedBySnapshot(snap, "https://evil-embed.example.org/x.m3u8"))
        assertFalse(HostNetwork.isAllowedBySnapshot(snap, "https://notembed.example.com/x"))
        assertFalse(HostNetwork.isAllowedBySnapshot(snap, "https://embed.example.com.evil.net/x"))
        assertFalse(HostNetwork.isAllowedBySnapshot(snap, "bukan-url"))
    }

    @Test
    fun `potret tetap berlaku sesudah konteks thread dibersihkan`() {
        val snap = HostNetwork.snapshotAllowlist()
        SessionScope.current = null
        HostNetwork.clearThreadAllowlist()
        // Sesi WebView berjalan di thread lain tanpa konteks plugin; potret
        // yang ditangkap di awal adalah satu-satunya dasar gerbangnya.
        assertTrue(HostNetwork.isAllowedBySnapshot(snap, "https://cdn.example.net/v.mp4"))
        assertFalse(HostNetwork.isAllowed("https://embed.example.com/e/1"))
    }

    @Test
    fun `potret kosong menolak semua`() {
        SessionScope.current = null
        HostNetwork.clearThreadAllowlist()
        val snap = HostNetwork.snapshotAllowlist()
        assertTrue(snap.isEmpty())
        assertFalse(HostNetwork.isAllowedBySnapshot(snap, "https://embed.example.com/e/1"))
    }
}
