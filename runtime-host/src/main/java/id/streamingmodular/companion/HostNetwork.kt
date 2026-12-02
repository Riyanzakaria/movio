package id.streamingmodular.companion

import com.lagradost.cloudstream3.SessionScope
import java.util.concurrent.ConcurrentHashMap

/** Gerbang jaringan host: allowlist per plugin (dari izin network:<host> di manifest).
 *  Lapisan jaringan plugin (NiceHttp) wajib lewat sini (dipasang sebagai
 *  NetworkGate.checker oleh ExtHostService).
 *
 *  Sejak konkurensi terbatas :ext, allowlist hidup di dua tempat yang aman
 *  untuk akses bersamaan:
 *  1. registry per id provider (diisi saat impor berhasil) — pemeriksa
 *     menyelesaikan provider dari SessionScope thread pemanggil;
 *  2. allowlist thread-local selama pemuatan plugin (load()), sebelum id
 *     provider terdaftar — hanya terlihat oleh thread yang memuat.
 *  Di luar dua itu (mis. thread buatan plugin sendiri tanpa konteks sesi),
 *  pemeriksaan gagal tertutup: tidak ada allowlist yang cocok = ditolak. */
object HostNetwork {
    private val registry = ConcurrentHashMap<String, Set<String>>()
    private val tl = ThreadLocal<Set<String>>()

    var allowlist: Set<String>
        get() = tl.get() ?: emptySet()
        set(v) { tl.set(v) }

    fun clearThreadAllowlist() { tl.remove() }

    fun register(providerId: String, hosts: Set<String>) {
        registry[providerId] = hosts
    }

    private fun matches(hosts: Set<String>, host: String): Boolean =
        hosts.any { it.equals(host, true) || host.endsWith(".$it", true) }

    /** Ekstraksi host dari otoritas URL secara toleran, setara toleransi tumpukan
     *  HTTP yang benar-benar mengirim permintaan (OkHttp): aksara yang tidak sah
     *  menurut parser URI ketat (mis. '|' mentah pada query TMDB SoraStream,
     *  spasi/aksara kurung pada query pencarian) TIDAK boleh membuat gerbang
     *  menolak host yang sebenarnya terhibah — itu penolakan sintaks, bukan
     *  kebijakan. Yang dibaca hanya potongan otoritas (scheme://[user@]host[:port]);
     *  path/query/fragment tidak pernah ikut menentukan host. Gagal tertutup
     *  tetap berlaku: tanpa otoritas yang bisa diidentifikasi, hasilnya null
     *  dan permintaan ditolak. */
    internal fun extractHost(url: String): String? {
        val s = url.trim()
        val schemeEnd = s.indexOf("://")
        if (schemeEnd <= 0) return null
        val authStart = schemeEnd + 3
        var authEnd = s.length
        for (i in authStart until s.length) {
            val c = s[i]
            if (c == '/' || c == '?' || c == '#') { authEnd = i; break }
        }
        var authority = s.substring(authStart, authEnd)
        val at = authority.lastIndexOf('@')
        if (at >= 0) authority = authority.substring(at + 1)
        val host = if (authority.startsWith("[")) {
            val close = authority.indexOf(']')
            if (close < 0) return null
            authority.substring(1, close)
        } else {
            authority.substringBefore(':')
        }
        return host.lowercase().ifEmpty { null }
    }

    /** Potret allowlist sesi yang sedang berjalan di thread pemanggil:
     *  gabungan allowlist thread-local (selama pemuatan plugin) dan registry
     *  provider dari SessionScope. Dipakai sesi WebView fallback, yang
     *  permintaannya tiba di thread WebView — jauh dari thread plugin — jadi
     *  gerbangnya harus memeriksa potret yang ditangkap di awal sesi, bukan
     *  keadaan thread saat permintaan tiba. */
    fun snapshotAllowlist(): Set<String> {
        val out = LinkedHashSet<String>()
        tl.get()?.let { out.addAll(it) }
        SessionScope.current?.let { registry[it]?.let { s -> out.addAll(s) } }
        return out
    }

    /** Pencocokan URL terhadap potret allowlist yang ditangkap sebelumnya.
     *  Semantik sufiksnya sama persis dengan isAllowed: host itu sendiri atau
     *  subdomainnya lolos, host asing tertolak. */
    fun isAllowedBySnapshot(snapshot: Set<String>, url: String): Boolean {
        if (snapshot.isEmpty()) return false
        val host = extractHost(url) ?: return false
        return matches(snapshot, host)
    }

    fun isAllowed(url: String): Boolean {
        val host = extractHost(url) ?: return false
        val byProvider = SessionScope.current?.let { registry[it] }
        if (byProvider != null && matches(byProvider, host)) return true
        val local = tl.get()
        return local != null && matches(local, host)
    }

    fun requireAllowed(url: String) {
        val ok = isAllowed(url)
        // Diagnostik gerbang: satu baris per permintaan yang melewati gerbang —
        // bukti observasi untuk isolasi perilaku jaringan plugin (provider mana,
        // thread mana, lolos/tidak). Permintaan yang TIDAK tercatat di sini berarti
        // tidak melewati gerbang sama sekali.
        android.util.Log.i("MovioGate", "session=${SessionScope.current} thread=${Thread.currentThread().name} url=$url -> ${if (ok) "ALLOW" else "BLOCK"}")
        if (!ok) throw SecurityException("Jaringan ditolak oleh allowlist plugin: $url")
    }
}
