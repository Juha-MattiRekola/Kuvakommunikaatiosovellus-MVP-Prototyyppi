package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.navigation

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageScreen
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.di.AppContainer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings.SettingsScreen
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings.SettingsViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd.VsdEditorScreen

object UsageRoute { const val route = "usage" }
object EditRoute { const val route = "edit" }
object SettingsRoute { const val route = "settings" }

@Composable
fun AacNavHost(viewModel: UsageViewModel, editViewModel: EditViewModel, container: AppContainer, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editState by editViewModel.uiState.collectAsStateWithLifecycle()
    var protectionVisible by remember { mutableStateOf(false) }
    fun enterEdit() {
        viewModel.setUsageVisible(false)
        viewModel.showCategories(false)
        viewModel.setScanBlocked(false)
        viewModel.resetInput()
        editViewModel.startSession(state.currentFolderId)
        navController.navigate(EditRoute.route) { launchSingleTop = true }
    }
    fun returnToUsage() {
        editViewModel.lockSession()
        navController.popBackStack(UsageRoute.route, inclusive = false)
    }
    NavHost(navController, startDestination = UsageRoute.route, modifier = modifier) {
        composable(UsageRoute.route) {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle) {
                val observer = LifecycleEventObserver { _, _ ->
                    viewModel.setUsageVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                }
                lifecycle.addObserver(observer)
                viewModel.setUsageVisible(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                onDispose { lifecycle.removeObserver(observer); viewModel.setUsageVisible(false) }
            }
            LaunchedEffect(Unit) { editViewModel.lockSession() }
            UsageScreen(state, viewModel, onRequestEdit = {
                if (state.isReady) {
                    viewModel.resetInput()
                    viewModel.setScanBlocked(true)
                    protectionVisible = true
                }
            }, onEditSwipe = {
                if (state.isReady) {
                    viewModel.resetInput()
                    // Kolmen sormen ele on itsessään aikuisen tarkistus; vain PIN-suojaus kysytään vielä.
                    if (state.settings.editProtectionType != EditProtectionType.PIN)
                        enterEdit()
                    else { viewModel.setScanBlocked(true); protectionVisible = true }
                }
            })
        }
        composable(EditRoute.route) {
            if (editState.sessionUnlocked) {
                if (editState.draft?.folder?.pageType == "VSD") VsdEditorScreen(
                    editState, editViewModel, container.mediaStorageManager,
                    container.audioFeedbackService, container.voiceRecorderService, container.vsdObjectDetector,
                ) else if (editState.draft != null) CardFolderEditorScreen(
                    editState, editViewModel, container.mediaStorageManager,
                    container.audioFeedbackService, container.voiceRecorderService,
                ) else EditScreen(editState, editViewModel, ::returnToUsage) {
                    navController.navigate(SettingsRoute.route) { launchSingleTop = true }
                }
            } else LockedDestination { returnToUsage() }
        }
        composable(SettingsRoute.route) {
            if (editState.sessionUnlocked) {
                val settingsViewModel: SettingsViewModel = viewModel(factory = viewModelFactory {
                    initializer {
                        SettingsViewModel(
                            settings = container.repository.settings,
                            updateSettings = container.repository::updateSettings,
                            resetSyllablePractice = container.settingsDataStore::resetSyllablePractice,
                            audio = container.audioFeedbackService,
                            exportArchive = container.backupArchiveService::exportArchive,
                            restoreArchive = {
                                container.audioFeedbackService.stop()
                                container.backupArchiveService.restoreArchive(it)
                            },
                            onRestored = {
                                editViewModel.onBackupRestored()
                                viewModel.onBackupRestored()
                            },
                        )
                    }
                })
                SettingsScreen(settingsViewModel) { navController.popBackStack() }
            } else LockedDestination { returnToUsage() }
        }
    }
    if (protectionVisible) EditProtectionDialog(state.settings, {
        protectionVisible = false
        viewModel.setScanBlocked(false)
    }) {
        protectionVisible = false
        enterEdit()
    }
}

@Composable
private fun LockedDestination(onBack: () -> Unit) {
    LaunchedEffect(Unit) { onBack() }
}
