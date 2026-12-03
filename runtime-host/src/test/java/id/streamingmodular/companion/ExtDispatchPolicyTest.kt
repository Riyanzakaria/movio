package id.streamingmodular.companion

import id.streamingmodular.companion.ExtDispatchPolicy.Lane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kejenuhan yang diuji di sini adalah pola dok. 69: sesi embed serial
 *  di dalam loadLinks menahan kolam bersama sampai panggilan lain —
 *  termasuk fan-out Pencarian atas banyak provider — ditolak. */
class ExtDispatchPolicyTest {

    @Test
    fun loadLinksGetsItsOwnLane() {
        assertEquals(Lane.LINKS, ExtDispatchPolicy.laneFor(what = 2, method = "loadLinks"))
    }

    @Test
    fun catalogWorkNeverSharesTheLinksLane() {
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(2, "getMainPage"))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(2, "search"))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(2, "load"))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(1, null))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(3, null))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(4, null))
        assertEquals(Lane.CATALOG, ExtDispatchPolicy.laneFor(5, null))
    }

    @Test
    fun catalogQueueAbsorbsAFullProviderFanOut() {
        // Bangku dok. 66/69 memasang 17 provider kandidat sekaligus;
        // fan-out Pencarian melempar 17 panggilan bersamaan. Pekerja +
        // antrean lajur katalog harus menampung semuanya agar tidak ada
        // provider yang gugur hanya karena urutan dispatch.
        val fanOut = 17
        val capacity = ExtDispatchPolicy.workers(Lane.CATALOG) + ExtDispatchPolicy.queueCapacity(Lane.CATALOG)
        assertTrue("kapasitas lajur katalog $capacity harus >= fan-out $fanOut", capacity >= fanOut)
    }

    @Test
    fun linksLaneStaysBoundedSoSessionsCannotPileUpWithoutLimit() {
        val capacity = ExtDispatchPolicy.workers(Lane.LINKS) + ExtDispatchPolicy.queueCapacity(Lane.LINKS)
        assertTrue("resolusi tautan harus tetap terbatas, bukan antrean tak berujung", capacity in 2..8)
    }

    @Test
    fun saturationMessagesAreHumanAndLaneSpecific() {
        assertTrue(ExtDispatchPolicy.saturatedMessage(Lane.CATALOG).contains("coba lagi"))
        assertTrue(ExtDispatchPolicy.saturatedMessage(Lane.LINKS).contains("coba lagi"))
    }
}
