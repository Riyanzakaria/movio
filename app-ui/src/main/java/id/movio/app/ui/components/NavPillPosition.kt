package id.movio.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Perhitungan posisi pil navigasi bawah, sebagai fungsi murni supaya bisa
 * diuji tanpa perangkat.
 *
 * Pil harus duduk mepet ke bawah: tepat di atas bilah navigasi sistem —
 * stick gestur tipis pada navigasi gestur, bilah tombol yang lebih tinggi
 * pada navigasi 3 tombol — di semua ukuran layar. Karena itu jarak bawah
 * pil tidak pernah berupa tebakan dp tetap: jaraknya adalah inset bilah
 * navigasi yang dilaporkan perangkat itu sendiri, ditambah satu jarak
 * kecil tetap [GAP_ABOVE_NAV_BAR_DP]. Perangkat yang melaporkan inset
 * lebih besar (3 tombol) otomatis memberi ruang lebih besar; perangkat
 * gestur memberi ruang kecil; tidak ada angka yang diasumsikan dari satu
 * model HP tertentu.
 *
 * Ruang kosong di ujung daftar tab ([contentClearanceDp]) dihitung dari
 * rumus yang sama, supaya isi terakhir daftar tidak pernah tertutup pil —
 * termasuk saat inset perangkat besar, yang dulu membuat clearance tetap
 * 104dp kurang dari tinggi tumpukan pil sebenarnya.
 */
object NavPillPosition {

    /** Jarak kecil tetap antara tepi bawah pil dan tepi atas bilah navigasi sistem. */
    const val GAP_ABOVE_NAV_BAR_DP: Float = 6f

    /** Tinggi pil navigasi bawah. */
    const val PILL_HEIGHT_DP: Float = 64f

    /** Napas antara tepi atas pil dan isi terakhir daftar yang tergulir ke ujung. */
    const val CONTENT_BREATHING_DP: Float = 12f

    /** Tambahan tinggi tumpukan saat mini-player tampil di atas pil (cangkang ±58dp + jarak 10dp). */
    const val MINI_PLAYER_EXTRA_DP: Float = 68f

    /**
     * Jarak dari tepi bawah layar ke tepi bawah pil: inset bilah navigasi
     * perangkat + jarak kecil tetap. Inset negatif (tidak pernah dilaporkan
     * perangkat sehat) diperlakukan sebagai nol, bukan menggeser pil keluar layar.
     */
    fun bottomPaddingDp(navBarInsetBottomDp: Float): Float =
        navBarInsetBottomDp.coerceAtLeast(0f) + GAP_ABOVE_NAV_BAR_DP

    /**
     * Ruang kosong bawah yang harus disediakan daftar tab supaya isi
     * terakhirnya berhenti tepat di atas pil (plus napas), dihitung dari
     * inset perangkat yang sama dengan yang memosisikan pil.
     */
    fun contentClearanceDp(navBarInsetBottomDp: Float, hasMiniPlayer: Boolean): Float =
        bottomPaddingDp(navBarInsetBottomDp) +
            PILL_HEIGHT_DP +
            (if (hasMiniPlayer) MINI_PLAYER_EXTRA_DP else 0f) +
            CONTENT_BREATHING_DP
}

/** Inset bawah bilah navigasi perangkat saat ini, dalam dp. */
@Composable
fun navBarInsetBottomDp(): Float {
    val density = LocalDensity.current
    return with(density) { WindowInsets.navigationBars.getBottom(density).toDp().value }
}

/** Jarak bawah pil navigasi dari tepi layar, berbasis inset perangkat. */
@Composable
fun navPillBottomPadding(): Dp = NavPillPosition.bottomPaddingDp(navBarInsetBottomDp()).dp

/** Ruang kosong bawah daftar tab agar isinya tidak tertutup pil navigasi. */
@Composable
fun movioTabContentClearance(hasMiniPlayer: Boolean): Dp =
    NavPillPosition.contentClearanceDp(navBarInsetBottomDp(), hasMiniPlayer).dp
