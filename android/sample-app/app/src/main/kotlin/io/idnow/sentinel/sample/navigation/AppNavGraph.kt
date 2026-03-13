package io.idnow.sentinel.sample.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import io.idnow.sentinel.SecurityReport
import io.idnow.sentinel.sample.ui.camera.CameraScreen
import io.idnow.sentinel.sample.ui.capture.CaptureScreen
import io.idnow.sentinel.sample.ui.home.HomeScreen
import io.idnow.sentinel.sample.ui.liveness.LivenessScreen
import io.idnow.sentinel.sample.ui.policy.PolicyScreen
import io.idnow.sentinel.sample.ui.report.ReportScreen

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home     : Screen("home",     "Home",     Icons.Default.Home)
    data object Report   : Screen("report",   "Report",   Icons.Default.Assessment)
    data object Camera   : Screen("camera",   "Camera",   Icons.Default.Videocam)
    data object Capture  : Screen("capture",  "Capture",  Icons.Default.FiberManualRecord)
    data object Liveness : Screen("liveness", "Liveness", Icons.Default.Face)
    data object Policy   : Screen("policy",   "Policy",   Icons.Default.Policy)
}

private val bottomNavScreens = listOf(
    Screen.Home, Screen.Report, Screen.Camera,
    Screen.Capture, Screen.Liveness, Screen.Policy
)

@Composable
fun AppNavGraph() {
    val navController = rememberNavController()
    // Shared state: last SecurityReport, set by Home, read by Policy
    var lastReport by remember { mutableStateOf<SecurityReport?>(null) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                bottomNavScreens.forEach { screen ->
                    NavigationBarItem(
                        selected = currentRoute == screen.route,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = false
                                }
                                launchSingleTop = true
                                restoreState = false
                            }
                        },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onReportReady = { report ->
                        lastReport = report
                        navController.navigate(Screen.Report.route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Screen.Report.route)   { ReportScreen(report = lastReport) }
            composable(Screen.Camera.route)   { CameraScreen() }
            composable(Screen.Capture.route)  { CaptureScreen() }
            composable(Screen.Liveness.route) { LivenessScreen() }
            composable(Screen.Policy.route)   { PolicyScreen(lastReport = lastReport) }
        }
    }
}
