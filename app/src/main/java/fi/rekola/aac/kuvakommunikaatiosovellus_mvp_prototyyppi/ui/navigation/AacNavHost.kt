package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageScreen
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.di.AppContainer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.*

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
            LaunchedEffect(Unit) { editViewModel.lockSession() }
            UsageScreen(state, viewModel, onRequestEdit = {
                if (state.isReady) {
                    viewModel.resetInput()
                    protectionVisible = true
                }
            }, onEditSwipe = {
                if (state.isReady) {
                    viewModel.resetInput()
                    if (state.settings.editProtectionType in listOf(EditProtectionType.SWIPE, EditProtectionType.NONE))
                        enterEdit()
                    else protectionVisible = true
                }
            })
        }
        composable(EditRoute.route) {
            if (editState.sessionUnlocked) {
                if (editState.draft != null) CardFolderEditorScreen(
                    editState, editViewModel, container.mediaStorageManager,
                    container.audioFeedbackService, container.voiceRecorderService,
                ) else EditScreen(editState, editViewModel, ::returnToUsage) {
                    navController.navigate(SettingsRoute.route) { launchSingleTop = true }
                }
            } else LockedDestination { returnToUsage() }
        }
        composable(SettingsRoute.route) {
            if (editState.sessionUnlocked) PlaceholderScreen(
                title = "Asetukset",
                description = "Sovelluksen asetusten muokkaus lisätään vaiheessa 5.",
                onBack = { navController.popBackStack() },
            ) else LockedDestination { returnToUsage() }
        }
    }
    if (protectionVisible) EditProtectionDialog(state.settings, { protectionVisible = false }) {
        protectionVisible = false
        enterEdit()
    }
}

@Composable
private fun LockedDestination(onBack: () -> Unit) {
    LaunchedEffect(Unit) { onBack() }
}

@Composable
private fun PlaceholderScreen(title: String, description: String, onBack: () -> Unit, onSettings: (() -> Unit)? = null) {
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(description)
            if (onSettings != null) Button(onSettings, Modifier.heightIn(min = 48.dp)) { Text("Asetukset") }
            Button(onBack, Modifier.heightIn(min = 48.dp)) { Text("Takaisin") }
        }
    }
}
