package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState

enum class SettingsOperation { PREVIEW, EXPORT, RESTORE, STOP_AUDIO, RESET_PRACTICE }
enum class SavedTimeField { DURATION, UNTIL_TIME }

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
    val pendingWrites: Int = 0,
    val operation: SettingsOperation? = null,
    val audioState: AudioFeedbackState = AudioFeedbackState(),
    val protectionSelection: EditProtectionType? = null,
    val pinInput: String = "",
    val pinError: String? = null,
    val timeError: String? = null,
    val savedTimeField: SavedTimeField? = null,
    val practiceResetSaved: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    val isBusy: Boolean get() = operation != null
    val canEdit: Boolean get() = !isLoading && !isBusy
    val canGoBack: Boolean get() = !isBusy && pendingWrites == 0
    val selectedProtection: EditProtectionType
        get() = protectionSelection ?: settings.editProtectionType
}
