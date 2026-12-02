package id.movio.app.data

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import id.movio.domain.HomeChipSelection
import id.movio.domain.HomeRailData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keadaan Beranda sebagaimana ditampilkan: memuat, terisi, atau gagal. */
sealed interface HomeUi {
    data object Loading : HomeUi
    data class Ready(val outcome: HomeOutcome, val languages: List<String>) : HomeUi
    data class Failed(val reason: String) : HomeUi
}

/** Keadaan Cari: diam (riwayat + peringkat), memuat, terisi, atau gagal. */
sealed interface SearchUi {
    data object Idle : SearchUi
    data object Loading : SearchUi
    data class Ready(val outcome: SearchOutcome) : SearchUi
    data class Failed(val reason: String) : SearchUi
}

/**
 * Pemegang keadaan Beranda dan Cari di tingkat aplikasi.
 *
 * Dibuat untuk apa: isi dan posisi gulir dua tab utama harus bertahan
 * saat pengguna berpindah tab dan kembali. Logikanya bagaimana: keadaan
 * yang dulu hidup di ingatan layar — yang ikut dibuang setiap kali
 * destinasi keluar dari komposisi — kini dipegang di sini, di luar
 * layar mana pun; layar hanya membaca dan menuliskannya. Gulir disimpan
 * sebagai objek keadaan daftar itu sendiri (indeks + offset), jadi
 * memulihkannya bukan menggambar ulang dari tebakan. Hasil yang
 * dilayaninya apa: kembali ke Beranda atau Cari menampilkan keadaan
 * terakhir seketika, persis seperti ditinggalkan.
 */
object TabStateStore {

    // --- Beranda ---

    val homeUiState = mutableStateOf<HomeUi>(HomeUi.Loading)

    /** Waktu (elapsedRealtime) muatan Beranda terakhir yang berhasil. */
    var homeLoadedAtMs: Long = 0L

    /** Nilai saklar dewasa yang berlaku saat muatan terakhir berhasil. */
    var homeAdultAtLoad: Boolean? = null

    val homeListState = LazyListState()

    val homeChipState = mutableStateOf(HomeChipSelection.ALL)

    val homeActiveGenreState = mutableStateOf<String?>(null)

    val homeTmdbHintsState = mutableStateOf<Map<String, CatalogTmdbHint>>(emptyMap())

    val homeSnapshotDiffState = mutableStateOf(CatalogSnapshotStore.SnapshotDiff(false, emptySet()))

    private val railStates = mutableMapOf<String, LazyListState>()

    /** Keadaan gulir horizontal satu rel, dikunci provider + nama seksi. */
    fun railListState(providerId: String, section: String): LazyListState =
        railStates.getOrPut("$providerId|$section") { LazyListState() }

    private val _homeScrollTopRequests = MutableStateFlow(0)

    /** Naik setiap kali tab Beranda yang sedang aktif diketuk ulang. */
    val homeScrollTopRequests: StateFlow<Int> = _homeScrollTopRequests.asStateFlow()

    /** Nilai sinyal Beranda yang sudah ditangani layarnya. Sinyal adalah
     *  kejadian sekali pakai: tanpa penanda ini, nilai terakhir akan
     *  terbaca ulang sebagai perintah baru setiap layar terbentuk lagi. */
    var homeScrollTopHandled: Int = 0

    fun requestHomeScrollTop() {
        _homeScrollTopRequests.value += 1
    }

    // --- Cari ---

    val searchQueryState = mutableStateOf("")

    val searchUiState = mutableStateOf<SearchUi>(SearchUi.Idle)

    val searchLanguagesState = mutableStateOf<List<String>>(emptyList())

    val searchFirstRailState = mutableStateOf<HomeRailData?>(null)

    /** Pemicu muat ulang tegas dari layar Cari (tombol Coba lagi). */
    val searchKeyState = mutableIntStateOf(0)

    /** Kueri terakhir yang selesai dimuat beserta nilai searchKey saat itu. */
    var lastCompletedQuery: String? = null
    var servedSearchKey: Int = -1

    val searchGridState = LazyGridState()
    val searchIdleListState = LazyListState()
    val searchSelectedGenreState = mutableStateOf<String?>(null)
    val searchCategoryChipState = mutableStateOf(HomeChipSelection.ALL)

    private val _searchScrollTopRequests = MutableStateFlow(0)

    /** Naik setiap kali tab Cari yang sedang aktif diketuk ulang. */
    val searchScrollTopRequests: StateFlow<Int> = _searchScrollTopRequests.asStateFlow()

    /** Nilai sinyal Cari yang sudah ditangani layarnya. */
    var searchScrollTopHandled: Int = 0

    fun requestSearchScrollTop() {
        _searchScrollTopRequests.value += 1
    }
}
