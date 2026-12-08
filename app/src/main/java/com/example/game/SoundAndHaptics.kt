package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class SoundAndHaptics(context: Context, private val scope: CoroutineScope) {
    private val appContext = context.applicationContext

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    fun dispatch(event: GameEvent, soundEnabled: Boolean, hapticsEnabled: Boolean) {
        if (hapticsEnabled) {
            triggerHaptic(event)
        }
        if (soundEnabled) {
            triggerSynthTone(event)
        }
    }

    private fun triggerHaptic(event: GameEvent) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val (durationMs, amplitude) = when (event) {
            GameEvent.WALL_BOUNCE -> 14L to 70
            GameEvent.BUMPER_HIT -> 28L to 160
            GameEvent.ORB_COLLECTED -> 16L to 95
            GameEvent.SWITCH_ACTIVATED -> 32L to 150
            GameEvent.JUMP_LAUNCH -> 24L to 130
            GameEvent.CHECKPOINT_REACHED -> 26L to 120
            GameEvent.HAZARD_HIT -> 85L to 230
            GameEvent.ABYSS_FALL -> 60L to 180
            GameEvent.LEVEL_COMPLETE -> 95L to 200
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Ignore haptic errors on virtual emulators
        }
    }

    private fun triggerSynthTone(event: GameEvent) {
        scope.launch(Dispatchers.Default) {
            when (event) {
                GameEvent.WALL_BOUNCE -> playSweep(210.0, 140.0, 45, 0.22f)
                GameEvent.BUMPER_HIT -> playSweep(310.0, 560.0, 85, 0.28f)
                GameEvent.ORB_COLLECTED -> playSweep(660.0, 990.0, 90, 0.26f)
                GameEvent.SWITCH_ACTIVATED -> playSweep(420.0, 840.0, 140, 0.30f)
                GameEvent.JUMP_LAUNCH -> playSweep(240.0, 740.0, 150, 0.28f)
                GameEvent.CHECKPOINT_REACHED -> playSweep(520.0, 780.0, 130, 0.25f)
                GameEvent.HAZARD_HIT -> playSweep(320.0, 75.0, 190, 0.35f)
                GameEvent.ABYSS_FALL -> playSweep(440.0, 110.0, 220, 0.30f)
                GameEvent.LEVEL_COMPLETE -> {
                    playSweep(523.25, 659.25, 110, 0.28f)
                    playSweep(659.25, 1046.5, 200, 0.32f)
                }
            }
        }
    }

    private fun playSweep(startHz: Double, endHz: Double, durationMs: Int, volume: Float) {
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs) / 1000
        if (numSamples <= 0) return

        val pcm = ShortArray(numSamples)
        var phase = 0.0
        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = sin(PI * t) // Smooth clickless envelope
            val sample = (sin(phase) * env * volume * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = sample.toShort()
        }

        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(numSamples * 2)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 20L)
        } catch (_: Exception) {
            // Gracefully ignore audio unavailability in headless environments
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
        }
    }
}
