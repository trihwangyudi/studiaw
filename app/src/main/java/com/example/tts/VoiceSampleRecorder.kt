package com.example.tts

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.ArrayList
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Real-time microphone voice sample recorder for voice cloning.
 * Captures 24kHz mono PCM via AudioRecord (requires RECORD_AUDIO runtime permission)
 * and writes a normalized WAV file ready for Zero-Shot & Acoustic voice cloning.
 */
class VoiceSampleRecorder {

  data class RecordingStatus(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val level: Float = 0f,
  )

  private val _status = MutableStateFlow(RecordingStatus())
  val status: StateFlow<RecordingStatus> = _status.asStateFlow()

  private var audioRecord: AudioRecord? = null
  private var captureJob: Job? = null
  private val capturedSamples = ArrayList<Float>(24000 * 16)
  private var activeSampleRate = AudioFileDecoder.TARGET_CLONE_SAMPLE_RATE

  @SuppressLint("MissingPermission")
  fun startRecording(
    scope: CoroutineScope,
    maxDurationMs: Long = 14_000L,
    onAutoStopReady: () -> Unit = {},
    onError: (String) -> Unit = {},
  ) {
    if (_status.value.isRecording) return

    val preferredRates = intArrayOf(AudioFileDecoder.TARGET_CLONE_SAMPLE_RATE, 16000, 44100)
    var selectedRate = 24000
    var minBuf = 0
    var recorder: AudioRecord? = null

    for (sr in preferredRates) {
      val bufSize = AudioRecord.getMinBufferSize(
        sr,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
      if (bufSize > 0) {
        val candidate = runCatching {
          AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sr,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufSize * 3,
          )
        }.getOrNull()
        if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
          recorder = candidate
          selectedRate = sr
          minBuf = bufSize
          break
        } else {
          runCatching { candidate?.release() }
        }
      }
    }

    if (recorder == null) {
      onError("Mikrofon tidak dapat diinisialisasi di perangkat ini.")
      return
    }

    synchronized(capturedSamples) {
      capturedSamples.clear()
    }
    activeSampleRate = selectedRate
    audioRecord = recorder
    _status.value = RecordingStatus(isRecording = true, elapsedMs = 0L, level = 0f)

    captureJob = scope.launch(Dispatchers.IO) {
      val readShorts = ShortArray((minBuf / 2).coerceAtLeast(1024))
      val startMs = System.currentTimeMillis()
      try {
        recorder.startRecording()
        while (isActive && _status.value.isRecording) {
          val read = recorder.read(readShorts, 0, readShorts.size)
          if (read > 0) {
            var sumSq = 0.0
            synchronized(capturedSamples) {
              for (i in 0 until read) {
                val f = readShorts[i] / 32768f
                capturedSamples.add(f)
                sumSq += f * f
              }
            }
            val rms = sqrt(sumSq / read).toFloat()
            val visualLevel = (rms * 4.5f).coerceIn(0f, 1f)
            val elapsed = System.currentTimeMillis() - startMs
            _status.value = RecordingStatus(
              isRecording = true,
              elapsedMs = elapsed,
              level = visualLevel,
            )
            if (elapsed >= maxDurationMs) {
              _status.value = _status.value.copy(isRecording = false)
              launch(Dispatchers.Main) { onAutoStopReady() }
              break
            }
          } else {
            delay(10)
          }
        }
      } catch (t: Throwable) {
        _status.value = RecordingStatus()
        onError("Gagal merekam suara: ${t.message ?: "Error mikrofon"}")
      } finally {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        audioRecord = null
      }
    }
  }

  fun stopAndWriteWav(destWavFile: File): AudioFileDecoder.DecodedReferenceAudio {
    _status.value = _status.value.copy(isRecording = false)
    runCatching { audioRecord?.stop() }
    captureJob?.cancel()
    captureJob = null

    val rawArray = synchronized(capturedSamples) {
      val arr = FloatArray(capturedSamples.size)
      for (i in capturedSamples.indices) {
        arr[i] = capturedSamples[i]
      }
      capturedSamples.clear()
      arr
    }

    _status.value = RecordingStatus()
    val prepared = AudioFileDecoder.prepareReferenceAudio(
      rawSamples = rawArray,
      sourceSampleRate = activeSampleRate,
      targetSampleRate = AudioFileDecoder.TARGET_CLONE_SAMPLE_RATE,
    )
    AudioPostProcessor.writeWavFile(prepared.samples, prepared.sampleRate, destWavFile)
    return prepared
  }

  fun cancelRecording() {
    _status.value = RecordingStatus()
    runCatching { audioRecord?.stop() }
    captureJob?.cancel()
    captureJob = null
    synchronized(capturedSamples) {
      capturedSamples.clear()
    }
  }
}
