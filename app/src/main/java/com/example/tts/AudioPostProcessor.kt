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
    prosodyMood: ProsodyMood = ProsodyMood.STORY_CADENCE,
    expressiveness: Float = 0.65f,
    usePitchContour: Boolean = true,
    intonationRange: Float = 1.0f,
    emphasisSpans: List<EmphasisSpan> = emptyList(),
    energyGain: Float = 1.0f,
    flatPitchShiftOnly: Boolean = false,
  ): FloatArray {
    if (rawSamples.isEmpty()) return rawSamples

    var data = rawSamples.copyOf()

    // 1. Duration-preserving pitch & semitone rule contour via 75%-overlap WSOLA + cubic resample
    val clampedPitch = pitchFactor.coerceIn(0.62f, 1.48f)
    val expLevel = if (flatPitchShiftOnly) 0f else expressiveness.coerceIn(0f, 1f)
    val rangeMul = if (flatPitchShiftOnly) 0f else intonationRange.coerceIn(0.45f, 1.85f)
    val activeSpans = if (flatPitchShiftOnly) emptyList() else emphasisSpans
    if (flatPitchShiftOnly) {
      if (abs(clampedPitch - 1.0f) >= 0.015f) {
        data = pitchContourPreserveDuration(
          input = data,
          sampleRate = sampleRate,
          basePitch = clampedPitch,
          mood = prosodyMood,
          expressiveness = 0f,
          intonationRange = 0f,
          emphasisSpans = emptyList(),
          uniformPitchOnly = true,
        )
      }
    } else if (usePitchContour && (abs(clampedPitch - 1.0f) >= 0.015f || expLevel >= 0.15f || activeSpans.isNotEmpty())) {
      data = pitchContourPreserveDuration(
        input = data,
        sampleRate = sampleRate,
        basePitch = clampedPitch,
        mood = prosodyMood,
        expressiveness = expLevel,
        intonationRange = rangeMul,
        emphasisSpans = activeSpans,
        uniformPitchOnly = false,
      )
    }

    // 2. Expressive amplitude dynamics + emotion energyGain + smooth micro fade-in/out
    applyProsodyEnvelope(
      samples = data,
      sampleRate = sampleRate,
      mood = prosodyMood,
      expressiveness = if (flatPitchShiftOnly) 0f else expLevel,
      energyGain = energyGain,
      preserveEnvelope = flatPitchShiftOnly,
    )

    // 3. Character EQ + high-frequency VITS buzz smoothing
    data = applyEq(data, sampleRate, eqPreset)

    // 4. Optional Room Reverb with short decay tail
    val rev = reverbAmount.coerceIn(0f, 0.7f)
    if (rev >= 0.02f) {
      data = applySchroederReverb(data, sampleRate, rev)
    }

    // 5. Warm broadcast compressor + soft peak limiter
    applySoftCompressor(data, drive = if (eqPreset == EqPreset.RADIO) 1.55f else 1.22f)

    return data
  }

  /**
   * Computes a natural pitch multiplier aligning measured synthesized voice F0
   * toward a cloned speaker's analyzed fundamental frequency F0 (clamped cleanly to avoid artifacts).
   */
  fun computeClonedPitchMultiplier(
    profile: AcousticVoiceProfile,
    sourceNominalF0Hz: Float = 185f,
  ): Float {
    val targetF0 = profile.estimatedF0Hz.coerceIn(78f, 320f)
    return (targetF0 / sourceNominalF0Hz.coerceAtLeast(80f)).coerceIn(0.68f, 1.42f)
  }

  /**
   * Automatically calibrates emotional pitch shift, intonation range, speed, and energy
   * for a specific speaker's vocal register (low bass vs medium vs high/bright) so adding low or
   * high emotions stays expressive WITHOUT crossing into another character's vocal range.
   */
  fun calibrateCharacterEmotion(
    profile: AcousticVoiceProfile?,
    emotion: VoiceEmotion,
    baseSpeed: Float = 1.0f,
    responsiveness: EmotionResponsiveness = EmotionResponsiveness.AUTO,
    fallbackPreset: VoiceCharacterPreset = VoiceCharacterPreset.NARATOR,
  ): CharacterEmotionCalibration {
    val baselineF0 = profile?.estimatedF0Hz?.coerceIn(78f, 320f)
      ?: (fallbackPreset.pitchFactor * 165f).coerceIn(85f, 300f)
    val warmth = profile?.warmthScore ?: when (fallbackPreset) {
      VoiceCharacterPreset.BERAT_ANTAGONIS, VoiceCharacterPreset.NARATOR, VoiceCharacterPreset.BATIN_REVERB -> 0.70f
      VoiceCharacterPreset.COWOK_ASIK -> 0.60f
      else -> 0.42f
    }
    val bright = profile?.brightnessScore ?: when (fallbackPreset) {
      VoiceCharacterPreset.CERIA_MUDA, VoiceCharacterPreset.ANAK_KECIL -> 0.72f
      else -> 0.45f
    }

    val (rawMaxDown, rawMaxUp, registerRangeMul, hzFloor, hzCeil) = when {
      baselineF0 < 135f -> {
        // Low / deep voice: grounded, controlled ceiling so shouting never turns thin/high
        val up = (2.1f + bright * 0.6f).coerceIn(1.9f, 2.7f)
        val down = -(1.4f + warmth * 0.4f).coerceIn(1.2f, 1.8f)
        Quint(down, up, 0.76f + bright * 0.14f, max(baselineF0 * 0.86f, 76f), min(baselineF0 * 1.19f, 175f))
      }
      baselineF0 > 195f -> {
        // High / bright voice: nimble rises without chipmunking, safe floor so sadness never turns male bass
        val up = (2.2f + bright * 0.6f).coerceIn(1.9f, 2.8f)
        val down = -(1.4f + warmth * 0.4f).coerceIn(1.2f, 1.8f)
        Quint(down, up, 1.02f + bright * 0.14f, max(baselineF0 * 0.86f, 155f), min(baselineF0 * 1.19f, 325f))
      }
      else -> {
        // Mid register: balanced emotional headroom
        val up = (2.5f + bright * 0.7f).coerceIn(2.3f, 3.2f)
        val down = -(1.8f + warmth * 0.5f).coerceIn(1.6f, 2.3f)
        Quint(down, up, 0.90f + bright * 0.14f, max(baselineF0 * 0.83f, 112f), min(baselineF0 * 1.24f, 245f))
      }
    }

    val boundGain = when (responsiveness) {
      EmotionResponsiveness.SUBTLE -> 0.68f
      EmotionResponsiveness.AUTO -> 1.00f
      EmotionResponsiveness.EXPRESSIVE -> 1.18f
    }
    val hzMaxUpSt = (12.0 * kotlin.math.ln((hzCeil / baselineF0).toDouble().coerceAtLeast(1.02)) / kotlin.math.ln(2.0)).toFloat()
    val hzMaxDownSt = (12.0 * kotlin.math.ln((hzFloor / baselineF0).toDouble().coerceAtMost(0.98)) / kotlin.math.ln(2.0)).toFloat()

    val maxUpSt = min(rawMaxUp * boundGain, hzMaxUpSt).coerceAtLeast(0.8f)
    val maxDownSt = max(rawMaxDown * boundGain, hzMaxDownSt).coerceAtMost(-0.6f)

    val respMul = responsiveness.multiplier
    val scaledShift = if (emotion == VoiceEmotion.AUTO) {
      0f
    } else {
      val raw = emotion.pitchSemitones * respMul * (0.82f + (registerRangeMul - 0.82f) * 0.45f)
      raw.coerceIn(maxDownSt, maxUpSt)
    }

    val pitchMul = 2.0.pow(scaledShift / 12.0).toFloat()
    val calRange = (emotion.pitchRangeMul * registerRangeMul * (0.76f + 0.24f * respMul)).coerceIn(0.45f, 1.38f)
    val calSpeed = (baseSpeed * (1f + (emotion.speedMul - 1f) * (0.65f + 0.35f * respMul))).coerceIn(0.68f, 1.48f)
    val calEnergy = (1f + (emotion.energyGain - 1f) * (0.72f + 0.28f * respMul)).coerceIn(0.68f, 1.24f)

    return CharacterEmotionCalibration(
      baselineF0Hz = baselineF0,
      effectivePitchSemitones = scaledShift,
      emotionPitchMultiplier = pitchMul,
      maxDownSemitones = maxDownSt,
      maxUpSemitones = maxUpSt,
      calibratedIntonationRange = calRange,
      calibratedSpeedFactor = calSpeed,
      calibratedEnergyGain = calEnergy,
    )
  }

  private data class Quint(
    val downSt: Float,
    val upSt: Float,
    val rangeMul: Float,
    val hzFloor: Float,
    val hzCeil: Float,
  )

  private fun sampleBandDbAtFreq(sourceBands: List<Float>, targetFreqHz: Float): Float {
    val freqs = AcousticVoiceProfile.BAND_FREQUENCIES_HZ
    val clamped = targetFreqHz.coerceIn(freqs.first(), freqs.last())
    if (clamped <= freqs.first()) return sourceBands.first()
    if (clamped >= freqs.last()) return sourceBands.last()
    val logTarget = kotlin.math.ln(clamped.toDouble())
    for (i in 0 until freqs.lastIndex) {
      val f0 = freqs[i]
      val f1 = freqs[i + 1]
      if (clamped in f0..f1) {
        val l0 = kotlin.math.ln(f0.toDouble())
        val l1 = kotlin.math.ln(f1.toDouble())
        val frac = ((logTarget - l0) / (l1 - l0).coerceAtLeast(1e-6)).toFloat().coerceIn(0f, 1f)
        return sourceBands[i] * (1f - frac) + sourceBands[i + 1] * frac
      }
    }
    return sourceBands.last()
  }

  /**
   * Transfers the cloned speaker's 8-band vocal-tract spectral envelope (110Hz..5200Hz),
   * warmth, and brightness onto Indonesian synthesized speech so native Indonesian
   * pronunciation & accent are preserved while taking on the cloned speaker's timbre.
   * When [appliedPitchMultiplier] != 1.0, compensates for WSOLA formant drift so the
   * speaker's throat/mouth timbre stays locked even during high or low emotions.
   */
  fun applyAcousticVoiceProfile(
    samples: FloatArray,
    sampleRate: Int,
    profile: AcousticVoiceProfile,
    sourceProfile: AcousticVoiceProfile? = null,
    appliedPitchMultiplier: Float = 1.0f,
  ): FloatArray {
    if (samples.isEmpty()) return samples

    val bandFreqs = AcousticVoiceProfile.BAND_FREQUENCIES_HZ
    val targetBands = profile.spectralBandsDb
    val sourceBands = sourceProfile?.spectralBandsDb

    val filters = ArrayList<Biquad>()
    if (targetBands.size == bandFreqs.size && sourceBands != null && sourceBands.size == bandFreqs.size) {
      val pitchWarp = appliedPitchMultiplier.coerceIn(0.62f, 1.55f)
      // Formant-compensated 8-band vocal-tract peaking match
      for (b in bandFreqs.indices) {
        val effectiveSourceDb = if (abs(pitchWarp - 1.0f) < 0.02f) {
          sourceBands[b]
        } else {
          sampleBandDbAtFreq(sourceBands, bandFreqs[b] / pitchWarp)
        }
        val deltaDb = (targetBands[b] - effectiveSourceDb).toDouble().coerceIn(-8.0, 8.0)
        if (abs(deltaDb) >= 0.4) {
          filters.add(Biquad.peakingEq(sampleRate, bandFreqs[b].toDouble(), q = 1.45, gainDb = deltaDb))
        }
      }
    } else {
      val warmthDeltaDb = ((profile.warmthScore - 0.50f) * 11.0).coerceIn(-4.5, 5.5)
      val brightDeltaDb = ((profile.brightnessScore - 0.50f) * 10.0).coerceIn(-4.5, 5.0)
      filters.add(Biquad.lowShelf(sampleRate, 220.0, warmthDeltaDb))
      filters.add(Biquad.highShelf(sampleRate, 3000.0, brightDeltaDb))
    }

    if (filters.isEmpty()) return samples
    val out = samples.copyOf()
    for (f in filters) {
      for (i in out.indices) {
        out[i] = f.process(out[i])
      }
    }
    for (i in out.indices) {
      out[i] = tanh(out[i] * 1.04f) * 0.96f
    }
    return out
  }

  /**
   * Concatenates audio buffers with optional raised-cosine crossfade between adjacent speech phrases
   * so chunked phrase synthesis joins smoothly without clicks or abrupt cuts.
   */
  fun concatSegmentsWithCrossfade(
    segments: List<Pair<FloatArray, Boolean>>,
    sampleRate: Int,
    crossfadeMs: Int = 16,
  ): FloatArray {
    if (segments.isEmpty()) return FloatArray(0)
    val maxFade = ((sampleRate * crossfadeMs) / 1000).coerceIn(1, 1024)
    val estTotal = segments.sumOf { it.first.size }
    val out = FloatArray(estTotal)
    var writePos = 0

    for ((idx, pair) in segments.withIndex()) {
      val seg = pair.first
      val allowFade = pair.second
      if (seg.isEmpty()) continue
      if (idx == 0 || !allowFade || writePos < maxFade || seg.size < maxFade * 2) {
        seg.copyInto(out, destinationOffset = writePos)
        writePos += seg.size
      } else {
        val fadeLen = minOf(maxFade, writePos / 2, seg.size / 3)
        val overlapStart = writePos - fadeLen
        for (k in 0 until fadeLen) {
          val t = k.toFloat() / fadeLen.toFloat()
          val wOut = 0.5f * (1f + cos(t * PI.toFloat()))
          val wIn = 1f - wOut
          out[overlapStart + k] = out[overlapStart + k] * wOut + seg[k] * wIn
        }
        seg.copyInto(out, destinationOffset = writePos, startIndex = fadeLen, endIndex = seg.size)
        writePos += (seg.size - fadeLen)
      }
    }
    return if (writePos == out.size) out else out.copyOf(writePos)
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

  /**
   * Decodes an Android-generated RIFF PCM WAV file into mono normalized floats + sampleRate.
   */
  fun readWavFileAsMonoFloat(wavFile: File): Pair<FloatArray, Int> {
    val bytes = wavFile.readBytes()
    require(bytes.size >= 44) { "File WAV hasil sintesis tidak valid." }
    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val riff = ByteArray(4).also { bb.get(it) }
    require(String(riff, Charsets.US_ASCII) == "RIFF") { "Header RIFF WAV tidak valid." }
    bb.int // chunkSize
    val wave = ByteArray(4).also { bb.get(it) }
    require(String(wave, Charsets.US_ASCII) == "WAVE") { "Header WAVE tidak valid." }

    var channels = 1
    var sampleRate = 22050
    var bitsPerSample = 16
    var dataOffset = -1
    var dataLen = 0

    while (bb.remaining() >= 8) {
      val idBytes = ByteArray(4).also { bb.get(it) }
      val id = String(idBytes, Charsets.US_ASCII)
      val size = bb.int
      if (size < 0 || size > bb.remaining()) break
      when (id) {
        "fmt " -> {
          val startPos = bb.position()
          bb.short // audioFormat (1 = PCM)
          channels = bb.short.toInt().coerceAtLeast(1)
          sampleRate = bb.int.coerceAtLeast(8000)
          bb.int // byteRate
          bb.short // blockAlign
          bitsPerSample = bb.short.toInt().coerceAtLeast(8)
          bb.position(startPos + size + (size and 1))
        }
        "data" -> {
          dataOffset = bb.position()
          dataLen = size
          break
        }
        else -> {
          bb.position(bb.position() + size + (size and 1))
        }
      }
    }

    require(dataOffset >= 0 && dataLen > 0) { "Chunk data audio WAV kosong." }
    bb.position(dataOffset)
    val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
    val frameCount = dataLen / (channels * bytesPerSample)
    val out = FloatArray(frameCount)

    for (f in 0 until frameCount) {
      var sum = 0f
      for (c in 0 until channels) {
        val sample = when (bitsPerSample) {
          16 -> bb.short / 32768f
          8 -> ((bb.get().toInt() and 0xFF) - 128) / 128f
          else -> {
            repeat(bytesPerSample - 2) { bb.get() }
            bb.short / 32768f
          }
        }
        sum += sample
      }
      out[f] = sum / channels.toFloat()
    }
    return out to sampleRate
  }

  fun resampleCubic(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
    if (input.size < 4 || srcRate == dstRate || srcRate <= 0 || dstRate <= 0) return input
    val ratio = srcRate.toDouble() / dstRate.toDouble()
    val outLen = max(1, (input.size.toDouble() / ratio).roundToInt())
    val out = FloatArray(outLen)
    val maxIdx = input.size - 1
    for (i in 0 until outLen) {
      val pos = (i * ratio).coerceIn(0.0, (maxIdx - 1).toDouble())
      val idx = pos.toInt()
      val t = (pos - idx).toFloat()
      val p0 = input[(idx - 1).coerceAtLeast(0)]
      val p1 = input[idx]
      val p2 = input[(idx + 1).coerceAtMost(maxIdx)]
      val p3 = input[(idx + 2).coerceAtMost(maxIdx)]
      val t2 = t * t
      val t3 = t2 * t
      out[i] = 0.5f * (
        (2f * p1) +
          (-p0 + p2) * t +
          (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
          (-p0 + 3f * p1 - 3f * p2 + p3) * t3
        )
    }
    return out
  }

  fun trimSilence(samples: FloatArray, sampleRate: Int): FloatArray {
    if (samples.isEmpty()) return samples
    val threshold = 0.004f
    var start = 0
    while (start < samples.size && abs(samples[start]) < threshold) start++
    if (start >= samples.size) return FloatArray(0)
    var end = samples.size - 1
    while (end > start && abs(samples[end]) < threshold) end--
    val padStart = (start - (sampleRate * 0.025f).toInt()).coerceAtLeast(0)
    val padEnd = (end + 1 + (sampleRate * 0.055f).toInt()).coerceAtMost(samples.size)
    return samples.copyOfRange(padStart, padEnd)
  }

  /**
   * Procedural PCM sound effect synthesizer for Studio Ghibli room ambience,
   * cat vocalizations (meow/chirrup/purr), footsteps, sachet crinkle, and camera whooshes.
   * Respects pitchFactor, speed, EQ preset, and Schroeder reverb.
   */
  fun synthesizeSfx(
    sfxTag: String,
    sampleRate: Int,
    pitchFactor: Float = 1.0f,
    speed: Float = 1.0f,
    eqPreset: EqPreset = EqPreset.NATURAL,
    reverbAmount: Float = 0.15f,
  ): FloatArray {
    val key = sfxTag.trim().lowercase()
    val pitch = pitchFactor.coerceIn(0.65f, 1.45f)
    val spd = speed.coerceIn(0.65f, 1.55f)

    var data = when {
      key.contains("breeze") || key.contains("angin") || key.contains("window") ->
        genWindowBreeze(sampleRate, pitch, spd)
      key.contains("step") || key.contains("walk") || key.contains("sniff") || key.contains("langkah") ->
        genCatStepsAndSniff(sampleRate, pitch, spd)
      key.contains("crinkle") || key.contains("sachet") || key.contains("foil") || key.contains("plastik") ->
        genSachetCrinkle(sampleRate, pitch, spd)
      key.contains("curious") || key.contains("mrrp") || key.contains("tanya") ->
        genCatMeow(sampleRate, pitch, spd, startled = false)
      key.contains("shock") || key.contains("kaget") || key.contains("leap") || key.contains("lompat") ->
        genCatShockLeap(sampleRate, pitch, spd)
      key.contains("sparkle") || key.contains("chime") || key.contains("binar") || key.contains("eye") ->
        genEyeSparkleChime(sampleRate, pitch, spd)
      key.contains("orbit") || key.contains("whoosh") || key.contains("putar") || key.contains("360") ->
        genOrbitWhoosh(sampleRate, pitch, spd)
      key.contains("purr") || key.contains("hug") || key.contains("dengkur") || key.contains("peluk") ->
        genCatPurrHug(sampleRate, pitch, spd)
      else ->
        genCatMeow(sampleRate, pitch, spd, startled = false)
    }

    data = applyEq(data, sampleRate, eqPreset)
    val rev = reverbAmount.coerceIn(0f, 0.7f)
    if (rev >= 0.02f) {
      data = applySchroederReverb(data, sampleRate, rev)
    }
    applySoftCompressor(data, drive = 1.18f)
    return data
  }

  private fun genWindowBreeze(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (4.5f / speed).coerceIn(1.5f, 8.0f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    val rng = Random(101)
    val bpLow = Biquad.bandPass(sr, (320.0 * pitch).coerceIn(140.0, 900.0), 1.1)
    val bpAir = Biquad.bandPass(sr, (1150.0 * pitch).coerceIn(400.0, 2600.0), 1.6)
    var pink = 0f

    // Distant gentle bird chirps at 1.2s and 2.8s
    val birdStarts = listOf((n * 0.25f).toInt(), (n * 0.62f).toInt())
    val birdLen = (sr * 0.14f).toInt()

    for (i in 0 until n) {
      val t = i.toFloat() / sr
      val pos = i.toFloat() / n
      val env = sin(pos * PI).toFloat().pow(0.75f) *
        (0.65f + 0.35f * sin(2f * PI.toFloat() * 0.42f * t))
      val white = rng.nextFloat() * 2f - 1f
      pink = 0.94f * pink + 0.06f * white
      val breeze = bpLow.process(pink) * 0.55f + bpAir.process(white) * 0.14f
      var sample = breeze * env * 0.75f

      for (bs in birdStarts) {
        val local = i - bs
        if (local in 0 until birdLen) {
          val u = local.toFloat() / birdLen
          val bEnv = sin(u * PI).toFloat().pow(1.3f)
          val freq = (2750f + 900f * sin(u * PI.toFloat())) * pitch
          val phase = 2f * PI.toFloat() * freq * (local.toFloat() / sr)
          sample += sin(phase) * bEnv * 0.085f
        }
      }
      out[i] = sample
    }
    return out
  }

  private fun genCatStepsAndSniff(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (4.2f / speed).coerceIn(1.5f, 7.5f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    val rng = Random(202)

    // 5 soft padded cat steps on wood
    val stepTimes = floatArrayOf(0.25f, 0.85f, 1.45f, 2.05f, 2.65f)
    val stepDur = (sr * 0.075f).toInt()
    for ((idx, stSec) in stepTimes.withIndex()) {
      val start = ((stSec / speed) * sr).toInt()
      val baseFreq = (135f + (idx % 2) * 18f) * pitch
      for (k in 0 until stepDur) {
        val pos = start + k
        if (pos >= n) break
        val u = k.toFloat() / stepDur
        val env = (1f - u).pow(2.4f) * sin(min(1f, u * 6f) * PI.toFloat() * 0.5f)
        val thud = sin(2f * PI.toFloat() * baseFreq * (1f - u * 0.35f) * (k.toFloat() / sr))
        val pad = (rng.nextFloat() * 2f - 1f) * 0.25f
        out[pos] += (thud * 0.75f + pad) * env * 0.32f
      }
    }

    // Two soft curious nose sniffs near the end
    val sniffTimes = floatArrayOf(3.15f, 3.55f)
    val sniffDur = (sr * 0.16f).toInt()
    val sniffBp = Biquad.bandPass(sr, (1650.0 * pitch).coerceIn(600.0, 3800.0), 2.2)
    for (snSec in sniffTimes) {
      val start = ((snSec / speed) * sr).toInt()
      for (k in 0 until sniffDur) {
        val pos = start + k
        if (pos >= n) break
        val u = k.toFloat() / sniffDur
        val env = sin(u * PI).toFloat().pow(1.4f)
        val noise = rng.nextFloat() * 2f - 1f
        out[pos] += sniffBp.process(noise) * env * 0.28f
      }
    }
    return out
  }

  private fun genSachetCrinkle(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (2.4f / speed).coerceIn(1.0f, 5.0f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    val rng = Random(303)
    val hp = Biquad.highPass(sr, (2100.0 * pitch).coerceIn(900.0, 5200.0), 0.9)
    val bp = Biquad.bandPass(sr, (4100.0 * pitch).coerceIn(1500.0, 7500.0), 1.4)

    var burstEnv = 0f
    for (i in 0 until n) {
      val pos = i.toFloat() / n
      val macro = sin(pos * PI).toFloat().pow(0.6f)
      if (rng.nextFloat() < 0.014f * speed) {
        burstEnv = 0.45f + rng.nextFloat() * 0.55f
      }
      burstEnv *= 0.975f
      val raw = rng.nextFloat() * 2f - 1f
      val crackle = (hp.process(raw) * 0.45f + bp.process(raw) * 0.65f) * burstEnv * macro
      out[i] = crackle * 0.62f
    }
    return out
  }

  private fun genCatMeow(sr: Int, pitch: Float, speed: Float, startled: Boolean): FloatArray {
    val durSec = (if (startled) 0.52f else 0.68f) / speed
    val n = (sr * durSec).toInt().coerceAtLeast(1024)
    val out = FloatArray(n)
    var phase = 0.0
    var lp = 0f

    // Formant filters swept smoothly from M->E->A->O/W
    val f1Peak = if (startled) 1050.0 else 820.0
    val f2Peak = if (startled) 2450.0 else 2050.0

    val bp1 = Biquad.bandPass(sr, f1Peak * pitch.coerceIn(0.8f, 1.3f), 4.2)
    val bp2 = Biquad.bandPass(sr, f2Peak * pitch.coerceIn(0.8f, 1.3f), 5.0)

    for (i in 0 until n) {
      val u = i.toFloat() / n
      val t = i.toFloat() / sr
      val pitchCurve = if (startled) {
        // Sharp upward leap then quick drop: "MROW!"
        520.0 + 460.0 * sin(min(1.0, u * 1.35) * PI * 0.72) - 180.0 * u
      } else {
        // Curious questioning rising meow: "mrrp?"
        390.0 + 190.0 * u * u + 45.0 * sin(u * PI)
      }
      val vibrato = 1.0 + 0.018 * sin(2.0 * PI * 24.0 * t)
      val f0 = (pitchCurve * pitch * vibrato).coerceIn(180.0, 1450.0)
      phase += f0 / sr
      val saw = ((phase - kotlin.math.floor(phase)) * 2.0 - 1.0).toFloat()
      val softGlottal = tanh(saw * 1.4f) + 0.35f * sin(2.0 * PI * phase).toFloat()

      val formant = bp1.process(softGlottal) * 0.85f + bp2.process(softGlottal) * 0.52f
      lp += 0.38f * (formant - lp)

      val env = if (startled) {
        sin(min(1f, u * 8f) * PI.toFloat() * 0.5f) * (1f - u).pow(0.75f)
      } else {
        sin(u * PI).toFloat().pow(0.85f)
      }
      val onsetM = if (u < 0.16f) 0.35f + 0.65f * (u / 0.16f) else 1f
      val mix = (lp * 0.82f + softGlottal * 0.12f) * env * onsetM * 0.85f
      out[i] = mix
    }
    return out
  }

  private fun genCatShockLeap(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (2.1f / speed).coerceIn(1.2f, 4.0f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    val rng = Random(404)

    // 1. Whip-zoom whoosh (0.00 - 0.25s)
    val whooshLen = (n * 0.16f).toInt()
    val bpWhoosh = Biquad.bandPass(sr, (850.0 * pitch).coerceIn(300.0, 2200.0), 1.8)
    for (i in 0 until whooshLen) {
      val u = i.toFloat() / whooshLen
      val env = sin(u * PI).toFloat()
      out[i] += bpWhoosh.process(rng.nextFloat() * 2f - 1f) * env * 0.55f
    }

    // 2. Startled Cat "MROW!" (at 0.10s)
    val meow = genCatMeow(sr, pitch * 1.08f, speed, startled = true)
    val meowStart = (n * 0.06f).toInt()
    for (i in meow.indices) {
      val p = meowStart + i
      if (p < n) out[p] += meow[i] * 0.92f
    }

    // 3. Cute comic bounce pop/boing (at 0.12s)
    val boingStart = (n * 0.08f).toInt()
    val boingLen = (sr * 0.28f / speed).toInt()
    var bPhase = 0.0
    for (k in 0 until boingLen) {
      val p = boingStart + k
      if (p >= n) break
      val u = k.toFloat() / boingLen
      val freq = (320.0 + 540.0 * (1f - (1f - u).pow(2f))) * pitch
      bPhase += freq / sr
      val env = (1f - u).pow(1.6f) * sin(min(1f, u * 10f) * PI.toFloat() * 0.5f)
      out[p] += sin(2.0 * PI * bPhase).toFloat() * env * 0.22f
    }

    // 4. Soft wooden landing thud + sachet rustle (at ~68% of clip)
    val landStart = (n * 0.68f).toInt()
    val thudLen = (sr * 0.14f).toInt()
    for (k in 0 until thudLen) {
      val p = landStart + k
      if (p >= n) break
      val u = k.toFloat() / thudLen
      val env = (1f - u).pow(2.2f)
      out[p] += sin(2f * PI.toFloat() * (115f * pitch) * (1f - u * 0.5f) * (k.toFloat() / sr)) * env * 0.42f
    }
    val rustle = genSachetCrinkle(sr, pitch, speed * 1.4f)
    for (k in 0 until min(rustle.size, n - landStart)) {
      out[landStart + k] += rustle[k] * 0.45f
    }
    return out
  }

  private fun genEyeSparkleChime(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (2.8f / speed).coerceIn(1.2f, 5.0f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    // Studio Ghibli warm pentatonic celesta notes: C5, E5, G5, B5, D6, G6
    val notes = doubleArrayOf(523.25, 659.25, 783.99, 987.77, 1174.66, 1567.98)
    val step = (n * 0.11f).toInt().coerceAtLeast(1)
    for ((idx, freq) in notes.withIndex()) {
      val start = idx * step
      val len = min(n - start, (sr * 1.2f).toInt())
      val f = freq * pitch
      for (k in 0 until len) {
        val t = k.toFloat() / sr
        val u = k.toFloat() / len
        val attack = min(1f, k / (sr * 0.012f))
        val decay = (1f - u).pow(2.5f)
        val tone = sin(2.0 * PI * f * t).toFloat() * 0.68f +
          sin(2.0 * PI * f * 2.0 * t).toFloat() * 0.18f
        out[start + k] += tone * attack * decay * 0.24f
      }
    }
    // Two cute happy sniffs near the end
    val rng = Random(505)
    val bp = Biquad.bandPass(sr, (1750.0 * pitch).coerceIn(700.0, 3800.0), 2.3)
    for (offsetRatio in floatArrayOf(0.72f, 0.84f)) {
      val s = (n * offsetRatio).toInt()
      val len = (sr * 0.13f).toInt()
      for (k in 0 until len) {
        if (s + k >= n) break
        val env = sin((k.toFloat() / len) * PI).toFloat().pow(1.4f)
        out[s + k] += bp.process(rng.nextFloat() * 2f - 1f) * env * 0.24f
      }
    }
    return out
  }

  private fun genOrbitWhoosh(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (3.6f / speed).coerceIn(1.5f, 6.5f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)
    val rng = Random(606)
    val bp1 = Biquad.bandPass(sr, (440.0 * pitch).coerceIn(180.0, 1400.0), 1.3)
    val bp2 = Biquad.bandPass(sr, (920.0 * pitch).coerceIn(320.0, 2600.0), 1.8)
    var pink = 0f
    for (i in 0 until n) {
      val pos = i.toFloat() / n
      val env = sin(pos * PI).toFloat().pow(0.9f)
      val sweep = 0.5f + 0.5f * sin(pos * PI.toFloat() * 2f)
      val w = rng.nextFloat() * 2f - 1f
      pink = 0.92f * pink + 0.08f * w
      out[i] = (bp1.process(pink) * (1f - sweep * 0.5f) + bp2.process(pink) * sweep * 0.65f) * env * 0.68f
    }
    // Overlay subtle playful sachet rustle in the middle
    val rustle = genSachetCrinkle(sr, pitch, speed * 1.15f)
    val rStart = (n * 0.25f).toInt()
    for (k in 0 until min(rustle.size, n - rStart)) {
      out[rStart + k] += rustle[k] * 0.35f
    }
    return out
  }

  private fun genCatPurrHug(sr: Int, pitch: Float, speed: Float): FloatArray {
    val durSec = (4.2f / speed).coerceIn(1.8f, 7.5f)
    val n = (sr * durSec).toInt()
    val out = FloatArray(n)

    // 1. Sachet hug crinkle at beginning
    val crinkle = genSachetCrinkle(sr, pitch, speed * 1.25f)
    for (i in 0 until min(crinkle.size, (n * 0.45f).toInt())) {
      out[i] += crinkle[i] * 0.48f
    }

    // 2. Gentle happy cat trill/meow around 0.25s
    val trill = genCatMeow(sr, pitch * 1.04f, speed * 1.2f, startled = false)
    val tStart = (n * 0.06f).toInt()
    for (i in trill.indices) {
      if (tStart + i < n) out[tStart + i] += trill[i] * 0.55f
    }

    // 3. Warm rhythmic 26 Hz cat purring + golden-hour fade out
    val purrLp = Biquad.lowPass(sr, (420.0 * pitch).coerceIn(180.0, 900.0), 0.8)
    val carrierBase = 88.0 * pitch.coerceIn(0.75f, 1.35f)
    for (i in 0 until n) {
      val t = i.toFloat() / sr
      val pos = i.toFloat() / n
      // Inhale/exhale breath cycle (~1.35s) + 25Hz purr flutter
      val breathCycle = 0.55f + 0.45f * sin(2f * PI.toFloat() * 0.75f * t)
      val purrPulse = 0.5f + 0.5f * sin(2f * PI.toFloat() * 25.5f * t)
      val rumble = sin(2.0 * PI * carrierBase * t).toFloat() * 0.65f +
        sin(2.0 * PI * carrierBase * 2.0 * t).toFloat() * 0.28f
      val fade = if (pos > 0.72f) ((1f - pos) / 0.28f).pow(1.4f) else sin(min(1f, pos * 6f) * PI.toFloat() * 0.5f)
      out[i] += purrLp.process(rumble) * breathCycle * purrPulse * fade * 0.42f
    }
    return out
  }

  private fun contourPitchAt(
    basePitch: Float,
    u: Float,
    mood: ProsodyMood,
    expressiveness: Float,
    intonationRange: Float = 1.0f,
    emphasisSpans: List<EmphasisSpan> = emptyList(),
  ): Float {
    val range = (intonationRange * (0.60f + expressiveness.coerceIn(0f, 1f) * 0.55f)).coerceIn(0.35f, 2.0f)
    val x = u.coerceIn(0f, 1f)

    // 1. Kata pertama frasa: +1 semitone awalan segar
    val initialLiftSt = if (x < 0.22f) {
      1.0f * sin((x / 0.22f) * PI.toFloat()) * minOf(range, 1.4f)
    } else 0f

    // 2. Kata penting (ALL CAPS / *teks* / kata kunci): +3 semitone lokal
    var emphasisSt = 0f
    for (span in emphasisSpans) {
      val width = (span.endRatio - span.startRatio).coerceAtLeast(0.05f)
      if (x in span.startRatio..span.endRatio) {
        val localU = ((x - span.startRatio) / width).coerceIn(0f, 1f)
        emphasisSt += span.extraSemitones * sin(localU * PI.toFloat()) * minOf(range, 1.35f)
      }
    }

    // 3. Aturan pola tanda baca dalam semitone (dikonversi 2^(st/12)):
    val patternSt = when (mood) {
      ProsodyMood.QUESTION -> {
        // Tanya (?): sedikit turun di tengah lalu naik +4 st di kata terakhir
        val midDip = -0.8f * sin(min(1f, x * 1.4f) * PI.toFloat())
        val endRise = if (x > 0.68f) 4.0f * ((x - 0.68f) / 0.32f).pow(1.2f) else 0f
        (midDip + endRise) * range
      }
      ProsodyMood.SHOCK -> {
        // Seru (!): naik tajam di awal (+3 st), tekanan kuat, sedikit turun di ujung
        val surge = 3.0f * sin(min(1f, x * 2.5f) * PI.toFloat() * 0.70f)
        val tailDrop = -1.1f * (x * x)
        (surge + tailDrop) * range
      }
      ProsodyMood.PARAGRAPH_END -> {
        // Akhir paragraf: turun lebih dalam (-4 st)
        val openLift = 0.6f * sin(min(1f, x * 2.0f) * PI.toFloat())
        val deepDrop = if (x > 0.60f) -4.0f * ((x - 0.60f) / 0.40f).pow(1.1f) else 0f
        (openLift + deepDrop) * range
      }
      ProsodyMood.WARM_GENTLE -> {
        // Ragu (...) / Sedih: melandai, bergelombang kecil
        val droop = -1.4f * x
        val wave = 0.9f * sin(x * PI.toFloat() * 3.0f)
        (droop + wave) * range
      }
      ProsodyMood.CURIOUS -> {
        // Ceria / koma (,): bergelombang hidup
        val arch1 = 1.4f * sin(x * PI.toFloat() * 1.5f)
        val arch2 = 0.7f * sin(x * 2f * PI.toFloat() * 2.0f) - 0.3f
        (arch1 + arch2) * range
      }
      ProsodyMood.STORY_CADENCE -> {
        // Pernyataan (.): naik ringan tengah lalu turun -2 st di kata terakhir
        val midWave = 0.7f * sin(x * PI.toFloat() * 1.6f)
        val endDrop = if (x > 0.70f) -2.0f * ((x - 0.70f) / 0.30f) else 0f
        (midWave + endDrop) * range
      }
    }

    val totalSemitones = (initialLiftSt + emphasisSt + patternSt).coerceIn(-6.5f, +7.5f)
    val multiplier = 2.0.pow(totalSemitones / 12.0).toFloat()
    return (basePitch * multiplier).coerceIn(0.58f, 1.52f)
  }

  private fun emphasisStretchAt(u: Float, emphasisSpans: List<EmphasisSpan>): Float {
    if (emphasisSpans.isEmpty()) return 1.0f
    var stretch = 1.0f
    for (span in emphasisSpans) {
      val width = (span.endRatio - span.startRatio).coerceAtLeast(0.05f)
      if (u in span.startRatio..span.endRatio) {
        val localU = ((u - span.startRatio) / width).coerceIn(0f, 1f)
        val s = 1.0f + (span.durationStretch - 1.0f) * sin(localU * PI.toFloat())
        if (s > stretch) stretch = s
      }
    }
    return stretch.coerceIn(1.0f, 1.30f)
  }

  private fun applyProsodyEnvelope(
    samples: FloatArray,
    sampleRate: Int,
    mood: ProsodyMood,
    expressiveness: Float,
    energyGain: Float = 1.0f,
    preserveEnvelope: Boolean = false,
  ) {
    if (samples.isEmpty()) return
    val n = samples.size
    val fadeIn = min(n / 4, (sampleRate * 0.008f).toInt()).coerceAtLeast(1)
    val fadeOut = min(n / 4, (sampleRate * 0.014f).toInt()).coerceAtLeast(1)
    val depth = if (preserveEnvelope) 0f else 0.3f + expressiveness.coerceIn(0f, 1f) * 0.7f
    val clampedGain = energyGain.coerceIn(0.55f, 1.35f)

    for (i in 0 until n) {
      val u = i.toFloat() / n.toFloat()
      var dyn = if (preserveEnvelope) {
        clampedGain
      } else {
        val rawDyn = when (mood) {
          ProsodyMood.SHOCK -> 1.15f - 0.16f * (u * u)
          ProsodyMood.QUESTION -> 0.94f + 0.20f * (u * u)
          ProsodyMood.PARAGRAPH_END -> 1.02f - 0.28f * max(0f, (u - 0.58f) / 0.42f)
          ProsodyMood.WARM_GENTLE -> 0.96f + 0.08f * sin(u * PI.toFloat()) - 0.22f * max(0f, u - 0.62f)
          ProsodyMood.CURIOUS -> 0.97f + 0.12f * sin(u * 2f * PI.toFloat() * 1.5f)
          ProsodyMood.STORY_CADENCE -> 1.03f + 0.08f * sin(u * PI.toFloat() * 1.8f) - 0.18f * max(0f, u - 0.68f)
        }
        (1.0f + (rawDyn - 1.0f) * depth) * clampedGain
      }
      if (i < fadeIn) {
        dyn *= sin((i.toFloat() / fadeIn) * PI.toFloat() * 0.5f)
      } else if (i >= n - fadeOut) {
        val rem = (n - 1 - i).coerceAtLeast(0).toFloat() / fadeOut
        dyn *= sin(rem * PI.toFloat() * 0.5f)
      }
      samples[i] *= dyn
    }
  }

  private fun pitchContourPreserveDuration(
    input: FloatArray,
    sampleRate: Int,
    basePitch: Float,
    mood: ProsodyMood,
    expressiveness: Float,
    intonationRange: Float = 1.0f,
    emphasisSpans: List<EmphasisSpan> = emptyList(),
    uniformPitchOnly: Boolean = false,
  ): FloatArray {
    if (input.size < 1024) return input.copyOf()

    val (stretched, contentLen) = wsolaTimeStretchVariable(
      input = input,
      sampleRate = sampleRate,
      basePitch = basePitch,
      mood = mood,
      expressiveness = expressiveness,
      intonationRange = intonationRange,
      emphasisSpans = emphasisSpans,
      uniformPitchOnly = uniformPitchOnly,
    )
    if (stretched.size < 4 || contentLen < 4) return input.copyOf()

    val targetLen = if (uniformPitchOnly) {
      input.size
    } else {
      val extraHoldRatio = emphasisSpans.sumOf {
        ((it.endRatio - it.startRatio) * (it.durationStretch - 1.0f) * 0.65).toDouble()
      }.toFloat().coerceIn(0f, 0.22f)
      (input.size * (1f + extraHoldRatio)).roundToInt().coerceAtLeast(input.size)
    }

    val cumPos = DoubleArray(targetLen)
    cumPos[0] = 0.0
    for (i in 1 until targetLen) {
      val pitch = if (uniformPitchOnly) {
        basePitch.toDouble()
      } else {
        val u = i.toFloat() / targetLen.toFloat()
        contourPitchAt(basePitch, u, mood, expressiveness, intonationRange, emphasisSpans).toDouble()
      }
      val tempoSlow = if (uniformPitchOnly) 1.0 else {
        val u = i.toFloat() / targetLen.toFloat()
        emphasisStretchAt(u, emphasisSpans).toDouble()
      }
      cumPos[i] = cumPos[i - 1] + (pitch / tempoSlow)
    }
    val totalCum = cumPos[targetLen - 1].coerceAtLeast(1.0)
    val safeEnd = (contentLen - 2).coerceIn(1, stretched.size - 2).toDouble()
    val scale = safeEnd / totalCum

    // 4-tap Catmull-Rom cubic interpolation for smooth, alias-free speech timbre
    val out = FloatArray(targetLen)
    val maxIdx = stretched.size - 1
    for (i in 0 until targetLen) {
      val pos = (cumPos[i] * scale).coerceIn(0.0, (maxIdx - 1).toDouble())
      val idx = pos.toInt()
      val t = (pos - idx).toFloat()
      val p0 = stretched[(idx - 1).coerceAtLeast(0)]
      val p1 = stretched[idx]
      val p2 = stretched[(idx + 1).coerceAtMost(maxIdx)]
      val p3 = stretched[(idx + 2).coerceAtMost(maxIdx)]
      val t2 = t * t
      val t3 = t2 * t
      out[i] = 0.5f * (
        (2f * p1) +
          (-p0 + p2) * t +
          (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
          (-p0 + 3f * p1 - 3f * p2 + p3) * t3
        )
    }
    return out
  }

  /**
   * Menggeser pitch (pitchFactor) dan durasi (durationScale) potongan audio suku kata
   * memakai WSOLA 75%-overlap + interpolasi kubik, lengkap dengan kurva linear st [awal..akhir]
   * serta mikro-vibrato opsional untuk suku kata panjang (> 220 ms).
   */
  internal fun wsolaShiftPitchAndDuration(
    input: FloatArray,
    sampleRate: Int,
    startPitchMul: Float,
    endPitchMul: Float,
    durationScale: Float,
    enableMicroVibrato: Boolean = false,
  ): FloatArray {
    if (input.size < 256) return input.copyOf()
    val midPitch = ((startPitchMul + endPitchMul) * 0.5f).coerceIn(0.60f, 1.65f)
    val durScale = durationScale.coerceIn(0.60f, 1.80f)
    // WSOLA mengubah panjang menjadi input.size * (midPitch * durScale),
    // lalu resample menarik kembali ke input.size * durScale sehingga tempo & pitch terpisah.
    val stretchMul = (midPitch * durScale).coerceIn(0.45f, 2.40f)
    val (stretched, contentLen) = wsolaTimeStretchVariable(
      input = input,
      sampleRate = sampleRate,
      basePitch = stretchMul,
      mood = ProsodyMood.STORY_CADENCE,
      expressiveness = 0f,
      intonationRange = 0f,
      emphasisSpans = emptyList(),
      uniformPitchOnly = true,
    )
    if (stretched.size < 4 || contentLen < 4) return input.copyOf()

    val targetLen = (input.size * durScale).roundToInt().coerceIn(64, sampleRate * 10)
    val cumPos = DoubleArray(targetLen)
    cumPos[0] = 0.0
    val vibratoDepthSt = if (enableMicroVibrato && targetLen > (sampleRate * 0.22f)) 0.14 else 0.0
    for (i in 1 until targetLen) {
      val u = i.toFloat() / targetLen.toFloat()
      val baseP = (startPitchMul * (1f - u) + endPitchMul * u).coerceIn(0.58f, 1.65f)
      val vibMul = if (vibratoDepthSt > 0.0) {
        val tSec = i.toDouble() / sampleRate.toDouble()
        val vibSt = vibratoDepthSt * sin(2.0 * PI * 5.6 * tSec)
        2.0.pow(vibSt / 12.0)
      } else {
        1.0
      }
      cumPos[i] = cumPos[i - 1] + (baseP * vibMul)
    }
    val totalCum = cumPos[targetLen - 1].coerceAtLeast(1.0)
    val safeEnd = (contentLen - 2).coerceIn(1, stretched.size - 2).toDouble()
    val scale = safeEnd / totalCum

    val out = FloatArray(targetLen)
    val maxIdx = stretched.size - 1
    for (i in 0 until targetLen) {
      val pos = (cumPos[i] * scale).coerceIn(0.0, (maxIdx - 1).toDouble())
      val idx = pos.toInt()
      val t = (pos - idx).toFloat()
      val p0 = stretched[(idx - 1).coerceAtLeast(0)]
      val p1 = stretched[idx]
      val p2 = stretched[(idx + 1).coerceAtMost(maxIdx)]
      val p3 = stretched[(idx + 2).coerceAtMost(maxIdx)]
      val t2 = t * t
      val t3 = t2 * t
      out[i] = 0.5f * (
        (2f * p1) +
          (-p0 + p2) * t +
          (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
          (-p0 + 3f * p1 - 3f * p2 + p3) * t3
        )
    }
    return out
  }

  private fun wsolaTimeStretchVariable(
    input: FloatArray,
    sampleRate: Int,
    basePitch: Float,
    mood: ProsodyMood,
    expressiveness: Float,
    intonationRange: Float = 1.0f,
    emphasisSpans: List<EmphasisSpan> = emptyList(),
    uniformPitchOnly: Boolean = false,
  ): Pair<FloatArray, Int> {
    // 40ms window with 75% overlap (hopOut = winSize/4) for noticeably smoother speech
    val winSize = ((sampleRate * 0.040f).toInt()).coerceIn(256, 2048) and 0xFFFC
    if (input.size <= winSize + 32) return input.copyOf() to input.size

    val hopOut = winSize / 4
    val searchRadius = (sampleRate * 0.011f).toInt().coerceIn(32, 360)
    val maxCapacity = (input.size * 1.75f).roundToInt() + winSize * 4
    val out = FloatArray(maxCapacity)
    val norm = FloatArray(maxCapacity)

    val hann = FloatArray(winSize) { i ->
      (0.5 * (1.0 - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
    }

    val firstCopy = min(winSize, input.size)
    for (i in 0 until firstCopy) {
      out[i] = input[i] * hann[i]
      norm[i] = hann[i]
    }

    var lastPitch = if (uniformPitchOnly) basePitch else contourPitchAt(basePitch, 0f, mood, expressiveness, intonationRange, emphasisSpans)
    var inPos = hopOut.toDouble() / lastPitch.toDouble()
    var outPos = hopOut
    var furthestOut = firstCopy

    while (outPos + winSize < maxCapacity && inPos.toInt() + winSize < input.size) {
      lastPitch = if (uniformPitchOnly) {
        basePitch
      } else {
        val u = (inPos / input.size.toDouble()).toFloat().coerceIn(0f, 1f)
        contourPitchAt(basePitch, u, mood, expressiveness, intonationRange, emphasisSpans)
      }
      val hopInIdeal = max(8.0, hopOut.toDouble() / lastPitch.toDouble())

      val centerIn = inPos.toInt()
      val minOff = max(0, centerIn - searchRadius)
      val maxOff = min(input.size - winSize, centerIn + searchRadius)

      var bestOff = centerIn.coerceIn(minOff, maxOff)
      var bestScore = Float.NEGATIVE_INFINITY
      val overlapCheck = (hopOut * 2).coerceAtMost(winSize / 2)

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
        // Small proximity tie-breaker prevents sub-harmonic jumps that cause metallic phase warble
        val distPenalty = 0.08f * (abs(cand - centerIn).toFloat() / searchRadius.toFloat())
        val score = (dot / sqrt(magA * magB)) - distPenalty
        if (score > bestScore) {
          bestScore = score
          bestOff = cand
        }
        cand += 2
      }

      for (i in 0 until winSize) {
        val w = hann[i]
        out[outPos + i] += input[bestOff + i] * w
        norm[outPos + i] += w
      }
      furthestOut = max(furthestOut, outPos + winSize)

      outPos += hopOut
      inPos += hopInIdeal
    }

    val contentLen = furthestOut.coerceIn(2, maxCapacity)
    val result = FloatArray(contentLen)
    for (i in 0 until contentLen) {
      val n = norm[i]
      result[i] = if (n > 1e-4f) out[i] / n else out[i]
    }
    return result to contentLen
  }

  internal class Biquad {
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

      fun bandPass(sr: Int, freq: Double, q: Double = 1.5): Biquad {
        val safeFreq = freq.coerceIn(30.0, sr * 0.45)
        val safeQ = q.coerceIn(0.3, 18.0)
        val w0 = 2.0 * PI * safeFreq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * safeQ)
        val a0 = 1.0 + alpha
        return Biquad().apply {
          b0 = alpha / a0
          b1 = 0.0
          b2 = -alpha / a0
          a1 = (-2.0 * cosW) / a0
          a2 = (1.0 - alpha) / a0
        }
      }

      fun peakingEq(sr: Int, freq: Double, q: Double = 1.4, gainDb: Double): Biquad {
        val safeFreq = freq.coerceIn(35.0, sr * 0.44)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * safeFreq / sr
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q.coerceIn(0.4, 8.0))
        val a0 = 1.0 + alpha / a
        return Biquad().apply {
          b0 = (1.0 + alpha * a) / a0
          b1 = (-2.0 * cosW) / a0
          b2 = (1.0 - alpha * a) / a0
          a1 = (-2.0 * cosW) / a0
          a2 = (1.0 - alpha / a) / a0
        }
      }
    }
  }

  internal fun applyEq(input: FloatArray, sr: Int, eqPreset: EqPreset): FloatArray {
    val filters = when (eqPreset) {
      EqPreset.NATURAL -> listOf(
        Biquad.highPass(sr, 75.0),
        Biquad.lowPass(sr, (sr * 0.34).coerceAtMost(7400.0), 0.72),
      )
      EqPreset.WARM -> listOf(
        Biquad.highPass(sr, 75.0),
        Biquad.lowShelf(sr, 210.0, 4.5),
        Biquad.highShelf(sr, 4500.0, -3.2),
        Biquad.lowPass(sr, (sr * 0.32).coerceAtMost(6800.0), 0.72),
      )
      EqPreset.DEEP -> listOf(
        Biquad.highPass(sr, 60.0),
        Biquad.lowShelf(sr, 165.0, 6.5),
        Biquad.highShelf(sr, 3200.0, -4.5),
        Biquad.lowPass(sr, (sr * 0.28).coerceAtMost(5800.0), 0.75),
      )
      EqPreset.BRIGHT -> listOf(
        Biquad.highPass(sr, 105.0),
        Biquad.lowShelf(sr, 240.0, 1.5),
        Biquad.highShelf(sr, 2400.0, 2.8),
        Biquad.lowPass(sr, (sr * 0.34).coerceAtMost(7400.0), 0.72),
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

  internal fun applySchroederReverb(input: FloatArray, sr: Int, wetMix: Float): FloatArray {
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
