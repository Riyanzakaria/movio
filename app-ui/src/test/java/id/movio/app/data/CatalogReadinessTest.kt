package id.movio.app.data

import id.movio.companionclient.CompanionNotConnectedException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogReadinessTest {

    @Test
    fun `putus sambungan runtime adalah belum siap`() {
        assertTrue(CatalogReadiness.isRuntimeNotReady(CompanionNotConnectedException("x")))
    }

    @Test
    fun `proses pendamping belum terikat adalah belum siap`() {
        assertTrue(CatalogReadiness.isRuntimeNotReady(CompanionCallException("EXT_UNAVAILABLE", "x")))
        assertTrue(CatalogReadiness.isRuntimeNotReady(CompanionCallException("EXT_TIMEOUT", "x")))
    }

    @Test
    fun `kegagalan katalog lain bukan belum siap`() {
        assertFalse(CatalogReadiness.isRuntimeNotReady(CompanionCallException("EMPTY_DETAIL", "x")))
        assertFalse(CatalogReadiness.isRuntimeNotReady(CompanionCallException("LOAD_TIMEOUT", "x")))
        assertFalse(CatalogReadiness.isRuntimeNotReady(IllegalStateException("x")))
    }

    @Test
    fun `beranda kosong dari registri bench adalah belum siap`() {
        val empty = HomeOutcome(emptyList(), emptyList(), noProviders = true)
        assertTrue(CatalogReadiness.homeResultNotReady(empty, seedAvailable = true))
        assertFalse(CatalogReadiness.homeResultNotReady(empty, seedAvailable = false))
    }

    @Test
    fun `beranda semua gagal karena runtime belum terhubung adalah belum siap`() {
        val outcome = HomeOutcome(
            rails = emptyList(),
            failures = listOf(
                ProviderFailure("Satu", "Runtime belum terhubung. Tunggu sebentar, lalu coba lagi."),
            ),
            noProviders = false,
        )
        assertTrue(CatalogReadiness.homeResultNotReady(outcome, seedAvailable = true))
    }

    @Test
    fun `beranda semua gagal karena sumber tidak menjawab bukan belum siap`() {
        val outcome = HomeOutcome(
            rails = emptyList(),
            failures = listOf(ProviderFailure("Satu", "Sumber tidak menjawab. Coba lagi nanti.")),
            noProviders = false,
        )
        assertFalse(CatalogReadiness.homeResultNotReady(outcome, seedAvailable = true))
    }

    @Test
    fun `cari kosong dari registri bench adalah belum siap`() {
        val empty = SearchOutcome(emptyList(), emptyList(), noProviders = true)
        assertTrue(CatalogReadiness.searchResultNotReady(empty, seedAvailable = true))
        assertFalse(CatalogReadiness.searchResultNotReady(empty, seedAvailable = false))
    }
}
