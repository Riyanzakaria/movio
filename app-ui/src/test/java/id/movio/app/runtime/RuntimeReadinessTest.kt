package id.movio.app.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeReadinessTest {

    @Test
    fun `tersambung berisi siap untuk semua varian`() {
        val state = RuntimeState.Connected(listOf("Satu"))
        assertTrue(runtimeReady(state, seedAvailable = true))
        assertTrue(runtimeReady(state, seedAvailable = false))
    }

    @Test
    fun `tersambung kosong hanya siap bila tidak ada pengisi registri`() {
        val state = RuntimeState.Connected(emptyList())
        assertFalse(runtimeReady(state, seedAvailable = true))
        assertTrue(runtimeReady(state, seedAvailable = false))
    }

    @Test
    fun `tidak tersambung tidak pernah siap`() {
        assertFalse(runtimeReady(RuntimeState.Unreachable("x"), seedAvailable = false))
        assertFalse(runtimeReady(RuntimeState.Loading, seedAvailable = false))
    }
}
