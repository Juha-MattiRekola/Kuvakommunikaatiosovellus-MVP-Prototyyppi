package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState

data class UsageUiState(
    val hotspots: List<VsdHotspotEntity> = emptyList(),
    val scanKey: String? = null,
    val categoriesVisible: Boolean = false,
    val isLoading: Boolean = true,
    val currentFolderId: Long = StarterVocabulary.ROOT_ID,
    val currentFolder: FolderWithImages? = null,
    val folderBackStack: List<Long> = emptyList(),
    val folders: List<FolderWithImages> = emptyList(),
    val cards: List<CardWithImages> = emptyList(),
    val coreWords: List<CardWithImages> = emptyList(),
    val allFolders: List<FolderWithImages> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val audioState: AudioFeedbackState = AudioFeedbackState(),
    val messageBarCards: List<CardWithImages> = emptyList(),
    val isMessageFlipped: Boolean = false,
    val enlargedCard: CardWithImages? = null,
    val supportedCard: CardWithImages? = null,
    val wordForms: WordForms = WordForms(),
    val errorMessage: String? = null,
) {
    val canGoBack: Boolean get() = currentFolderId != StarterVocabulary.ROOT_ID
    val isReady: Boolean get() = !isLoading && currentFolder != null
}
