package id.movio.app.data

import android.content.Context
import id.movio.domain.IncidentEntry
import id.movio.domain.IncidentKind
import id.movio.domain.Incidents
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Log insiden lokal: catatan terstruktur atas kejadian yang layak
 * diketahui sesudahnya — aplikasi berhenti mendadak, jalur pemulihan
 * basis data terpakai, daftar awal jatuh ke inti terbundel. Semuanya
 * tinggal di perangkat (berkas di folder pribadi aplikasi); tidak ada
 * jaringan, tidak ada telemetri. Pengguna melihat, membagikan, dan
 * menghapusnya dari Pengaturan → Log insiden.
 *
 * Pencatatan tidak boleh pernah menjadi kegagalan baru: setiap jalur
 * di sini menelan pengecualiannya sendiri.
 */
object IncidentLog {

    private const val FILE_NAME = "incident-log.txt"

    /** Di atas ukuran ini berkas ditulis ulang hasil retensi saat catatan berikutnya masuk. */
    private const val REWRITE_THRESHOLD_BYTES = 128 * 1024

    private val lock = Any()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Catat memakai konteks yang sudah dipasang [init]; diam bila belum terpasang. */
    fun record(kind: IncidentKind, title: String, detail: String = "") {
        val ctx = appContext ?: return
        record(ctx, kind, title, detail)
    }

    fun record(context: Context, kind: IncidentKind, title: String, detail: String = "") {
        runCatching {
            val entry = IncidentEntry(System.currentTimeMillis(), kind, title, detail)
            synchronized(lock) {
                val file = file(context)
                file.parentFile?.mkdirs()
                file.appendText(Incidents.encode(entry) + "\n")
                if (file.length() > REWRITE_THRESHOLD_BYTES) {
                    val kept = Incidents.trim(Incidents.decodeAll(file.readText()))
                    file.writeText(Incidents.encodeAll(kept) + "\n")
                }
            }
        }
    }

    /** Semua catatan, terbaru di atas. */
    fun readAll(context: Context): List<IncidentEntry> = runCatching {
        synchronized(lock) {
            val file = file(context)
            if (!file.exists()) emptyList()
            else Incidents.decodeAll(file.readText()).asReversed()
        }
    }.getOrDefault(emptyList())

    fun clear(context: Context) {
        runCatching {
            synchronized(lock) { file(context).delete() }
        }
    }

    fun exportText(context: Context): String =
        Incidents.exportText(readAll(context).asReversed()) { formatTime(it) }

    fun formatTime(atMs: Long): String =
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(atMs))

    /**
     * Pasang pencatat crash: pengecualian yang tidak tertangkap dicatat
     * dulu, lalu diserahkan ke penangan bawaan supaya perilaku berhenti
     * aplikasi tidak berubah sama sekali.
     */
    fun installCrashHandler(context: Context) {
        init(context)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(
                IncidentKind.CRASH,
                "Aplikasi berhenti mendadak",
                describe(error, thread.name),
            )
            previous?.uncaughtException(thread, error)
        }
    }

    /** Ringkasan pengecualian yang terbaca manusia: jenis, pesan, dan jejak teratas. */
    fun describe(error: Throwable, threadName: String): String {
        val sb = StringBuilder()
        sb.append(error.javaClass.simpleName)
        error.message?.takeIf { it.isNotBlank() }?.let { sb.append(": ").append(it) }
        sb.append("\nUtas: ").append(threadName)
        error.stackTrace.take(10).forEach { frame ->
            sb.append("\ndi ").append(frame.className).append('.').append(frame.methodName)
            sb.append(" (").append(frame.fileName ?: "?").append(':').append(frame.lineNumber).append(')')
        }
        error.cause?.let { cause ->
            sb.append("\nSebab: ").append(cause.javaClass.simpleName)
            cause.message?.takeIf { it.isNotBlank() }?.let { sb.append(": ").append(it) }
        }
        return Incidents.capDetail(sb.toString())
    }

    private fun file(context: Context): File =
        File(context.applicationContext.filesDir, FILE_NAME)
}
