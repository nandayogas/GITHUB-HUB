package com.githubhub.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.githubhub.app.ui.activity.ActivityScreen
import com.githubhub.app.ui.explorer.RepoDetailScreen
import com.githubhub.app.ui.home.HomeScreen
import com.githubhub.app.ui.profile.ProfileScreen
import com.githubhub.app.ui.repos.ReposScreen
import com.githubhub.app.ui.settings.SettingsScreen
import com.githubhub.app.ui.theme.Background
import com.githubhub.app.ui.theme.OnSurface
import com.githubhub.app.ui.theme.OnSurfaceMuted
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface
import com.githubhub.app.ui.upload.UploadScreen
import kotlinx.coroutines.launch

enum class Screen(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Repositories("repositories", "Repos", Icons.Filled.Folder),
    Upload("upload", "Upload", Icons.Filled.CloudUpload),
    Activity("activity", "Activity", Icons.Filled.History),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

/** Rute yang menampilkan header dengan hamburger. Rute detail memakai tombol kembali sendiri. */
private val TOP_LEVEL_ROUTES = setOf(
    Screen.Home.route,
    Screen.Repositories.route,
    Screen.Upload.route,
    Screen.Activity.route,
    Screen.Settings.route,
)

@Composable
fun AppNav(onLogout: () -> Unit = {}) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    fun navigateTo(route: String) {
        scope.launch { drawerState.close() }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(current = currentRoute, onSelect = { navigateTo(it) })
        },
    ) {
        Scaffold(
            containerColor = Background,
            topBar = {
                if (currentRoute in TOP_LEVEL_ROUTES) {
                    TopHeader(
                        onMenu = { scope.launch { drawerState.open() } },
                        onNotifications = { navigateTo(Screen.Activity.route) },
                        onSettings = { navigateTo(Screen.Settings.route) },
                    )
                }
            },
            bottomBar = {
                BottomBar(current = currentRoute, onSelect = { navigateTo(it) })
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Screen.Home.route,
                modifier = Modifier.padding(padding),
            ) {
                composable(Screen.Home.route) {
                    HomeScreen(
                        onOpenRepos = { navigateTo(Screen.Repositories.route) },
                        onOpenProfile = { navController.navigate("profile") },
                        onOpenRepo = { repo -> navController.navigate("repo/${repo.fullName}") },
                    )
                }
                composable(Screen.Repositories.route) {
                    ReposScreen(onOpenRepo = { repo -> navController.navigate("repo/${repo.fullName}") })
                }
                composable("repo/{owner}/{name}") { entry ->
                    RepoDetailScreen(
                        owner = entry.arguments?.getString("owner").orEmpty(),
                        name = entry.arguments?.getString("name").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("profile") {
                    ProfileScreen(onBack = { navController.popBackStack() })
                }
                composable(Screen.Upload.route) { UploadScreen() }
                composable(Screen.Activity.route) { ActivityScreen() }
                composable(Screen.Settings.route) { SettingsScreen(onLogout = onLogout) }
            }
        }
    }
}

@Composable
private fun DrawerContent(current: String?, onSelect: (String) -> Unit) {
    ModalDrawerSheet(drawerContainerColor = Surface) {
        Row(modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp)) {
            Text("GitHub ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OnSurface)
            Text("Hub", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Pink)
        }
        Screen.entries.forEach { screen ->
            NavigationDrawerItem(
                label = { Text(screen.label) },
                icon = { Icon(screen.icon, contentDescription = null) },
                selected = current == screen.route,
                onClick = { onSelect(screen.route) },
                colors = drawerColors(),
                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
            )
        }
        NavigationDrawerItem(
            label = { Text("Profil") },
            icon = { Icon(Icons.Filled.Person, contentDescription = null) },
            selected = current == "profile",
            onClick = { onSelect("profile") },
            colors = drawerColors(),
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
        )
    }
}

@Composable
private fun drawerColors() = NavigationDrawerItemDefaults.colors(
    selectedContainerColor = Pink.copy(alpha = 0.15f),
    selectedTextColor = Pink,
    selectedIconColor = Pink,
)

@Composable
private fun TopHeader(onMenu: () -> Unit, onNotifications: () -> Unit, onSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenu) {
            Icon(Icons.Filled.Menu, contentDescription = "Menu", tint = OnSurface)
        }
        Row(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text("GitHub ", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = OnSurface)
            Text("Hub", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Pink)
        }
        IconButton(onClick = onNotifications) {
            Icon(Icons.Filled.Notifications, contentDescription = "Aktivitas", tint = OnSurface)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Pengaturan", tint = OnSurface)
        }
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(92.dp)) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(68.dp)
                .background(Surface)
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarItem(Screen.Home, current, onSelect, Modifier.weight(1f))
            BarItem(Screen.Repositories, current, onSelect, Modifier.weight(1f))
            Spacer(Modifier.weight(1f))
            BarItem(Screen.Activity, current, onSelect, Modifier.weight(1f))
            BarItem(Screen.Settings, current, onSelect, Modifier.weight(1f))
        }
        // Tombol upload di tengah, menonjol di atas bar.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(60.dp)
                .clip(CircleShape)
                .background(Pink)
                .clickable { onSelect(Screen.Upload.route) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.CloudUpload,
                contentDescription = "Upload",
                tint = Color.Black,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun BarItem(screen: Screen, current: String?, onSelect: (String) -> Unit, modifier: Modifier) {
    val color = if (current == screen.route) Pink else OnSurfaceMuted
    Column(
        modifier = modifier.clickable { onSelect(screen.route) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(screen.icon, contentDescription = screen.label, tint = color, modifier = Modifier.size(24.dp))
        Text(screen.label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
