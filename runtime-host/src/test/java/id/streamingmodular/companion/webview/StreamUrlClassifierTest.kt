package id.streamingmodular.companion.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pola kasus nyata dari ronde ekosistem: halaman embed hanya shell,
 *  alamat aliran muncul dari permintaan yang dibuat skrip halamannya. */
class StreamUrlClassifierTest {

    @Test
    fun `pola videonode - shell halaman ditolak, m3u8 dari skrip diterima`() {
        // Halaman shell videonode.de: 5.871 byte, hanya script.min.js.
        assertNull(StreamUrlClassifier.classify("https://videonode.de/e/abc123"))
        assertNull(StreamUrlClassifier.classify("https://videonode.de/assets/script.min.js"))
        val c = StreamCandidateCollector()
        assertTrue(c.offer("https://cdn.videonode.de/hls/abc123/master.m3u8"))
        assertEquals(
            StreamUrlClassifier.Kind.HLS,
            c.candidates().single().second,
        )
    }

    @Test
    fun `pola streamplay - mp4 langsung dari XHR diterima sebagai video`() {
        assertEquals(
            StreamUrlClassifier.Kind.VIDEO,
            StreamUrlClassifier.classify("https://streamplay.example/watch/xyz/file.mp4?token=abc"),
        )
    }

    @Test
    fun `pola abyss - beberapa kualitas adalah kandidat berbeda`() {
        val c = StreamCandidateCollector()
        assertTrue(c.offer("https://abyssplayer.example/hls/film/720/index.m3u8"))
        assertTrue(c.offer("https://abyssplayer.example/hls/film/1080/index.m3u8"))
        assertEquals(2, c.candidates().size)
        assertEquals(
            listOf(720, 1080),
            c.candidates().map {
                com.lagradost.cloudstream3.utils.getQualityFromName(it.first)
            },
        )
    }

    @Test
    fun `manifest dash diterima`() {
        assertEquals(
            StreamUrlClassifier.Kind.DASH,
            StreamUrlClassifier.classify("https://cdn.example.com/dash/movie/manifest.mpd"),
        )
    }

    @Test
    fun `aliran lewat parameter query diterima`() {
        assertEquals(
            StreamUrlClassifier.Kind.HLS,
            StreamUrlClassifier.classify("https://player.example.com/embed.php?file=https://cdn.example.com/x/master.m3u8"),
        )
    }

    @Test
    fun `url non aliran ditolak`() {
        val rejected = listOf(
            "https://embed.example.com/watch/123",
            "https://embed.example.com/page.html",
            "https://embed.example.com/app.js",
            "https://embed.example.com/player.mjs",
            "https://embed.example.com/style.css",
            "https://embed.example.com/poster.jpg",
            "https://embed.example.com/cover.webp",
            "https://embed.example.com/api/info.json",
            "https://embed.example.com/font.woff2",
            "https://embed.example.com/subtitle.vtt",
            // Nama berkas menipu: ekstensi gambar tetap gambar.
            "https://cdn.example.com/m3u8.png",
        )
        for (u in rejected) assertNull("harus ditolak: $u", StreamUrlClassifier.classify(u))
    }

    @Test
    fun `duplikat disatukan walau fragmen dan huruf host berbeda`() {
        val c = StreamCandidateCollector()
        assertTrue(c.offer("https://CDN.example.com/hls/a/master.m3u8#satu"))
        assertFalse(c.offer("https://cdn.example.com/hls/a/master.m3u8#dua"))
        assertFalse(c.offer("https://cdn.example.com/hls/a/master.m3u8"))
        assertEquals(1, c.candidates().size)
    }

    @Test
    fun `tautan aliran langsung dikenali agar loadExtractor tidak memasukkannya ke WebView`() {
        assertTrue(StreamUrlClassifier.isStreamUrl("https://cdn.example.com/film.mp4"))
        assertTrue(StreamUrlClassifier.isStreamUrl("https://cdn.example.com/live.m3u8"))
        assertFalse(StreamUrlClassifier.isStreamUrl("https://embed.example.com/e/xyz"))
    }
}
