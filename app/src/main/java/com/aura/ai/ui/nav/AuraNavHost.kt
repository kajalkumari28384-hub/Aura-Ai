package com.aura.ai.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aura.ai.ui.screens.ChatScreen
import com.aura.ai.ui.screens.DashboardScreen
import com.aura.ai.ui.screens.OnboardingScreen
import com.aura.ai.ui.screens.PermissionsScreen
import com.aura.ai.ui.screens.SettingsScreen
import com.aura.ai.ui.screens.TaskMonitorScreen
import com.aura.ai.ui.screens.VoiceScreen

/** Trimmed navigation: only the screens that matter for voice-first control. */
object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val CHAT = "chat"
    const val VOICE = "voice"
    const val TASKS = "tasks"
    const val PERMISSIONS = "permissions"
    const val SETTINGS = "settings"
}

@Composable
fun AuraNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(
        navController = navController,
        startDestination = Routes.ONBOARDING,
        enterTransition = {
            fadeIn(tween(220)) + slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                tween(220),
            )
        },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = {
            fadeOut(tween(180)) + slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                tween(220),
            )
        },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                navController.navigate(Routes.DASHBOARD) {
                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                }
            })
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                onNavigate = { navController.navigate(it) },
            )
        }
        composable(Routes.CHAT) { ChatScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.VOICE) { VoiceScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TASKS) { TaskMonitorScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { navController.popBackStack() }) }
    }
}
