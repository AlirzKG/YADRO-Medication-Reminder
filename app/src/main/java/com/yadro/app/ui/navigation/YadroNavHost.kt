package com.yadro.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Settings
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.yadro.app.ui.screens.calendar.CalendarScreen
import com.yadro.app.ui.screens.calendar.DailyHistoryScreen
import com.yadro.app.ui.screens.home.HomeScreen
import com.yadro.app.ui.screens.meds.MedicationDetailScreen
import com.yadro.app.ui.screens.meds.MedicationFormScreen
import com.yadro.app.ui.screens.meds.MedicationListScreen
import com.yadro.app.ui.screens.onboarding.OnboardingScreen
import com.yadro.app.ui.screens.reports.ReportsScreen
import com.yadro.app.ui.screens.settings.AboutScreen
import com.yadro.app.ui.screens.settings.ConnectScreen
import com.yadro.app.ui.screens.settings.NotificationSettingsScreen
import com.yadro.app.ui.screens.settings.SettingsScreen
import com.yadro.app.ui.screens.settings.UpdatesScreen
import com.yadro.app.ui.screens.splash.SplashScreen

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val MEDS = "meds"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val MED_FORM = "medForm?medId={medId}"
    const val MED_DETAIL = "medDetail/{medId}"
    const val DAILY = "daily/{epochDay}"
    const val NOTIF_SETTINGS = "notifSettings"
    const val CONNECT = "connect"
    const val UPDATES = "updates"
    const val ABOUT = "about"

    fun medForm(medId: Long? = null) =
        if (medId == null) "medForm?medId=" else "medForm?medId=$medId"

    fun medDetail(medId: Long) = "medDetail/$medId"
    fun daily(epochDay: Long) = "daily/$epochDay"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val topLevel = listOf(
    TopLevelDestination(Routes.HOME, "خانه", Icons.Outlined.Home),
    TopLevelDestination(Routes.CALENDAR, "تقویم", Icons.Outlined.CalendarMonth),
    TopLevelDestination(Routes.MEDS, "داروهای من", Icons.Outlined.Medication),
    TopLevelDestination(Routes.REPORTS, "گزارش‌ها", Icons.Outlined.Insights),
    TopLevelDestination(Routes.SETTINGS, "تنظیمات", Icons.Outlined.Settings),
)

@Composable
fun YadroApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = topLevel.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    for (destination in topLevel) {
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(
                    onFinished = { onboardingDone ->
                        val target = if (onboardingDone) Routes.HOME else Routes.ONBOARDING
                        navController.navigate(target) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onDone = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onAddMedication = { navController.navigate(Routes.medForm()) },
                    onOpenMedication = { navController.navigate(Routes.medDetail(it)) },
                    onOpenCalendar = { navController.navigate(Routes.CALENDAR) }
                )
            }
            composable(Routes.CALENDAR) {
                CalendarScreen(
                    onOpenDaily = { navController.navigate(Routes.daily(it)) }
                )
            }
            composable(Routes.MEDS) {
                MedicationListScreen(
                    onAddMedication = { navController.navigate(Routes.medForm()) },
                    onOpenMedication = { navController.navigate(Routes.medDetail(it)) }
                )
            }
            composable(Routes.REPORTS) {
                ReportsScreen()
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenNotificationSettings = { navController.navigate(Routes.NOTIF_SETTINGS) },
                    onOpenConnect = { navController.navigate(Routes.CONNECT) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenUpdates = { navController.navigate(Routes.UPDATES) }
                )
            }

            composable(
                Routes.MED_FORM,
                arguments = listOf(navArgument("medId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { entry ->
                val medId = entry.arguments?.getString("medId")?.toLongOrNull()
                MedicationFormScreen(
                    medicationId = medId,
                    onDone = { navController.popBackStack() }
                )
            }

            composable(
                Routes.MED_DETAIL,
                arguments = listOf(navArgument("medId") { type = NavType.LongType })
            ) { entry ->
                val medId = entry.arguments?.getLong("medId") ?: return@composable
                MedicationDetailScreen(
                    medicationId = medId,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.medForm(medId)) }
                )
            }

            composable(
                Routes.DAILY,
                arguments = listOf(navArgument("epochDay") { type = NavType.LongType })
            ) { entry ->
                val epochDay = entry.arguments?.getLong("epochDay") ?: return@composable
                DailyHistoryScreen(
                    epochDay = epochDay,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.NOTIF_SETTINGS) {
                NotificationSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.CONNECT) {
                ConnectScreen(
                    onBack = { navController.popBackStack() },
                    onOpenUpdates = { navController.navigate(Routes.UPDATES) }
                )
            }
            composable(Routes.UPDATES) {
                UpdatesScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
