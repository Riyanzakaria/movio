package id.movio.app.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import id.movio.domain.LocalProfile

/**
 * Implementasi SQLite dari [IdentityStore], di atas basis data yang
 * sama dengan perpustakaan. SQL hanya hidup di berkas ini.
 */
class SqliteIdentityStore(private val db: SQLiteDatabase) : IdentityStore {

    init {
        LibrarySchema.ensureColumns(db)
    }

    override fun <T> inTransaction(block: () -> T): T {
        db.beginTransaction()
        try {
            val result = block()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    override fun profile(): LocalProfile? =
        db.rawQuery(
            "SELECT display_name, created_at FROM local_profile WHERE id = ?",
            arrayOf(PROFILE_ID.toString()),
        ).use { c -> if (c.moveToFirst()) LocalProfile(c.getString(0), c.getLong(1)) else null }

    override fun saveProfile(profile: LocalProfile) {
        val values = ContentValues().apply {
            put("id", PROFILE_ID)
            put("display_name", profile.displayName)
            put("created_at", profile.createdAtMs)
        }
        db.insertWithOnConflict("local_profile", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun contacts(): List<RoomContactRow> =
        db.rawQuery(
            "SELECT contact_id, name, friend_code, code_key, added_seq FROM room_contacts ORDER BY added_seq ASC",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(RoomContactRow(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
                }
            }
        }

    override fun contactByKey(codeKey: String): RoomContactRow? =
        db.rawQuery(
            "SELECT contact_id, name, friend_code, code_key, added_seq FROM room_contacts WHERE code_key = ?",
            arrayOf(codeKey),
        ).use { c ->
            if (c.moveToFirst()) {
                RoomContactRow(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
            } else {
                null
            }
        }

    override fun insertContact(row: RoomContactRow) {
        // insertOrThrow: pelanggaran UNIQUE code_key harus melempar,
        // bukan diam-diam mengganti baris milik kontak lain.
        db.insertOrThrow("room_contacts", null, row.toValues())
    }

    override fun updateContact(row: RoomContactRow) {
        db.update("room_contacts", row.toValues(), "contact_id = ?", arrayOf(row.contactId))
    }

    override fun deleteContact(contactId: String) {
        db.delete("room_contacts", "contact_id = ?", arrayOf(contactId))
    }

    override fun maxContactSeq(): Long =
        db.rawQuery("SELECT COALESCE(MAX(added_seq), 0) FROM room_contacts", null)
            .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    private fun RoomContactRow.toValues(): ContentValues = ContentValues().apply {
        put("contact_id", contactId)
        put("name", name)
        put("friend_code", friendCode)
        put("code_key", codeKey)
        put("added_seq", addedSeq)
    }

    companion object {
        /** Profil lokal tepat satu baris, selalu id ini. */
        private const val PROFILE_ID = 1
    }
}
