@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package id.movio.app

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogRuntime
import id.movio.app.data.ImportCodeLaunchStore
import id.movio.app.data.LibraryDatabase
import id.movio.app.data.LibraryRuntime
import id.movio.app.data.TabStateStore
import id.movio.app.player.DetailLaunchSnapshot
import id.movio.app.player.DetailLaunchStore
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.player.PlayerSession
import id.movio.app.ui.components.BookmarkIcon
import id.movio.app.ui.components.HomeIcon
import id.movio.app.ui.components.LayersIcon
import id.movio.app.ui.components.LocalAnimatedVisibilityScope
import id.movio.app.ui.components.LocalSharedTransitionScope
import id.movio.app.ui.components.MiniPlayerShell
import id.movio.app.ui.components.movioReducedMotion
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.screens.BerandaScreen
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.screens.CariScreen
import id.movio.app.ui.screens.DetailScreen
import id.movio.app.ui.screens.ImporKodeScreen
import id.movio.app.ui.screens.KodeCadanganScreen
import id.movio.app.ui.screens.KoleksiScreen
import id.movio.app.ui.screens.LogInsidenScreen
import id.movio.app.ui.screens.PengaturanScreen
import id.movio.app.ui.screens.ProfilScreen
import id.movio.app.ui.screens.TemanRoomScreen
import id.movio.app.ui.screens.PlayerScreen
import id.movio.app.ui.screens.ProviderDetailScreen
import id.movio.app.ui.screens.ProviderScreen
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.EpisodeMatcher
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.HistoryRow
import id.movio.domain.SourceTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Empat tujuan bilah bawah. */
private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Beranda("beranda", "Beranda", HomeIcon),
    Cari("cari", "Cari", SearchIcon),
    Koleksi("koleksi", "Koleksi", BookmarkIcon),
    Provider("provider", "Provider", LayersIcon),
}

private const val ROUTE_PENGATURAN = "pengaturan"
private const val ROUTE_PROFIL = "profil"
private const val ROUTE_KODE_CADANGAN = "kode-cadangan"
private const val ROUTE_IMPOR_KODE = "impor-kode"
private const val ROUTE_TEMAN_ROOM = "teman-room"
private const val ROUTE_LOG_INSIDEN = "log-insiden"
private const val ROUTE_PLAYER = "player"
private const val ROUTE_PROVIDER_DETAIL = "provider-detail/{providerId}"
private const val ROUTE_DETAIL = "detail/{providerId}/{url}/{title}/{poster}"

@Composable
fun MovioApp() {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Destination.Beranda.route
    val scope = rememberCoroutineScope()

    // Keadaan filter Beranda & Cari dipakai bersama dan bertahan antar sesi.
    var filter by remember { mutableStateOf(AppSettings.filter(context)) }
    fun updateFilter(next: CatalogFilterState) {
        filter = next
        AppSettings.saveFilter(context, next)
        AppSettings.setShowAdult(context, next.showAdult)
    }

    fun goTo(route: String) {
        if (route == Destination.Beranda.route) {
            // Ikon Beranda selalu membawa pulang ke akar Beranda. Layar
            // yang menumpuk di atasnya (Detail, Pengaturan) dibuang —
            // tanpa ini, restoreState memulihkan Detail lama dan ketuk
            // Beranda terasa tidak berefek.
            if (navController.popBackStack(Destination.Beranda.route, false)) return
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openTitle(providerId: String, url: String, title: String, posterUrl: String?) {
        navController.navigate(
            "detail/${Uri.encode(providerId)}/${Uri.encode(url)}/${Uri.encode(title)}/${Uri.encode(posterUrl ?: "")}",
        )
    }

    // Putar langsung dari hero Beranda: muat detail di belakang layar,
    // bangun permintaan putar, lalu buka pemutar. Bila pemuatan gagal,
    // pengguna dibawa ke Detail — di sana kegagalannya terlihat jelas
    // beserta jalan keluarnya, bukan berhenti diam di Beranda.
    fun playTitle(item: SourceTitle) {
        scope.launch {
            try {
                val repo = CatalogRuntime.repository(context)
                val detail = repo.loadDetail(item.providerId, item.url)
                val data = detail.dataUrl ?: detail.episodes.firstOrNull()?.data
                if (data == null) {
                    openTitle(item.providerId, item.url, item.name, item.posterUrl)
                    return@launch
                }
                val siblings = repo.siblingsOf(item.providerId, item.url)
                val providerName = siblings.firstOrNull { it.providerId == item.providerId }?.providerName
                    ?: repo.providersInfo().firstOrNull { it.id == item.providerId }?.name
                    ?: item.providerId
                PlayerSession.request = PlayerRequestFactory.build(
                    detail = detail,
                    providerId = item.providerId,
                    providerName = providerName,
                    data = data,
                    siblings = siblings,
                    posterUrl = item.posterUrl,
                    detailUrl = item.url,
                )
                PlayerSession.fixture = null
                navController.navigate(ROUTE_PLAYER)
            } catch (e: Exception) {
                openTitle(item.providerId, item.url, item.name, item.posterUrl)
            }
        }
    }

    // Jalur uji fixture: extra debug "playUrl" langsung membuka pemutar.
    LaunchedEffect(Unit) {
        if (PlayerSession.fixture != null) {
            navController.navigate(ROUTE_PLAYER)
        }
    }

    // Jalur uji impor: extra debug "backupCode" membuka layar Impor Kode
    // dengan bidang tempel yang sudah terisi dari simpanan serah-terima.
    LaunchedEffect(Unit) {
        if (ImportCodeLaunchStore.pending != null) {
            navController.navigate(ROUTE_IMPOR_KODE)
        }
    }

    // Perpustakaan lokal dipanaskan di mulai dingin; pemberitahuan
    // pemulihan basis data (bila ada) disampaikan sekali lewat dialog.
    var libraryNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        LibraryRuntime.warmUp(context)
        libraryNotice = withContext(Dispatchers.IO) {
            runCatching { LibraryRuntime.repository(context) }
            LibraryRuntime.pendingNotice(context)
        }
    }

    // Putar dari rel Lanjutkan / tab Riwayat: episode dicocokkan lewat
    // nomor hasil normalisasi di sumber yang aktif; sumber tidak aktif
    // atau episode tidak ditemukan membawa pengguna ke Detail judul itu
    // (keadaan sumber nonaktif di sana menjelaskan + memberi jalan).
    fun playFromHistory(row: HistoryRow) {
        fun openDetailFromRow() {
            DetailLaunchStore.pending = DetailLaunchSnapshot(
                titleKey = row.titleKey,
                titleName = row.titleName,
                kind = row.kind,
                year = row.year,
                posterUrl = row.posterUrl,
                providerId = row.providerId,
                titleUrl = row.titleUrl,
            )
            openTitle(row.providerId, row.titleUrl ?: "", row.titleName, row.posterUrl)
        }
        scope.launch {
            try {
                val repo = CatalogRuntime.repository(context)
                val group = repo.groupFor(row.titleKey) ?: repo.groupByName(row.titleName)
                val source = group?.sources?.firstOrNull { it.providerId == row.providerId }
                    ?: group?.sources?.firstOrNull()
                if (group == null || source == null) {
                    openDetailFromRow()
                    return@launch
                }
                val detail = repo.loadDetail(source.providerId, source.url)
                val numbers = detail.episodes.mapIndexed { index, ep ->
                    EpisodeNormalizer.display(detail.name, ep, index + 1).number
                }
                val matched = EpisodeMatcher.matchIndex(row.episodeNumber, row.episodeIndex, numbers)
                val data = when {
                    matched >= 0 -> detail.episodes[matched].data
                    detail.episodes.isEmpty() -> detail.dataUrl
                    else -> null
                }
                if (data == null) {
                    openDetailFromRow()
                    return@launch
                }
                val siblings = repo.siblingsOf(source.providerId, source.url)
                val providerName = siblings.firstOrNull { it.providerId == source.providerId }?.providerName
                    ?: repo.providersInfo().firstOrNull { it.id == source.providerId }?.name
                    ?: source.providerId
                PlayerSession.request = PlayerRequestFactory.build(
                    detail = detail,
                    providerId = source.providerId,
                    providerName = providerName,
                    data = data,
                    siblings = siblings,
                    posterUrl = group.primary.posterUrl ?: row.posterUrl,
                    detailUrl = source.url,
                )
                PlayerSession.fixture = null
                navController.navigate(ROUTE_PLAYER)
            } catch (e: Exception) {
                openDetailFromRow()
            }
        }
    }

    libraryNotice?.let { notice ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                LibraryRuntime.clearNotice(context)
                libraryNotice = null
            },
            text = {
                Text(
                    text = if (notice == LibraryDatabase.NOTICE_RESTORED_FROM_BACKUP) {
                        "Sebagian data koleksimu dipulihkan dari cadangan terakhir. " +
                            "Beberapa perubahan terbaru mungkin tidak ikut pulih."
                    } else {
                        "Koleksi dan riwayatmu dimulai dari kosong karena data sebelumnya tidak bisa dipulihkan."
                    },
                    style = MovioType.Body,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        LibraryRuntime.clearNotice(context)
                        libraryNotice = null
                    },
                ) {
                    Text(text = "Mengerti", style = MovioType.Label, color = MovioColors.Accent)
                }
            },
        )
    }

    Scaffold(
        containerColor = MovioColors.Bg,
        bottomBar = {
            if (currentRoute == ROUTE_PLAYER) return@Scaffold
            Column {
                PlayerSession.sessionTitle?.let { sessionTitle ->
                    MiniPlayerShell(
                        title = sessionTitle,
                        onOpen = { navController.navigate(ROUTE_PLAYER) },
                        onClose = { PlayerSession.closeSession() },
                    )
                }
                NavigationBar(containerColor = MovioColors.Surface) {
                    for (dest in Destination.entries) {
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                // Ketuk ulang tab yang sedang aktif bukan
                                // navigasi: Beranda dan Cari menggulir ke
                                // atas tanpa menyegarkan apa pun.
                                if (selected) {
                                    when (dest) {
                                        Destination.Beranda -> TabStateStore.requestHomeScrollTop()
                                        Destination.Cari -> TabStateStore.requestSearchScrollTop()
                                        else -> goTo(dest.route)
                                    }
                                } else {
                                    goTo(dest.route)
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = {
                                Text(
                                    text = dest.label,
                                    style = MovioType.Label,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MovioColors.Accent,
                                selectedTextColor = MovioColors.Accent,
                                unselectedIconColor = MovioColors.TextSecondary,
                                unselectedTextColor = MovioColors.TextSecondary,
                                indicatorColor = Color.Transparent,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Transisi antar tab: pudar singkat dengan kurva & durasi token
        // gerak. Beranda/Detail/Pemutar tidak diberi transisi di sini —
        // transisi elemen bersama poster di jalur itu yang memimpin.
        val reduceMotion = movioReducedMotion()
        val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
            if (reduceMotion) EnterTransition.None
            else fadeIn(tween(durationMillis = MovioMotion.EntranceMs, easing = MovioMotion.EasingStandard))
        }
        val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
            if (reduceMotion) ExitTransition.None
            else fadeOut(tween(durationMillis = MovioMotion.EntranceMs, easing = MovioMotion.EasingStandard))
        }
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = Destination.Beranda.route,
                    modifier = Modifier.padding(padding),
                ) {
                    composable(Destination.Beranda.route) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            BerandaScreen(
                                filter = filter,
                                onFilterChange = ::updateFilter,
                                onOpenTitle = { openTitle(it.providerId, it.url, it.name, it.posterUrl) },
                                onOpenSettings = { navController.navigate(ROUTE_PENGATURAN) },
                                onOpenProvider = { goTo(Destination.Provider.route) },
                                onOpenSearch = { goTo(Destination.Cari.route) },
                                onPlayTitle = { playTitle(it) },
                                onContinueClick = { playFromHistory(it) },
                                onOpenProfile = { navController.navigate(ROUTE_PROFIL) },
                            )
                        }
                    }
                    composable(
                        Destination.Cari.route,
                        enterTransition = tabEnter,
                        exitTransition = tabExit,
                        popEnterTransition = tabEnter,
                        popExitTransition = tabExit,
                    ) {
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            CariScreen(
                                filter = filter,
                                onFilterChange = ::updateFilter,
                                onOpenTitle = {
                                    openTitle(it.primary.providerId, it.primary.url, it.primary.name, it.primary.posterUrl)
                                },
                                onOpenProvider = { goTo(Destination.Provider.route) },
                            )
                        }
                    }
                    composable(
                        Destination.Koleksi.route,
                        enterTransition = tabEnter,
                        exitTransition = tabExit,
                        popEnterTransition = tabEnter,
                        popExitTransition = tabExit,
                    ) {
                        KoleksiScreen(
                            showAdult = filter.showAdult,
                            onOpenBeranda = { goTo(Destination.Beranda.route) },
                            onOpenTitle = { snapshot ->
                                DetailLaunchStore.pending = snapshot
                                openTitle(
                                    snapshot.providerId ?: "",
                                    snapshot.titleUrl ?: "",
                                    snapshot.titleName,
                                    snapshot.posterUrl,
                                )
                            },
                            onContinueClick = { playFromHistory(it) },
                        )
                    }
                    composable(
                        Destination.Provider.route,
                        enterTransition = tabEnter,
                        exitTransition = tabExit,
                        popEnterTransition = tabEnter,
                        popExitTransition = tabExit,
                    ) {
                        ProviderScreen(
                            onOpenBeranda = { goTo(Destination.Beranda.route) },
                            onOpenProvider = { providerId ->
                                navController.navigate(
                                    "provider-detail/${Uri.encode(providerId)}",
                                )
                            },
                        )
                    }
                    composable(
                        ROUTE_PROVIDER_DETAIL,
                        arguments = listOf(
                            navArgument("providerId") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        ProviderDetailScreen(
                            providerId = entry.arguments?.getString("providerId") ?: "",
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ROUTE_PENGATURAN) {
                        PengaturanScreen(
                            filter = filter,
                            onFilterChange = ::updateFilter,
                            onBack = { navController.popBackStack() },
                            onOpenExport = { navController.navigate(ROUTE_KODE_CADANGAN) },
                            onOpenImport = { navController.navigate(ROUTE_IMPOR_KODE) },
                            onOpenIncidentLog = { navController.navigate(ROUTE_LOG_INSIDEN) },
                        )
                    }
                    composable(ROUTE_LOG_INSIDEN) {
                        LogInsidenScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ROUTE_PROFIL) {
                        ProfilScreen(
                            onBack = { navController.popBackStack() },
                            onOpenKodeCadangan = { navController.navigate(ROUTE_KODE_CADANGAN) },
                            onOpenTemanRoom = { navController.navigate(ROUTE_TEMAN_ROOM) },
                            onOpenPengaturan = { navController.navigate(ROUTE_PENGATURAN) },
                        )
                    }
                    composable(ROUTE_KODE_CADANGAN) {
                        KodeCadanganScreen(
                            onBack = { navController.popBackStack() },
                            onOpenImpor = { navController.navigate(ROUTE_IMPOR_KODE) },
                        )
                    }
                    composable(ROUTE_IMPOR_KODE) {
                        ImporKodeScreen(
                            onBack = { navController.popBackStack() },
                            onOpenProfil = {
                                navController.popBackStack()
                                navController.navigate(ROUTE_PROFIL) { launchSingleTop = true }
                            },
                        )
                    }
                    composable(ROUTE_TEMAN_ROOM) {
                        TemanRoomScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        ROUTE_DETAIL,
                        arguments = listOf(
                            navArgument("providerId") { type = NavType.StringType },
                            navArgument("url") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType },
                            navArgument("poster") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                            DetailScreen(
                                providerId = entry.arguments?.getString("providerId") ?: "",
                                url = entry.arguments?.getString("url") ?: "",
                                title = entry.arguments?.getString("title") ?: "",
                                posterUrl = entry.arguments?.getString("poster")?.ifEmpty { null },
                                onBack = { navController.popBackStack() },
                                onPlay = { request ->
                                    PlayerSession.request = request
                                    PlayerSession.fixture = null
                                    navController.navigate(ROUTE_PLAYER)
                                },
                            )
                        }
                    }
                    composable(ROUTE_PLAYER) {
                        PlayerScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
