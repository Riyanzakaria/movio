package id.streamingmodular.companion

import com.lagradost.cloudstream3.SessionScope
import java.net.URI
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
        hosts.any { it == host || host.endsWith(".$it") }

    fun isAllowed(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull() ?: return false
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
