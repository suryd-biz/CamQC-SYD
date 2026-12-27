package com.syd.camqc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.syd.camqc.data.local.AppDatabase
import com.syd.camqc.ui.camera.CameraScreen
import com.syd.camqc.ui.export.ExportReportScreen
import com.syd.camqc.ui.gallery.GalleryScreen
import com.syd.camqc.ui.home.GroupListScreen
import com.syd.camqc.ui.home.HomeScreen
import com.syd.camqc.ui.settings.SettingsScreen
import com.syd.camqc.utils.PrefsManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.getInstance(applicationContext).qcDao()

        setContent {
            var isDarkMode by remember { mutableStateOf(PrefsManager.isDarkMode(applicationContext)) }

            val colorScheme = if (isDarkMode) {
                darkColorScheme(
                    primary = Color(0xFF71C9CE),
                    secondary = Color(0xFFA6E3E9),
                    background = Color(0xFF0F172A),
                    surface = Color(0xFF1E293B),
                    onPrimary = Color(0xFF0B2528),
                    onBackground = Color(0xFFE3FDFD),
                    onSurface = Color(0xFFE3FDFD)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF1E6F78),
                    secondary = Color(0xFF71C9CE),
                    background = Color(0xFFE3FDFD),
                    surface = Color(0xFFFFFFFF),
                    onPrimary = Color.White,
                    onBackground = Color(0xFF0F172A),
                    onSurface = Color(0xFF0F172A)
                )
            }

            MaterialTheme(colorScheme = colorScheme) {
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            dao = dao,
                            isDarkMode = isDarkMode,
                            onToggleTheme = {
                                isDarkMode = !isDarkMode
                                PrefsManager.setDarkMode(applicationContext, isDarkMode)
                            },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenProject = { projectId ->
                                navController.navigate("groups/$projectId")
                            },
                            onExitApp = { finish() }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            isDarkMode = isDarkMode,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = "groups/{projectId}",
                        arguments = listOf(navArgument("projectId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val projectId = backStackEntry.arguments?.getLong("projectId") ?: return@composable
                        GroupListScreen(
                            dao = dao,
                            projectId = projectId,
                            isDarkMode = isDarkMode,
                            onBack = { navController.popBackStack() },
                            onOpenGallery = { groupId -> navController.navigate("gallery/$groupId") },
                            onOpenCamera = { groupId -> navController.navigate("camera/$groupId") }
                        )
                    }

                    composable(
                        route = "gallery/{groupId}",
                        arguments = listOf(navArgument("groupId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val groupId = backStackEntry.arguments?.getLong("groupId") ?: return@composable
                        GalleryScreen(
                            dao = dao,
                            groupId = groupId,
                            isDarkMode = isDarkMode,
                            onBack = { navController.popBackStack() },
                            onOpenCamera = { id -> navController.navigate("camera/$id") },
                            onOpenExport = { id -> navController.navigate("export/$id") }
                        )
                    }

                    composable(
                        route = "camera/{groupId}",
                        arguments = listOf(navArgument("groupId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val groupId = backStackEntry.arguments?.getLong("groupId") ?: return@composable
                        CameraScreen(
                            dao = dao,
                            groupId = groupId,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = "export/{groupId}",
                        arguments = listOf(navArgument("groupId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val groupId = backStackEntry.arguments?.getLong("groupId") ?: return@composable
                        ExportReportScreen(
                            dao = dao,
                            groupId = groupId,
                            isDarkMode = isDarkMode,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
