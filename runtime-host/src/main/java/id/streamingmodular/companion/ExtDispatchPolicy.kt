package id.streamingmodular.companion

/** Kebijakan lajur dispatch proses :ext.
 *
 *  Dibuat untuk apa: menghentikan kejenuhan runtime yang membuat jalur
 *  putar menyerah "Runtime belum terhubung" sesudah ±2 menit. Logikanya
 *  bagaimana: dulu semua panggilan berbagi satu kolam 3 pekerja + antrean
 *  8. Panggilan loadLinks bisa menduduki pekerja sampai 120 detik (di
 *  dalamnya sesi WebView fallback berjalan serial sampai 30 detik per
 *  embed), dan fan-out Beranda/Pencarian melempar satu panggilan per
 *  provider secara paralel — gabungan keduanya memenuhi kolam dan
 *  antrean, sehingga panggilan berikutnya (termasuk resolusi putar dan
 *  pemeriksaan kesiapan) ditolak atau mengantre melewati batas bacanya
 *  dan runtime tampak "belum terhubung". Sekarang kelas panggilan
 *  dipisah sejak pintu masuk: resolusi tautan punya lajurnya sendiri
 *  yang terbatas, dan lajur katalog (Beranda, Pencarian, detail, impor,
 *  daftar, pemulihan) tidak bisa lagi kelaparan oleh sesi embed — dengan
 *  antrean yang cukup untuk fan-out seluruh provider terpasang.
 *  Hasil yang dilayaninya: pekerjaan katalog dan kesiapan runtime tetap
 *  terjawab walau resolusi tautan sedang berat, dan penolakan saat
 *  benar-benar penuh tetap seketika dengan pesan manusia.
 *
 *  Jalur gagalnya: lajur yang penuh menolak dengan QUEUE_SATURATED —
 *  pemanggil mendapat jawaban jujur untuk mencoba lagi, bukan menunggu
 *  tanpa batas di belakang pekerjaan kelas lain. */
object ExtDispatchPolicy {

    enum class Lane { CATALOG, LINKS }

    /** what: 1=IMPORT 2=CALL 3=LIST 4=RESTORE 5=DELETE (protokol ExtHostService). */
    fun laneFor(what: Int, method: String?): Lane =
        if (what == 2 && method == "loadLinks") Lane.LINKS else Lane.CATALOG

    fun workers(lane: Lane): Int = when (lane) {
        Lane.CATALOG -> 3
        Lane.LINKS -> 2
    }

    fun queueCapacity(lane: Lane): Int = when (lane) {
        // Fan-out katalog melempar satu panggilan per provider terpasang
        // secara paralel; antrean harus menampung ledakan itu seluruhnya
        // agar provider di urutan belakang tidak ditolak hanya karena
        // urutan (itulah yang menyembunyikan judul non-anime di Pencarian).
        Lane.CATALOG -> 32
        Lane.LINKS -> 4
    }

    fun saturatedMessage(lane: Lane): String = when (lane) {
        Lane.CATALOG -> "Antrean proses :ext penuh — coba lagi sebentar"
        Lane.LINKS -> "Resolusi tautan sedang penuh — coba lagi sebentar"
    }
}
