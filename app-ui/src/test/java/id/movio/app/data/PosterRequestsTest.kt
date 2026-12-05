package id.movio.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PosterRequestsTest {

    @Test
    fun `referer diambil dari asal alamat gambar`() {
        assertEquals(
            "https://anichin.moe/",
            PosterRequests.refererFor("https://anichin.moe/wp-content/uploads/2025/01/poster.webp"),
        )
        assertEquals(
            "https://otakudesu.blog/",
            PosterRequests.refererFor("https://otakudesu.blog/wp-content/uploads/2026/10/160033.jpg"),
        )
    }

    @Test
    fun `port nonstandar ikut terbawa`() {
        assertEquals(
            "http://10.0.2.2:18091/",
            PosterRequests.refererFor("http://10.0.2.2:18091/multi.jpg"),
        )
    }

    @Test
    fun `alamat tak wajar tidak menghasilkan referer`() {
        assertNull(PosterRequests.refererFor("bukan alamat"))
        assertNull(PosterRequests.refererFor("/relatif/saja.jpg"))
    }

    @Test
    fun `varian besar adalah alamat tanpa sufiks ukuran`() {
        assertEquals(
            "https://v2.samehadaku.how/wp-content/uploads/2026/12/image.jpg",
            PosterRequests.upgradedUrl("https://v2.samehadaku.how/wp-content/uploads/2026/12/image-300x169.jpg"),
        )
        assertEquals(
            "https://s.example/foto.webp",
            PosterRequests.upgradedUrl("https://s.example/foto-595x892.webp"),
        )
    }

    @Test
    fun `alamat tanpa sufiks ukuran tidak punya varian`() {
        assertNull(PosterRequests.upgradedUrl("https://otakudesu.blog/wp-content/uploads/2026/10/160033.jpg"))
        assertNull(PosterRequests.upgradedUrl("https://r2.nyomo.my.id/images/20261021-1792522129-b1d88558.jpg"))
        assertNull(PosterRequests.upgradedUrl("https://s.example/foto-300x169.mp4"))
    }
}
