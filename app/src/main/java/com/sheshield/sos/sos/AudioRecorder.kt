package com.sheshield.sos.sos

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Records a short audio clip as evidence (like Himmat Plus' auto-captured clip).
 *
 * SYLLABUS: Multithreading with an Executor. A single-thread scheduled executor
 * stops the recording after N seconds without blocking the main thread.
 */
class AudioRecorder(private val context: Context) {

    private val scheduler = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "sos-audio") }
    private var recorder: MediaRecorder? = null
    private var stopTask: ScheduledFuture<*>? = null
    @Volatile var currentFile: File? = null
        private set

    val isRecording: Boolean get() = recorder != null

    @Synchronized
    fun start(seconds: Int, onFinished: (File?) -> Unit = {}): File? {
        if (isRecording) return currentFile
        if (!context.hasPermission(PermissionPolicy.RECORD_AUDIO)) return null

        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "sos_$stamp.m4a")

        return try {
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
            r.apply {
                // VOICE_COMMUNICATION turns on the phone's echo-cancellation + noise-suppression
                // (the same processing used for calls), which reduces the siren in the recording.
                setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(22_050)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = r
            currentFile = file
            stopTask = scheduler.schedule({ onFinished(stop()) }, seconds.toLong(), TimeUnit.SECONDS)
            file
        } catch (e: Exception) {
            Log.e("AudioRecorder", "Could not start recording", e)
            releaseQuietly()
            file.delete()
            null
        }
    }

    @Synchronized
    fun stop(): File? {
        stopTask?.cancel(false)
        stopTask = null
        val r = recorder ?: return null
        val file = currentFile
        try {
            r.stop()
        } catch (e: RuntimeException) {
            // stop() throws if no valid audio was captured - delete the empty file
            file?.delete()
            releaseQuietly()
            return null
        }
        releaseQuietly()
        return file
    }

    private fun releaseQuietly() {
        runCatching { recorder?.release() }
        recorder = null
    }

    fun shutdown() {
        stop()
        scheduler.shutdownNow()
    }
}
