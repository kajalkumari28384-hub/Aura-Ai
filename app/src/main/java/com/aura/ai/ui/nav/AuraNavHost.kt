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
import com.aura.ai.ui.screens.DiagnosticsScreen
import com.aura.ai.ui.screens.DocumentsScreen
import com.aura.ai.ui.screens.GestureScreen
import com.aura.ai.ui.screens.MemoryScreen
import com.aura.ai.ui.screens.OnboardingScreen
import com.aura.ai.ui.screens.PrivacyScreen
import com.aura.ai.ui.screens.PromptStudioScreen
import com.aura.ai.ui.screens.ProvidersScreen
import com.aura.ai.ui.screens.ScreenIntelScreen
import com.aura.ai.ui.screens.SettingsScreen
import com.aura.ai.ui.screens.TaskMonitorScreen
import com.aura.ai.ui.screens.VoiceScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val CHAT = "chat"
    const val VOICE = "voice"
    const val SCREEN_INTEL = "screen"
    const val GESTURE = "gesture"
    const val PROMPTS = "prompts"
    const val TASKS = "tasks"
    const val DOCUMENTS = "documents"
    const val MEMORY = "memory"
    const val PROVIDERS = "providers"
    const val PERMISSIONS = "permissions"
    const val PRIVACY = "privacy"
    const val SETTINGS = "settings"
    const val DIAGNOSTICS = "diagnostics"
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
        composable(Routes.SCREEN_INTEL) { ScreenIntelScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.GESTURE) { GestureScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PROMPTS) { PromptStudioScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TASKS) { TaskMonitorScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DOCUMENTS) { DocumentsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.MEMORY) { MemoryScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PROVIDERS) { ProvidersScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PERMISSIONS) { PermissionsScreenRoute(onBack = { navController.popBackStack() }) }
        composable(Routes.PRIVACY) { PrivacyScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { navController.popBackStack() }) }
    }
}

/** Kept tiny so the manifest settingsActivity entry stays valid. */
@Composable
private fun PermissionsScreenRoute(onBack: () -> Unit) {
    com.aura.ai.ui.screens.PermissionsScreen(onBack = onBack)
}
