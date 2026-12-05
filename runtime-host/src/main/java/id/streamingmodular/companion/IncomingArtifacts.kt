package id.streamingmodular.companion

import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Penulisan berkas artefak yang baru tiba dari aplikasi, sebelum diteruskan
 *  ke proses :ext untuk diimpor.
 *
 *  Dibuat untuk apa: menghilangkan impor pertama yang gagal BAD_PACKAGE pada
 *  proses segar padahal berkasnya identik dengan pin. Logikanya bagaimana:
 *  dulu semua impor berbagi satu nama berkas yang ditimpa di tempat, jadi
 *  impor yang berjalan bersamaan (bootstrap awal memasang banyak artefak)
 *  bisa membaca zip yang sedang ditimpa impor lain — terpotong di tengah
 *  (galat ZLIB/LOC). Sekarang setiap impor menulis ke berkas temporer
 *  uniknya sendiri, disinkronkan ke disk, lalu diganti namanya secara
 *  atomik; pembaca hanya pernah melihat berkas yang utuh, dan dua impor
 *  bersamaan tidak pernah menyentuh berkas yang sama. Hasil yang
 *  dilayaninya: impor pertama pada proses segar seandal impor kedua.
 *
 *  Jalur gagalnya: penulisan atau penggantian nama yang gagal melempar
 *  pengecualian ke pemanggil (impor gagal dengan alasan yang sebenarnya),
 *  dan berkas temporer yang tertinggal dibersihkan pemanggil lewat
 *  [discard] sesudah dispatch selesai — proses :ext menyalin artefak ke
 *  tempatnya sendiri saat impor, jadi berkas tiba tidak perlu disimpan. */
object IncomingArtifacts {

    /** Menulis [bytes] sebagai berkas utuh bernama unik di [dir] dan
     *  mengembalikan berkas finalnya (ekstensi [extension], tanpa titik). */
    fun writeAtomically(dir: File, baseName: String, extension: String, bytes: ByteArray): File {
        dir.mkdirs()
        val unique = "$baseName-${UUID.randomUUID()}"
        val tmp = File(dir, "$unique.tmp")
        val target = File(dir, "$unique.$extension")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            check(tmp.renameTo(target)) { "Gagal mengganti nama berkas tiba $unique" }
        } catch (e: Throwable) {
            tmp.delete()
            target.delete()
            throw e
        }
        return target
    }

    /** Menghapus berkas tiba sesudah dispatch impor selesai; kegagalan
     *  menghapus tidak pernah menggagalkan impor yang sudah berjalan. */
    fun discard(file: File) {
        runCatching { if (file.exists()) file.delete() }
    }
}
