package com.sheshield.sos.sos

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin

/**
 * Loud police-style siren, synthesised in code (no audio asset needed).
 * Plays on the ALARM stream at full volume so it is loud even when the
 * ringer is on silent, then restores the user's volume when it stops.
 */
class SirenPlayer(context: Context) {

    private val vibrator: Vibrator? = ContextCompat.getSystemService(context, Vibrator::class.java)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "sos-siren") }
    private var track: AudioTrack? = null
    private var stopTask: ScheduledFuture<*>? = null
    private var savedVolume = -1

    val isPlaying: Boolean get() = track != null

    @Volatile private var gapped = false

    /**
     * Gapped mode (used while evidence is recording): 2.4 s of siren, then 1.2 s of
     * silence, so the recording gets clean windows of voice. Normal mode = non-stop.
     */
    @Synchronized
    fun setGapped(enabled: Boolean) {
        if (gapped == enabled) return
        gapped = enabled
        val t = track ?: return
        runCatching { t.stop() }
        t.release()
        track = null
        runCatching { track = newPlayingTrack() }.onFailure { Log.e("SirenPlayer", "re-arm failed", it) }
    }

    private fun newPlayingTrack(): AudioTrack {
        val pcm = if (gapped) gappedPcm() else sirenPcm()
        val t = buildTrack(pcm.size * 2)
        t.write(pcm, 0, pcm.size)
        t.setLoopPoints(0, pcm.size, -1) // loop forever until stop()
        t.play()
        return t
    }

    private fun gappedPcm(): ShortArray {
        val one = sirenPcm()
        val out = ShortArray(one.size * 3) // 2 sweeps + 1 silent slot = 3.6 s
        one.copyInto(out, 0)
        one.copyInto(out, one.size)
        return out
    }

    @Synchronized
    fun start(seconds: Int) {
        if (track != null) return
        try {
            savedVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            runCatching {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            }
            track = newPlayingTrack()
            vibrateContinuously()
            stopTask = scheduler.schedule({ stop() }, seconds.toLong(), TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.e("SirenPlayer", "Siren failed", e)
            stop()
        }
    }

    @Synchronized
    fun stop() {
        gapped = false
        stopTask?.cancel(false)
        stopTask = null
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
        runCatching { vibrator?.cancel() }
        if (savedVolume >= 0) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0) }
            savedVolume = -1
        }
    }

    /** Strong repeating vibration for as long as the siren plays. */
    @Suppress("DEPRECATION")
    private fun vibrateContinuously() {
        val v = vibrator ?: return
        val pattern = longArrayOf(0, 800, 300)
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            else v.vibrate(pattern, 0)
        }
    }

    private fun buildTrack(bufferBytes: Int): AudioTrack {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } else {
            @Suppress("DEPRECATION")
            AudioTrack(attrs, format, bufferBytes, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE)
        }
    }

    /** One 1.2 s cycle: frequency sweeps 650 Hz -> 1450 Hz -> 650 Hz ("wail"). */
    private fun sirenPcm(): ShortArray {
        val samples = (SAMPLE_RATE * 1.2).toInt()
        val out = ShortArray(samples)
        var phase = 0.0
        for (i in 0 until samples) {
            val t = i.toDouble() / samples
            val sweep = if (t < 0.5) t * 2 else (1 - t) * 2
            val freq = 650 + 800 * sweep
            phase += 2 * PI * freq / SAMPLE_RATE
            out[i] = (sin(phase) * Short.MAX_VALUE * 0.95).toInt().toShort()
        }
        return out
    }

    fun shutdown() {
        stop()
        scheduler.shutdownNow()
    }

    private companion object { const val SAMPLE_RATE = 22_050 }
}
