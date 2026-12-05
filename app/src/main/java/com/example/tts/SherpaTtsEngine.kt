package com.example.tts

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.core.content.FileProvider
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import kotlin.math.abs

class SherpaTtsEngine(private val context: Context) {

  private val ttsPool = object : LinkedHashMap<String, OfflineTts>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OfflineTts>?): Boolean {
      if (size > 2) {
        runCatching { eldest?.value?.release() }
        return true
      }
      return false
    }
  }

  private fun quantizeNoiseTier(v: Float): Float = when {
    v < 0.65f -> 0.56f
    v < 0.86f -> 0.78f
    else -> 0.94f
  }

  private fun quantizeRhythmTier(v: Float): Float = when {
    v < 0.82f -> 0.75f
    v < 1.01f -> 0.94f
    else -> 1.08f
  }

  @Synchronized
  private fun getOrCreateTts(
    voice: InstalledVoiceState,
    noiseScale: Float,
    noiseScaleW: Float,
  ): OfflineTts {
    val qNoise = quantizeNoiseTier(noiseScale)
    val qNoiseW = quantizeRhythmTier(noiseScaleW)
    val key = "${voice.spec.id}|${voice.modelPath}|$qNoise|$qNoiseW"
    ttsPool[key]?.let { return it }

    val vitsConfig = OfflineTtsVitsModelConfig(
      model = voice.modelPath,
      lexicon = "",
      tokens = voice.tokensPath,
      dataDir = voice.espeakDataPath,
      dictDir = "",
      noiseScale = qNoise.coerceIn(0.1f, 1.2f),
      noiseScaleW = qNoiseW.coerceIn(0.1f, 1.4f),
      lengthScale = 1.0f,
    )

    val modelConfig = OfflineTtsModelConfig(
      vits = vitsConfig,
      numThreads = 2,
      debug = false,
      provider = "cpu",
    )

    val config = OfflineTtsConfig(
      model = modelConfig,
      maxNumSentences = 2,
      silenceScale = 0.16f,
    )

    val created = OfflineTts(assetManager = null, config = config)
    ttsPool[key] = created
    return created
  }

  @Synchronized
  private fun getOrCreatePocketTts(cloneModel: InstalledCloneModelState): OfflineTts {
    val key = "pocket|${cloneModel.spec.id}|${cloneModel.installDir}"
    ttsPool[key]?.let { return it }

    val dir = File(cloneModel.installDir)
    val pocketConfig = OfflineTtsPocketModelConfig(
      lmFlow = File(dir, "lm_flow.int8.onnx").absolutePath,
      lmMain = File(dir, "lm_main.int8.onnx").absolutePath,
      encoder = File(dir, "encoder.onnx").absolutePath,
      decoder = File(dir, "decoder.int8.onnx").absolutePath,
      textConditioner = File(dir, "text_conditioner.onnx").absolutePath,
      vocabJson = File(dir, "vocab.json").absolutePath,
      tokenScoresJson = File(dir, "token_scores.json").absolutePath,
      voiceEmbeddingCacheCapacity = 50,
    )

    val modelConfig = OfflineTtsModelConfig(
      pocket = pocketConfig,
      numThreads = 2,
      debug = false,
      provider = "cpu",
    )

    val config = OfflineTtsConfig(
      model = modelConfig,
      maxNumSentences = 1,
      silenceScale = 0.16f,
    )

    val created = OfflineTts(assetManager = null, config = config)
    ttsPool[key] = created
    return created
  }

  @Synchronized
  fun release() {
    ttsPool.values.forEach { runCatching { it.release() } }
    ttsPool.clear()
  }

  data class SynthesisResult(
    val uri: Uri,
    val file: File,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val engineUsedLabel: String,
  )

  private fun isNetworkConnected(): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching false
      val net = cm.activeNetwork ?: return@runCatching false
      val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)
  }

  suspend fun synthesizeDialogueToWav(
    voice: InstalledVoiceState?,
    lines: List<DialogueLine>,
    engineType: TtsEngineType = TtsEngineType.SHERPA_OFFLINE,
    systemEngine: AndroidSystemTtsEngine? = null,
    systemVoiceName: String? = null,
    cloneModel: InstalledCloneModelState? = null,
    clonedVoice: ClonedVoiceProfile? = null,
    onProgress: (Float, String) -> Unit,
  ): SynthesisResult {
    val validLines = lines.filter { it.text.isNotBlank() }
    require(validLines.isNotEmpty()) { "Tuliskan minimal satu baris teks dialog." }

    val expandedPerLine = validLines.map { line ->
      line to TtsScriptParser.expandLineToExecutionSteps(line)
    }.filter { it.second.isNotEmpty() }

    require(expandedPerLine.isNotEmpty()) {
      "Tidak ada teks ucapan atau perintah @sfx yang valid untuk diproses."
    }

    val needsSpeechModel = expandedPerLine.any { (_, steps) ->
      steps.any { it is TtsScriptParser.ExecutionStep.Speech }
    }

    val sherpaReady = voice != null && voice.isInstalled
    val cloneReady = cloneModel != null && cloneModel.isInstalled && clonedVoice != null
    val resolvedEngine = when (engineType) {
      TtsEngineType.CLONE_ZERO_SHOT -> {
        if (needsSpeechModel) {
          require(cloneModel != null && cloneModel.isInstalled) {
            "Model Kloning Suara (Pocket TTS) belum diunduh."
          }
          require(clonedVoice != null && File(clonedVoice.wavPath).exists()) {
            "Rekam atau impor sampel suara referensi (.wav/.mp3/.m4a) terlebih dahulu."
          }
        }
        TtsEngineType.CLONE_ZERO_SHOT
      }
      TtsEngineType.SHERPA_OFFLINE -> {
        if (needsSpeechModel) {
          require(sherpaReady) {
            "Model suara '${voice?.spec?.name ?: "Sherpa-ONNX"}' belum terpasang."
          }
        }
        TtsEngineType.SHERPA_OFFLINE
      }
      TtsEngineType.SYSTEM_NEURAL -> {
        if (needsSpeechModel) {
          require(systemEngine != null) { "Mesin suara Google / Sistem HP belum siap." }
        }
        TtsEngineType.SYSTEM_NEURAL
      }
      TtsEngineType.HYBRID_AUTO -> {
        val online = isNetworkConnected()
        when {
          !needsSpeechModel -> TtsEngineType.SHERPA_OFFLINE
          online && systemEngine != null -> TtsEngineType.SYSTEM_NEURAL
          sherpaReady -> TtsEngineType.SHERPA_OFFLINE
          cloneReady -> TtsEngineType.CLONE_ZERO_SHOT
          systemEngine != null -> TtsEngineType.SYSTEM_NEURAL
          else -> throw IllegalStateException("Tidak ada mesin TTS online maupun model lokal yang siap.")
        }
      }
    }

    val clonedRefAudio: Pair<FloatArray, Int>? = if (clonedVoice != null && File(clonedVoice.wavPath).exists()) {
      AudioPostProcessor.readWavFileAsMonoFloat(File(clonedVoice.wavPath))
    } else {
      null
    }
    val acousticProfile = clonedVoice?.toAcousticProfile()

    val segments = mutableListOf<Pair<FloatArray, Boolean>>()
    var sampleRate = if (resolvedEngine == TtsEngineType.CLONE_ZERO_SHOT) 24000 else 22050
    var activeBackend = resolvedEngine

    expandedPerLine.forEachIndexed { idx, (line, steps) ->
      val stepBase = idx.toFloat() / expandedPerLine.size.toFloat()
      val lineHasSpeech = steps.any { it is TtsScriptParser.ExecutionStep.Speech }

      steps.forEach { step ->
        when (step) {
          is TtsScriptParser.ExecutionStep.Sfx -> {
            onProgress(stepBase, "Menyintesis efek suara ${idx + 1}/${expandedPerLine.size} (${step.tag})…")
            val sfxSamples = AudioPostProcessor.synthesizeSfx(
              sfxTag = step.tag,
              sampleRate = sampleRate,
              pitchFactor = step.line.pitchFactor,
              speed = step.line.speed,
              eqPreset = step.line.eqPreset,
              reverbAmount = step.line.reverbAmount,
            )
            segments.add(sfxSamples to false)
          }
          is TtsScriptParser.ExecutionStep.Pause -> {
            if (step.durationMs > 0) {
              segments.add(AudioPostProcessor.createSilence(sampleRate, step.durationMs) to false)
            }
          }
          is TtsScriptParser.ExecutionStep.Speech -> {
            val plan = step.prosodyPlan
            onProgress(
              stepBase,
              "Frasa ${idx + 1}/${expandedPerLine.size} [${plan.emotion.name.lowercase()}]: ${step.spokenText.take(26)}…",
            )
            val cleanText = TtsScriptParser.cleanSpokenText(step.spokenText)
            if (cleanText.isNotBlank()) {
              val expressiveness = ((plan.noiseScale - 0.25f) / 0.75f).coerceIn(0.40f, 1.0f)

              val processed = if (activeBackend == TtsEngineType.CLONE_ZERO_SHOT) {
                val pocketTts = getOrCreatePocketTts(cloneModel!!)
                sampleRate = pocketTts.sampleRate().takeIf { it > 0 } ?: 24000
                val ref = clonedRefAudio!!
                val genCfg = GenerationConfig(
                  silenceScale = 0.16f,
                  speed = plan.speedFactor.coerceIn(0.65f, 1.55f),
                  sid = 0,
                  referenceAudio = ref.first,
                  referenceSampleRate = ref.second,
                  referenceText = "",
                  numSteps = 5,
                  extra = emptyMap(),
                )
                val rawAudio = pocketTts.generateWithConfig(
                  text = cleanText,
                  config = genCfg,
                )
                // Keep cloned voice identity while applying emotion pitch curve & preset nuance
                val presetOffset = (step.line.pitchFactor / step.line.preset.pitchFactor.coerceAtLeast(0.5f)).coerceIn(0.75f, 1.35f)
                val emotionOffset = Math.pow(2.0, (plan.emotion.pitchSemitones / 12.0)).toFloat()
                AudioPostProcessor.processLine(
                  rawSamples = trimTrailingSilence(rawAudio.samples, sampleRate),
                  sampleRate = sampleRate,
                  pitchFactor = (presetOffset * emotionOffset).coerceIn(0.72f, 1.38f),
                  eqPreset = step.line.eqPreset,
                  reverbAmount = step.line.reverbAmount,
                  prosodyMood = step.mood,
                  expressiveness = expressiveness,
                  usePitchContour = true,
                  intonationRange = plan.intonationRange,
                  emphasisSpans = plan.emphasisSpans,
                  energyGain = plan.energyGain,
                )
              } else {
                // Hybrid fallback inside synth() if systemEngine fails while Sherpa offline is available
                var useSystemForPhrase = (activeBackend == TtsEngineType.SYSTEM_NEURAL && systemEngine != null)

                val rawSystemSamples: FloatArray? = if (useSystemForPhrase) {
                  runCatching {
                    val moodPitchNudge = when (step.mood) {
                      ProsodyMood.SHOCK -> 1.08f
                      ProsodyMood.QUESTION -> 1.06f
                      ProsodyMood.CURIOUS -> 1.04f
                      ProsodyMood.PARAGRAPH_END -> 0.94f
                      ProsodyMood.WARM_GENTLE -> 0.96f
                      ProsodyMood.STORY_CADENCE -> 1.00f
                    }
                    // When cloning profile is active, synthesize neutral 1.0 pitch first so WSOLA
                    // accurately matches measured source F0 -> target cloned F0 without double-shifting.
                    val sysPitch = if (acousticProfile != null) {
                      1.0f
                    } else {
                      (plan.basePitchFactor * moodPitchNudge).coerceIn(0.65f, 1.45f)
                    }
                    systemEngine!!.synthesizeToMonoFloat(
                      text = cleanText,
                      voiceName = systemVoiceName,
                      pitch = sysPitch,
                      speechRate = plan.speedFactor.coerceIn(0.60f, 1.55f),
                      targetSampleRate = sampleRate,
                    )
                  }.getOrElse { err ->
                    if (engineType == TtsEngineType.HYBRID_AUTO && sherpaReady) {
                      useSystemForPhrase = false
                      activeBackend = TtsEngineType.SHERPA_OFFLINE
                      null
                    } else {
                      throw err
                    }
                  }
                } else null

                if (useSystemForPhrase && rawSystemSamples != null) {
                  if (acousticProfile != null) {
                    val srcProfile = AudioFileDecoder.analyzeAcousticProfile(rawSystemSamples, sampleRate)
                    val clonePitchMul = AudioPostProcessor.computeClonedPitchMultiplier(
                      profile = acousticProfile,
                      sourceNominalF0Hz = srcProfile.estimatedF0Hz,
                    )
                    val emotionOffset = Math.pow(2.0, (plan.emotion.pitchSemitones / 12.0)).toFloat()
                    val shifted = AudioPostProcessor.processLine(
                      rawSamples = rawSystemSamples,
                      sampleRate = sampleRate,
                      pitchFactor = (clonePitchMul * emotionOffset).coerceIn(0.68f, 1.42f),
                      eqPreset = step.line.eqPreset,
                      reverbAmount = step.line.reverbAmount,
                      prosodyMood = step.mood,
                      expressiveness = expressiveness,
                      usePitchContour = true,
                      intonationRange = (plan.intonationRange * 0.65f).coerceIn(0.45f, 1.35f),
                      emphasisSpans = plan.emphasisSpans,
                      energyGain = plan.energyGain,
                    )
                    AudioPostProcessor.applyAcousticVoiceProfile(shifted, sampleRate, acousticProfile, srcProfile)
                  } else {
                    AudioPostProcessor.processLine(
                      rawSamples = rawSystemSamples,
                      sampleRate = sampleRate,
                      pitchFactor = 1.0f,
                      eqPreset = step.line.eqPreset,
                      reverbAmount = step.line.reverbAmount,
                      prosodyMood = step.mood,
                      expressiveness = expressiveness,
                      usePitchContour = false,
                      intonationRange = plan.intonationRange,
                      emphasisSpans = plan.emphasisSpans,
                      energyGain = plan.energyGain,
                    )
                  }
                } else {
                  val tts = getOrCreateTts(
                    voice = voice!!,
                    noiseScale = plan.noiseScale,
                    noiseScaleW = plan.noiseScaleW,
                  )
                  sampleRate = tts.sampleRate().takeIf { it > 0 } ?: 22050
                  val rawAudio = tts.generate(
                    text = cleanText,
                    sid = 0,
                    speed = plan.speedFactor.coerceIn(0.58f, 1.65f),
                  )
                  val rawTrimmed = trimTrailingSilence(rawAudio.samples, sampleRate)
                  if (acousticProfile != null) {
                    val srcProfile = AudioFileDecoder.analyzeAcousticProfile(rawTrimmed, sampleRate)
                    val clonePitchMul = AudioPostProcessor.computeClonedPitchMultiplier(
                      profile = acousticProfile,
                      sourceNominalF0Hz = srcProfile.estimatedF0Hz,
                    )
                    val emotionOffset = Math.pow(2.0, (plan.emotion.pitchSemitones / 12.0)).toFloat()
                    val shifted = AudioPostProcessor.processLine(
                      rawSamples = rawTrimmed,
                      sampleRate = sampleRate,
                      pitchFactor = (clonePitchMul * emotionOffset).coerceIn(0.68f, 1.42f),
                      eqPreset = step.line.eqPreset,
                      reverbAmount = step.line.reverbAmount,
                      prosodyMood = step.mood,
                      expressiveness = expressiveness,
                      usePitchContour = true,
                      intonationRange = plan.intonationRange,
                      emphasisSpans = plan.emphasisSpans,
                      energyGain = plan.energyGain,
                    )
                    AudioPostProcessor.applyAcousticVoiceProfile(shifted, sampleRate, acousticProfile, srcProfile)
                  } else {
                    AudioPostProcessor.processLine(
                      rawSamples = rawTrimmed,
                      sampleRate = sampleRate,
                      pitchFactor = plan.basePitchFactor,
                      eqPreset = step.line.eqPreset,
                      reverbAmount = step.line.reverbAmount,
                      prosodyMood = step.mood,
                      expressiveness = expressiveness,
                      usePitchContour = true,
                      intonationRange = plan.intonationRange,
                      emphasisSpans = plan.emphasisSpans,
                      energyGain = plan.energyGain,
                    )
                  }
                }
              }

              segments.add(processed to (step.postClausePauseMs == 0))
              if (step.postClausePauseMs > 0) {
                if (plan.includeBreathBeforeNext && step.postClausePauseMs >= 260) {
                  val pre = (step.postClausePauseMs * 0.30f).toInt()
                  val post = (step.postClausePauseMs * 0.35f).toInt()
                  segments.add(AudioPostProcessor.createSilence(sampleRate, pre) to false)
                  segments.add(AudioPostProcessor.createBreathSample(sampleRate, durationMs = 150) to false)
                  segments.add(AudioPostProcessor.createSilence(sampleRate, post) to false)
                } else {
                  segments.add(AudioPostProcessor.createSilence(sampleRate, step.postClausePauseMs) to false)
                }
              }
            }
          }
        }
      }

      // Add pause and optional soft breath before next card/line
      if (idx < expandedPerLine.lastIndex) {
        if (line.includeBreath && line.pauseAfterMs >= 180 && lineHasSpeech) {
          val preSilence = AudioPostProcessor.createSilence(sampleRate, (line.pauseAfterMs * 0.35f).toInt())
          val breath = AudioPostProcessor.createBreathSample(sampleRate, durationMs = 200)
          val postSilence = AudioPostProcessor.createSilence(sampleRate, (line.pauseAfterMs * 0.45f).toInt())
          segments.add(preSilence to false)
          segments.add(breath to false)
          segments.add(postSilence to false)
        } else if (line.pauseAfterMs > 0) {
          segments.add(AudioPostProcessor.createSilence(sampleRate, line.pauseAfterMs) to false)
        }
      } else if (line.pauseAfterMs > 0) {
        segments.add(AudioPostProcessor.createSilence(sampleRate, minOf(line.pauseAfterMs, 500)) to false)
      }
    }

    onProgress(0.92f, "Menyambung frasa (crossfade) & menulis WAV…")
    val combined = AudioPostProcessor.concatSegmentsWithCrossfade(segments, sampleRate, crossfadeMs = 16)

    val outDir = File(context.filesDir, "tts_outputs").apply { mkdirs() }
    outDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
    val fileName = "studiaw_tts_${System.currentTimeMillis() / 1000}.wav"
    val outFile = File(outDir, fileName)
    AudioPostProcessor.writeWavFile(combined, sampleRate, outFile)

    val durationMs = ((combined.size.toDouble() / sampleRate.toDouble()) * 1000.0).toLong()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    onProgress(1f, "Suara dialog selesai (${String.format(java.util.Locale.US, "%.1f", durationMs / 1000f)} dtk)")

    val cloneTag = if (clonedVoice != null) " • Klon: ${clonedVoice.name}" else ""
    val engineUsedLabel = when {
      !needsSpeechModel -> "Sintesis DSP"
      activeBackend == TtsEngineType.CLONE_ZERO_SHOT ->
        "Kloning AI (Pocket)$cloneTag"
      engineType == TtsEngineType.HYBRID_AUTO && activeBackend == TtsEngineType.SHERPA_OFFLINE ->
        "Hibrida • Lokal (${voice?.spec?.name ?: "Sherpa"})$cloneTag"
      engineType == TtsEngineType.HYBRID_AUTO ->
        "Hibrida • Google/HP$cloneTag"
      activeBackend == TtsEngineType.SHERPA_OFFLINE ->
        "${voice?.spec?.name ?: "Sherpa-ONNX Lokal"}$cloneTag"
      else -> "Google / Sistem HP$cloneTag"
    }

    return SynthesisResult(
      uri = uri,
      file = outFile,
      fileName = fileName,
      durationMs = durationMs,
      sizeBytes = outFile.length(),
      engineUsedLabel = engineUsedLabel,
    )
  }

  companion object {
    fun isSfxLine(line: DialogueLine): Boolean = TtsScriptParser.isSfxLine(line)

    fun extractSfxTag(line: DialogueLine): String? = TtsScriptParser.extractSfxTag(line)
  }

  private fun trimTrailingSilence(samples: FloatArray, sampleRate: Int): FloatArray {
    if (samples.isEmpty()) return samples
    val threshold = 0.004f
    var end = samples.size - 1
    val keepPad = (sampleRate * 0.06f).toInt()
    while (end > 0 && abs(samples[end]) < threshold) {
      end--
    }
    val finalEnd = (end + keepPad).coerceAtMost(samples.size)
    return if (finalEnd < samples.size) samples.copyOf(finalEnd) else samples
  }
}
