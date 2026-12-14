package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.AacRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PurgeDeletedMediaUseCase(
    private val repository: AacRepository,
    private val storage: MediaStorageManager,
) {
    private val pendingPaths = linkedSetOf<String>()
    /** Kutsu muokkausistunnon päätyttyä, kun poistoja ei enää voi kumota. Virheet välittyvät kutsujalle. */
    suspend operator fun invoke() {
        // Tallennetut omat kuvat säilyvät Kirjastossasi, vaikka viimeinen kortti poistetaan.
        pendingPaths += repository.purgeDeleted().filterNot { it.startsWith("images/") }
        withContext(Dispatchers.IO) {
            pendingPaths.toList().forEach { path ->
                storage.delete(path)
                pendingPaths.remove(path)
            }
        }
    }
}
