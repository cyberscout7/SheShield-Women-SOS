package com.sheshield.sos.sos

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Silent evidence capture with CameraX (no preview on screen):
 * one photo from each camera (back = surroundings, front = attacker/face),
 * then a short video from the back camera.
 *
 * Bound to the foreground service's lifecycle (LifecycleService is a LifecycleOwner).
 * Video is recorded WITHOUT sound because the microphone is already used by the
 * audio-evidence recorder.
 */
class EvidenceCamera(private val context: Context) {

    private val mainExecutor = ContextCompat.getMainExecutor(context)

    val dir: File get() = File(context.filesDir, "evidence").apply { mkdirs() }

    suspend fun capture(owner: LifecycleOwner, videoSeconds: Int): List<File> = withContext(Dispatchers.Main) {
        if (!context.hasPermission(PermissionPolicy.CAMERA)) return@withContext emptyList()
        val provider = cameraProvider() ?: return@withContext emptyList()
        val files = mutableListOf<File>()
        try {
            for (selector in listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)) {
                if (!runCatching { provider.hasCamera(selector) }.getOrDefault(false)) continue
                takePhoto(provider, owner, selector)?.let(files::add)
            }
            if (videoSeconds > 0 && runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) {
                recordVideo(provider, owner, videoSeconds)?.let(files::add)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Evidence capture failed", e)
        } finally {
            runCatching { provider.unbindAll() }
        }
        files
    }

    private suspend fun cameraProvider(): ProcessCameraProvider? = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ cont.resume(runCatching { future.get() }.getOrNull()) }, mainExecutor)
    }

    private suspend fun takePhoto(provider: ProcessCameraProvider, owner: LifecycleOwner, selector: CameraSelector): File? {
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
        provider.unbindAll()
        provider.bindToLifecycle(owner, selector, capture)
        delay(700) // let auto-exposure settle; first frame is often dark
        val side = if (selector == CameraSelector.DEFAULT_FRONT_CAMERA) "front" else "back"
        val file = newFile("photo_$side", "jpg")
        val ok = withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                capture.takePicture(
                    ImageCapture.OutputFileOptions.Builder(file).build(),
                    mainExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) = cont.resume(true)
                        override fun onError(exception: ImageCaptureException) {
                            Log.w(TAG, "Photo failed", exception)
                            cont.resume(false)
                        }
                    },
                )
            }
        } ?: false
        provider.unbind(capture)
        return file.takeIf { ok && it.length() > 0 } ?: run { file.delete(); null }
    }

    private suspend fun recordVideo(provider: ProcessCameraProvider, owner: LifecycleOwner, seconds: Int): File? {
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .build()
        val videoCapture = VideoCapture.withOutput(recorder)
        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, videoCapture)
        val file = newFile("video", "mp4")

        var onFinalized: ((Boolean) -> Unit)? = null
        val recording = videoCapture.output
            .prepareRecording(context, FileOutputOptions.Builder(file).build())
            .start(mainExecutor) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    if (event.hasError()) Log.w(TAG, "Video error ${event.error}", event.cause)
                    onFinalized?.invoke(!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE)
                }
            }
        delay(seconds * 1_000L)
        val ok = withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                onFinalized = { success -> if (cont.isActive) cont.resume(success) }
                recording.stop()
            }
        } ?: false
        provider.unbind(videoCapture)
        return file.takeIf { ok && it.length() > 0 } ?: run { file.delete(); null }
    }

    private fun newFile(prefix: String, ext: String): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(dir, "${prefix}_$stamp.$ext")
    }

    private companion object { const val TAG = "EvidenceCamera" }
}
