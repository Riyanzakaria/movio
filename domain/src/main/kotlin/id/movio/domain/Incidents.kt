package id.movio.domain

/** Jenis kejadian yang layak dicatat di log insiden perangkat. */
enum class IncidentKind { CRASH, DATABASE_RECOVERY, SEED_FALLBACK, RUNTIME_FAILURE }

/**
 * Satu catatan insiden: kapan, jenis apa, ringkasan yang bisa dibaca
 * manusia, dan rincian secukupnya untuk diagnosis. Judul dan rincian
 * ditulis oleh pemanggil dalam bahasa pengguna; kelas ini hanya
 * mengurus bentuk simpan, retensi, dan teks ekspornya.
 */
data class IncidentEntry(
    val atMs: Long,
    val kind: IncidentKind,
    val title: String,
    val detail: String,
)

object Incidents {

    /** Retensi: paling banyak entri terbaru yang disimpan. */
    const val MAX_ENTRIES = 100

    /** Rincian dipotong ke batas ini supaya satu insiden tidak membengkakkan log. */
    const val MAX_DETAIL_CHARS = 2_000

    /** Label jenis dalam bahasa pengguna. */
    fun kindLabel(kind: IncidentKind): String = when (kind) {
        IncidentKind.CRASH -> "Aplikasi berhenti"
        IncidentKind.DATABASE_RECOVERY -> "Pemulihan data"
        IncidentKind.SEED_FALLBACK -> "Daftar awal cadangan"
        IncidentKind.RUNTIME_FAILURE -> "Runtime bermasalah"
    }

    /** Potong rincian ke batas simpan. */
    fun capDetail(detail: String): String =
        if (detail.length <= MAX_DETAIL_CHARS) detail else detail.take(MAX_DETAIL_CHARS) + "…"

    /** Terapkan retensi: urutan lama→baru masuk, yang dipertahankan yang terbaru. */
    fun trim(entries: List<IncidentEntry>): List<IncidentEntry> =
        if (entries.size <= MAX_ENTRIES) entries else entries.takeLast(MAX_ENTRIES)

    // Bentuk simpan: satu baris per entri, kolom dipisah tab, teks lolos
    // dengan garis miring terbalik (\\, \t, \n, \r). Baris yang tidak
    // terurai dibuang saat baca, bukan menggagalkan seluruh log.
    fun encode(entry: IncidentEntry): String = buildString {
        append(entry.atMs)
        append('\t')
        append(entry.kind.name)
        append('\t')
        append(escape(entry.title))
        append('\t')
        append(escape(capDetail(entry.detail)))
    }

    fun decode(line: String): IncidentEntry? {
        val parts = line.split('\t')
        if (parts.size != 4) return null
        val atMs = parts[0].toLongOrNull() ?: return null
        val kind = runCatching { IncidentKind.valueOf(parts[1]) }.getOrNull() ?: return null
        return IncidentEntry(atMs, kind, unescape(parts[2]), unescape(parts[3]))
    }

    fun encodeAll(entries: List<IncidentEntry>): String =
        entries.joinToString("\n") { encode(it) }

    fun decodeAll(text: String): List<IncidentEntry> =
        text.split('\n').mapNotNull { decode(it.trimEnd('\r')) }

    /**
     * Teks ekspor yang dibaca manusia, terbaru di atas. Pemformat waktu
     * diserahkan ke pemanggil (lapisan perangkat yang tahu zona & lokal).
     */
    fun exportText(entries: List<IncidentEntry>, formatTime: (Long) -> String): String {
        if (entries.isEmpty()) return "Log insiden Movio — belum ada insiden tercatat."
        val sb = StringBuilder("Log insiden Movio — ${entries.size} catatan, terbaru di atas.\n")
        for (entry in entries.asReversed()) {
            sb.append('\n')
            sb.append('[').append(formatTime(entry.atMs)).append("] ")
            sb.append(kindLabel(entry.kind)).append(" — ").append(entry.title).append('\n')
            if (entry.detail.isNotBlank()) sb.append(entry.detail).append('\n')
        }
        return sb.toString().trimEnd()
    }

    private fun escape(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }
    }

    private fun unescape(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
