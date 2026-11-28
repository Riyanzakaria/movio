package id.movio.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.movio.app.ui.components.FolderIcon
import id.movio.app.ui.components.GridIcon
import id.movio.app.ui.components.HomeIcon
import id.movio.app.ui.components.MiniPlayerShell
import id.movio.app.ui.components.SearchIcon
import id.movio.app.ui.screens.BerandaScreen
import id.movio.app.ui.screens.CariScreen
import id.movio.app.ui.screens.KoleksiScreen
import id.movio.app.ui.screens.ProviderScreen
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioType

/** Empat tujuan bilah bawah sesuai Design System (dok. 20 §3). */
private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Beranda("beranda", "Beranda", HomeIcon),
    Cari("cari", "Cari", SearchIcon),
    Koleksi("koleksi", "Koleksi", FolderIcon),
    Provider("provider", "Provider", GridIcon),
}

@Composable
fun MovioApp() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Destination.Beranda.route

    fun goTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MovioColors.Bg,
        bottomBar = {
            Column {
                MiniPlayerShell()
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
                                indicatorColor = MovioColors.SurfaceRaised,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Beranda.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(Destination.Beranda.route) { BerandaScreen() }
            composable(Destination.Cari.route) { CariScreen { goTo(Destination.Beranda.route) } }
            composable(Destination.Koleksi.route) { KoleksiScreen { goTo(Destination.Beranda.route) } }
            composable(Destination.Provider.route) { ProviderScreen { goTo(Destination.Beranda.route) } }
        }
    }
}
