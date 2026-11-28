package id.movio.httpadapters

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Paritas safe-fetch Kotlin terhadap tests/ssrf.test.js (Node) + bukti pin IP
 * (dok. 19 butir 1) yang tidak dimiliki Node: resolusi DNS terjadi SATU KALI
 * per hop dan koneksi memakai alamat hasil validasi itu, sehingga rebinding
 * antara validasi dan koneksi tidak punya celah.
 *
 * Server fixture = soket mentah lokal berlabel (bukan sumber nyata), padanan
 * server http.createServer pada uji Node.
 */
class SafeFetchTest {

    companion object {
        private lateinit var server: FixtureServer

        @BeforeClass
        @JvmStatic
        fun startServer() {
            server = FixtureServer()
        }

        @AfterClass
        @JvmStatic
        fun stopServer() {
            server.close()
        }

        private fun base(): String = "http://127.0.0.1:${server.port}"
    }

    /** Server HTTP/1.1 minimal di atas soket mentah, rute meniru fixture Node. */
    private class FixtureServer {
        private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port: Int = serverSocket.localPort

        @Volatile
        private var running = true
        private val thread = Thread {
            while (running) {
                try {
                    val socket = serverSocket.accept()
                    Thread { handle(socket) }.apply { isDaemon = true }.start()
                } catch (e: Exception) {
                    if (!running) break
                }
            }
        }

        init {
            thread.isDaemon = true
            thread.start()
        }

        fun close() {
            running = false
            try {
                serverSocket.close()
            } catch (_: Exception) {
                // abaikan
            }
        }

        private fun handle(socket: Socket) {
            try {
                socket.use { s ->
                    s.soTimeout = 5_000
                    val reader = BufferedReader(
                        InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1),
                    )
                    val requestLine = reader.readLine() ?: return
                    while (true) {
                        val line = reader.readLine()
                        if (line.isNullOrEmpty()) break
                    }
                    val path = requestLine.split(' ').getOrNull(1) ?: "/"
                    val out = s.getOutputStream()
                    fun respond(status: Int, text: String, headers: Map<String, String>, body: ByteArray) {
                        val head = buildString {
                            append("HTTP/1.1 $status $text\r\n")
                            headers.forEach { (k, v) -> append("$k: $v\r\n") }
                            append("Content-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                        }
                        out.write(head.toByteArray(Charsets.ISO_8859_1))
                        out.write(body)
                        out.flush()
                    }
                    when (path) {
                        "/ok" -> respond(
                            200, "OK", mapOf("Content-Type" to "application/json"),
                            "{\"halo\":1}".toByteArray(Charsets.UTF_8),
                        )
                        "/loop" -> respond(302, "Found", mapOf("Location" to "/loop"), ByteArray(0))
                        "/redir" -> respond(302, "Found", mapOf("Location" to "/ok"), ByteArray(0))
                        "/big" -> respond(200, "OK", emptyMap(), ByteArray(5000) { 'x'.code.toByte() })
                        "/slow" -> {
                            Thread.sleep(2500)
                            respond(200, "OK", mapOf("Content-Type" to "application/json"), "{}".toByteArray())
                        }
                        else -> respond(404, "Not Found", emptyMap(), ByteArray(0))
                    }
                }
            } catch (_: Exception) {
                // klien mungkin sudah menyerah (uji timeout) — fixture diam saja
            }
        }
    }

    private class StubTransport(
        private val handler: (ValidatedTarget) -> RawResponse,
    ) : Transport {
        val calls = mutableListOf<ValidatedTarget>()

        override fun execute(target: ValidatedTarget, timeoutMs: Int, maxBytes: Int): RawResponse {
            calls += target
            return handler(target)
        }
    }

    // Padanan "klasifikasi IP privat" (ssrf.test.js) — daftar alamat yang sama persis.
    @Test
    fun privateIpClassification() {
        for (ip in listOf(
            "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.1",
            "169.254.1.1", "100.64.0.1", "::1", "fe80::1", "fd00::1",
        )) {
            assertTrue(ip, IpClassifier.isPrivateIp(ip))
        }
        for (ip in listOf("8.8.8.8", "1.1.1.1", "172.32.0.1", "2606:4700:4700::1111")) {
            assertFalse(ip, IpClassifier.isPrivateIp(ip))
        }
    }

    // Padanan "URL berbahaya ditolak sebelum jaringan disentuh" (ssrf.test.js).
    @Test
    fun dangerousUrlsRejectedBeforeNetwork() {
        val safety = UrlSafety()
        assertThrows(SsrfException::class.java) { safety.assertUrlSafe("file:///etc/passwd") }
        val loopback = assertThrows(SsrfException::class.java) {
            safety.assertUrlSafe("http://127.0.0.1:17890/health")
        }
        assertTrue(loopback.message!!.contains(Regex("privat|loopback")))
        assertThrows(SsrfException::class.java) { safety.assertUrlSafe("http://10.0.0.5/admin") }
        assertThrows(SsrfException::class.java) {
            safety.assertUrlSafe("http://169.254.169.254/latest/meta-data")
        }
        assertThrows(SsrfException::class.java) { safety.assertUrlSafe("http://localhost:8080/") }
        assertThrows(SsrfException::class.java) { safety.assertUrlSafe("gopher://example.com/") }
        assertThrows(SsrfException::class.java) { safety.assertUrlSafe("bukan url sama sekali") }
    }

    // DNS yang menyelesaikan ke IP privat ditolak; DNS kosong dinyatakan; DNS publik lolos + terpin.
    @Test
    fun dnsOutcomesValidated() {
        val toPrivate = UrlSafety(DnsResolver { listOf(InetAddress.getByName("192.168.1.1")) })
        val e = assertThrows(SsrfException::class.java) { toPrivate.assertUrlSafe("http://evil.example/") }
        assertTrue(e.message!!.contains("menyelesaikan ke IP privat"))

        val empty = UrlSafety(DnsResolver { emptyList() })
        assertThrows(SsrfException::class.java) { empty.assertUrlSafe("http://hilang.example/") }

        val toPublic = UrlSafety(DnsResolver { listOf(InetAddress.getByName("93.184.216.34")) })
        val target = toPublic.assertUrlSafe("http://pub.example/data")
        assertEquals(listOf("93.184.216.34"), target.addresses.map { it.hostAddress })
    }

    // Padanan "fetcher bawaan memblokir server lokal; allowLocal eksplisit membukanya".
    @Test
    fun fetcherBlocksLocalByDefaultAllowLocalOpens() {
        assertThrows(SsrfException::class.java) { SafeFetcher().fetchText("${base()}/ok") }
        val text = SafeFetcher(SafeFetchConfig(allowLocal = true)).fetchText("${base()}/ok")
        assertEquals("{\"halo\":1}", text)
    }

    // Padanan "redirect berputar dan respons raksasa dihentikan" (ssrf.test.js).
    @Test
    fun redirectLoopAndOversizeStopped() {
        val f = SafeFetcher(SafeFetchConfig(allowLocal = true, maxBytes = 1000))
        val loop = assertThrows(SsrfException::class.java) { f.fetchText("${base()}/loop") }
        assertTrue(loop.message!!.contains(Regex("(?i)redirect")))
        val big = assertThrows(SsrfException::class.java) { f.fetchText("${base()}/big") }
        assertTrue(big.message!!.contains("melebihi batas"))
    }

    // Redirect relatif yang sah diikuti sampai isi akhir.
    @Test
    fun redirectFollowedToContent() {
        val f = SafeFetcher(SafeFetchConfig(allowLocal = true))
        assertEquals("{\"halo\":1}", f.fetchText("${base()}/redir"))
    }

    // Plafon adapter Stremio adalah parameter: respons 5000 byte lolos pada
    // plafon 16 MB, tertahan pada plafon bawaan kecil — tanpa hardcode di fetcher.
    @Test
    fun stremioCapIsAParameter() {
        assertEquals(16_000_000, SafeFetchConfig.stremioAdapter().maxBytes)
        assertEquals(2_000_000, SafeFetchConfig().maxBytes)
        val big = SafeFetcher(
            SafeFetchConfig(allowLocal = true, maxBytes = SafeFetchConfig.STREMIO_RESPONSE_CAP_BYTES),
        ).fetchBytes("${base()}/big")
        assertEquals(5000, big.size)
    }

    // Bukti PIN (dok. 19 butir 1): resolver "berkhianat" pada panggilan kedua
    // (rebinding ke IP privat) tidak berpengaruh — resolusi hanya terjadi sekali
    // dan transport menerima alamat hasil validasi pertama.
    @Test
    fun connectionPinnedToValidatedAddress() {
        var dnsCalls = 0
        val rebinding = DnsResolver {
            dnsCalls++
            if (dnsCalls == 1) {
                listOf(InetAddress.getByName("93.184.216.34"))
            } else {
                listOf(InetAddress.getByName("10.0.0.5"))
            }
        }
        val transport = StubTransport {
            RawResponse(200, emptyMap(), "{\"ok\":true}".toByteArray(Charsets.UTF_8))
        }
        val fetcher = SafeFetcher(SafeFetchConfig(), rebinding, transport)
        assertEquals("{\"ok\":true}", fetcher.fetchText("http://pub.example/data"))
        assertEquals(1, dnsCalls) // tidak ada resolusi kedua antara validasi dan koneksi
        assertEquals(1, transport.calls.size)
        assertEquals("93.184.216.34", transport.calls[0].addresses[0].hostAddress)
    }

    // Setiap hop redirect divalidasi ulang: redirect ke metadata loopback
    // tertahan SEBELUM transport dipanggil untuk hop itu.
    @Test
    fun redirectToPrivateBlockedPerHop() {
        val dns = DnsResolver { listOf(InetAddress.getByName("93.184.216.34")) }
        val transport = StubTransport {
            RawResponse(302, mapOf("location" to "http://169.254.169.254/latest"), ByteArray(0))
        }
        val fetcher = SafeFetcher(SafeFetchConfig(), dns, transport)
        assertThrows(SsrfException::class.java) { fetcher.fetchBytes("http://pub.example/start") }
        assertEquals(1, transport.calls.size)
    }

    // Timeout dinyatakan sebagai kegagalan fetch dengan batasnya (pola dok. 34).
    @Test
    fun timeoutDeclared() {
        val f = SafeFetcher(SafeFetchConfig(allowLocal = true, timeoutMs = 300))
        val e = assertThrows(FetchException::class.java) { f.fetchText("${base()}/slow") }
        assertTrue(e.message!!.contains("300"))
    }

    // Status HTTP non-2xx menjadi kegagalan bernama statusnya, bukan hasil karangan.
    @Test
    fun httpErrorStatusSurfaced() {
        val f = SafeFetcher(SafeFetchConfig(allowLocal = true))
        val e = assertThrows(FetchException::class.java) { f.fetchText("${base()}/tidak-ada") }
        assertEquals("HTTP 404", e.message)
    }
}
