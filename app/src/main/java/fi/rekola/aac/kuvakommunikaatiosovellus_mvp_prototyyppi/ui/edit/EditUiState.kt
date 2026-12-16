package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.CoreWordPolicy

enum class EditorImageSource { SYMBOLS, GALLERY, CAMERA }

data class ContentDraft(
    val card: KuvakorttiEntity? = null,
    val folder: KansioEntity? = null,
    val images: List<KuvaresurssiEntity> = emptyList(),
    val audioDurationMs: Long = 0,
    val selectedImageIndex: Int = 0,
    val hotspots: List<VsdHotspotEntity> = emptyList(),
    val hotspotUndo: List<List<VsdHotspotEntity>> = emptyList(),
) {
    init { require((card == null) != (folder == null)) }
    val label: String get() = card?.label ?: checkNotNull(folder).title
    val audioPath: String? get() = card?.audioPath ?: folder?.audioPath
    val audioStartMs: Int get() = card?.audioStartMs ?: checkNotNull(folder).audioStartMs
    val audioEndMs: Int get() = card?.audioEndMs ?: checkNotNull(folder).audioEndMs
    val bgColor: Int get() = card?.bgColor ?: checkNotNull(folder).bgColor
    val textColor: Int get() = card?.textColor ?: checkNotNull(folder).textColor
    val selectedImage: KuvaresurssiEntity? get() = images.getOrNull(selectedImageIndex)
    fun withLabel(value: String) = copy(card = card?.copy(label = value), folder = folder?.copy(title = value))
    fun withAudio(path: String?, start: Int = 0, end: Int = 0, duration: Long = audioDurationMs) = copy(
        card = card?.copy(audioPath = path, audioStartMs = start, audioEndMs = end),
        folder = folder?.copy(audioPath = path, audioStartMs = start, audioEndMs = end),
        audioDurationMs = duration,
    )
}

data class EditUiState(
    val sessionUnlocked: Boolean = false,
    val currentFolderId: Long = StarterVocabulary.ROOT_ID,
    val currentFolder: FolderWithImages? = null,
    val folders: List<FolderWithImages> = emptyList(),
    val allFolders: List<FolderWithImages> = emptyList(),
    val cards: List<CardWithImages> = emptyList(),
    val coreWords: List<CardWithImages> = emptyList(),
    val history: List<Long> = emptyList(),
    val selectedFolders: Set<Long> = emptySet(),
    val selectedCards: Set<Long> = emptySet(),
    val selectionMode: Boolean = false,
    val deleting: Boolean = false,
    val arranging: Boolean = false,
    val moveDestinationId: Long? = null,
    val libraryImages: List<String> = emptyList(),
    val imageReferences: List<ImageReference> = emptyList(),
    val drafts: List<ContentDraft> = emptyList(),
    val draftIndex: Int = 0,
    val pendingImages: List<String> = emptyList(),
    val requestedImageSource: EditorImageSource? = null,
    val undoCount: Int = 0,
    val busy: Boolean = false,
    val loading: Boolean = true,
    val errorMessage: String? = null,
    val settings: AppSettings = AppSettings(),
) {
    val draft: ContentDraft? get() = drafts.getOrNull(draftIndex)
    val canGoBack: Boolean get() = currentFolderId != StarterVocabulary.ROOT_ID
    val canChooseMoveDestination: Boolean get() = selectionMode && !deleting && !arranging &&
        !loading && !busy && (selectedFolders.isNotEmpty() || selectedCards.isNotEmpty())

    internal fun moveDestinationPath(id: Long): List<KansioEntity> {
        val foldersById = allFolders.associateBy { it.folder.id }
        val visited = mutableSetOf<Long>()
        val path = mutableListOf<KansioEntity>()
        var current = foldersById[id]?.folder
        while (current != null && !current.isDeleted && current.id !in selectedFolders && visited.add(current.id)) {
            path += current
            if (current.id == StarterVocabulary.ROOT_ID && current.parentId == null) return path.asReversed()
            current = current.parentId?.let { foldersById[it]?.folder }
        }
        return emptyList()
    }

    internal fun moveDestinationIssue(id: Long): String? {
        val destination = moveDestinationPath(id).lastOrNull()
            ?: return "Kansiota ei voi käyttää siirtokohteena."
        return when {
            id == currentFolderId -> "Kohteet ovat jo tässä kansiossa."
            destination.pageType == "GRID" -> null
            destination.pageType == "VSD" && selectedFolders.isEmpty() -> null
            destination.pageType == "VSD" -> "Tilannekuvasivulle voi siirtää vain kuvakortteja."
            else -> "Kansiota ei voi käyttää siirtokohteena."
        }
    }
    fun imageInUse(path: String): Boolean = imageReferences.any { it.imagePath == path } ||
        drafts.any { draft -> draft.folder?.vsdBgPath == path || draft.images.any { it.imagePath == path } }
    fun otherPinnedCount(card: KuvakorttiEntity): Int {
        val editedIds = drafts.mapNotNull { it.card?.id?.takeIf { id -> id != 0L } }.toSet()
        return coreWords.count { it.card.id !in editedIds && it.card.id != card.id } +
            drafts.filterIndexed { index, _ -> index != draftIndex }.count { it.card?.isCoreWord == true }
    }
    val canToggleCore: Boolean get() = draft?.card?.let {
        CoreWordPolicy.canToggle(it.isCoreWord, otherPinnedCount(it))
    } ?: false
}
