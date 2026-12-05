package id.movio.app.data

import id.movio.domain.TitleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Regresi temuan uji migrasi: pembaca riwayat/daftar pantau dulu memakai
 * valueOf tanpa jalur aman, jadi satu baris berjenis tak dikenal membuat
 * aplikasi berhenti. Parse kini mengembalikan null untuk nama asing dan
 * pembaca baris melewatinya; nama sah tidak berubah tafsirnya.
 */
class TitleKindParseTest {

    @Test
    fun everyKnownKindParsesToItself() {
        for (kind in TitleKind.entries) {
            assertEquals(kind, parseTitleKindOrNull(kind.name))
        }
    }

    @Test
    fun unknownNamesReturnNullInsteadOfThrowing() {
        assertNull(parseTitleKindOrNull("anime")) // huruf kecil: asing bagi penyimpanan
        assertNull(parseTitleKindOrNull("DOKUMENTER"))
        assertNull(parseTitleKindOrNull(""))
        assertNull(parseTitleKindOrNull(" MOVIE"))
    }

    @Test
    fun nullReturnsNull() {
        assertNull(parseTitleKindOrNull(null))
    }
}
