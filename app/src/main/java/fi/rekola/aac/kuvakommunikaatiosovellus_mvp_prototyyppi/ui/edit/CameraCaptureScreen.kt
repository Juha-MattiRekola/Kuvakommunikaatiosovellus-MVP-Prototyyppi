package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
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
fun CameraCaptureScreen(storage: MediaStorageManager, onAccept: (String) -> Unit, onCancel: () -> Unit,
    mode: CameraCaptureMode = CameraCaptureMode.SQUARE_CARD) {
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
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }
    var frontCamera by remember { mutableStateOf(false) }
    val active = remember { AtomicBoolean(true) }
    val temporary = remember { mutableListOf<File>() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        if (!it) error = "Kameran käyttöä ei sallittu. Voit valita kuvan galleriasta."
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(allowed, lifecycle, previewSize) {
        var provider: ProcessCameraProvider? = null
        var disposed = false
        if (allowed && previewSize.width > 0 && previewSize.height > 0) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!disposed) {
                    try {
                        provider = future.get()
                        val camera = checkNotNull(provider)
                        val selector = if (camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
                            CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                        frontCamera = selector == CameraSelector.DEFAULT_FRONT_CAMERA
                        val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                        preview.targetRotation = rotation
                        capture.targetRotation = rotation
                        preview.setSurfaceProvider(previewView.surfaceProvider)
                        val viewport = ViewPort.Builder(Rational(previewSize.width, previewSize.height), rotation)
                            .setScaleType(ViewPort.FILL_CENTER).setLayoutDirection(previewView.layoutDirection).build()
                        val group = UseCaseGroup.Builder().setViewPort(viewport)
                            .addUseCase(preview).addUseCase(capture).build()
                        camera.bindToLifecycle(lifecycle, selector, group)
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
        if (photo == null) Text(if (mode == CameraCaptureMode.VSD_SCENE)
            "Tilannekuva: koko kehystetty näkymä tallennetaan." else "Korttikuva: neliön sisällä oleva alue tallennetaan.")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (photo != null) AsyncImage(photo, "Otettu ja rajattu kuva", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else if (allowed) {
                AndroidView({ previewView }, Modifier.fillMaxSize().onSizeChanged { previewSize = it })
                val guideSide = minOf(maxWidth, maxHeight) * CameraCropGeometry.GUIDE_FRACTION
                val guide = if (mode == CameraCaptureMode.SQUARE_CARD) Modifier.size(guideSide)
                    else Modifier.size(maxWidth * CameraCropGeometry.GUIDE_FRACTION,
                        maxHeight * CameraCropGeometry.GUIDE_FRACTION)
                Box(guide.border(BorderStroke(4.dp, Color.White)))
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
                    val viewSize = previewSize
                    val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = frontCamera }
                    capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).setMetadata(metadata).build(), executor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                if (active.get()) scope.launch {
                                    try {
                                        withContext(NonCancellable) {
                                            withContext(Dispatchers.IO) { cropCameraPhoto(file, viewSize) }
                                            if (active.get()) photo = file
                                            else file.delete()
                                        }
                                    } catch (failure: IOException) {
                                        Log.e("CameraCapture", "Kuvan rajaaminen epäonnistui.", failure)
                                        error = "Kuvaa ei voitu rajata. Yritä uudelleen."
                                    } finally { busy = false }
                                }
                                else if (file.exists() && !file.delete())
                                    Log.e("CameraCapture", "Tilapäisen kuvan poistaminen epäonnistui.")
                            }

                            private fun cropCameraPhoto(file: File, viewSize: IntSize) {
                                val source = BitmapFactory.decodeFile(file.absolutePath) ?: throw IOException("Kuvaa ei voitu lukea.")
                                var oriented: Bitmap? = null
                                var cropped: Bitmap? = null
                                try {
                                    val matrix = Matrix()
                                    when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                                        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
                                        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
                                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                                        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
                                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
                                    }
                                    val normalized = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                                    oriented = normalized
                                    val bounds = CameraCropGeometry.crop(normalized.width, normalized.height,
                                        viewSize.width, viewSize.height, mode)
                                    val croppedImage = Bitmap.createBitmap(normalized, bounds.left, bounds.top, bounds.width, bounds.height)
                                    cropped = croppedImage
                                    file.outputStream().use {
                                        if (!croppedImage.compress(Bitmap.CompressFormat.JPEG, 95, it)) throw IOException("Kuvaa ei voitu tallentaa.")
                                    }
                                } finally {
                                    cropped?.takeUnless { it === oriented || it === source }?.recycle()
                                    oriented?.takeUnless { it === source }?.recycle()
                                    source.recycle()
                                }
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
