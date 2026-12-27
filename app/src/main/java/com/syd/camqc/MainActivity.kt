package com.syd.camqc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.syd.camqc.data.local.AppDatabase
import com.syd.camqc.ui.camera.CameraScreen
import com.syd.camqc.ui.export.ExportHistoryScreen
import com.syd.camqc.ui.export.ExportReportScreen
import com.syd.camqc.ui.gallery.GalleryScreen
import com.syd.camqc.ui.home.GroupListScreen
import com.syd.camqc.ui.home.HomeScreen
import com.syd.camqc.ui.settings.SettingsScreen
import com.syd.camqc.ui.theme.CamQcAppleTheme
import com.syd.camqc.utils.PrefsManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.getInstance(applicationContext).qcDao()

        setContent {
            var isDarkMode by remember { mutableStateOf(PrefsManager.isDarkMode(applicationContext)) }
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route.orEmpty()
            val isCameraRoute = currentRoute.startsWith("camera/")

            // Otomatis sesuaikan warna ikon status bar & navigation bar (Gelap di Light Mode, Putih di Dark/Camera Mode)
            val useDarkSystemBars = isDarkMode || isCameraRoute
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            CamQcAppleTheme(darkTheme = isDarkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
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
                                onOpenExports = { navController.navigate("exports") },
                                onOpenProject = { projectId ->
                                    navController.navigate("groups/$projectId")
                                },
                                onExitApp = { finish() }
                            )
                        }

                        composable("settings") {
                            SettingsScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("exports") {
                            ExportHistoryScreen(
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
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
