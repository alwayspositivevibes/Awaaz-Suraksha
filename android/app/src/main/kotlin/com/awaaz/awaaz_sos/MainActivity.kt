package com.awaaz.awaaz_sos

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : FlutterActivity() {
    private val sirenChannel = "com.awaaz.awaaz_sos/siren"
    private val audioChannel = "com.awaaz.awaaz_sos/audio"

    @Volatile
    private var isSirenPlaying = false
    private var sirenThread: Thread? = null
    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, sirenChannel).setMethodCallHandler { call, result ->
            when (call.method) {
                "startSiren" -> {
                    startSiren()
                    result.success(true)
                }
                "stopSiren" -> {
                    stopSiren()
                    result.success(true)
                }
                else -> result.notImplemented()
            }
        }

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, audioChannel).setMethodCallHandler { call, result ->
            when (call.method) {
                "playFile" -> {
                    val path = call.argument<String>("path")
                    if (path != null && File(path).exists()) {
                        playAudioFile(path)
                        result.success(true)
                    } else {
                        result.error("FILE_NOT_FOUND", "Audio file not found", null)
                    }
                }
                "stopFile" -> {
                    stopAudioFile()
                    result.success(true)
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun startSiren() {
        if (isSirenPlaying) return
        isSirenPlaying = true

        // Ensure alarm stream has audible volume if muted
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (current < max) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        } catch (_: Exception) {
        }

        // Start repeating vibration pattern
        try {
            val pattern = longArrayOf(0, 300, 150, 300, 150)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(pattern, 0)
                }
            }
        } catch (_: Exception) {
        }

        sirenThread = thread(start = true) {
            val sampleRate = 44100
            val toneDurationMs = 300
            val samplesPerTone = (sampleRate * toneDurationMs) / 1000
            val buffer = ShortArray(samplesPerTone * 2)

            // High-decibel dual-tone alternating siren (880 Hz + 660 Hz with harmonic richness)
            for (i in 0 until samplesPerTone) {
                val t = i.toDouble() / sampleRate
                val wave = 0.75 * sin(2.0 * PI * 880.0 * t) + 0.25 * sin(2.0 * PI * 1760.0 * t)
                buffer[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            for (i in 0 until samplesPerTone) {
                val t = i.toDouble() / sampleRate
                val wave = 0.75 * sin(2.0 * PI * 660.0 * t) + 0.25 * sin(2.0 * PI * 1320.0 * t)
                buffer[samplesPerTone + i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val trackBufSize = maxOf(minBuf, buffer.size * 2)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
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
                .setBufferSizeInBytes(trackBufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            try {
                track.play()
                while (isSirenPlaying) {
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                } catch (_: Exception) {
                }
                track.release()
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }
    }

    private fun stopSiren() {
        isSirenPlaying = false
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
        } catch (_: Exception) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.cancel()
            }
        } catch (_: Exception) {
        }
    }

    private fun playAudioFile(path: String) {
        stopAudioFile()
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener {
                    stopAudioFile()
                }
                start()
            }
        } catch (_: Exception) {
            stopAudioFile()
        }
    }

    private fun stopAudioFile() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    override fun onDestroy() {
        stopSiren()
        stopAudioFile()
        super.onDestroy()
    }
}
