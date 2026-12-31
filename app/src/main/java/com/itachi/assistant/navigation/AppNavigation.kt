package com.itachi.assistant.navigation

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.itachi.assistant.features.settings.PermissionScreen
import com.itachi.assistant.features.settings.SettingsScreen
import com.itachi.assistant.features.voice.ItachiViewModel
import com.itachi.assistant.features.voice.VoiceScreen

object Routes {
    const val VOICE = "voice"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"
}

@Composable
fun AppNavigation(
    viewModel: ItachiViewModel = hiltViewModel()
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.VOICE
    ) {
        composable(Routes.VOICE) {
            VoiceScreen(
                viewModel = viewModel,
                onNavigateSettings = { navController.navigate(Routes.SETTINGS) },
                onNavigatePermissions = { navController.navigate(Routes.PERMISSIONS) }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) }
            )
        }
        composable(Routes.PERMISSIONS) {
            PermissionScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
