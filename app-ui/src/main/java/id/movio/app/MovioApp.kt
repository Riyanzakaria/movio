package id.movio.app

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import id.movio.app.data.TmdbRepository
import id.movio.app.player.DetailLaunchSnapshot
import id.movio.app.player.DetailLaunchStore
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.player.PlayerSession
import id.movio.app.ui.components.BookmarkFilledIcon
import id.movio.app.ui.components.BookmarkIcon
import id.movio.app.ui.components.HomeFilledIcon
import id.movio.app.ui.components.HomeIcon
import id.movio.app.ui.components.LayersIcon
import id.movio.app.ui.components.MiniPlayerShell
import id.movio.app.ui.components.SapuanDialog
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.components.movioPressScale
import id.movio.app.ui.components.navPillBottomPadding
import id.movio.app.ui.components.movioReducedMotion
import id.movio.app.ui.screens.BerandaScreen
import id.movio.app.ui.screens.CariScreen
import id.movio.app.ui.screens.DetailScreen
import id.movio.app.ui.screens.ImporKodeScreen
import id.movio.app.ui.screens.KodeCadanganScreen
import id.movio.app.ui.screens.KoleksiScreen
import id.movio.app.ui.screens.LogInsidenScreen
import id.movio.app.ui.screens.PengaturanScreen
import id.movio.app.ui.screens.PlayerScreen
import id.movio.app.ui.screens.ProfilScreen
import id.movio.app.ui.screens.ProviderDetailScreen
import id.movio.app.ui.screens.ProviderScreen
import id.movio.app.ui.screens.TemanRoomScreen
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.EpisodeMatcher
import id.movio.domain.EpisodeNormalizer
import id.movio.domain.HistoryRow
import id.movio.domain.SourceTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Empat tujuan pil navigasi bawah (hanya muncul pada 4 tab utama). */
private enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val activeIcon: ImageVector = icon,
) {
    Beranda("beranda", "Beranda", HomeIcon, HomeFilledIcon),
    Cari("cari", "Cari", SearchIcon, SearchIcon),
    Koleksi("koleksi", "Koleksi", BookmarkIcon, BookmarkFilledIcon),
    Provider("provider", "Provider", LayersIcon, LayersIcon),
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
                val backdrop = detail.backgroundPosterUrl?.takeIf { it.isNotBlank() && it != item.posterUrl }
                    ?: TmdbRepository.cachedBackdropFor(context, detail.name, detail.kind, detail.year)
                PlayerSession.request = PlayerRequestFactory.build(
                    detail = detail,
                    providerId = item.providerId,
                    providerName = providerName,
                    data = data,
                    siblings = siblings,
                    posterUrl = item.posterUrl,
                    detailUrl = item.url,
                    backdropUrl = backdrop,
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
                val chosenPoster = group.primary.posterUrl ?: row.posterUrl
                val backdrop = detail.backgroundPosterUrl?.takeIf { it.isNotBlank() && it != chosenPoster }
                    ?: TmdbRepository.cachedBackdropFor(context, detail.name, detail.kind, detail.year)
                PlayerSession.request = PlayerRequestFactory.build(
                    detail = detail,
                    providerId = source.providerId,
                    providerName = providerName,
                    data = data,
                    siblings = siblings,
                    posterUrl = chosenPoster,
                    detailUrl = source.url,
                    backdropUrl = backdrop,
                )
                PlayerSession.fixture = null
                navController.navigate(ROUTE_PLAYER)
            } catch (e: Exception) {
                openDetailFromRow()
            }
        }
    }

    libraryNotice?.let { notice ->
        val body = if (notice == LibraryDatabase.NOTICE_RESTORED_FROM_BACKUP) {
            "Sebagian data koleksimu dipulihkan dari cadangan terakhir. " +
                "Beberapa perubahan terbaru mungkin tidak ikut pulih."
        } else {
            "Koleksi dan riwayatmu dimulai dari kosong karena data sebelumnya tidak bisa dipulihkan."
        }
        SapuanDialog(
            onDismissRequest = {
                LibraryRuntime.clearNotice(context)
                libraryNotice = null
            },
            title = "Pemulihan Koleksi",
            bodyText = body,
            confirmLabel = "Mengerti",
            dismissLabel = null,
            onConfirm = {
                LibraryRuntime.clearNotice(context)
                libraryNotice = null
            },
        )
    }

    val isMainTab = Destination.entries.any { it.route == currentRoute }
    val reduceMotion = movioReducedMotion()
    val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (reduceMotion) EnterTransition.None
        else fadeIn(tween(durationMillis = MovioMotion.EntranceMs, easing = MovioMotion.EasingStandard))
    }
    val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (reduceMotion) ExitTransition.None
        else fadeOut(tween(durationMillis = MovioMotion.EntranceMs, easing = MovioMotion.EasingStandard))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MovioColors.Bg),
    ) {
        NavHost(
            navController = navController,
            startDestination = Destination.Beranda.route,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(Destination.Beranda.route) {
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
            composable(
                Destination.Cari.route,
                enterTransition = tabEnter,
                exitTransition = tabExit,
                popEnterTransition = tabEnter,
                popExitTransition = tabExit,
            ) {
                CariScreen(
                    filter = filter,
                    onFilterChange = ::updateFilter,
                    onOpenTitle = {
                        openTitle(it.primary.providerId, it.primary.url, it.primary.name, it.primary.posterUrl)
                    },
                    onOpenProvider = { goTo(Destination.Provider.route) },
                    onOpenSettings = { navController.navigate(ROUTE_PENGATURAN) },
                )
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
                    onOpenSearch = { goTo(Destination.Cari.route) },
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
                    onOpenSettings = { navController.navigate(ROUTE_PENGATURAN) },
                    onOpenKodeCadangan = { navController.navigate(ROUTE_KODE_CADANGAN) },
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
                        navController.navigate("provider-detail/${Uri.encode(providerId)}")
                    },
                    onOpenSettings = { navController.navigate(ROUTE_PENGATURAN) },
                )
            }
            composable(
                ROUTE_PROVIDER_DETAIL,
                arguments = listOf(navArgument("providerId") { type = NavType.StringType }),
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
                LogInsidenScreen(onBack = { navController.popBackStack() })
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
                TemanRoomScreen(onBack = { navController.popBackStack() })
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
            composable(ROUTE_PLAYER) {
                PlayerScreen(onBack = { navController.popBackStack() })
            }
        }

        if (isMainTab) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Pil duduk mepet di atas bilah navigasi perangkat:
                    // jarak bawahnya dihitung dari inset bilah navigasi
                    // perangkat itu sendiri + jarak kecil tetap, bukan
                    // padding tetap yang menebak satu model HP.
                    .padding(start = 12.dp, end = 12.dp, bottom = navPillBottomPadding()),
            ) {
                PlayerSession.sessionTitle?.let { sessionTitle ->
                    MiniPlayerShell(
                        title = sessionTitle,
                        onOpen = { navController.navigate(ROUTE_PLAYER) },
                        onClose = { PlayerSession.closeSession() },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
                MovioFloatingNavPill(
                    currentRoute = currentRoute,
                    onSelect = { dest ->
                        val selected = currentRoute == dest.route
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
                )
            }
        }
    }
}

@Composable
private fun MovioFloatingNavPill(
    currentRoute: String,
    onSelect: (Destination) -> Unit,
) {
    val pillShape = RoundedCornerShape(MovioRadius.Chip)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(22.dp, pillShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(pillShape)
            .background(MovioColors.SurfaceRaised)
            .border(1.dp, MovioColors.LineStrong, pillShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (dest in Destination.entries) {
            val selected = currentRoute == dest.route
            val interaction = remember { MutableInteractionSource() }
            val fg = if (selected) MovioColors.OnActivePill else MovioColors.TextMuted
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(if (selected) MovioColors.ActivePill else Color.Transparent)
                    .movioPressScale(interaction, pressedScale = 0.96f)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(dest) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (selected) dest.activeIcon else dest.icon,
                    contentDescription = dest.label,
                    tint = fg,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = dest.label,
                    style = MovioType.NavLabel,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
