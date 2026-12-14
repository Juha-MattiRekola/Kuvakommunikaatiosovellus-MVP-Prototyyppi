package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

class SettingsViewModel(
    settings: Flow<AppSettings>,
    private val updateSettings: suspend ((AppSettings) -> AppSettings) -> Unit,
    private val audio: AudioFeedback,
    private val exportArchive: suspend (OutputStream) -> Unit,
    private val restoreArchive: suspend (InputStream) -> Unit,
    private val onRestored: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val resetSyllablePractice: suspend () -> Unit = {
        error("Tavutuksen harjoittelulaskuria ei ole yhdistetty.")
    },
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState())
    val uiState = mutableState.asStateFlow()

    // One queue orders writes, previews and archives. Archive reservation is synchronous,
    // so a second click cannot queue a restore or change settings during an export.
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private var protectionRevision = 0
    private var writeFailureRevision = 0
    private var timeFeedbackJob: Job? = null
    private var practiceFeedbackJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                for (command in commands) {
                    // Cancellation of one provider must not strand later queued commands.
                    supervisorScope { launch { command() }.join() }
                }
            } finally {
                commands.cancel()
                mutableState.update { it.copy(pendingWrites = 0, operation = null) }
            }
        }
        viewModelScope.launch {
            try {
                settings.collect { value ->
                    mutableState.update { it.copy(settings = value, isLoading = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportFailure("Asetusten lukeminen epäonnistui.", error)
            }
        }
        viewModelScope.launch {
            audio.state.collect { value -> mutableState.update { it.copy(audioState = value) } }
        }
    }

    fun changeSettings(transform: (AppSettings) -> AppSettings) {
        if (!uiState.value.canEdit) return
        enqueueWrite(transform)
    }

    private fun enqueueWrite(
        transform: (AppSettings) -> AppSettings,
        onSaved: () -> Unit = {},
    ) {
        mutableState.update { it.copy(pendingWrites = it.pendingWrites + 1, error = null, message = null) }
        commands.trySend {
            try {
                updateSettings { current ->
                    transform(current).also { validateChanges(current, it) }
                }
                onSaved()
            } catch (cancelled: CancellationException) {
                writeFailureRevision++
                throw cancelled
            } catch (error: Exception) {
                writeFailureRevision++
                reportFailure("Asetusten tallentaminen epäonnistui.", error)
            } finally {
                mutableState.update { it.copy(pendingWrites = it.pendingWrites - 1) }
            }
        }
    }

    fun selectProtection(type: EditProtectionType) {
        if (!uiState.value.canEdit) return
        val revision = ++protectionRevision
        mutableState.update {
            it.copy(protectionSelection = type, pinInput = "", pinError = null)
        }
        if (type != EditProtectionType.PIN) {
            enqueueWrite({ it.copy(editProtectionType = type) }) {
                if (revision == protectionRevision) {
                    mutableState.update { it.copy(protectionSelection = null) }
                }
            }
        }
    }

    fun editPin(value: String) {
        if (!uiState.value.canEdit) return
        mutableState.update { it.copy(pinInput = value, pinError = null) }
    }

    fun savePin() {
        val state = uiState.value
        if (!state.canEdit || state.selectedProtection != EditProtectionType.PIN) return
        val pin = state.pinInput
        val revision = protectionRevision
        if (pin.length != 4 || pin.any { it !in '0'..'9' }) {
            mutableState.update { it.copy(pinError = "Kirjoita neljä numeroa (0–9).") }
            return
        }
        enqueueWrite({ it.copy(editProtectionType = EditProtectionType.PIN, editPinCode = pin) }) {
            if (revision == protectionRevision) {
                mutableState.update {
                    it.copy(protectionSelection = null, pinInput = "", pinError = null, message = "PIN-koodi tallennettiin.")
                }
            }
        }
    }

    fun saveDuration(minutes: String) {
        if (!uiState.value.canEdit) return
        clearTimeFeedback()
        val value = minutes.toIntOrNull()
        if (value == null || value !in 1..1440) {
            mutableState.update { it.copy(timeError = "Anna aika väliltä 1–1440 minuuttia.") }
            return
        }
        mutableState.update { it.copy(timeError = null) }
        enqueueWrite({ it.copy(keepScreenOnMinutes = value) }) {
            showTimeFeedback(SavedTimeField.DURATION)
        }
    }

    fun saveUntilTime(hour: String, minute: String) {
        if (!uiState.value.canEdit) return
        clearTimeFeedback()
        val h = hour.toIntOrNull()
        val m = minute.toIntOrNull()
        if (h == null || m == null || h !in 0..23 || m !in 0..59) {
            mutableState.update { it.copy(timeError = "Anna tunnit väliltä 0–23 ja minuutit väliltä 0–59.") }
            return
        }
        mutableState.update { it.copy(timeError = null) }
        enqueueWrite({ it.copy(keepScreenOnUntilHour = h, keepScreenOnUntilMinute = m) }) {
            showTimeFeedback(SavedTimeField.UNTIL_TIME)
        }
    }

    private fun clearTimeFeedback() {
        timeFeedbackJob?.cancel()
        mutableState.update { it.copy(savedTimeField = null) }
    }

    private fun showTimeFeedback(field: SavedTimeField) {
        clearTimeFeedback()
        mutableState.update { it.copy(savedTimeField = field) }
        timeFeedbackJob = viewModelScope.launch {
            delay(900)
            mutableState.update { it.copy(savedTimeField = null) }
        }
    }

    fun previewAudio() = runOperation(SettingsOperation.PREVIEW) {
        audio.speakCard(
            KuvakorttiEntity(
                folderId = 0, label = "Hei! Tämä on suomenkielisen puheen kokeilu.",
                bgColor = -1, borderColor = -16777216, textColor = -16777216,
            ),
        )
    }

    fun resetPracticeCounts() {
        if (!uiState.value.canEdit) return
        practiceFeedbackJob?.cancel()
        mutableState.update { it.copy(practiceResetSaved = false) }
        runOperation(SettingsOperation.RESET_PRACTICE) {
            resetSyllablePractice()
            mutableState.update { it.copy(practiceResetSaved = true, message = "Tavutuksen harjoittelukerrat nollattiin.") }
            practiceFeedbackJob = viewModelScope.launch {
                delay(900)
                mutableState.update { it.copy(practiceResetSaved = false) }
            }
        }
    }

    fun leaveSettings(onBack: () -> Unit) {
        if (!uiState.value.canGoBack) return
        runOperation(SettingsOperation.STOP_AUDIO, requiresSettings = false) {
            audio.stop()
            onBack()
        }
    }

    fun exportBackup(openStream: () -> OutputStream) = runOperation(SettingsOperation.EXPORT) {
        withContext(ioDispatcher) { openStream().use { exportArchive(it) } }
        mutableState.update { it.copy(message = "Varmuuskopio tallennettiin.") }
    }

    fun restoreBackup(openStream: () -> InputStream) = runOperation(SettingsOperation.RESTORE) {
        withContext(ioDispatcher) {
            var committed = false
            var closeError: Exception? = null
            try {
                openStream().use {
                    restoreArchive(it)
                    committed = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!committed) throw error
                closeError = error
            } finally {
                // A committed restore cannot be undone by a stream-close failure or by
                // cancellation while dispatching back to Main. Invalidate stale UI anyway.
                if (committed) withContext(NonCancellable + Dispatchers.Main.immediate) {
                    mutableState.update {
                        it.copy(
                            message = "Varmuuskopio palautettiin.",
                            protectionSelection = null, pinInput = "", pinError = null, timeError = null,
                            error = if (closeError != null) {
                                "Tiedot palautettiin, mutta varmuuskopiotiedoston sulkeminen epäonnistui."
                            } else null,
                        )
                    }
                    try {
                        onRestored()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        reportExternalError("Tiedot palautettiin, mutta näkymän päivittäminen epäonnistui. Avaa sovellus uudelleen.")
                    }
                }
            }
        }
    }

    private fun runOperation(
        operation: SettingsOperation,
        requiresSettings: Boolean = true,
        action: suspend () -> Unit,
    ) {
        if (uiState.value.isBusy || requiresSettings && uiState.value.isLoading) return
        val failureRevision = writeFailureRevision
        mutableState.update { it.copy(operation = operation, error = null, message = null) }
        commands.trySend {
            try {
                if (failureRevision == writeFailureRevision) {
                    action()
                } else {
                    reportExternalError("Toimintoa ei aloitettu, koska asetusten tallentaminen epäonnistui. Tallenna asetukset uudelleen.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val prefix = when (operation) {
                    SettingsOperation.PREVIEW -> "Puheen kokeilu epäonnistui."
                    SettingsOperation.EXPORT -> "Varmuuskopion tallentaminen epäonnistui."
                    SettingsOperation.RESTORE -> "Varmuuskopion palauttaminen epäonnistui."
                    SettingsOperation.STOP_AUDIO -> "Puheen pysäyttäminen epäonnistui."
                    SettingsOperation.RESET_PRACTICE -> "Harjoittelukertojen nollaaminen epäonnistui."
                }
                reportFailure(prefix, error)
            } finally {
                mutableState.update { it.copy(operation = null) }
            }
        }
    }

    fun reportExternalError(message: String) {
        mutableState.update { it.copy(error = message, message = null) }
    }

    private fun reportFailure(prefix: String, error: Exception) {
        val explanation = when (error) {
            is SecurityException -> "Sovelluksella ei ole lupaa käyttää tiedostoa tai toimintoa."
            is IOException -> "Tarkista tiedosto, tallennustila ja yhteys tallennuspaikkaan."
            is IllegalArgumentException -> "Tarkista tiedoston sisältö tai antamasi arvot."
            is IllegalStateException -> "Toiminto ei ole nyt käytettävissä. Yritä uudelleen."
            else -> "Tietojen käsittely epäonnistui. Yritä uudelleen."
        }
        reportExternalError("$prefix $explanation")
    }

    private fun validateChanges(before: AppSettings, after: AppSettings) {
        if (before.portraitColumns != after.portraitColumns) require(after.portraitColumns in 1..5)
        if (before.landscapeColumns != after.landscapeColumns) require(after.landscapeColumns in 2..8)
        if (before.minPressDurationMs != after.minPressDurationMs) {
            require(after.minPressDurationMs in 0L..1500L && after.minPressDurationMs % 100 == 0L)
        }
        if (before.doubleTapBlockMs != after.doubleTapBlockMs) {
            require(after.doubleTapBlockMs in 0L..4000L && after.doubleTapBlockMs % 250 == 0L)
        }
        if (before.globalSpeechRate != after.globalSpeechRate) require(after.globalSpeechRate in 0.5f..2f)
        if (before.globalSpeechPitch != after.globalSpeechPitch) require(after.globalSpeechPitch in 0.5f..2f)
        if (before.keepScreenOnMinutes != after.keepScreenOnMinutes) require(after.keepScreenOnMinutes in 1..1440)
        if (before.editPinCode != after.editPinCode ||
            before.editProtectionType != after.editProtectionType && after.editProtectionType == EditProtectionType.PIN) {
            require(after.editPinCode.length == 4 && after.editPinCode.all { it in '0'..'9' })
        }
    }

    override fun onCleared() {
        commands.cancel()
        super.onCleared()
    }
}
