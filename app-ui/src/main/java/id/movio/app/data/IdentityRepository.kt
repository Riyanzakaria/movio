package id.movio.app.data

import id.movio.domain.BackupCode
import id.movio.domain.BackupPayload
import id.movio.domain.IdentityRules
import id.movio.domain.LocalProfile
import id.movio.domain.RoomContact

/**
 * Kebijakan identitas lokal di atas [IdentityStore]: profil dibuat
 * sekali, kontak berkunci dedupe kode ternormalisasi, ekspor dan
 * pemulihan kode cadangan. Jam, pengacak, dan pembangkit id disuntikkan
 * supaya kebijakan ini teruji tanpa perangkat. Semua fungsi sinkron dan
 * memblokir; pemanggil wajib menjalankannya di luar utas utama.
 */
class IdentityRepository(
    private val store: IdentityStore,
    private val clock: () -> Long,
    private val randomBelow: (Int) -> Int,
    private val idGenerator: () -> String,
    private val onChanged: () -> Unit = {},
) {

    sealed class ContactResult {
        data object Ok : ContactResult()
        data class Rejected(val message: String) : ContactResult()
    }

    sealed class ImportInspection {
        data class Ready(
            val payload: BackupPayload,
            val newContacts: Int,
            val existingContacts: Int,
        ) : ImportInspection()

        data class Rejected(val kind: BackupCode.Kind) : ImportInspection()
    }

    data class ImportSummary(
        val addedContacts: Int,
        val skippedContacts: Int,
        val profileReplaced: Boolean,
    )

    // ---------- profil ----------

    /**
     * Profil perangkat ini, dibuat tepat satu kali saat pertama
     * dibutuhkan: nama bawaan acak dan waktu buat dari jam yang
     * disuntikkan. Sesudah ada, tidak pernah dibuat ulang.
     */
    fun profile(): LocalProfile {
        store.profile()?.let { return it }
        val created = store.inTransaction {
            store.profile()?.let { return@inTransaction it }
            val fresh = LocalProfile(
                displayName = IdentityRules.defaultProfileName(100 + randomBelow(900)),
                createdAtMs = clock(),
            )
            store.saveProfile(fresh)
            fresh
        }
        onChanged()
        return created
    }

    /**
     * Ganti nama profil. Mengembalikan pesan galat bila ditolak, atau
     * null bila tersimpan; penolakan tidak mengubah nama lama.
     */
    fun rename(raw: String): String? {
        val normalized = IdentityRules.normalizeName(raw)
        IdentityRules.nameError(normalized)?.let { return it }
        val current = profile()
        store.inTransaction {
            store.saveProfile(current.copy(displayName = normalized))
        }
        onChanged()
        return null
    }

    // ---------- kontak ----------

    fun contacts(): List<RoomContactRow> = store.contacts().sortedBy { it.addedSeq }

    fun addContact(name: String, friendCode: String): ContactResult {
        val cleanName = name.trim()
        val cleanCode = friendCode.trim()
        validateContact(cleanName, cleanCode)?.let { return ContactResult.Rejected(it) }
        val key = IdentityRules.contactKey(cleanCode)
        store.contactByKey(key)?.let { owner ->
            return ContactResult.Rejected("Kode ini sudah tersimpan untuk ${owner.name}.")
        }
        store.inTransaction {
            store.insertContact(
                RoomContactRow(
                    contactId = idGenerator(),
                    name = cleanName,
                    friendCode = cleanCode,
                    codeKey = key,
                    addedSeq = store.maxContactSeq() + 1,
                ),
            )
        }
        onChanged()
        return ContactResult.Ok
    }

    fun updateContact(contactId: String, name: String, friendCode: String): ContactResult {
        val existing = contacts().firstOrNull { it.contactId == contactId }
            ?: return ContactResult.Rejected("Kontak ini sudah tidak ada.")
        val cleanName = name.trim()
        val cleanCode = friendCode.trim()
        validateContact(cleanName, cleanCode)?.let { return ContactResult.Rejected(it) }
        val key = IdentityRules.contactKey(cleanCode)
        store.contactByKey(key)?.let { owner ->
            if (owner.contactId != contactId) {
                return ContactResult.Rejected("Kode ini sudah tersimpan untuk ${owner.name}.")
            }
        }
        store.inTransaction {
            store.updateContact(existing.copy(name = cleanName, friendCode = cleanCode, codeKey = key))
        }
        onChanged()
        return ContactResult.Ok
    }

    fun deleteContact(contactId: String) {
        store.inTransaction { store.deleteContact(contactId) }
        onChanged()
    }

    private fun validateContact(name: String, friendCode: String): String? = when {
        name.isEmpty() -> "Isi nama kontak dulu."
        friendCode.isEmpty() -> "Isi kode temannya dulu."
        name.length > IdentityRules.MAX_NAME_CHARS -> "Nama kontak maksimal 60 huruf."
        friendCode.length > IdentityRules.MAX_CODE_CHARS -> "Kode teman maksimal 64 huruf."
        else -> null
    }

    // ---------- kode cadangan ----------

    /** Kode cadangan perangkat ini: profil + seluruh kontak, urutan simpan. */
    fun exportCode(): String {
        val current = profile()
        return BackupCode.encode(
            BackupPayload(
                profileName = current.displayName,
                profileCreatedAtMs = current.createdAtMs,
                contacts = contacts().map { RoomContact(it.name, it.friendCode) },
            ),
        )
    }

    /**
     * Periksa kode tanpa menulis apa pun: hasil siap membawa hitungan
     * kontak baru vs yang sudah ada, supaya pengguna memutuskan sebelum
     * data apa pun berubah.
     */
    fun inspectImport(raw: String): ImportInspection =
        when (val result = BackupCode.decode(raw)) {
            is BackupCode.DecodeResult.Error -> ImportInspection.Rejected(result.kind)
            is BackupCode.DecodeResult.Ok -> {
                val merge = IdentityRules.mergeContacts(
                    existing = contacts().map { RoomContact(it.name, it.friendCode) },
                    incoming = result.payload.contacts,
                )
                ImportInspection.Ready(
                    payload = result.payload,
                    newContacts = merge.added.size,
                    existingContacts = merge.skipped.size,
                )
            }
        }

    /**
     * Terapkan muatan yang sudah diperiksa, dalam satu transaksi.
     * Nama profil hanya diganti bila [replaceProfile] benar; kontak
     * selalu digabungkan tanpa duplikat.
     */
    fun applyImport(payload: BackupPayload, replaceProfile: Boolean): ImportSummary {
        var summary: ImportSummary? = null
        store.inTransaction {
            if (replaceProfile) {
                store.saveProfile(LocalProfile(payload.profileName, payload.profileCreatedAtMs))
            }
            val merge = IdentityRules.mergeContacts(
                existing = store.contacts().map { RoomContact(it.name, it.friendCode) },
                incoming = payload.contacts,
            )
            var seq = store.maxContactSeq()
            for (contact in merge.added) {
                seq += 1
                store.insertContact(
                    RoomContactRow(
                        contactId = idGenerator(),
                        name = contact.name,
                        friendCode = contact.friendCode,
                        codeKey = IdentityRules.contactKey(contact.friendCode),
                        addedSeq = seq,
                    ),
                )
            }
            summary = ImportSummary(
                addedContacts = merge.added.size,
                skippedContacts = merge.skipped.size,
                profileReplaced = replaceProfile,
            )
        }
        onChanged()
        return summary!!
    }
}
