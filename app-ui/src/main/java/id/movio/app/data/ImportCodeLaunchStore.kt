package id.movio.app.data

/**
 * Serah-terima teks kode cadangan dari pintu masuk proses (extra debug)
 * ke layar Impor Kode. Layar Impor membaca nilai ini sekali sebagai isi
 * awal bidang tempel lalu mengosongkannya.
 */
object ImportCodeLaunchStore {
    @Volatile
    var pending: String? = null
}
