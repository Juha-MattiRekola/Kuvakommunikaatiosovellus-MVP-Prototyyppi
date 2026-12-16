package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/** Käyttää sovellukseen pakattua mallia. Kuva ei poistu laitteelta eikä vaadi mallin latausta. */
class MlKitVsdObjectDetector(private val storage: MediaStorageManager) : VsdObjectDetector {
    override suspend fun detect(relativePath: String): List<VsdSuggestion> = withContext(Dispatchers.IO) {
        val bitmap = storage.decodeUpright(storage.resolve(relativePath), maxSide = 1280)
            ?: throw IOException("Kuvaa ei voitu lukea.")
        try {
            ensureActive()
            val options = ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build()
            val client = ObjectDetection.getClient(options)
            try {
                // ML Kit voi lukea kuvaa vielä editorin sulkeuduttua. Odota tehtävän päättymistä
                // myös peruutuksessa ennen kuin suljet tunnistimen ja vapautat bittikartan.
                val task = client.process(InputImage.fromBitmap(bitmap, 0))
                val objects = suspendCoroutine<List<DetectedObject>> { continuation ->
                    task.addOnCompleteListener {
                        if (it.isSuccessful) continuation.resume(it.result)
                        else continuation.resumeWithException(it.exception ?: IOException("Tunnistus keskeytyi."))
                    }
                }
                ensureActive()
                VsdSuggestedHotspotMapper.map(bitmap.width, bitmap.height, objects.map { obj ->
                    val box = obj.boundingBox
                    DetectionBox(box.left, box.top, box.right, box.bottom,
                        obj.labels.maxByOrNull { it.confidence }?.text)
                })
            } finally {
                client.close()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
