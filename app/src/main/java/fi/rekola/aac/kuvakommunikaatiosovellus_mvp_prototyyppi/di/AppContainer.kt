package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.di

import android.content.Context
import androidx.room.Room
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.SettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.aacSettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.AppDatabase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.AacRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.PurgeDeletedMediaUseCase
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedback
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.AudioFeedbackService
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.HapticFeedbackHelper
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.VoiceRecorderService
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup.BackupArchiveService
import java.io.File
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.MlKitVsdObjectDetector
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdObjectDetector

/** Sovelluksen yhteiset palvelut. ML Kitin natiivitunnistin avataan vain pyynnön ajaksi. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = Room.databaseBuilder(appContext, AppDatabase::class.java, "aac.db")
        .addMigrations(AppDatabase.MIGRATION_1_2).build()
    val settingsDataStore = SettingsDataStore(appContext.aacSettingsDataStore)
    val repository = AacRepository(database, settingsDataStore)
    val mediaStorageManager = MediaStorageManager(appContext)
    val vsdObjectDetector: VsdObjectDetector = MlKitVsdObjectDetector(mediaStorageManager)
    val backupArchiveService = BackupArchiveService(repository, settingsDataStore,
        mediaStorageManager, File(appContext.cacheDir, "backup"))
    private val audioDelegate = lazy { AudioFeedbackService(appContext, mediaStorageManager, repository.settings) }
    val audioFeedbackService: AudioFeedback by audioDelegate
    private val recorderDelegate = lazy { VoiceRecorderService(appContext, mediaStorageManager) }
    val voiceRecorderService by recorderDelegate
    private val hapticDelegate = lazy { HapticFeedbackHelper(appContext) }
    val hapticFeedbackHelper by hapticDelegate
    val touchInputGuard = TouchInputGuard()
    val wordFormsParser = WordFormsParser
    val purgeDeletedMedia = PurgeDeletedMediaUseCase(repository, mediaStorageManager)

    /** Palvelut ovat sovelluksen laajuisia; UI:n sulkeutuessa riittää yleensä toiston stop. */
    suspend fun release() {
        try {
            if (audioDelegate.isInitialized()) audioFeedbackService.release()
        } finally {
            try {
                if (recorderDelegate.isInitialized()) voiceRecorderService.release()
            } finally {
                if (hapticDelegate.isInitialized()) hapticFeedbackHelper.release()
                touchInputGuard.reset()
            }
        }
    }
}
