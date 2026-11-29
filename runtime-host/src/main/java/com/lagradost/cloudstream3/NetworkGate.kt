package com.lagradost.cloudstream3

/**
 * Ruang lingkup sesi plugin yang sedang berjalan di proses :ext.
 * Dipakai Requests (NiceHttp) untuk mengisolasi cookie per provider:
 * companion mengisinya dengan nama provider sebelum memanggil kode plugin.
 *
 * Thread-local sejak pengerasan konkurensi :ext: beberapa dispatch dapat
 * berjalan bersamaan di thread pekerja berbeda tanpa saling menimpa sesi.
 * Konsekuensi yang disengaja: kode plugin yang pindah ke thread buatannya
 * sendiri (di luar shim coroutine host) kehilangan konteks sesi dan
 * fail-closed (cookie "global", gerbang menolak) — aman, bukan bocor.
 */
object SessionScope {
    private val tl = ThreadLocal<String?>()
    var current: String?
        get() = tl.get()
        set(v) { if (v == null) tl.remove() else tl.set(v) }
}

/** Gerbang jaringan host untuk lapisan HTTP plugin (NiceHttp).
 *  Companion memasang checker yang menegakkan allowlist per plugin (izin network:<host>);
 *  tanpa checker terpasang, semua permintaan ditolak (fail-closed). */
object NetworkGate {
    @Volatile var checker: ((String) -> Unit)? = null

    /** Pengalih fixture hasil review companion: memetakan URL asal plugin ke basis
     *  server fixture lokal (atau null bila URL tidak dialihkan). Ditetapkan companion
     *  hanya selama panggilan provider yang diberi hibah fixture; default null = mati.
     *  Kode plugin tidak diubah — pengalihan murni di lapisan host.
     *  Thread-local: hibah fixture milik satu dispatch tidak boleh bocor ke dispatch lain. */
    private val rewriterTl = ThreadLocal<((String) -> String?)?>()
    var rewriter: ((String) -> String?)?
        get() = rewriterTl.get()
        set(v) { if (v == null) rewriterTl.remove() else rewriterTl.set(v) }

    fun requireAllowed(url: String) {
        val c = checker ?: throw SecurityException("Jaringan ditolak: gerbang jaringan host belum terpasang")
        c(url)
    }

    fun rewrite(url: String): String? = rewriter?.invoke(url)
}

/** Jepretan konteks panggilan plugin (sesi + pengalih fixture) untuk dibawa
 *  menyeberang hop dispatcher oleh shim coroutine host (utils.Coroutines),
 *  karena konteksnya thread-local. */
object CallContext {
    fun snapshot(): Pair<String?, ((String) -> String?)?> =
        SessionScope.current to NetworkGate.rewriter

    fun restore(snap: Pair<String?, ((String) -> String?)?>) {
        SessionScope.current = snap.first
        NetworkGate.rewriter = snap.second
    }

    fun clear() {
        SessionScope.current = null
        NetworkGate.rewriter = null
    }
}
