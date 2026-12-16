package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

fun VsdHotspotEntity.asFeedbackCard() = KuvakorttiEntity(
    id = -id, folderId = folderId, label = label, audioPath = audioPath,
    bgColor = -1, borderColor = -16777216, textColor = -16777216,
    wordForms = wordForms,
)

data class AudioFeedbackState(
    val isTtsReady: Boolean = false,
    val finnishVoiceAvailable: Boolean = false,
    val isSpeaking: Boolean = false,
    val errorMessage: String? = null,
    val playbackIndex: Int? = null,
    val sequenceId: Long? = null,
)

/** Erottaa valinnan laitekohtaisesta toistosta. Puheen käynnistymistä ei voi päätellä napautuksen ajasta. */
interface AudioFeedback {
    val state: StateFlow<AudioFeedbackState>

    /** Tavalliset komennot käynnistävät asynkronisen toiston; virheitä seurataan state-virrasta. */
    suspend fun speakCard(card: KuvakorttiEntity)
    suspend fun speakFolder(folder: KansioEntity)
    suspend fun speakCardWithSyllables(card: KuvakorttiEntity)
    suspend fun speakFolderWithSyllables(folder: KansioEntity)
    suspend fun speakSequence(cards: List<KuvakorttiEntity>)
    /** Odottaa sekvenssin loppuun. State raportoi tunnisteen ja todella alkaneen äänen indeksin. Peruutus pysäyttää oman sekvenssin. */
    suspend fun speakMessageSequence(cards: List<KuvakorttiEntity>, sequenceId: Long)
    /** Puhuu tekstin yhtenä jaksona. UTF-16-välit viittaavat tekstiin; peruuta palautettu Job lopettaaksesi toiston. */
    suspend fun speakUnified(text: String, onRange: (start: Int, endExclusive: Int) -> Unit): Job
    suspend fun stop()
    suspend fun release()
}

/**
 * Yksi toisto kerrallaan, myös viestipalkissa. Uusi komento odottaa edellisen siivouksen.
 * Asetukset luetaan repositorysta kerran lausetta kohti. Ilman suomen ääntä äänitteet
 * toimivat edelleen; muuta kieltä ei käytetä huomaamatta suomen sijaan.
 */
class AudioFeedbackService(
    context: Context,
    private val storage: MediaStorageManager,
    private val settings: Flow<AppSettings>,
) : AudioFeedback {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playback = ReplacingPlayback(scope)
    private val commands = Mutex()
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
            ) {
                mutableState.value = mutableState.value.copy(errorMessage = "Äänentoisto keskeytyi.")
                playback.cancel()
            }
        }, handler)
        .build()
    private val mutableState = MutableStateFlow(AudioFeedbackState())
    override val state = mutableState.asStateFlow()
    private val ttsInitialized = CompletableDeferred<Boolean>()
    private var tts: TextToSpeech? = null
    private data class PendingUtterance(
        val id: String,
        val continuation: CancellableContinuation<Unit>,
        val onStart: () -> Unit,
        val onRange: (Int, Int) -> Unit,
    )
    private var utterance: PendingUtterance? = null
    private var released = false

    init {
        scope.launch {
            tts = TextToSpeech(appContext) { status ->
                handler.post { if (!released) initializeTts(status) }
            }
        }
    }

    private fun initializeTts(status: Int) {
        val engine = tts
        if (released || engine == null) return
        if (status != TextToSpeech.SUCCESS) {
            mutableState.value = mutableState.value.copy(errorMessage = "Puhepalvelua ei voitu käynnistää.")
            ttsInitialized.complete(false)
            return
        }
        engine.setAudioAttributes(attributes)
        val language = engine.setLanguage(Locale.forLanguageTag("fi-FI"))
        val available = language >= TextToSpeech.LANG_AVAILABLE
        // Suosi asennettua ääntä, joka toimii myös ilman verkkoyhteyttä.
        engine.voices?.firstOrNull {
            it.locale.language == "fi" && !it.isNetworkConnectionRequired
        }?.let { engine.voice = it }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                scope.launch {
                    activeUtterance(utteranceId)?.onStart?.invoke()
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                scope.launch {
                    activeUtterance(utteranceId)?.onRange?.invoke(start, end)
                }
            }

            override fun onDone(utteranceId: String?) = completeUtterance(utteranceId, null)

            override fun onStop(utteranceId: String?, interrupted: Boolean) =
                completeUtterance(utteranceId, IOException("Puheen toistaminen keskeytyi."))

            @Deprecated("Androidin vanhan TTS-rajapinnan takaisinkutsu")
            override fun onError(utteranceId: String?) =
                completeUtterance(utteranceId, IOException("Puheen toistaminen epäonnistui."))

            override fun onError(utteranceId: String?, errorCode: Int) =
                completeUtterance(utteranceId, IOException("Puheen toistaminen epäonnistui ($errorCode)."))
        })
        mutableState.value = mutableState.value.copy(
            isTtsReady = true,
            finnishVoiceAvailable = available,
            errorMessage = if (available) null else "Suomenkielinen puheääni puuttuu. Asenna se laitteen asetuksista.",
        )
        ttsInitialized.complete(available)
    }

    private fun activeUtterance(id: String?) =
        utterance?.takeIf { it.id == id && it.continuation.isActive }

    private fun completeUtterance(id: String?, error: IOException?) {
        scope.launch {
            val pending = activeUtterance(id) ?: return@launch
            utterance = null
            if (error == null) pending.continuation.resume(Unit)
            else pending.continuation.resumeWithException(error)
        }
    }

    override suspend fun speakCard(card: KuvakorttiEntity) = speakSequence(listOf(card))

    override suspend fun speakFolder(folder: KansioEntity) =
        replace(listOf(AudioPlaybackItem.folder(folder)))

    override suspend fun speakCardWithSyllables(card: KuvakorttiEntity) =
        replace(listOf(AudioPlaybackItem.card(card, withSyllables = true)))

    override suspend fun speakFolderWithSyllables(folder: KansioEntity) =
        replace(listOf(AudioPlaybackItem.folder(folder, withSyllables = true)))

    override suspend fun speakSequence(cards: List<KuvakorttiEntity>) = replace(cards.map {
        AudioPlaybackItem.card(it)
    })

    override suspend fun speakMessageSequence(cards: List<KuvakorttiEntity>, sequenceId: Long) {
        val job = startPlayback { play(cards.map { AudioPlaybackItem.card(it) }, sequenceId) }
        try {
            job.join()
        } finally {
            withContext(NonCancellable) { job.cancelAndJoin() }
        }
    }

    override suspend fun speakUnified(text: String, onRange: (Int, Int) -> Unit): Job = startPlayback {
        if (text.isNotBlank()) withPlayback(null) { currentSettings ->
            val params = AudioParams.combine(currentSettings)
            playUnifiedSpeech(text, params.speechRate, onRange) { started, range ->
                speakText(text, params, started, range)
            }
        }
    }

    private suspend fun startPlayback(play: suspend () -> Unit): Job = withContext(Dispatchers.Main.immediate) {
        commands.withLock {
            check(!released) { "Äänipalvelu on jo suljettu." }
            playback.replace(play)
        }
    }

    private suspend fun replace(items: List<AudioPlaybackItem>) {
        startPlayback { if (items.isNotEmpty()) play(items, null) }
    }

    private suspend fun play(items: List<AudioPlaybackItem>, sequenceId: Long?) =
        withPlayback(sequenceId) { currentSettings ->
            for ((index, item) in items.withIndex()) {
                val params = AudioParams.combine(currentSettings, item.card)
                val started = {
                    mutableState.value = mutableState.value.copy(playbackIndex = index.takeIf { sequenceId != null })
                }
                playWithSyllables(
                    words = item.syllables(),
                    normal = {
                        val file = item.path?.takeIf(String::isNotBlank)?.let { storage.resolve(it) }
                        if (file != null && file.isFile) {
                            playRecording(file, item.startMs, item.endMs, params.volume, started)
                        } else {
                            speakText(item.text, params, started)
                        }
                    },
                    speak = { syllable ->
                        val rate = (params.speechRate * syllable.rateMultiplier).coerceIn(0.5f, 2f)
                        speakText(syllable.text, params.copy(speechRate = rate))
                    },
                    silence = { speakSilence(it) },
                )
            }
        }

    private suspend fun withPlayback(sequenceId: Long?, play: suspend (AppSettings) -> Unit) {
        var focused = false
        try {
            mutableState.value = mutableState.value.copy(isSpeaking = true, errorMessage = null,
                playbackIndex = null, sequenceId = sequenceId)
            val currentSettings = settings.first()
            if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                throw IOException("Äänentoisto ei ole nyt käytettävissä.")
            }
            focused = true
            play(currentSettings)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            report(error)
        } catch (error: IllegalArgumentException) {
            report(error)
        } catch (error: IllegalStateException) {
            report(error)
        } catch (error: SecurityException) {
            report(error)
        } finally {
            utterance = null
            tts?.stop()
            if (focused) audioManager.abandonAudioFocusRequest(focusRequest)
            mutableState.value = mutableState.value.copy(isSpeaking = false, playbackIndex = null, sequenceId = null)
        }
    }

    private suspend fun speakText(
        text: CharSequence,
        params: AudioParams,
        onStart: () -> Unit = {},
        onRange: (Int, Int) -> Unit = { _, _ -> },
    ) {
        val engine = finnishEngine()
        if (engine.setSpeechRate(params.speechRate) == TextToSpeech.ERROR ||
            engine.setPitch(params.speechPitch) == TextToSpeech.ERROR
        ) throw IOException("Puheasetuksia ei voitu ottaa käyttöön.")
        awaitUtterance(onStart, onRange) { id ->
            val bundle = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, params.volume) }
            engine.speak(text, TextToSpeech.QUEUE_ADD, bundle, id)
        }
    }

    private suspend fun finnishEngine(): TextToSpeech {
        if (withTimeoutOrNull(10_000) { ttsInitialized.await() } != true) {
            throw IOException("Suomenkielinen puheääni ei ole käytettävissä. Tarkista laitteen puheasetukset.")
        }
        return checkNotNull(tts)
    }

    private suspend fun speakSilence(durationMs: Long) {
        val engine = finnishEngine()
        awaitUtterance { id -> engine.playSilentUtterance(durationMs, TextToSpeech.QUEUE_ADD, id) }
    }

    private suspend fun awaitUtterance(
        onStart: () -> Unit = {},
        onRange: (Int, Int) -> Unit = { _, _ -> },
        enqueue: (String) -> Int,
    ) {
        suspendCancellableCoroutine { continuation ->
            val id = UUID.randomUUID().toString()
            utterance = PendingUtterance(id, continuation, onStart, onRange)
            if (enqueue(id) == TextToSpeech.ERROR) {
                utterance = null
                continuation.resumeWithException(IOException("Puheen toistaminen epäonnistui."))
            }
        }
    }

    private suspend fun playRecording(file: File, startMs: Int, endMs: Int, volume: Float, onStart: () -> Unit) {
        val player = MediaPlayer()
        val prepared = CompletableDeferred<Unit>()
        val seeked = CompletableDeferred<Unit>()
        val completed = CompletableDeferred<Unit>()
        try {
            player.setAudioAttributes(attributes)
            player.setVolume(volume, volume)
            player.setOnPreparedListener { prepared.complete(Unit) }
            player.setOnSeekCompleteListener { seeked.complete(Unit) }
            player.setOnCompletionListener { completed.complete(Unit) }
            player.setOnErrorListener { _, what, extra ->
                val error = IOException("Äänitteen toistaminen epäonnistui ($what, $extra).")
                prepared.completeExceptionally(error)
                seeked.completeExceptionally(error)
                completed.completeExceptionally(error)
                true
            }
            player.setDataSource(file.absolutePath)
            player.prepareAsync()
            prepared.await()
            val start = startMs.coerceAtLeast(0)
            val end = if (endMs > startMs) endMs.coerceAtMost(player.duration) else player.duration
            if (start >= end) throw IOException("Äänitteen rajaus on tyhjä tai tiedoston ulkopuolella.")
            player.seekTo(start.toLong(), MediaPlayer.SEEK_CLOSEST)
            seeked.await()
            player.start()
            onStart()
            while (!completed.isCompleted) {
                val remaining = end - player.currentPosition
                if (remaining <= 0) break
                delay(remaining.toLong().coerceIn(1, 20))
            }
            if (completed.isCompleted) completed.await() else player.pause()
        } finally {
            player.release()
        }
    }

    private fun report(error: Exception) {
        Log.e("AudioFeedbackService", "Äänentoisto epäonnistui.", error)
        mutableState.value = mutableState.value.copy(errorMessage =
            "Äänentoisto epäonnistui. Tarkista laitteen puheasetukset ja äänitiedosto.",
        )
    }

    override suspend fun stop() = withContext(Dispatchers.Main.immediate) {
        commands.withLock {
            playback.stop()
        }
    }

    override suspend fun release() = withContext(NonCancellable + Dispatchers.Main.immediate) {
        commands.withLock {
            if (!released) {
                playback.stop()
                released = true
                tts?.shutdown()
                tts = null
                mutableState.value = mutableState.value.copy(
                    isTtsReady = false, finnishVoiceAvailable = false, isSpeaking = false,
                )
                scope.cancel()
            }
        }
    }
}
