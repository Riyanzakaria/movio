package id.movio.app.data

import id.movio.domain.LocalProfile

/** Satu baris kontak Teman Room apa adanya di penyimpanan. */
data class RoomContactRow(
    val contactId: String,
    val name: String,
    val friendCode: String,
    /** Kode teman ternormalisasi; penegak dedupe sekaligus kunci gabung impor. */
    val codeKey: String,
    val addedSeq: Long,
)

/**
 * Kontrak penyimpanan identitas lokal (profil + kontak Teman Room).
 * Kebijakan hidup di [IdentityRepository]; kontrak ini hanya menyimpan
 * dan membaca baris apa adanya, selalu di dalam transaksi yang diminta
 * pemanggil.
 */
interface IdentityStore {

    /** Jalankan [block] dalam satu transaksi: gagal di tengah = seluruhnya batal. */
    fun <T> inTransaction(block: () -> T): T

    fun profile(): LocalProfile?
    fun saveProfile(profile: LocalProfile)

    /** Semua kontak, urutan simpan menaik. */
    fun contacts(): List<RoomContactRow>
    fun contactByKey(codeKey: String): RoomContactRow?

    /** Sisipkan kontak baru; pelanggaran keunikan code_key melempar dari lapisan penyimpanan. */
    fun insertContact(row: RoomContactRow)
    fun updateContact(row: RoomContactRow)
    fun deleteContact(contactId: String)

    /** Urutan simpan terbesar yang sudah dipakai, 0 bila belum ada kontak. */
    fun maxContactSeq(): Long
}

/**
 * Implementasi memori untuk uji unit repositori: transaksinya adalah
 * salinan bayangan yang dipulihkan bila blok melempar — perilaku
 * batal-total yang sama dengan transaksi basis data sungguhan.
 */
class InMemoryIdentityStore : IdentityStore {

    private var profile: LocalProfile? = null
    private var contacts = LinkedHashMap<String, RoomContactRow>()

    override fun <T> inTransaction(block: () -> T): T {
        val profileCopy = profile
        val contactsCopy = LinkedHashMap(contacts)
        return try {
            block()
        } catch (e: Throwable) {
            profile = profileCopy
            contacts = contactsCopy
            throw e
        }
    }

    override fun profile(): LocalProfile? = profile

    override fun saveProfile(profile: LocalProfile) {
        this.profile = profile
    }

    override fun contacts(): List<RoomContactRow> =
        contacts.values.sortedBy { it.addedSeq }

    override fun contactByKey(codeKey: String): RoomContactRow? =
        contacts.values.firstOrNull { it.codeKey == codeKey }

    override fun insertContact(row: RoomContactRow) {
        check(contacts.values.none { it.codeKey == row.codeKey }) {
            "Kode teman sudah tersimpan: ${row.codeKey}"
        }
        contacts[row.contactId] = row
    }

    override fun updateContact(row: RoomContactRow) {
        contacts[row.contactId] = row
    }

    override fun deleteContact(contactId: String) {
        contacts.remove(contactId)
    }

    override fun maxContactSeq(): Long =
        contacts.values.maxOfOrNull { it.addedSeq } ?: 0L
}
