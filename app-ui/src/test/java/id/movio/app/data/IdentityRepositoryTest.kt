package id.movio.app.data

import id.movio.domain.BackupCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityRepositoryTest {

    private var clockMs = 5_000L
    private var idCounter = 0

    private fun newRepo(store: IdentityStore = InMemoryIdentityStore()): IdentityRepository =
        IdentityRepository(
            store = store,
            clock = { clockMs },
            randomBelow = { 42 },
            idGenerator = { "kontak-${++idCounter}" },
        )

    @Test
    fun ensureCreatesExactlyOneProfile() {
        val repo = newRepo()
        val first = repo.profile()
        assertEquals("Penonton#142", first.displayName)
        assertEquals(5_000L, first.createdAtMs)
        clockMs = 9_999L
        val second = repo.profile()
        assertEquals(first, second)
    }

    @Test
    fun renameValidPersistsAndBlankIsRejectedKeepingOldName() {
        val repo = newRepo()
        repo.profile()
        assertNull(repo.rename("  Budi Santoso  "))
        assertEquals("Budi Santoso", repo.profile().displayName)
        assertEquals(5_000L, repo.profile().createdAtMs)
        assertEquals("Nama tidak boleh kosong.", repo.rename("   "))
        assertEquals("Budi Santoso", repo.profile().displayName)
    }

    @Test
    fun addContactValidations() {
        val repo = newRepo()
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Isi nama kontak dulu."),
            repo.addContact("  ", "KODE-1"),
        )
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Isi kode temannya dulu."),
            repo.addContact("Budi", " "),
        )
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Nama kontak maksimal 60 huruf."),
            repo.addContact("N".repeat(61), "KODE-1"),
        )
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Kode teman maksimal 64 huruf."),
            repo.addContact("Budi", "K".repeat(65)),
        )
        assertTrue(repo.contacts().isEmpty())
    }

    @Test
    fun addContactDuplicateRejectedNamingOwner() {
        val repo = newRepo()
        assertEquals(IdentityRepository.ContactResult.Ok, repo.addContact("Budi", "KODE-1"))
        val result = repo.addContact("Orang Lain", " kode-1 ")
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Kode ini sudah tersimpan untuk Budi."),
            result,
        )
        assertEquals(1, repo.contacts().size)
        assertEquals("Budi", repo.contacts().single().name)
    }

    @Test
    fun updateContactMovesCodeAndDedupesAgainstOthers() {
        val repo = newRepo()
        repo.addContact("Budi", "KODE-1")
        repo.addContact("Sari", "KODE-2")
        val budi = repo.contacts().first { it.name == "Budi" }
        val sari = repo.contacts().first { it.name == "Sari" }

        // Pindah ke kode bebas: berhasil, urutan simpan dipertahankan.
        assertEquals(
            IdentityRepository.ContactResult.Ok,
            repo.updateContact(budi.contactId, "Budi Baru", "KODE-9"),
        )
        val moved = repo.contacts().first { it.contactId == budi.contactId }
        assertEquals("Budi Baru", moved.name)
        assertEquals("KODE-9", moved.friendCode)
        assertEquals(budi.addedSeq, moved.addedSeq)

        // Kode milik kontak lain: ditolak menyebut pemiliknya.
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Kode ini sudah tersimpan untuk Sari."),
            repo.updateContact(budi.contactId, "Budi Baru", "kode-2"),
        )

        // Kode sendiri dengan ejaan lain: bukan duplikat.
        assertEquals(
            IdentityRepository.ContactResult.Ok,
            repo.updateContact(sari.contactId, "Sari", " kode-2 "),
        )

        // Id yang sudah tidak ada.
        assertEquals(
            IdentityRepository.ContactResult.Rejected("Kontak ini sudah tidak ada."),
            repo.updateContact("tidak-ada", "X", "KODE-X"),
        )
    }

    @Test
    fun deleteContactRemoves() {
        val repo = newRepo()
        repo.addContact("Budi", "KODE-1")
        val id = repo.contacts().single().contactId
        repo.deleteContact(id)
        assertTrue(repo.contacts().isEmpty())
    }

    @Test
    fun exportInspectApplyMergesIntoSecondRepository() {
        val source = newRepo()
        source.rename("Riyan")
        source.addContact("Budi", "KODE-1")
        source.addContact("Sari", "KODE-2")
        val code = source.exportCode()

        val target = newRepo()
        target.rename("Perangkat Kedua")
        target.addContact("Budi Versi Lain", "kode-1")

        val inspection = target.inspectImport(code)
        assertTrue(inspection is IdentityRepository.ImportInspection.Ready)
        inspection as IdentityRepository.ImportInspection.Ready
        assertEquals("Riyan", inspection.payload.profileName)
        assertEquals(1, inspection.newContacts)
        assertEquals(1, inspection.existingContacts)
        // Periksa tidak menulis apa pun.
        assertEquals(1, target.contacts().size)

        val summary = target.applyImport(inspection.payload, replaceProfile = false)
        assertEquals(1, summary.addedContacts)
        assertEquals(1, summary.skippedContacts)
        assertEquals(false, summary.profileReplaced)
        // Gabungkan: nama perangkat kedua dipertahankan, kontak tergabung.
        assertEquals("Perangkat Kedua", target.profile().displayName)
        assertEquals(
            listOf("Budi Versi Lain" to "kode-1", "Sari" to "KODE-2"),
            target.contacts().map { it.name to it.friendCode },
        )
    }

    @Test
    fun applyTwiceIsIdempotent() {
        val source = newRepo()
        source.addContact("Budi", "KODE-1")
        source.addContact("Sari", "KODE-2")
        val payload = (source.inspectImport(source.exportCode()) as IdentityRepository.ImportInspection.Ready).payload

        val target = newRepo()
        target.applyImport(payload, replaceProfile = false)
        val afterFirst = target.contacts()
        val second = target.applyImport(payload, replaceProfile = false)
        assertEquals(0, second.addedContacts)
        assertEquals(2, second.skippedContacts)
        assertEquals(afterFirst, target.contacts())
    }

    @Test
    fun replaceProfileReplacesNameAndCreatedAt() {
        val source = newRepo()
        source.profile()
        source.rename("Nama Sumber")

        val target = newRepo()
        clockMs = 77_000L
        val targetProfile = target.profile()
        assertEquals(77_000L, targetProfile.createdAtMs)

        val payload = (source.inspectImport(source.exportCode()) as IdentityRepository.ImportInspection.Ready).payload
        val summary = target.applyImport(payload, replaceProfile = true)
        assertTrue(summary.profileReplaced)
        assertEquals("Nama Sumber", target.profile().displayName)
        assertEquals(5_000L, target.profile().createdAtMs)
    }

    @Test
    fun damagedCodeInspectionRejectedAndStateUntouched() {
        val repo = newRepo()
        repo.rename("Tetap")
        repo.addContact("Budi", "KODE-1")
        val profileBefore = repo.profile()
        val contactsBefore = repo.contacts()

        val random = repo.inspectImport("ini bukan kode sama sekali")
        assertTrue(random is IdentityRepository.ImportInspection.Rejected)
        assertEquals(
            BackupCode.Kind.NOT_A_CODE,
            (random as IdentityRepository.ImportInspection.Rejected).kind,
        )

        val good = repo.exportCode()
        val mid = good.length / 2
        val flipped = good.substring(0, mid) + (if (good[mid] == 'A') 'B' else 'A') + good.substring(mid + 1)
        val corrupted = repo.inspectImport(flipped)
        assertTrue(corrupted is IdentityRepository.ImportInspection.Rejected)

        assertEquals(profileBefore, repo.profile())
        assertEquals(contactsBefore, repo.contacts())
    }

    @Test
    fun exportedContactsRecoverExactlyInOrder() {
        val source = newRepo()
        source.addContact("Budi", "KODE-1")
        source.addContact("Sari Wulandari", "kode sari 2")
        source.addContact("Teman % Tab\tBaru", "KODE-3")
        val expected = source.contacts().map { it.name to it.friendCode }

        val target = newRepo()
        val inspection = target.inspectImport(source.exportCode())
        assertTrue(inspection is IdentityRepository.ImportInspection.Ready)
        target.applyImport(
            (inspection as IdentityRepository.ImportInspection.Ready).payload,
            replaceProfile = true,
        )
        assertEquals(expected, target.contacts().map { it.name to it.friendCode })
        assertEquals(source.profile(), target.profile())
    }
}
