package com.example.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.util.Log
import java.io.File
import kotlin.math.min

data class RecordedVoiceNote(
    val file: File,
    val base64: String,
    val durationMs: Long,
    val waveform: List<Long>
)

class VoiceRecorderController(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private val amplitudeSamples = mutableListOf<Long>()

    fun startRecording(): Boolean {
        stopRecordingInternal(deleteFile = true)
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(24000)
                setMaxDuration(90_000) // 90s cap keeps inline Firestore payload reliable
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            amplitudeSamples.clear()
            true
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed to start recording", e)
            stopRecordingInternal(deleteFile = true)
            false
        }
    }

    fun pollAmplitude(): Int {
        val amp = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        val normalized = ((amp / 32767f) * 100f).toInt().coerceIn(8, 100)
        if (amplitudeSamples.size < 48) {
            amplitudeSamples.add(normalized.toLong())
        } else {
            amplitudeSamples.removeAt(0)
            amplitudeSamples.add(normalized.toLong())
        }
        return normalized
    }

    fun currentWaveformSnapshot(): List<Long> = amplitudeSamples.toList()

    fun stopAndPrepare(): RecordedVoiceNote? {
        val file = outputFile ?: return null
        val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(500L)
        stopRecordingInternal(deleteFile = false)
        return try {
            if (!file.exists() || file.length() == 0L) return null
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > 340_000) {
                Log.w("VoiceRecorder", "Voice note exceeds 340KB limit: ${encoded.length}")
                return null
            }
            val wave = if (amplitudeSamples.isEmpty()) {
                listOf(20L, 45L, 70L, 50L, 85L, 40L, 60L, 30L)
            } else {
                downsampleWaveform(amplitudeSamples, 28)
            }
            RecordedVoiceNote(
                file = file,
                base64 = encoded,
                durationMs = min(elapsed, 90_000L),
                waveform = wave
            )
        } catch (e: Exception) {
            Log.e("VoiceRecorder", "Failed reading recorded voice file", e)
            null
        }
    }

    fun cancelRecording() {
        stopRecordingInternal(deleteFile = true)
    }

    private fun stopRecordingInternal(deleteFile: Boolean) {
        try {
            recorder?.apply {
                stop()
                reset()
                release()
            }
        } catch (_: Exception) {
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
        } finally {
            recorder = null
        }
        if (deleteFile) {
            outputFile?.delete()
            outputFile = null
        }
    }

    private fun downsampleWaveform(samples: List<Long>, targetCount: Int): List<Long> {
        if (samples.size <= targetCount) return samples
        val step = samples.size.toFloat() / targetCount.toFloat()
        return (0 until targetCount).map { idx ->
            val pos = (idx * step).toInt().coerceIn(0, samples.lastIndex)
            samples[pos]
        }
    }
}

class VoicePlayerController(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var currentKey: String? = null

    fun playOrPause(
        key: String,
        base64Audio: String?,
        localFile: File? = null,
        onProgress: (Boolean, Float, Int) -> Unit,
        onComplete: () -> Unit
    ) {
        if (currentKey == key && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                val progress = if (mp.duration > 0) mp.currentPosition.toFloat() / mp.duration else 0f
                onProgress(false, progress, mp.currentPosition)
            } else {
                mp.start()
                val progress = if (mp.duration > 0) mp.currentPosition.toFloat() / mp.duration else 0f
                onProgress(true, progress, mp.currentPosition)
            }
            return
        }

        stop()
        try {
            val fileToPlay = when {
                localFile != null && localFile.exists() -> localFile
                !base64Audio.isNullOrBlank() -> {
                    val safeName = "play_${key.replace(Regex("[^a-zA-Z0-9_]"), "_")}.m4a"
                    val cached = File(context.cacheDir, safeName)
                    if (!cached.exists() || cached.length() == 0L) {
                        val decoded = Base64.decode(base64Audio, Base64.DEFAULT)
                        cached.writeBytes(decoded)
                    }
                    cached
                }
                else -> return
            }

            val mp = MediaPlayer().apply {
                setDataSource(fileToPlay.absolutePath)
                prepare()
                setOnCompletionListener {
                    currentKey = null
                    onComplete()
                    stop()
                }
                start()
            }
            mediaPlayer = mp
            currentKey = key
            onProgress(true, 0f, 0)
        } catch (e: Exception) {
            Log.e("VoicePlayer", "Playback failed", e)
            stop()
            onComplete()
        }
    }

    fun currentProgress(key: String): Pair<Boolean, Float> {
        val mp = mediaPlayer ?: return false to 0f
        if (currentKey != key) return false to 0f
        val duration = mp.duration.takeIf { it > 0 } ?: return mp.isPlaying to 0f
        return mp.isPlaying to (mp.currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    fun saveAudioCopy(key: String, base64Audio: String): File? {
        return try {
            val dir = File(context.filesDir, "saved_voice_notes").apply { mkdirs() }
            val out = File(dir, "chatwave_voice_${key.takeLast(8)}.m4a")
            out.writeBytes(Base64.decode(base64Audio, Base64.DEFAULT))
            out
        } catch (e: Exception) {
            Log.e("VoicePlayer", "Failed to save audio copy", e)
            null
        }
    }

    fun stop() {
        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
            currentKey = null
        }
    }
}
