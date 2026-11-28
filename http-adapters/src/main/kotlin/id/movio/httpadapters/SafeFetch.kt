package id.movio.httpadapters

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Safe-fetch — porting Kotlin dari src/universal/safe-fetch.js (Fase 4, dok. 19),
 * diperkeras dengan PIN IP (syarat warisan dok. 19 butir 1):
 *
 *  - skema hanya http/https;
 *  - host diselesaikan via DNS; SEMUA alamat hasil harus publik (IP privat /
 *    loopback / link-local / CGNAT / multicast ditolak) — kecuali allowLocal:true
 *    yang dinyatakan eksplisit (hanya untuk uji lokal);
 *  - koneksi soket dibuka ke alamat hasil validasi itu sendiri (pin): DNS tidak
 *    diselesaikan ulang antara validasi dan koneksi, sehingga celah
 *    TOCTOU/DNS-rebinding tertutup;
 *  - redirect diikuti manual maks [SafeFetchConfig.maxRedirects] hop, setiap
 *    hop divalidasi + dipin ulang;
 *  - batas waktu dan plafon ukuran respons adalah parameter konfigurasi.
 *    Plafon bawaan 2 MB (padanan Node); fetcher adapter Stremio memakai
 *    16 MB (dok. 29/34) lewat [SafeFetchConfig.stremioAdapter] — parameter,
 *    bukan hardcode di dalam fetcher.
 *
 * Perbedaan bentuk dari Node yang disengaja: Node mengembalikan JSON terurai;
 * di sini [SafeFetcher.fetchText]/[SafeFetcher.fetchBytes] mengembalikan isi
 * mentah — penguraian JSON adalah urusan adapter pemanggil.
 */

class SsrfException(message: String) : Exception(message) {
    val code: String = "SSRF_BLOCKED"
}

class FetchException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Klasifikasi alamat privat — padanan `isPrivateIp` Node (rentang yang sama persis). */
object IpClassifier {
    fun isPrivateIp(ip: String): Boolean {
        parseIpv4(ip)?.let { (a, b) ->
            if (a == 10 || a == 127 || a == 0) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 169 && b == 254) return true
            if (a == 100 && b in 64..127) return true
            if (a >= 224) return true
            return false
        }
        if (ip.contains(':')) {
            val low = ip.lowercase()
            if (low == "::1" || low == "::") return true
            if (low.startsWith("::ffff:")) {
                val mapped = low.substring(7)
                if (parseIpv4(mapped) != null) return isPrivateIp(mapped)
            }
            val firstHextet = low.substringBefore(':')
            val v = firstHextet.toIntOrNull(16) ?: return true
            if (v in 0xfe80..0xfebf) return true // link-local fe80::/10
            if (v in 0xfc00..0xfdff) return true // unique-local fc00::/7
            return false
        }
        return true // bukan IP yang dikenal -> perlakukan sebagai tidak aman
    }

    private fun parseIpv4(ip: String): Pair<Int, Int>? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        val nums = parts.map { p ->
            if (p.isEmpty() || p.any { !it.isDigit() }) return null
            p.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
        }
        return nums[0] to nums[1]
    }
}

/** Resolusi DNS yang dapat disuntikkan (uji membuktikan pin + anti-rebinding tanpa jaringan). */
fun interface DnsResolver {
    fun resolve(host: String): List<InetAddress>
}

object SystemDnsResolver : DnsResolver {
    override fun resolve(host: String): List<InetAddress> = try {
        InetAddress.getAllByName(host).toList()
    } catch (e: UnknownHostException) {
        emptyList()
    }
}

data class SafeFetchConfig(
    /** Escape hatch uji lokal: melewati seluruh pemeriksaan SSRF. Jangan untuk sumber nyata. */
    val allowLocal: Boolean = false,
    val timeoutMs: Int = 10_000,
    val maxBytes: Int = 2_000_000,
    val maxRedirects: Int = 3,
) {
    companion object {
        const val DEFAULT_MAX_BYTES = 2_000_000

        /** Plafon respons fetcher adapter Stremio (dok. 29/34): meta serial nyata bisa ±7,9 MB. */
        const val STREMIO_RESPONSE_CAP_BYTES = 16_000_000

        /** Konfigurasi fetcher bawaan adapter Stremio; opsi pemanggil selalu menang. */
        fun stremioAdapter(
            allowLocal: Boolean = false,
            timeoutMs: Int = 10_000,
            maxRedirects: Int = 3,
        ): SafeFetchConfig = SafeFetchConfig(
            allowLocal = allowLocal,
            timeoutMs = timeoutMs,
            maxBytes = STREMIO_RESPONSE_CAP_BYTES,
            maxRedirects = maxRedirects,
        )
    }
}

data class ParsedUrl(
    val scheme: String,
    val host: String,
    val port: Int,
    val explicitPort: Boolean,
    val requestTarget: String,
    val isIpLiteral: Boolean,
)

/** Hasil validasi: URL terurai + alamat yang SUDAH divalidasi dan akan dipin untuk koneksi. */
data class ValidatedTarget(
    val parsed: ParsedUrl,
    val addresses: List<InetAddress>,
)

internal fun defaultPort(scheme: String): Int = when (scheme) {
    "http" -> 80
    "https" -> 443
    else -> -1
}

internal fun parseUrl(rawUrl: String): ParsedUrl {
    val sep = rawUrl.indexOf("://")
    if (sep <= 0) throw SsrfException("URL tidak valid: $rawUrl")
    val scheme = rawUrl.substring(0, sep).lowercase()
    val rest = rawUrl.substring(sep + 3)
    val authEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authEnd)
    var tail = rest.substring(authEnd)
    val frag = tail.indexOf('#')
    if (frag >= 0) tail = tail.substring(0, frag)
    val requestTarget = when {
        tail.isEmpty() -> "/"
        tail.startsWith("?") -> "/$tail"
        else -> tail
    }
    val hostPort = authority.substringAfterLast('@')
    if (hostPort.isEmpty()) throw SsrfException("URL tidak valid: $rawUrl")
    val host: String
    var port: Int? = null
    if (hostPort.startsWith("[")) {
        val close = hostPort.indexOf(']')
        if (close < 0) throw SsrfException("URL tidak valid: $rawUrl")
        host = hostPort.substring(1, close).lowercase()
        val after = hostPort.substring(close + 1)
        if (after.startsWith(":")) {
            port = after.substring(1).toIntOrNull()
                ?: throw SsrfException("URL tidak valid: $rawUrl")
        }
    } else {
        val colon = hostPort.lastIndexOf(':')
        val portPart = if (colon >= 0) hostPort.substring(colon + 1) else ""
        if (colon >= 0 && portPart.isNotEmpty() && portPart.all { it.isDigit() }) {
            host = hostPort.substring(0, colon).lowercase()
            port = portPart.toInt()
        } else {
            host = hostPort.lowercase()
        }
    }
    if (host.isEmpty()) throw SsrfException("URL tidak valid: $rawUrl")
    val isIpLiteral = host.contains(':') || host.split('.').let { parts ->
        parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { c -> c.isDigit() } }
    }
    return ParsedUrl(
        scheme = scheme,
        host = host,
        port = port ?: defaultPort(scheme),
        explicitPort = port != null,
        requestTarget = requestTarget,
        isIpLiteral = isIpLiteral,
    )
}

/**
 * Pemeriksaan keamanan URL (padanan `assertUrlSafe` Node) yang mengembalikan
 * target tervalidasi beserta alamat pin-nya.
 */
class UrlSafety(private val dns: DnsResolver = SystemDnsResolver) {

    fun assertUrlSafe(rawUrl: String, allowLocal: Boolean = false): ValidatedTarget {
        val u = parseUrl(rawUrl)
        if (u.scheme != "http" && u.scheme != "https") {
            throw SsrfException("Skema ditolak: ${u.scheme}:")
        }
        if (allowLocal) {
            // Escape hatch uji lokal (semantik Node: seluruh pemeriksaan dilewati).
            // Alamat tetap diselesaikan di sini karena transport soket membutuhkannya.
            val addrs = resolveAll(u)
            if (addrs.isEmpty()) throw SsrfException("Host tidak dapat diselesaikan: ${u.host}")
            return ValidatedTarget(u, addrs)
        }
        val host = u.host
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            throw SsrfException("Host lokal ditolak: $host")
        }
        if (u.isIpLiteral) {
            if (IpClassifier.isPrivateIp(host)) {
                throw SsrfException("IP privat/loopback ditolak: $host")
            }
            return ValidatedTarget(u, listOf(InetAddress.getByName(host)))
        }
        val addrs = dns.resolve(host)
        if (addrs.isEmpty()) throw SsrfException("Host tidak dapat diselesaikan: $host")
        for (a in addrs) {
            val text = a.hostAddress ?: continue
            if (IpClassifier.isPrivateIp(text)) {
                throw SsrfException("Host $host menyelesaikan ke IP privat $text")
            }
        }
        return ValidatedTarget(u, addrs)
    }

    private fun resolveAll(u: ParsedUrl): List<InetAddress> =
        if (u.isIpLiteral) listOf(InetAddress.getByName(u.host)) else dns.resolve(u.host)
}

data class RawResponse(
    val status: Int,
    /** Kunci header huruf kecil. */
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawResponse) return false
        return status == other.status && headers == other.headers && body.contentEquals(other.body)
    }

    override fun hashCode(): Int {
        var result = status
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.contentHashCode()
        return result
    }
}

/** Lapisan transport: mengeksekusi SATU permintaan ke target yang sudah dipin. */
interface Transport {
    fun execute(target: ValidatedTarget, timeoutMs: Int, maxBytes: Int): RawResponse
}

/**
 * Transport soket nyata: koneksi dibuka ke alamat hasil validasi (pin) —
 * tidak ada resolusi DNS kedua. Untuk HTTPS, SNI + verifikasi nama host
 * (endpoint identification) tetap memakai nama host asal, bukan IP pin.
 */
class SocketTransport : Transport {
    override fun execute(target: ValidatedTarget, timeoutMs: Int, maxBytes: Int): RawResponse {
        val parsed = target.parsed
        val address = target.addresses.firstOrNull()
            ?: throw FetchException("Host tidak dapat diselesaikan: ${parsed.host}")
        val raw = Socket()
        try {
            raw.connect(InetSocketAddress(address, parsed.port), timeoutMs)
            raw.soTimeout = timeoutMs
            val socket = if (parsed.scheme == "https") wrapTls(raw, parsed) else raw
            socket.soTimeout = timeoutMs
            val out = socket.getOutputStream()
            out.write(buildRequest(parsed).toByteArray(Charsets.US_ASCII))
            out.flush()
            return readResponse(BufferedInputStream(socket.getInputStream()), maxBytes)
        } catch (e: SocketTimeoutException) {
            throw FetchException("Batas waktu $timeoutMs ms terlampaui", e)
        } catch (e: SsrfException) {
            throw e
        } catch (e: IOException) {
            throw FetchException("Koneksi gagal: ${e.message}", e)
        } finally {
            try {
                raw.close()
            } catch (_: IOException) {
                // abaikan: penutupan soket pembungkus/utama bersifat best-effort
            }
        }
    }

    private fun wrapTls(raw: Socket, parsed: ParsedUrl): SSLSocket {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val ssl = factory.createSocket(raw, parsed.host, parsed.port, true) as SSLSocket
        val params = ssl.sslParameters
        if (!parsed.isIpLiteral) {
            params.serverNames = listOf(SNIHostName(parsed.host))
        }
        params.endpointIdentificationAlgorithm = "HTTPS"
        ssl.sslParameters = params
        ssl.startHandshake()
        return ssl
    }

    private fun buildRequest(parsed: ParsedUrl): String {
        val hostHeader = buildString {
            if (parsed.host.contains(':')) append('[').append(parsed.host).append(']') else append(parsed.host)
            if (parsed.port != defaultPort(parsed.scheme)) append(':').append(parsed.port)
        }
        return buildString {
            append("GET ").append(parsed.requestTarget).append(" HTTP/1.1\r\n")
            append("Host: ").append(hostHeader).append("\r\n")
            append("User-Agent: Movio SafeFetch\r\n")
            append("Accept: */*\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
    }

    private fun readResponse(input: BufferedInputStream, maxBytes: Int): RawResponse {
        val statusLine = readLine(input) ?: throw FetchException("Respons kosong")
        val parts = statusLine.split(' ')
        val status = parts.getOrNull(1)?.toIntOrNull()
            ?: throw FetchException("Baris status tidak valid: $statusLine")
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        // Badan respons redirect tidak dipakai pemanggil (padanan Node: cabang
        // redirect berjalan sebelum badan dibaca) — jangan dibaca/dibatasi.
        if (status in 300..399) return RawResponse(status, headers, ByteArray(0))
        val body = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true ->
                readChunked(input, maxBytes)
            headers["content-length"] != null ->
                readExactly(input, headers.getValue("content-length").toIntOrNull() ?: 0, maxBytes)
            else -> readToEnd(input, maxBytes)
        }
        return RawResponse(status, headers, body)
    }

    private fun readLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream()
        var b: Int
        var any = false
        while (true) {
            b = input.read()
            if (b < 0) break
            any = true
            if (b == '\n'.code) break
            buf.write(b)
        }
        if (!any) return null
        val bytes = buf.toByteArray()
        val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == '\r'.code.toByte()) {
            bytes.size - 1
        } else {
            bytes.size
        }
        return String(bytes, 0, len, Charsets.ISO_8859_1)
    }

    private fun appendCapped(out: ByteArrayOutputStream, buf: ByteArray, n: Int, maxBytes: Int) {
        out.write(buf, 0, n)
        if (out.size() > maxBytes) throw SsrfException("Respons melebihi batas $maxBytes byte")
    }

    private fun readExactly(input: BufferedInputStream, length: Int, maxBytes: Int): ByteArray {
        if (length > maxBytes) throw SsrfException("Respons melebihi batas $maxBytes byte")
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var remaining = length
        while (remaining > 0) {
            val n = input.read(buf, 0, minOf(buf.size, remaining))
            if (n < 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    private fun readToEnd(input: BufferedInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            appendCapped(out, buf, n, maxBytes)
        }
        return out.toByteArray()
    }

    private fun readChunked(input: BufferedInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLine(input) ?: break
            val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: 0
            if (size <= 0) {
                // trailer: konsumsi sampai baris kosong
                while (true) {
                    val trailer = readLine(input)
                    if (trailer.isNullOrEmpty()) break
                }
                break
            }
            var remaining = size
            val buf = ByteArray(8192)
            while (remaining > 0) {
                val n = input.read(buf, 0, minOf(buf.size, remaining))
                if (n < 0) break
                appendCapped(out, buf, n, maxBytes)
                remaining -= n
            }
            readLine(input) // CRLF penutup chunk
        }
        return out.toByteArray()
    }
}

/**
 * Fetcher aman (padanan `createSafeFetcher` Node): validasi + pin per hop,
 * redirect manual terbatas, plafon ukuran ditegakkan saat membaca.
 */
class SafeFetcher(
    private val config: SafeFetchConfig = SafeFetchConfig(),
    dns: DnsResolver = SystemDnsResolver,
    private val transport: Transport = SocketTransport(),
) {
    private val urlSafety = UrlSafety(dns)

    fun fetchBytes(rawUrl: String): ByteArray {
        var url = rawUrl
        for (hop in 0..config.maxRedirects) {
            val target = urlSafety.assertUrlSafe(url, config.allowLocal)
            val res = transport.execute(target, config.timeoutMs, config.maxBytes)
            if (res.status in 300..399) {
                val loc = res.headers["location"]
                    ?: throw FetchException("HTTP ${res.status} tanpa Location")
                if (hop == config.maxRedirects) throw SsrfException("Terlalu banyak redirect")
                url = resolveRedirect(loc, url)
                continue
            }
            if (res.status !in 200..299) throw FetchException("HTTP ${res.status}")
            if (res.body.size > config.maxBytes) {
                throw SsrfException("Respons melebihi batas ${config.maxBytes} byte")
            }
            return res.body
        }
        throw SsrfException("Terlalu banyak redirect")
    }

    fun fetchText(rawUrl: String): String = fetchBytes(rawUrl).toString(Charsets.UTF_8)

    private fun resolveRedirect(location: String, currentUrl: String): String {
        if (location.contains("://")) return location
        val sep = currentUrl.indexOf("://")
        val scheme = currentUrl.substring(0, sep)
        val rest = currentUrl.substring(sep + 3)
        val authEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, authEnd)
        if (location.startsWith("//")) return "$scheme:$location"
        if (location.startsWith("/")) return "$scheme://$authority$location"
        val currentPath = rest.substring(authEnd).substringBefore('?').substringBefore('#')
        val dir = currentPath.substringBeforeLast('/', "")
        return "$scheme://$authority$dir/$location"
    }
}
