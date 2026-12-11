package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0,
    val errorMessage: String? = null,
)

data class RecordedAudio(val relativePath: String, val durationMs: Long)

/** UI pyytää RECORD_AUDIO-luvan ennen start-kutsua. Epäonnistuneet tiedostot poistetaan. */
class VoiceRecorderService(context: Context, private val storage: MediaStorageManager) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(RecordingState())
    val state = mutableState.asStateFlow()
    private var recorder: MediaRecorder? = null
    private var currentPath: String? = null
    private var ticker: Job? = null
    private var released = false

    suspend fun start() = withContext(Dispatchers.Main.immediate) {
        mutex.withLock {
            check(!released) { "Nauhuri on jo suljettu." }
            check(recorder == null) { "Nauhoitus on jo käynnissä." }
            check(currentPath == null) { "Peruuta keskeneräinen nauhoitus ennen uutta nauhoitusta." }
            if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                mutableState.value = RecordingState(errorMessage = "Salli mikrofonin käyttö ennen nauhoitusta.")
                throw SecurityException("Salli mikrofonin käyttö ennen nauhoitusta.")
            }
            var started = false
            try {
                currentPath = storage.createAudioPath()
                val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(appContext)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                recorder = newRecorder
                newRecorder.apply {
                    // VOICE_RECOGNITION ohittaa automaattisen vahvistuksen, joka säröytti lähiäänitteitä.
                    setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioChannels(1)
                    setAudioSamplingRate(44_100)
                    setAudioEncodingBitRate(128_000)
                    setOutputFile(storage.resolve(checkNotNull(currentPath)).absolutePath)
                    setOnErrorListener { failedRecorder, _, _ ->
                        scope.launch {
                            mutex.withLock {
                                if (recorder === failedRecorder) {
                                    try {
                                        discard()
                                        mutableState.value = RecordingState(
                                            errorMessage = "Nauhoitus keskeytyi. Yritä uudelleen.",
                                        )
                                    } catch (error: IOException) {
                                        Log.e("VoiceRecorderService", "Äänitteen poistaminen epäonnistui.", error)
                                        mutableState.value = RecordingState(
                                            errorMessage = "Keskeneräistä äänitettä ei voitu poistaa. Peruuta nauhoitus uudelleen.",
                                        )
                                    }
                                }
                            }
                        }
                    }
                    prepare()
                    start()
                }
                val startedAt = SystemClock.elapsedRealtime()
                mutableState.value = RecordingState(isRecording = true)
                ticker = scope.launch {
                    while (isActive) {
                        mutableState.value = mutableState.value.copy(
                            durationMs = SystemClock.elapsedRealtime() - startedAt,
                        )
                        delay(50)
                    }
                }
                started = true
            } finally {
                if (!started) {
                    try {
                        discard()
                    } finally {
                        mutableState.value = RecordingState(errorMessage = "Nauhoitusta ei voitu aloittaa.")
                    }
                }
            }
        }
    }

    suspend fun stop(): RecordedAudio = withContext(Dispatchers.Main.immediate) {
        mutex.withLock {
            check(!released) { "Nauhuri on jo suljettu." }
            val active = checkNotNull(recorder) { "Nauhoitus ei ole käynnissä." }
            val path = checkNotNull(currentPath)
            ticker?.cancel()
            ticker = null
            var completed = false
            try {
                // MediaRecorder.stop voi epäonnistua, jos ääntä ei ole vielä kertynyt.
                active.stop()
                active.release()
                recorder = null
                mutableState.value = mutableState.value.copy(isRecording = false)
                val duration = readDurationMs(path)
                mutableState.value = RecordingState(durationMs = duration)
                currentPath = null
                completed = true
                RecordedAudio(path, duration)
            } finally {
                if (!completed) {
                    try {
                        discard()
                    } finally {
                        mutableState.value = RecordingState(
                            errorMessage = "Äänitettä ei voitu tallentaa. Nauhoita uudelleen.",
                        )
                    }
                }
            }
        }
    }

    suspend fun cancel() = withContext(Dispatchers.Main.immediate) {
        mutex.withLock {
            check(!released) { "Nauhuri on jo suljettu." }
            discard()
            mutableState.value = RecordingState()
        }
    }

    suspend fun readDurationMs(relativePath: String): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(storage.resolve(relativePath).absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: throw IOException("Äänitteen kestoa ei voitu lukea.")
            if (duration <= 0) throw IOException("Äänite on tyhjä.")
            duration
        } finally {
            retriever.release()
        }
    }

    suspend fun release() = withContext(NonCancellable + Dispatchers.Main.immediate) {
        mutex.withLock {
            if (!released) {
                try {
                    discard()
                } finally {
                    released = true
                    mutableState.value = RecordingState()
                    scope.cancel()
                }
            }
        }
    }

    private fun discard() {
        ticker?.cancel()
        ticker = null
        try {
            recorder?.release()
        } finally {
            recorder = null
            val path = currentPath
            mutableState.value = mutableState.value.copy(isRecording = false)
            path?.let { storage.delete(it) }
            currentPath = null
        }
    }
}
