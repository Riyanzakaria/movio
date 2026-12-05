package id.movio.domain

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Batas muatan katalog: selalu berhingga, dan selalu lebih longgar dari
 * waktu yang dibutuhkan satu panggilan sah kelasnya — supaya muatan
 * lambat yang sah tidak dipotong, tetapi muatan yang menggantung selalu
 * diputus.
 */
class LoadDeadlineTest {

    @Test
    fun `semua batas berhingga dan masuk akal untuk ditunggu pengguna`() {
        for (ms in listOf(LoadDeadlines.HOME_MS, LoadDeadlines.SEARCH_MS, LoadDeadlines.DETAIL_MS)) {
            assertTrue("batas harus positif dan di bawah 3 menit: $ms", ms in 1..180_000)
        }
    }

    @Test
    fun `batas beranda dan cari melampaui anggaran dispatch katalog plus margin klien`() {
        val oneCatalogCall = DispatchBudgets.CATALOG_MS
        assertTrue(LoadDeadlines.HOME_MS > oneCatalogCall)
        assertTrue(LoadDeadlines.SEARCH_MS > oneCatalogCall)
    }

    @Test
    fun `batas detail melampaui anggaran dispatch load`() {
        assertTrue(LoadDeadlines.DETAIL_MS > DispatchBudgets.DETAIL_MS)
    }
}
