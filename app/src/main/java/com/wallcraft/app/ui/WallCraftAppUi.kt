package com.wallcraft.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wallcraft.app.AppContainer
import com.wallcraft.app.data.AppSettings
import com.wallcraft.app.ui.browse.BrowseMode
import com.wallcraft.app.ui.browse.BrowserScreen
import com.wallcraft.app.ui.categories.CategoriesScreen
import com.wallcraft.app.ui.preview.PreviewScreen
import com.wallcraft.app.ui.settings.SettingsScreen

private enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    GALLERY("gallery", "Explore", Icons.Outlined.Explore, Icons.Filled.Explore),
    FAVORITES("favorites", "Favorites", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    CATEGORIES("categories", "Categories", Icons.Outlined.CollectionsBookmark, Icons.Filled.CollectionsBookmark),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

private object Routes {
    const val PREVIEW = "preview/{id}"
    const val USER_CATEGORY = "category/{id}"
    fun preview(id: String) = "preview/${Uri.encode(id)}"
    fun userCategory(id: Long) = "category/$id"
}

/**
 * App shell. Compact windows get a bottom navigation bar; medium/expanded windows
 * (tablets, foldables, landscape) get a navigation rail.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WallCraftAppUi(
    container: AppContainer,
    settings: AppSettings,
    deepLinkWallpaperId: String?,
    onDeepLinkHandled: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showNavigation = currentDestination == null ||
        TopDestination.entries.any { it.route == currentDestination.route }
    val isOnline by container.network.isOnline.collectAsStateWithLifecycle()
    val useRail = LocalConfiguration.current.screenWidthDp >= 600

    NotificationPermissionOnFirstRun(settings.notificationsEnabled)

    fun navigateTop(destination: TopDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun isSelected(destination: TopDestination) =
        currentDestination?.hierarchy?.any { it.route == destination.route } == true

    CompositionLocalProvider(
        LocalOfflineMode provides settings.offlineMode,
        LocalIsOnline provides isOnline,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (useRail && showNavigation) {
                NavigationRail(
                    header = {
                        Icon(
                            Icons.Filled.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    },
                ) {
                    Spacer(Modifier.weight(1f))
                    TopDestination.entries.forEach { destination ->
                        val selected = isSelected(destination)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTop(destination) },
                            icon = {
                                Icon(if (selected) destination.selectedIcon else destination.icon, contentDescription = null)
                            },
                            label = { Text(destination.label) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useRail && showNavigation) {
                        NavigationBar {
                            TopDestination.entries.forEach { destination ->
                                val selected = isSelected(destination)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTop(destination) },
                                    icon = {
                                        Icon(
                                            if (selected) destination.selectedIcon else destination.icon,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(destination.label) },
                                )
                            }
                        }
                    }
                },
            ) { padding ->
                AppNavHost(
                    navController = navController,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .consumeWindowInsets(padding),
                )
            }
        }
    }

    // Tapping a push/update notification opens that wallpaper.
    LaunchedEffect(deepLinkWallpaperId) {
        val id = deepLinkWallpaperId ?: return@LaunchedEffect
        navController.navigate(Routes.preview(id))
        onDeepLinkHandled()
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, modifier: Modifier) {
    val openPreview: (String) -> Unit = { navController.navigate(Routes.preview(it)) }

    NavHost(navController, startDestination = TopDestination.GALLERY.route, modifier = modifier) {
        composable(TopDestination.GALLERY.route) {
            BrowserScreen(mode = BrowseMode.Gallery, onOpenWallpaper = openPreview)
        }
        composable(TopDestination.FAVORITES.route) {
            BrowserScreen(mode = BrowseMode.Favorites, onOpenWallpaper = openPreview)
        }
        composable(TopDestination.CATEGORIES.route) {
            CategoriesScreen(onOpenCategory = { navController.navigate(Routes.userCategory(it)) })
        }
        composable(TopDestination.SETTINGS.route) {
            SettingsScreen()
        }
        composable(
            Routes.USER_CATEGORY,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: return@composable
            BrowserScreen(
                mode = BrowseMode.UserCategory(id),
                onOpenWallpaper = openPreview,
                onBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.PREVIEW,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) {
            PreviewScreen(onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun NotificationPermissionOnFirstRun(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (enabled && !granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
