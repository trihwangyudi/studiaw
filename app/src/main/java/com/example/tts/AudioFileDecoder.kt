package com.example.tts

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Decodes user-selected reference audio (.wav, .mp3, .m4a, .aac, .ogg, .flac)
 * into clean mono FloatArray PCM at targetSampleRate (24 kHz for Pocket TTS cloning)
 * and extracts an acoustic speaker fingerprint (F0 Hz, warmth, brightness, RMS).
 */
object AudioFileDecoder {

  const val TARGET_CLONE_SAMPLE_RATE = 24000
  private const val MAX_PROMPT_SECONDS = 14
  private const val MIN_PROMPT_SECONDS = 0.8f

  data class DecodedReferenceAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val durationMs: Long,
    val profile: AcousticVoiceProfile,
  )

  fun decodeUriToReferenceAudio(
    context: Context,
    uri: Uri,
    targetSampleRate: Int = TARGET_CLONE_SAMPLE_RATE,
  ): DecodedReferenceAudio {
    val decodedPair = decodeViaMediaCodec(context, uri)
      ?: decodeDirectWavFallback(context, uri)
      ?: throw IllegalArgumentException(
        "Format audio tidak didukung atau file rusak. Gunakan WAV, MP3, M4A, AAC, atau OGG."
      )

    return prepareReferenceAudio(
      rawSamples = decodedPair.first,
      sourceSampleRate = decodedPair.second,
      targetSampleRate = targetSampleRate,
    )
  }

  fun decodeWavFileToReferenceAudio(
    wavFile: File,
    targetSampleRate: Int = TARGET_CLONE_SAMPLE_RATE,
  ): DecodedReferenceAudio {
    val (raw, sr) = AudioPostProcessor.readWavFileAsMonoFloat(wavFile)
    return prepareReferenceAudio(raw, sr, targetSampleRate)
  }

  fun prepareReferenceAudio(
    rawSamples: FloatArray,
    sourceSampleRate: Int,
    targetSampleRate: Int = TARGET_CLONE_SAMPLE_RATE,
  ): DecodedReferenceAudio {
    require(rawSamples.isNotEmpty()) { "Audio kosong, tidak ada suara terdeteksi." }

    val resampled = if (sourceSampleRate != targetSampleRate) {
      AudioPostProcessor.resampleCubic(rawSamples, sourceSampleRate, targetSampleRate)
    } else {
      rawSamples.copyOf()
    }

    val trimmed = AudioPostProcessor.trimSilence(resampled, targetSampleRate)
    val clipped = if (trimmed.size > targetSampleRate * MAX_PROMPT_SECONDS) {
      trimmed.copyOf(targetSampleRate * MAX_PROMPT_SECONDS)
    } else {
      trimmed
    }

    val durationSec = clipped.size.toFloat() / targetSampleRate.toFloat()
    require(durationSec >= MIN_PROMPT_SECONDS) {
      "Durasi suara terlalu pendek (${String.format(java.util.Locale.US, "%.1f", durationSec)} dtk). Minimal 1 detik ucapan jelas."
    }

    // Gentle peak normalization to -1 dBFS (~0.88) while guarding against silence
    var maxPeak = 0f
    for (s in clipped) {
      val a = abs(s)
      if (a > maxPeak) maxPeak = a
    }
    require(maxPeak > 0.005f) { "Volume rekaman atau file audio terlalu pelan / senyap." }

    val scale = if (maxPeak > 0.88f || maxPeak < 0.35f) (0.78f / maxPeak).coerceAtMost(6.0f) else 1.0f
    if (scale != 1.0f) {
      for (i in clipped.indices) {
        clipped[i] = (clipped[i] * scale).coerceIn(-0.98f, 0.98f)
      }
    }

    val profile = analyzeAcousticProfile(clipped, targetSampleRate)
    val durationMs = ((clipped.size.toDouble() / targetSampleRate.toDouble()) * 1000.0).toLong()
    return DecodedReferenceAudio(
      samples = clipped,
      sampleRate = targetSampleRate,
      durationMs = durationMs,
      profile = profile,
    )
  }

  /**
   * Pure-Kotlin speaker timbre & pitch analyzer:
   * - Median fundamental frequency F0 (Hz) over voiced frames (68 Hz - 350 Hz)
   * - Spectral warmth (low-band energy ratio) & brightness (high-band energy ratio)
   * - 8-band vocal-tract spectral envelope (110 Hz .. 5200 Hz) in dB relative to mean band level
   */
  fun analyzeAcousticProfile(samples: FloatArray, sampleRate: Int): AcousticVoiceProfile {
    if (samples.size < sampleRate / 5) {
      return AcousticVoiceProfile(estimatedF0Hz = 165f, warmthScore = 0.5f, brightnessScore = 0.5f, rmsLevel = 0.1f)
    }

    // RMS calculation
    var sumSq = 0.0
    for (s in samples) sumSq += s * s
    val rms = sqrt(sumSq / samples.size).toFloat().coerceIn(0.01f, 0.9f)

    // Frame-based autocorrelation F0 detector on 40ms windows across active voiced segments
    val winSize = (sampleRate * 0.040f).toInt().coerceIn(256, 2048)
    val hop = (sampleRate * 0.025f).toInt().coerceAtLeast(128)
    val minLag = (sampleRate / 350.0).toInt().coerceAtLeast(16)
    val maxLag = (sampleRate / 68.0).toInt().coerceAtMost(winSize - 16)

    val bandFreqs = AcousticVoiceProfile.BAND_FREQUENCIES_HZ
    val bandAccum = DoubleArray(bandFreqs.size)
    // Precompute Goertzel coefficients and Hann window for leakage-free O(N) spectral measurement
    val bandCoeffs = DoubleArray(bandFreqs.size) { b ->
      val f = bandFreqs[b].toDouble().coerceAtMost(sampleRate * 0.45)
      2.0 * cos(2.0 * PI * f / sampleRate.toDouble())
    }
    val goertzelWindow = DoubleArray(winSize) { i ->
      0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1).coerceAtLeast(1)))
    }

    val f0Estimates = ArrayList<Float>()
    var lowBandAcc = 0.0
    var midBandAcc = 0.0
    var highBandAcc = 0.0

    var lpState = 0.0
    var lpMidState = 0.0

    var pos = 0
    while (pos + winSize <= samples.size && f0Estimates.size < 180) {
      var frameEnergy = 0.0
      for (i in 0 until winSize) {
        val x = samples[pos + i].toDouble()
        frameEnergy += x * x

        // Simple 1-pole crossover energy split: <280Hz (warmth), 280..2400Hz (mid), >2400Hz (brightness)
        lpState += 0.065 * (x - lpState)
        lpMidState += 0.42 * (x - lpMidState)
        val low = lpState
        val mid = lpMidState - lpState
        val high = x - lpMidState
        lowBandAcc += low * low
        midBandAcc += mid * mid
        highBandAcc += high * high
      }

      val frameRms = sqrt(frameEnergy / winSize)
      if (frameRms > rms * 0.45) {
        // Measure 8-band Goertzel spectral energy on active voiced frames (full sample rate, Hann-windowed)
        for (b in bandFreqs.indices) {
          val coeff = bandCoeffs[b]
          var sPrev = 0.0
          var sPrev2 = 0.0
          for (i in 0 until winSize) {
            val wSample = samples[pos + i].toDouble() * goertzelWindow[i]
            val s = wSample + coeff * sPrev - sPrev2
            sPrev2 = sPrev
            sPrev = s
          }
          val power = (sPrev2 * sPrev2 + sPrev * sPrev - coeff * sPrev * sPrev2).coerceAtLeast(1e-12)
          bandAccum[b] += power
        }

        // Normalized autocorrelation lag curve across pitch range (68 Hz .. 350 Hz)
        var r0 = 1e-9
        val limit = winSize - maxLag
        for (i in 0 until limit) {
          val v = samples[pos + i].toDouble()
          r0 += v * v
        }
        val corrCurve = DoubleArray(maxLag + 1)
        var globalMax = 0.0
        for (lag in minLag..maxLag) {
          var cross = 0.0
          var rLag = 1e-9
          for (i in 0 until limit step 2) {
            val a = samples[pos + i].toDouble()
            val b = samples[pos + i + lag].toDouble()
            cross += a * b
            rLag += b * b
          }
          val normCorr = (cross * 2.0) / sqrt(r0 * (rLag * 2.0) + 1e-9)
          corrCurve[lag] = normCorr
          if (normCorr > globalMax) globalMax = normCorr
        }
        if (globalMax > 0.45) {
          // Pick the FIRST local peak >= 88% of globalMax to prevent 2x/3x sub-harmonic octave errors
          val threshold = max(0.45, globalMax * 0.88)
          var bestLag = -1
          for (lag in (minLag + 1) until maxLag) {
            val c = corrCurve[lag]
            if (c >= threshold && c >= corrCurve[lag - 1] && c >= corrCurve[lag + 1]) {
              bestLag = lag
              break
            }
          }
          if (bestLag > 0) {
            val hz = sampleRate.toFloat() / bestLag.toFloat()
            if (hz in 68f..350f) {
              f0Estimates.add(hz)
            }
          }
        }
      }
      pos += hop
    }

    val medianF0 = if (f0Estimates.isNotEmpty()) {
      f0Estimates.sort()
      f0Estimates[f0Estimates.size / 2]
    } else {
      165f
    }

    val rawDb = DoubleArray(bandFreqs.size) { b ->
      10.0 * kotlin.math.log10(bandAccum[b].coerceAtLeast(1e-9))
    }
    val meanDb = rawDb.average()
    val normBandsDb = rawDb.map { (it - meanDb).toFloat().coerceIn(-16f, 16f) }

    val totalBand = (lowBandAcc + midBandAcc + highBandAcc).coerceAtLeast(1e-9)
    val warmth = ((lowBandAcc / totalBand) * 2.2).toFloat().coerceIn(0.15f, 0.95f)
    val brightness = ((highBandAcc / totalBand) * 3.0).toFloat().coerceIn(0.15f, 0.95f)

    return AcousticVoiceProfile(
      estimatedF0Hz = medianF0,
      warmthScore = warmth,
      brightnessScore = brightness,
      rmsLevel = rms,
      spectralBandsDb = normBandsDb,
    )
  }

  private fun decodeDirectWavFallback(context: Context, uri: Uri): Pair<FloatArray, Int>? {
    return runCatching {
      val tmp = File.createTempFile("wav_import_", ".wav", context.cacheDir)
      try {
        context.contentResolver.openInputStream(uri)?.use { input ->
          tmp.outputStream().use { out -> input.copyTo(out) }
        } ?: return@runCatching null
        AudioPostProcessor.readWavFileAsMonoFloat(tmp)
      } finally {
        tmp.delete()
      }
    }.getOrNull()
  }

  private fun decodeViaMediaCodec(context: Context, uri: Uri): Pair<FloatArray, Int>? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    return try {
      val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
      pfd.use {
        extractor.setDataSource(it.fileDescriptor)
      }

      var audioTrackIndex = -1
      var trackFormat: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
        if (mime.startsWith("audio/")) {
          audioTrackIndex = i
          trackFormat = fmt
          break
        }
      }
      if (audioTrackIndex < 0 || trackFormat == null) return null

      extractor.selectTrack(audioTrackIndex)
      val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
      var outSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
        trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      } else {
        TARGET_CLONE_SAMPLE_RATE
      }
      var outChannels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
        trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
      } else {
        1
      }
      var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(trackFormat, null, null, 0)
      codec.start()

      val bufferInfo = MediaCodec.BufferInfo()
      val pcmBytes = ByteArrayOutputStream(256 * 1024)
      val maxBytesCap = 48000 * 4 * 20 // Cap decode buffer safely at ~20s max stereo PCM

      var inputDone = false
      var outputDone = false

      while (!outputDone && pcmBytes.size() < maxBytesCap) {
        if (!inputDone) {
          val inIdx = codec.dequeueInputBuffer(10_000)
          if (inIdx >= 0) {
            val inBuf = codec.getInputBuffer(inIdx)
            if (inBuf != null) {
              val sampleSize = extractor.readSampleData(inBuf, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val pts = extractor.sampleTime
                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                extractor.advance()
              }
            }
          }
        }

        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
        when {
          outIdx >= 0 -> {
            if (bufferInfo.size > 0) {
              val outBuf = codec.getOutputBuffer(outIdx)
              if (outBuf != null) {
                outBuf.position(bufferInfo.offset)
                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                val chunk = ByteArray(bufferInfo.size)
                outBuf.get(chunk)
                pcmBytes.write(chunk)
              }
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
          outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val newFmt = codec.outputFormat
            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
              outSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
              outChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
              pcmEncoding = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
            }
          }
        }
      }

      val rawBytes = pcmBytes.toByteArray()
      if (rawBytes.isEmpty()) return null
      val mono = bytesToMonoFloat(rawBytes, outChannels, pcmEncoding)
      mono to outSampleRate
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      runCatching { extractor.release() }
    }
  }

  private fun bytesToMonoFloat(
    bytes: ByteArray,
    channels: Int,
    pcmEncoding: Int,
  ): FloatArray {
    val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
    val bytesPerSample = if (isFloat) 4 else 2
    val frameSize = channels * bytesPerSample
    val frames = bytes.size / frameSize
    if (frames <= 0) return FloatArray(0)

    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val out = FloatArray(frames)
    for (f in 0 until frames) {
      var sum = 0f
      for (c in 0 until channels) {
        val sample = if (isFloat) {
          bb.float.coerceIn(-1f, 1f)
        } else {
          bb.short / 32768f
        }
        sum += sample
      }
      out[f] = sum / channels.toFloat()
    }
    return out
  }
}
