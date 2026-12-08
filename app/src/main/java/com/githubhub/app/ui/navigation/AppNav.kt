package com.githubhub.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.githubhub.app.R
import com.githubhub.app.ui.home.HomeScreen
import com.githubhub.app.ui.explorer.RepoDetailScreen
import com.githubhub.app.ui.activity.ActivityScreen
import com.githubhub.app.ui.settings.SettingsScreen
import com.githubhub.app.ui.profile.ProfileScreen
import com.githubhub.app.ui.repos.ReposScreen
import com.githubhub.app.ui.upload.UploadScreen
import com.githubhub.app.ui.theme.Pink
import com.githubhub.app.ui.theme.Surface

enum class Screen(val route: String, val label: String, val iconRes: Int) {
    Home("home", "Home", R.drawable.ic_home),
    Repositories("repositories", "Repos", R.drawable.ic_folder),
    Upload("upload", "Upload", R.drawable.ic_upload),
    Activity("activity", "Activity", R.drawable.ic_history),
    Settings("settings", "Settings", R.drawable.ic_settings),
}

@Composable
fun AppNav(onLogout: () -> Unit = {}) {
    val navController = rememberNavController()

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                val backStack by navController.currentBackStackEntryAsState()
                val currentDestination = backStack?.destination

                Screen.entries.forEach { screen ->
                    val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(screen.iconRes),
                                contentDescription = screen.label,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        label = { Text(screen.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Pink,
                            selectedTextColor = Pink,
                            indicatorColor = Pink.copy(alpha = 0.15f),
                        ),
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onOpenUpload = { navController.navigate(Screen.Upload.route) { launchSingleTop = true } },
                    onOpenProfile = { navController.navigate("profile") },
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

@Composable
private fun Placeholder(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(title)
    }
}
