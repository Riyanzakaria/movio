package id.streamingmodular.companion

import com.lagradost.cloudstream3.SessionScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Mengunci perilaku gerbang jaringan host: host yang terhibah tidak boleh
 *  ditolak hanya karena URL-nya memuat aksara yang ditolak parser URI ketat
 *  (kasus nyata: query TMDB SoraStream memakai '|' mentah sebagai pemisah),
 *  dan host di luar hibah tetap tertolak pada semua bentuk URL. */
class HostNetworkTest {

    @Before
    fun setUp() {
        HostNetwork.register("ProviderUji", setOf("api.themoviedb.org", "example.com"))
        SessionScope.current = "ProviderUji"
    }

    @After
    fun tearDown() {
        SessionScope.current = null
        HostNetwork.clearThreadAllowlist()
    }

    @Test
    fun `host terhibah dengan pipa mentah di query diizinkan`() {
        assertTrue(
            HostNetwork.isAllowed(
                "https://api.themoviedb.org/3/trending/all/day?api_key=x&without_keywords=190370|13059|226161&page=1"
            )
        )
    }

    @Test
    fun `host terhibah dengan spasi dan kurung di query diizinkan`() {
        assertTrue(HostNetwork.isAllowed("https://example.com/search?q=judul film {baru}"))
    }

    @Test
    fun `subdomain dari host terhibah diizinkan`() {
        assertTrue(HostNetwork.isAllowed("https://link.example.com/abc"))
    }

    @Test
    fun `host mirip tapi bukan subdomain ditolak`() {
        assertFalse(HostNetwork.isAllowed("https://notexample.com/abc"))
        assertFalse(HostNetwork.isAllowed("https://example.com.evil.net/abc"))
    }

    @Test
    fun `host di luar hibah ditolak walau query jinak`() {
        assertFalse(HostNetwork.isAllowed("https://api.lain.org/3/trending"))
    }

    @Test
    fun `host besar-kecil tidak peka`() {
        assertTrue(HostNetwork.isAllowed("https://API.TheMovieDB.org/3/trending"))
    }

    @Test
    fun `userinfo dan port tidak mengubah host`() {
        assertEquals("example.com", HostNetwork.extractHost("https://user:pass@example.com:8443/x?y=1"))
        assertTrue(HostNetwork.isAllowed("https://user:pass@example.com:8443/x?y=1"))
    }

    @Test
    fun `url tanpa otoritas ditolak`() {
        assertNull(HostNetwork.extractHost("bukan-url"))
        assertNull(HostNetwork.extractHost("https:///path-saja"))
        assertFalse(HostNetwork.isAllowed("bukan-url"))
    }

    @Test
    fun `tanpa sesi provider dan tanpa allowlist thread ditolak`() {
        SessionScope.current = null
        assertFalse(HostNetwork.isAllowed("https://example.com/"))
    }
}
