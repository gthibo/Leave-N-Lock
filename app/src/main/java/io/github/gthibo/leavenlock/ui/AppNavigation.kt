package io.github.gthibo.leavenlock.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import io.github.gthibo.leavenlock.ui.about.AboutScreen
import io.github.gthibo.leavenlock.ui.activity.ActivityScreen
import io.github.gthibo.leavenlock.ui.help.HelpScreen
import io.github.gthibo.leavenlock.ui.home.HomeScreen
import io.github.gthibo.leavenlock.ui.login.LoginScreen
import io.github.gthibo.leavenlock.ui.onboarding.OnboardingScreen
import io.github.gthibo.leavenlock.ui.onboarding.OnboardingViewModel
import io.github.gthibo.leavenlock.ui.settings.AppSettingsScreen
import io.github.gthibo.leavenlock.ui.settings.AutoLockSettingsScreen
import io.github.gthibo.leavenlock.ui.settings.CarAccountSettingsScreen
import io.github.gthibo.leavenlock.ui.settings.NotificationSettingsScreen
import io.github.gthibo.leavenlock.ui.settings.SettingsScreen
import io.github.gthibo.leavenlock.ui.settings.SettingsViewModel
import io.github.gthibo.leavenlock.ui.stats.StatsScreen

object Routes {
    const val HOME = "home"
    const val SETTINGS_GRAPH = "settings_graph"
    const val SETTINGS = "settings"
    const val SETTINGS_AUTO_LOCK = "settings/auto_lock"
    const val SETTINGS_CAR = "settings/car"
    const val SETTINGS_NOTIFICATIONS = "settings/notifications"
    const val SETTINGS_APP = "settings/app"
    const val LOGIN = "login"
    const val STATS = "stats"
    const val HELP = "help"
    const val ABOUT = "about"
    const val ACTIVITY = "activity"
}

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    unlockRequested: Boolean = false,
    onUnlockRequestHandled: () -> Unit = {},
) {
    // Show the first-run wizard until it's completed; then the normal app.
    val onboardingVm: OnboardingViewModel = hiltViewModel()
    val completed by onboardingVm.completed.collectAsStateWithLifecycle()
    when (completed) {
        null -> Unit // brief loading; render nothing to avoid a flash
        false -> OnboardingScreen(onFinish = onboardingVm::complete)
        else -> AppNavHost(navController, unlockRequested, onUnlockRequestHandled)
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    unlockRequested: Boolean,
    onUnlockRequestHandled: () -> Unit,
) {
    // The widget's "Unlock…" confirms on Home, whatever screen was open.
    LaunchedEffect(unlockRequested) {
        if (unlockRequested) navController.popBackStack(Routes.HOME, inclusive = false)
    }
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenDemoSettings = { navController.navigate(Routes.SETTINGS_APP) },
                onOpenHelp = { navController.navigate(Routes.HELP) },
                onOpenLogin = { navController.navigate(Routes.LOGIN) },
                onOpenActivity = { navController.navigate(Routes.ACTIVITY) },
                unlockRequested = unlockRequested,
                onUnlockRequestHandled = onUnlockRequestHandled,
            )
        }
        navigation(startDestination = Routes.SETTINGS, route = Routes.SETTINGS_GRAPH) {
            composable(Routes.SETTINGS) { entry ->
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAutoLock = { navController.navigate(Routes.SETTINGS_AUTO_LOCK) },
                    onOpenCar = { navController.navigate(Routes.SETTINGS_CAR) },
                    onOpenNotifications = { navController.navigate(Routes.SETTINGS_NOTIFICATIONS) },
                    onOpenApp = { navController.navigate(Routes.SETTINGS_APP) },
                    onOpenActivity = { navController.navigate(Routes.ACTIVITY) },
                    onOpenDiagnostics = { navController.navigate(Routes.STATS) },
                    onOpenHelp = { navController.navigate(Routes.HELP) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    viewModel = settingsViewModel(navController, entry),
                )
            }
            composable(Routes.SETTINGS_AUTO_LOCK) { entry ->
                AutoLockSettingsScreen(
                    onBack = { navController.popBackStack() },
                    viewModel = settingsViewModel(navController, entry),
                )
            }
            composable(Routes.SETTINGS_CAR) { entry ->
                CarAccountSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onLogin = { navController.navigate(Routes.LOGIN) },
                    viewModel = settingsViewModel(navController, entry),
                )
            }
            composable(Routes.SETTINGS_NOTIFICATIONS) { entry ->
                NotificationSettingsScreen(
                    onBack = { navController.popBackStack() },
                    viewModel = settingsViewModel(navController, entry),
                )
            }
            composable(Routes.SETTINGS_APP) { entry ->
                AppSettingsScreen(
                    onBack = { navController.popBackStack() },
                    viewModel = settingsViewModel(navController, entry),
                )
            }
        }
        composable(Routes.STATS) {
            StatsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ACTIVITY) {
            ActivityScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.HELP) {
            HelpScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onSuccess = { navController.popBackStack() },
            )
        }
    }
}

/**
 * The one [SettingsViewModel] shared by the overview and its four sub-pages, scoped to the
 * settings graph's back-stack entry (its init loads vehicles, an API call, so not one per page).
 */
@Composable
private fun settingsViewModel(navController: NavHostController, entry: NavBackStackEntry): SettingsViewModel {
    val parent = remember(entry) { navController.getBackStackEntry(Routes.SETTINGS_GRAPH) }
    return hiltViewModel(parent)
}
