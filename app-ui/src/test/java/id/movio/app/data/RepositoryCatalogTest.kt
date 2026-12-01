package id.movio.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Normalisasi alamat tempelan + penurunan id repository yang stabil. */
class RepositoryCatalogTest {

    @Test
    fun fullUrlPassesThroughTrimmed() {
        assertEquals(
            "https://contoh.id/repo.json",
            RepositoryCatalog.normalizeInputUrl("  https://contoh.id/repo.json  "),
        )
    }

    @Test
    fun bareDomainGetsHttps() {
        assertEquals(
            "https://contoh.id/repo.json",
            RepositoryCatalog.normalizeInputUrl("contoh.id/repo.json"),
        )
    }

    @Test
    fun trailingSlashIsRemoved() {
        assertEquals(
            "https://contoh.id/repo",
            RepositoryCatalog.normalizeInputUrl("https://contoh.id/repo/"),
        )
    }

    @Test
    fun garbageIsRejected() {
        assertNull(RepositoryCatalog.normalizeInputUrl(""))
        assertNull(RepositoryCatalog.normalizeInputUrl("bukan alamat"))
        assertNull(RepositoryCatalog.normalizeInputUrl("repo"))
    }

    @Test
    fun repoIdIsStableAndDropsFileSuffix() {
        val a = RepositoryCatalog.deriveRepoId("https://raw.githubusercontent.com/TeKuma25/IndoStream/builds/repo.json")
        val b = RepositoryCatalog.deriveRepoId("https://raw.githubusercontent.com/TeKuma25/IndoStream/builds/repo.json")
        assertEquals(a, b)
        assertEquals("raw-githubusercontent-com-tekuma25-indostream-builds", a)
    }

    @Test
    fun statusLabelsAreHuman() {
        assertEquals("Baik", RepositoryCatalog.statusLabel(1))
        assertEquals("Sedang turun", RepositoryCatalog.statusLabel(0))
        assertEquals("Beta", RepositoryCatalog.statusLabel(3))
    }
}
