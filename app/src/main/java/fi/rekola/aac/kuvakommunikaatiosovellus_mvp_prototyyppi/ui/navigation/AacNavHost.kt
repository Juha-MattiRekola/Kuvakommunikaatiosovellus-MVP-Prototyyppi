package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageScreen
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.UsageViewModel
import kotlin.random.Random

object UsageRoute { const val route = "usage" }
object EditRoute { const val route = "edit" }
object SettingsRoute { const val route = "settings" }

@Composable
fun AacNavHost(viewModel: UsageViewModel, modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var protectionVisible by remember { mutableStateOf(false) }
    // Oikeutta muokkaustilaan ei palauteta prosessin uudelleenkäynnistyksen yli.
    var adultUnlocked by remember { mutableStateOf(false) }
    fun enterEdit() {
        viewModel.resetInput()
        adultUnlocked = true
        navController.navigate(EditRoute.route) { launchSingleTop = true }
    }
    fun returnToUsage() {
        adultUnlocked = false
        navController.popBackStack(UsageRoute.route, inclusive = false)
    }
    NavHost(navController, startDestination = UsageRoute.route, modifier = modifier) {
        composable(UsageRoute.route) {
            LaunchedEffect(Unit) { adultUnlocked = false }
            UsageScreen(state, viewModel, onRequestEdit = {
                if (state.isReady) {
                    viewModel.resetInput()
                    if (state.settings.editProtectionType == EditProtectionType.NONE) enterEdit()
                    else protectionVisible = true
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
            if (adultUnlocked) PlaceholderScreen(
                title = "Muokkaustila",
                description = "Kansioiden ja kuvakorttien muokkaus lisätään vaiheessa 4.",
                onBack = ::returnToUsage,
                onSettings = { navController.navigate(SettingsRoute.route) },
            ) else LockedDestination { returnToUsage() }
        }
        composable(SettingsRoute.route) {
            if (adultUnlocked) PlaceholderScreen(
                title = "Asetukset",
                description = "Sovelluksen asetusten muokkaus lisätään vaiheessa 5.",
                onBack = ::returnToUsage,
            ) else LockedDestination { returnToUsage() }
        }
    }
    if (protectionVisible) {
        val pin = state.settings.editProtectionType == EditProtectionType.PIN
        val first = remember { Random.nextInt(2, 10) }
        val second = remember { Random.nextInt(2, 10) }
        var answer by rememberSaveable { mutableStateOf("") }
        var incorrect by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { protectionVisible = false },
            title = { Text("Vain aikuiselle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (pin) "Kirjoita PIN-koodi." else "Laske $first × $second.")
                    OutlinedTextField(
                        value = answer, onValueChange = { answer = it; incorrect = false },
                        label = { Text(if (pin) "PIN-koodi" else "Vastaus") },
                        singleLine = true, isError = incorrect,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = if (pin) PasswordVisualTransformation() else VisualTransformation.None,
                    )
                    if (incorrect) Text("Vastaus ei ole oikein. Yritä uudelleen.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val correct = if (pin) answer == state.settings.editPinCode else answer.toIntOrNull() == first * second
                    if (correct) {
                        protectionVisible = false
                        enterEdit()
                    } else incorrect = true
                }) { Text("Avaa") }
            },
            dismissButton = { TextButton(onClick = { protectionVisible = false }) { Text("Peruuta") } },
        )
    }
}

@Composable
private fun LockedDestination(onBack: () -> Unit) {
    LaunchedEffect(Unit) { onBack() }
}

@Composable
private fun PlaceholderScreen(title: String, description: String, onBack: () -> Unit, onSettings: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(description)
            if (onSettings != null) Button(onSettings, Modifier.heightIn(min = 48.dp)) { Text("Asetukset") }
            Button(onBack, Modifier.heightIn(min = 48.dp)) { Text("Takaisin käyttötilaan") }
        }
    }
}
