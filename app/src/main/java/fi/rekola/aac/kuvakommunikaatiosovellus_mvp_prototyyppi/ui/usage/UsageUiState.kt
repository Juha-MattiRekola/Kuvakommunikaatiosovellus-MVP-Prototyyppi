package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Punctuation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackState

data class VsdThumbnail(val imagePath: String, val coords: VsdHotspotCoords)
data class MessageItem(
    val card: CardWithImages,
    val thumbnail: VsdThumbnail? = null,
    val explicitForm: Boolean = false,
    val punctuation: List<Punctuation> = emptyList(),
) {
    internal fun sentenceWord(forSpeech: Boolean): FinnishSentenceComposer.Word {
        val label = card.card.label
        val override = card.card.speechText?.takeIf { it.isNotBlank() && !it.equals(label, ignoreCase = true) }
        return FinnishSentenceComposer.Word(
            if (forSpeech) override ?: label else label,
            explicitForm || (forSpeech && override != null),
            punctuation,
        )
    }
}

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
    val messageItems: List<MessageItem> = emptyList(),
    val isMessageFlipped: Boolean = false,
    val messagePresentation: Boolean = false,
    val messagePlaybackIndex: Int? = null,
    val pendingMessage: MessageItem? = null,
    val enlargedCard: CardWithImages? = null,
    val enlargedThumbnail: VsdThumbnail? = null,
    val supportedCard: CardWithImages? = null,
    val wordForms: WordForms = WordForms(),
    val showSyllables: Boolean = false,
    val errorMessage: String? = null,
) {
    val messageBarCards: List<CardWithImages> get() = messageItems.map { it.card }
    val formattedMessage: FinnishSentenceComposer.Sentence? by lazy(LazyThreadSafetyMode.NONE) {
        if (settings.smartSentenceFormatting)
            FinnishSentenceComposer.compose(messageItems.map { it.sentenceWord(forSpeech = false) })
        else null
    }
    val canGoBack: Boolean get() = currentFolderId != StarterVocabulary.ROOT_ID
    val isReady: Boolean get() = !isLoading && currentFolder != null
}
