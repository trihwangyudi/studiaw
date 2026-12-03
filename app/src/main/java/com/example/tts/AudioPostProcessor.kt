package com.example.tts

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Post-proses audio PCM offline (pengganti Web Audio API) agar 1 model suara
 * bisa menghasilkan beragam karakter tokoh: pitch-shift tanpa ubah tempo (WSOLA),
 * biquad EQ, room reverb, soft compressor/limiter, serta sisipan napas & jeda.
 */
object AudioPostProcessor {

  fun processLine(
    rawSamples: FloatArray,
    sampleRate: Int,
    pitchFactor: Float,
    eqPreset: EqPreset,
    reverbAmount: Float,
  ): FloatArray {
    if (rawSamples.isEmpty()) return rawSamples

    var data = rawSamples.copyOf()

    // 1. Duration-preserving pitch shift via WSOLA time-stretch + linear resample
    val clampedPitch = pitchFactor.coerceIn(0.65f, 1.45f)
    if (abs(clampedPitch - 1.0f) >= 0.02f) {
      data = pitchShiftPreserveDuration(data, sampleRate, clampedPitch)
    }

    // 2. Character EQ shaping
    data = applyEq(data, sampleRate, eqPreset)

    // 3. Optional Room Reverb with short decay tail
    val rev = reverbAmount.coerceIn(0f, 0.7f)
    if (rev >= 0.02f) {
      data = applySchroederReverb(data, sampleRate, rev)
    }

    // 4. Broadcast compressor + soft peak limiter
    applySoftCompressor(data, drive = if (eqPreset == EqPreset.RADIO) 1.55f else 1.25f)

    return data
  }

  fun createBreathSample(sampleRate: Int, durationMs: Int = 220): FloatArray {
    val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
    val out = FloatArray(count)
    val rng = Random(sampleRate + count)
    // Filtered soft inhalation noise shaped with smooth Hann-like envelope
    var lp = 0f
    var hpPrevIn = 0f
    var hpPrevOut = 0f
    for (i in 0 until count) {
      val white = rng.nextFloat() * 2f - 1f
      // Gentle low-pass + high-pass to keep airy chest/throat breath (~450Hz-1800Hz)
      lp += 0.22f * (white - lp)
      val hp = 0.88f * (hpPrevOut + lp - hpPrevIn)
      hpPrevIn = lp
      hpPrevOut = hp

      val pos = i.toFloat() / count.toFloat()
      val env = sin(pos * PI).toFloat().pow(1.4f)
      out[i] = (hp * env * 0.055f).coerceIn(-0.18f, 0.18f)
    }
    return out
  }

  fun createSilence(sampleRate: Int, durationMs: Int): FloatArray {
    val count = ((sampleRate * durationMs.coerceAtLeast(0)) / 1000).coerceAtLeast(0)
    return FloatArray(count)
  }

  fun writeWavFile(samples: FloatArray, sampleRate: Int, outFile: File) {
    val numChannels = 1
    val bitsPerSample = 16
    val dataBytes = samples.size * 2
    val totalChunkSize = 36 + dataBytes

    val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
      put("RIFF".toByteArray(Charsets.US_ASCII))
      putInt(totalChunkSize)
      put("WAVE".toByteArray(Charsets.US_ASCII))
      put("fmt ".toByteArray(Charsets.US_ASCII))
      putInt(16) // PCM fmt size
      putShort(1) // PCM format
      putShort(numChannels.toShort())
      putInt(sampleRate)
      putInt(sampleRate * numChannels * bitsPerSample / 8)
      putShort((numChannels * bitsPerSample / 8).toShort())
      putShort(bitsPerSample.toShort())
      put("data".toByteArray(Charsets.US_ASCII))
      putInt(dataBytes)
    }.array()

    outFile.parentFile?.mkdirs()
    BufferedOutputStream(FileOutputStream(outFile), 32 * 1024).use { bos ->
      bos.write(header)
      val pcmBuf = ByteBuffer.allocate(16 * 1024).order(ByteOrder.LITTLE_ENDIAN)
      for (s in samples) {
        val clamped = (s.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
        pcmBuf.putShort(clamped)
        if (pcmBuf.remaining() < 2) {
          bos.write(pcmBuf.array(), 0, pcmBuf.position())
          pcmBuf.clear()
        }
      }
      if (pcmBuf.position() > 0) {
        bos.write(pcmBuf.array(), 0, pcmBuf.position())
      }
    }
  }

  private fun pitchShiftPreserveDuration(
    input: FloatArray,
    sampleRate: Int,
    pitchFactor: Float,
  ): FloatArray {
    // 1. Time-stretch by pitchFactor using WSOLA
    val stretched = wsolaTimeStretch(input, sampleRate, stretchRatio = pitchFactor)
    // 2. Resample stretched signal back to original length
    val targetLen = input.size
    val out = FloatArray(targetLen)
    if (stretched.size < 2) return input.copyOf()
    val step = (stretched.size - 1).toDouble() / max(1, targetLen - 1).toDouble()
    for (i in 0 until targetLen) {
      val pos = i * step
      val idx = pos.toInt().coerceIn(0, stretched.size - 2)
      val frac = (pos - idx).toFloat()
      out[i] = stretched[idx] + (stretched[idx + 1] - stretched[idx]) * frac
    }
    return out
  }

  private fun wsolaTimeStretch(
    input: FloatArray,
    sampleRate: Int,
    stretchRatio: Float,
  ): FloatArray {
    val winSize = ((sampleRate * 0.036f).toInt()).coerceIn(256, 2048) and 0xFFFE
    val hopOut = winSize / 2
    val hopInIdeal = max(16.0, hopOut / stretchRatio.toDouble())
    val searchRadius = (sampleRate * 0.012f).toInt().coerceIn(32, 400)

    val outLen = max(winSize, (input.size * stretchRatio).roundToInt())
    val out = FloatArray(outLen + winSize)
    val norm = FloatArray(outLen + winSize)

    val hann = FloatArray(winSize) { i ->
      (0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
    }

    // Copy initial frame
    val firstCopy = min(winSize, input.size)
    for (i in 0 until firstCopy) {
      out[i] = input[i] * hann[i]
      norm[i] = hann[i]
    }

    var inPos = hopInIdeal
    var outPos = hopOut

    while (outPos + winSize < out.size && inPos.toInt() + winSize < input.size) {
      val centerIn = inPos.toInt()
      val minOff = max(0, centerIn - searchRadius)
      val maxOff = min(input.size - winSize, centerIn + searchRadius)

      // Search best normalized cross-correlation against overlap tail already in `out`
      var bestOff = centerIn.coerceIn(minOff, maxOff)
      var bestCorr = Float.NEGATIVE_INFINITY
      val overlapCheck = hopOut / 2

      var cand = minOff
      while (cand <= maxOff) {
        var dot = 0f
        var magA = 1e-6f
        var magB = 1e-6f
        for (k in 0 until overlapCheck step 2) {
          val a = out[outPos + k]
          val b = input[cand + k]
          dot += a * b
          magA += a * a
          magB += b * b
        }
        val score = dot / sqrt(magA * magB)
        if (score > bestCorr) {
          bestCorr = score
          bestOff = cand
        }
        cand += 2
      }

      for (i in 0 until winSize) {
        val w = hann[i]
        out[outPos + i] += input[bestOff + i] * w
        norm[outPos + i] += w
      }

      outPos += hopOut
      inPos += hopInIdeal
    }

    val result = FloatArray(outLen)
    for (i in 0 until outLen) {
      val n = norm[i]
      result[i] = if (n > 1e-4f) out[i] / n else out[i]
    }
    return result
  }

  private class Biquad {
    var b0 = 1.0
    var b1 = 0.0
    var b2 = 0.0
    var a1 = 0.0
    var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Float): Float {
      val y = b0 * x + z1
      z1 = b1 * x - a1 * y + z2
      z2 = b2 * x - a2 * y
      return y.toFloat()
    }

    companion object {
      fun highPass(sr: Int, freq: Double, q: Double = 0.707): Biquad {
        val w0 = 2.0 * PI * freq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        return Biquad().apply {
          b0 = ((1.0 + cosW) / 2.0) / a0
          b1 = (-(1.0 + cosW)) / a0
          b2 = ((1.0 + cosW) / 2.0) / a0
          a1 = (-2.0 * cosW) / a0
          a2 = (1.0 - alpha) / a0
        }
      }

      fun lowPass(sr: Int, freq: Double, q: Double = 0.707): Biquad {
        val w0 = 2.0 * PI * freq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        return Biquad().apply {
          b0 = ((1.0 - cosW) / 2.0) / a0
          b1 = (1.0 - cosW) / a0
          b2 = ((1.0 - cosW) / 2.0) / a0
          a1 = (-2.0 * cosW) / a0
          a2 = (1.0 - alpha) / a0
        }
      }

      fun lowShelf(sr: Int, freq: Double, gainDb: Double): Biquad {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        return Biquad().apply {
          b0 = (a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
          b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0
          b2 = (a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
          a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0
          a2 = ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        }
      }

      fun highShelf(sr: Int, freq: Double, gainDb: Double): Biquad {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
        return Biquad().apply {
          b0 = (a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) / a0
          b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) / a0
          b2 = (a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) / a0
          a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / a0
          a2 = ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0
        }
      }
    }
  }

  private fun applyEq(input: FloatArray, sr: Int, eqPreset: EqPreset): FloatArray {
    val filters = when (eqPreset) {
      EqPreset.NATURAL -> listOf(Biquad.highPass(sr, 75.0))
      EqPreset.WARM -> listOf(
        Biquad.highPass(sr, 80.0),
        Biquad.lowShelf(sr, 240.0, 3.5),
        Biquad.highShelf(sr, 5200.0, -2.0),
      )
      EqPreset.DEEP -> listOf(
        Biquad.highPass(sr, 65.0),
        Biquad.lowShelf(sr, 190.0, 5.5),
        Biquad.highShelf(sr, 3600.0, -3.0),
      )
      EqPreset.BRIGHT -> listOf(
        Biquad.highPass(sr, 110.0),
        Biquad.lowShelf(sr, 220.0, -2.0),
        Biquad.highShelf(sr, 2800.0, 4.2),
      )
      EqPreset.RADIO -> listOf(
        Biquad.highPass(sr, 380.0, 0.9),
        Biquad.lowPass(sr, 3100.0, 0.9),
        Biquad.highShelf(sr, 1800.0, 3.0),
      )
    }

    val out = input.copyOf()
    for (f in filters) {
      for (i in out.indices) {
        out[i] = f.process(out[i])
      }
    }
    if (eqPreset == EqPreset.RADIO) {
      for (i in out.indices) {
        out[i] = tanh(out[i] * 1.6f) * 0.72f
      }
    }
    return out
  }

  private fun applySchroederReverb(input: FloatArray, sr: Int, wetMix: Float): FloatArray {
    val tailSamples = (sr * 0.35f).toInt()
    val totalLen = input.size + tailSamples
    val dry = 1.0f - (wetMix * 0.35f)

    val combDelaysMs = floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)
    val combFeedback = 0.74f + (wetMix * 0.14f)
    val combAccum = FloatArray(totalLen)

    for (ms in combDelaysMs) {
      val d = ((sr * ms) / 1000f).toInt().coerceAtLeast(16)
      val buf = FloatArray(d)
      var idx = 0
      var lp = 0f
      for (i in 0 until totalLen) {
        val x = if (i < input.size) input[i] else 0f
        val delayed = buf[idx]
        lp = delayed * 0.75f + lp * 0.25f
        buf[idx] = x + lp * combFeedback
        combAccum[i] += delayed * 0.25f
        idx = (idx + 1) % d
      }
    }

    // Series Allpass diffusion
    val ap1 = allpass(combAccum, sr, delayMs = 5.0f, gain = 0.5f)
    val ap2 = allpass(ap1, sr, delayMs = 1.7f, gain = 0.5f)

    val out = FloatArray(totalLen)
    for (i in 0 until totalLen) {
      val x = if (i < input.size) input[i] else 0f
      out[i] = x * dry + ap2[i] * wetMix
    }
    return out
  }

  private fun allpass(input: FloatArray, sr: Int, delayMs: Float, gain: Float): FloatArray {
    val d = ((sr * delayMs) / 1000f).toInt().coerceAtLeast(8)
    val buf = FloatArray(d)
    val out = FloatArray(input.size)
    var idx = 0
    for (i in input.indices) {
      val bufOut = buf[idx]
      val v = input[i] + bufOut * gain
      buf[idx] = v
      out[i] = bufOut - gain * v
      idx = (idx + 1) % d
    }
    return out
  }

  private fun applySoftCompressor(samples: FloatArray, drive: Float) {
    var env = 0f
    val threshold = 0.35f
    val attack = 0.03f
    val release = 0.002f
    for (i in samples.indices) {
      val x = samples[i] * drive
      val level = abs(x)
      env = if (level > env) env + attack * (level - env) else env + release * (level - env)
      val gain = if (env > threshold) {
        (threshold + (env - threshold) * 0.32f) / env.coerceAtLeast(1e-5f)
      } else {
        1.0f
      }
      samples[i] = tanh(x * gain * 1.15f) * 0.94f
    }
  }
}
