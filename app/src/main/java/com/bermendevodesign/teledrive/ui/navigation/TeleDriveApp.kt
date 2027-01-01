package com.bermendevodesign.teledrive.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.ui.screens.browser.BrowserScreen
import com.bermendevodesign.teledrive.ui.screens.browser.BrowserViewModel
import com.bermendevodesign.teledrive.ui.screens.settings.SettingsScreen
import com.bermendevodesign.teledrive.ui.screens.setup.SetupScreen
import com.bermendevodesign.teledrive.ui.screens.setup.SetupViewModel
import com.bermendevodesign.teledrive.ui.screens.viewer.ViewerScreen

object Routes {
    const val SETUP = "setup"
    const val BROWSER = "browser?folderId={folderId}&folderName={folderName}"
    const val VIEWER = "viewer?fileId={fileId}"
    const val SETTINGS = "settings"

    fun viewer(fileId: Long): String = "viewer?fileId=$fileId"

    fun browser(folderId: Long? = null, folderName: String? = null): String {
        val id = folderId?.toString() ?: "-1"
        val name = android.net.Uri.encode(folderName ?: "TeleDrive")
        return "browser?folderId=$id&folderName=$name"
    }
}

@Composable
fun TeleDriveApp(repository: TeleDriveRepository) {
    val nav = rememberNavController()
    val config by repository.configFlow.collectAsStateWithLifecycle(initialValue = com.bermendevodesign.teledrive.domain.model.TelegramConfig())
    val start = if (config.isConfigured) Routes.browser() else Routes.SETUP

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.SETUP) {
            val vm: SetupViewModel = viewModel(factory = SetupViewModel.factory(repository))
            SetupScreen(
                viewModel = vm,
                onConfigured = {
                    nav.navigate(Routes.browser()) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Routes.BROWSER,
            arguments = listOf(
                navArgument("folderId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("folderName") { type = NavType.StringType; defaultValue = "TeleDrive" },
            )
        ) { backStack ->
            val folderIdArg = backStack.arguments?.getLong("folderId") ?: -1L
            val folderId = folderIdArg.takeIf { it >= 0 }
            val folderName = backStack.arguments?.getString("folderName") ?: "TeleDrive"
            val vm: BrowserViewModel = viewModel(
                factory = BrowserViewModel.factory(repository, folderId),
                key = "browser_${folderIdArg}"
            )
            BrowserScreen(
                folderName = folderName,
                viewModel = vm,
                onOpenFolder = { folder -> nav.navigate(Routes.browser(folder.id, folder.name)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenViewer = { file -> nav.navigate(Routes.viewer(file.id)) },
                onBack = { if (!nav.popBackStack()) nav.navigate(Routes.SETUP) },
                isRoot = folderId == null,
            )
        }

        composable(
            route = Routes.VIEWER,
            arguments = listOf(navArgument("fileId") { type = NavType.LongType }),
        ) { backStack ->
            val fileId = backStack.arguments?.getLong("fileId") ?: -1L
            ViewerScreen(
                repository = repository,
                fileId = fileId,
                onBack = { nav.popBackStack() },
            )
        }

        composable(Routes.SETTINGS) {
            val vm: SetupViewModel = viewModel(factory = SetupViewModel.factory(repository))
            SettingsScreen(
                viewModel = vm,
                onBack = { nav.popBackStack() },
                onResetDone = {
                    nav.navigate(Routes.SETUP) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
    }
}
