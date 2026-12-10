package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DatabaseSeeder(private val database: AppDatabase) {
    private val mutex = Mutex()
    private var initialized = false

    suspend fun ensureSeeded() = mutex.withLock {
        if (!initialized) {
            database.withTransaction {
                if (database.kansioDao().count() == 0) {
                    StarterVocabulary.folders.forEach { database.kansioDao().insert(it) }
                    StarterVocabulary.cards.forEach { database.kuvakorttiDao().insert(it) }
                    StarterVocabulary.images.forEach { database.kuvaresurssiDao().insert(it) }
                }
            }
            initialized = true
        }
    }
}
