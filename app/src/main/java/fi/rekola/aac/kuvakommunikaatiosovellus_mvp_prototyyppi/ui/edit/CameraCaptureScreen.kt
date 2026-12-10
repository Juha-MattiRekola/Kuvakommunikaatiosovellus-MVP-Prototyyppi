package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CameraCaptureScreen(storage: MediaStorageManager, onAccept: (String) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<File?>(null) }
    val capture = remember { ImageCapture.Builder().build() }
    val preview = remember { Preview.Builder().build() }
    val previewView = remember { PreviewView(context) }
    val active = remember { AtomicBoolean(true) }
    val temporary = remember { mutableListOf<File>() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        if (!it) error = "Kameran käyttöä ei sallittu. Voit valita kuvan galleriasta."
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(allowed, lifecycle) {
        var provider: ProcessCameraProvider? = null
        var disposed = false
        if (allowed) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!disposed) {
                    try {
                        provider = future.get()
                        val camera = checkNotNull(provider)
                        val selector = if (camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
                            CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                        preview.setSurfaceProvider(previewView.surfaceProvider)
                        camera.bindToLifecycle(lifecycle, selector, preview, capture)
                        ready = true
                    } catch (failure: ExecutionException) {
                        Log.e("CameraCapture", "Kameran avaaminen epäonnistui.", failure)
                        error = "Kameraa ei voi avata."
                    } catch (failure: IllegalArgumentException) {
                        Log.e("CameraCapture", "Kameraa ei löydy.", failure)
                        error = "Laitteessa ei ole käytettävää kameraa."
                    } catch (failure: IllegalStateException) {
                        Log.e("CameraCapture", "Kameran avaaminen epäonnistui.", failure)
                        error = "Kameraa ei voi avata."
                    } catch (failure: SecurityException) {
                        Log.e("CameraCapture", "Kameran lupa puuttuu.", failure)
                        error = "Salli kameran käyttö."
                    }
                }
            }, executor)
        }
        onDispose { disposed = true; ready = false; provider?.unbind(preview, capture) }
    }
    DisposableEffect(Unit) {
        onDispose {
            active.set(false)
            temporary.forEach { file ->
                if (file.exists() && !file.delete()) Log.e("CameraCapture", "Tilapäisen kuvan poistaminen epäonnistui.")
            }
        }
    }
    BackHandler { if (!busy) onCancel() }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (photo == null) "Ota kuva" else "Tarkista kuva", style = MaterialTheme.typography.titleLarge)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (photo != null) AsyncImage(photo, "Otettu kuva", Modifier.fillMaxSize())
            else if (allowed) {
                AndroidView({ previewView }, Modifier.fillMaxSize())
                Box(Modifier.fillMaxWidth(.9f).aspectRatio(1f).border(BorderStroke(4.dp, Color.White)))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!allowed) EditButton("Salli kamera", Icons.Default.CameraAlt) { permission.launch(Manifest.permission.CAMERA) }
            if (photo == null && allowed) EditButton("Ota kuva", Icons.Default.CameraAlt, ready && !busy) {
                try {
                    error = null
                    val file = File.createTempFile("aac_camera_", ".jpg", context.cacheDir)
                    temporary += file
                    busy = true
                    capture.targetRotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                    capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                if (active.get()) { photo = file; busy = false }
                                else if (file.exists() && !file.delete())
                                    Log.e("CameraCapture", "Tilapäisen kuvan poistaminen epäonnistui.")
                            }
                            override fun onError(exception: ImageCaptureException) {
                                Log.e("CameraCapture", "Kuvan ottaminen epäonnistui.", exception)
                                if (active.get()) { error = "Kuvan ottaminen epäonnistui. Yritä uudelleen."; busy = false }
                            }
                        })
                } catch (failure: IOException) {
                    Log.e("CameraCapture", "Kuvatiedoston luominen epäonnistui.", failure)
                    error = "Kuvaa ei voitu tallentaa."
                    busy = false
                } catch (failure: SecurityException) {
                    Log.e("CameraCapture", "Kameran lupa puuttuu.", failure)
                    error = "Kameran lupa puuttuu. Salli kameran käyttö laitteen asetuksista."
                    busy = false
                } catch (failure: IllegalStateException) {
                    Log.e("CameraCapture", "Kamera ei ole valmis.", failure)
                    error = "Kamera ei ole valmis. Yritä uudelleen."
                    busy = false
                }
            }
            if (photo != null) {
                EditButton("Yritä uudelleen", Icons.Default.Replay, !busy) { photo = null }
                EditButton("OK", Icons.Default.Check, !busy) {
                    val file = checkNotNull(photo)
                    busy = true
                    scope.launch {
                        try {
                            withContext(NonCancellable) {
                                val path = withContext(Dispatchers.IO) { file.inputStream().use { storage.copyImage(it, "jpg") } }
                                onAccept(path)
                            }
                        } catch (failure: IOException) {
                            Log.e("CameraCapture", "Kuvan tallentaminen epäonnistui.", failure)
                            error = "Kuvaa ei voitu tallentaa. Yritä uudelleen."
                        } finally { busy = false }
                    }
                }
            }
            EditButton("Peruuta", Icons.Default.Close, !busy, onClick = onCancel)
        }
    }
}
