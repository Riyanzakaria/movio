@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package id.movio.app

import android.net.Uri
import androidx.compose.animation.SharedTransitionLayout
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
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.movio.app.data.AppSettings
import id.movio.app.data.CatalogRuntime
import id.movio.app.player.PlayerRequestFactory
import id.movio.app.player.PlayerSession
import id.movio.app.ui.components.BookmarkIcon
import id.movio.app.ui.components.HomeIcon
import id.movio.app.ui.components.LayersIcon
import id.movio.app.ui.components.LocalAnimatedVisibilityScope
import id.movio.app.ui.components.LocalSharedTransitionScope
import id.movio.app.ui.components.MiniPlayerShell
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.screens.BerandaScreen
import id.movio.app.ui.screens.CariScreen
import id.movio.app.ui.screens.DetailScreen
import id.movio.app.ui.screens.KoleksiScreen
import id.movio.app.ui.screens.PengaturanScreen
import id.movio.app.ui.screens.PlayerScreen
import id.movio.app.ui.screens.ProviderScreen
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioType
import id.movio.domain.CatalogFilterState
import id.movio.domain.SourceTitle
import kotlinx.coroutines.launch

/** Empat tujuan bilah bawah. */
private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Beranda("beranda", "Beranda", HomeIcon),
    Cari("cari", "Cari", SearchIcon),
    Koleksi("koleksi", "Koleksi", BookmarkIcon),
    Provider("provider", "Provider", LayersIcon),
}

private const val ROUTE_PENGATURAN = "pengaturan"
private const val ROUTE_PLAYER = "player"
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
                            onClick = { goTo(dest.route) },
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
                            )
                        }
                    }
                    composable(Destination.Cari.route) {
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
                    composable(Destination.Koleksi.route) { KoleksiScreen { goTo(Destination.Beranda.route) } }
                    composable(Destination.Provider.route) { ProviderScreen { goTo(Destination.Beranda.route) } }
                    composable(ROUTE_PENGATURAN) {
                        PengaturanScreen(
                            filter = filter,
                            onFilterChange = ::updateFilter,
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
