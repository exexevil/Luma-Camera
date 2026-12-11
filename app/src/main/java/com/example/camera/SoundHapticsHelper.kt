package com.example.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaActionSound
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class SoundHapticsHelper(private val context: Context) {

    private val actionSound: MediaActionSound by lazy {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
            load(MediaActionSound.FOCUS_COMPLETE)
        }
    }

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun playShutter(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) {
            runCatching { actionSound.play(MediaActionSound.SHUTTER_CLICK) }
        }
        if (hapticsEnabled) vibratePulse(28L, 180)
    }

    fun playVideoStart(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) {
            runCatching { actionSound.play(MediaActionSound.START_VIDEO_RECORDING) }
        }
        if (hapticsEnabled) vibratePulse(35L, 200)
    }

    fun playVideoStop(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) {
            runCatching { actionSound.play(MediaActionSound.STOP_VIDEO_RECORDING) }
        }
        if (hapticsEnabled) vibratePulse(24L, 140)
    }

    fun playFocus(soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (soundEnabled) {
            runCatching { actionSound.play(MediaActionSound.FOCUS_COMPLETE) }
        }
        if (hapticsEnabled) vibratePulse(14L, 90)
    }

    fun playTick(hapticsEnabled: Boolean) {
        if (hapticsEnabled) vibratePulse(10L, 70)
    }

    fun playCuteChime(soundEnabled: Boolean, frequencyHz: Double = 880.0) {
        if (!soundEnabled) return
        CoroutineScope(Dispatchers.Default).launch {
            runCatching {
                val sampleRate = 22050
                val durationSec = 0.14
                val numSamples = (sampleRate * durationSec).toInt()
                val buffer = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val env = exp(-t * 22.0)
                    val sample = (sin(2.0 * PI * frequencyHz * t) * 0.45 +
                        sin(2.0 * PI * (frequencyHz * 1.5) * t) * 0.18) * env
                    buffer[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                kotlinx.coroutines.delay(180)
                track.release()
            }
        }
    }

    private fun vibratePulse(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }

    fun release() {
        runCatching { actionSound.release() }
    }
}
