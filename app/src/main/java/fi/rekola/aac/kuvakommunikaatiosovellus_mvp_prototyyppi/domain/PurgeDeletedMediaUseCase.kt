package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.AacRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PurgeDeletedMediaUseCase(
    private val repository: AacRepository,
    private val storage: MediaStorageManager,
) {
    /** Kutsu muokkausistunnon päätyttyä, kun poistoja ei enää voi kumota. Virheet välittyvät kutsujalle. */
    suspend operator fun invoke() {
        val paths = repository.purgeDeleted()
        withContext(Dispatchers.IO) { storage.deleteFiles(paths) }
    }
}
