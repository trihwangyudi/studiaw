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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class SherpaTtsEngine(private val context: Context) {

  private val baseSourceProfileCache = ConcurrentHashMap<String, AcousticVoiceProfile>()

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
  fun generateNeutralSegment(
    voice: InstalledVoiceState,
    text: String,
    speed: Float = 1.0f,
    noiseScale: Float = 0.72f,
    noiseScaleW: Float = 0.88f,
  ): Pair<FloatArray, Int> {
    val tts = getOrCreateTts(
      voice = voice,
      noiseScale = noiseScale,
      noiseScaleW = noiseScaleW,
    )
    val sr = tts.sampleRate().takeIf { it > 0 } ?: 22050
    val generated = tts.generate(text = text, sid = 0, speed = speed.coerceIn(0.65f, 1.45f))
    return trimTrailingSilence(generated.samples, sr) to sr
  }

  @Synchronized
  fun release() {
    ttsPool.values.forEach { runCatching { it.release() } }
    ttsPool.clear()
    baseSourceProfileCache.clear()
  }

  data class SynthesisResult(
    val uri: Uri,
    val file: File,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val engineUsedLabel: String,
    val wordMarkers: List<TandaKata> = emptyList(),
  )

  private sealed interface Pass1Item {
    data class ReadySegment(val samples: FloatArray, val allowCrossfade: Boolean) : Pass1Item
    data class RawSpeech(
      val step: TtsScriptParser.ExecutionStep.Speech,
      val backendUsed: TtsEngineType,
      val baseVoiceKey: String,
      val effectiveClone: ClonedVoiceProfile?,
      val rawSamples: FloatArray,
      val sampleRate: Int,
      val isVoiceLocked: Boolean,
    ) : Pass1Item
  }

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

  private fun resolveEffectiveClone(
    line: DialogueLine,
    globalClone: ClonedVoiceProfile?,
    allClones: List<ClonedVoiceProfile>,
  ): ClonedVoiceProfile? {
    return when (val id = line.clonedVoiceId) {
      DialogueLine.CLONE_NONE -> null
      null -> globalClone
      else -> allClones.firstOrNull { it.id == id } ?: globalClone
    }
  }

  suspend fun synthesizeDialogueToWav(
    voice: InstalledVoiceState?,
    lines: List<DialogueLine>,
    engineType: TtsEngineType = TtsEngineType.SHERPA_OFFLINE,
    systemEngine: AndroidSystemTtsEngine? = null,
    systemVoiceName: String? = null,
    cloneModel: InstalledCloneModelState? = null,
    clonedVoice: ClonedVoiceProfile? = null,
    allClonedVoices: List<ClonedVoiceProfile> = emptyList(),
    onProgress: (Float, String) -> Unit,
  ): SynthesisResult {
    val validLines = lines.filter { it.text.isNotBlank() }
    require(validLines.isNotEmpty()) { "Tuliskan minimal satu baris teks dialog." }

    val resolvedClonesPerLine = validLines.associate { line ->
      line.id to resolveEffectiveClone(line, clonedVoice, allClonedVoices)
    }

    val expandedPerLine = validLines.map { line ->
      val lineClone = resolvedClonesPerLine[line.id]
      val preserveUnity = (lineClone != null && lineClone.isLocked && line.lockVoice) || line.lockVoice
      line to TtsScriptParser.expandLineToExecutionSteps(line, preserveSentenceUnity = preserveUnity)
    }.filter { it.second.isNotEmpty() }

    require(expandedPerLine.isNotEmpty()) {
      "Tidak ada teks ucapan atau perintah @sfx yang valid untuk diproses."
    }

    val needsSpeechModel = expandedPerLine.any { (_, steps) ->
      steps.any { it is TtsScriptParser.ExecutionStep.Speech }
    }

    val sherpaReady = voice != null && voice.isInstalled
    val defaultResolvedEngine = when (engineType) {
      TtsEngineType.CLONE_ZERO_SHOT -> {
        if (needsSpeechModel) {
          require(cloneModel != null && cloneModel.isInstalled) {
            "Model Kloning Suara (Pocket TTS) belum diunduh."
          }
          val anyHasClone = resolvedClonesPerLine.values.any { it != null && File(it.wavPath).exists() }
          require(anyHasClone) {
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
          cloneModel != null && cloneModel.isInstalled && resolvedClonesPerLine.values.any { it != null } ->
            TtsEngineType.CLONE_ZERO_SHOT
          systemEngine != null -> TtsEngineType.SYSTEM_NEURAL
          else -> throw IllegalStateException("Tidak ada mesin TTS online maupun model lokal yang siap.")
        }
      }
    }

    // Cache loaded reference WAVs per ClonedVoiceProfile ID
    val refAudioCache = HashMap<String, Pair<FloatArray, Int>>()
    resolvedClonesPerLine.values.filterNotNull().distinctBy { it.id }.forEach { profile ->
      val f = File(profile.wavPath)
      if (f.exists()) {
        runCatching { AudioPostProcessor.readWavFileAsMonoFloat(f) }.getOrNull()?.let {
          refAudioCache[profile.id] = it
        }
      }
    }

    var activeDefaultBackend = defaultResolvedEngine
    var hasProducedSystemSpeech = false
    var outputSampleRate = if (defaultResolvedEngine == TtsEngineType.CLONE_ZERO_SHOT) 24000 else 22050

    // PASS 1: Synthesize raw speech & non-speech cues, keeping base voice consistent per speaker/engine
    val pass1Items = mutableListOf<Pass1Item>()
    val usedCloneNames = linkedSetOf<String>()

    expandedPerLine.forEachIndexed { idx, (line, steps) ->
      val lineProgress = (idx.toFloat() / expandedPerLine.size.toFloat()) * 0.62f
      val lineHasSpeech = steps.any { it is TtsScriptParser.ExecutionStep.Speech }
      val lineClone = resolvedClonesPerLine[line.id]
      lineClone?.let { usedCloneNames.add(it.name) }

      steps.forEach { step ->
        when (step) {
          is TtsScriptParser.ExecutionStep.Sfx -> {
            onProgress(lineProgress, "Efek suara ${idx + 1}/${expandedPerLine.size} (${step.tag})…")
            val sfxSamples = AudioPostProcessor.synthesizeSfx(
              sfxTag = step.tag,
              sampleRate = outputSampleRate,
              pitchFactor = step.line.pitchFactor,
              speed = step.line.speed,
              eqPreset = step.line.eqPreset,
              reverbAmount = step.line.reverbAmount,
            )
            pass1Items.add(Pass1Item.ReadySegment(sfxSamples, allowCrossfade = false))
          }
          is TtsScriptParser.ExecutionStep.Pause -> {
            if (step.durationMs > 0) {
              pass1Items.add(
                Pass1Item.ReadySegment(
                  AudioPostProcessor.createSilence(outputSampleRate, step.durationMs),
                  allowCrossfade = false,
                )
              )
            }
          }
          is TtsScriptParser.ExecutionStep.Speech -> {
            val stepClone = resolveEffectiveClone(step.line, clonedVoice, allClonedVoices) ?: lineClone
            stepClone?.let { usedCloneNames.add(it.name) }
            val isLocked = stepClone != null && stepClone.isLocked && step.line.lockVoice
            val plan = step.prosodyPlan

            onProgress(
              lineProgress,
              if (stepClone != null) {
                "Kalimat ${idx + 1}/${expandedPerLine.size} [${stepClone.name}]: ${step.spokenText.take(24)}…"
              } else {
                "Kalimat ${idx + 1}/${expandedPerLine.size}: ${step.spokenText.take(26)}…"
              },
            )
            val cleanText = TtsScriptParser.cleanSpokenText(step.spokenText)
            if (cleanText.isNotBlank()) {
              var stepBackend = when {
                stepClone?.lockedEngineType == TtsEngineType.SHERPA_OFFLINE && sherpaReady ->
                  TtsEngineType.SHERPA_OFFLINE
                stepClone?.lockedEngineType == TtsEngineType.SYSTEM_NEURAL && systemEngine != null ->
                  TtsEngineType.SYSTEM_NEURAL
                else -> activeDefaultBackend
              }

              val stepCal = stepClone?.let { cl ->
                AudioPostProcessor.calibrateCharacterEmotion(
                  profile = cl.toAcousticProfile(),
                  emotion = plan.emotion,
                  baseSpeed = step.line.speed,
                  responsiveness = cl.emotionResponsiveness,
                  fallbackPreset = step.line.preset,
                )
              }

              val pocketRef = stepClone?.let { refAudioCache[it.id] }
              if (stepBackend == TtsEngineType.CLONE_ZERO_SHOT && cloneModel != null && cloneModel.isInstalled && pocketRef != null) {
                val pocketTts = getOrCreatePocketTts(cloneModel)
                val sr = pocketTts.sampleRate().takeIf { it > 0 } ?: 24000
                outputSampleRate = sr
                val genCfg = GenerationConfig(
                  silenceScale = 0.16f,
                  speed = (stepCal?.calibratedSpeedFactor ?: plan.speedFactor).coerceIn(0.65f, 1.55f),
                  sid = 0,
                  referenceAudio = pocketRef.first,
                  referenceSampleRate = pocketRef.second,
                  referenceText = "",
                  numSteps = 5,
                  extra = emptyMap(),
                )
                val rawAudio = pocketTts.generateWithConfig(text = cleanText, config = genCfg)
                pass1Items.add(
                  Pass1Item.RawSpeech(
                    step = step,
                    backendUsed = TtsEngineType.CLONE_ZERO_SHOT,
                    baseVoiceKey = "pocket|${cloneModel.spec.id}|${stepClone.id}",
                    effectiveClone = stepClone,
                    rawSamples = trimTrailingSilence(rawAudio.samples, sr),
                    sampleRate = sr,
                    isVoiceLocked = isLocked,
                  )
                )
              } else {
                val stepSysVoice = stepClone?.lockedSystemVoiceName ?: systemVoiceName
                var rawSamples: FloatArray? = null
                var actualSr = 22050

                if (stepBackend == TtsEngineType.SYSTEM_NEURAL && systemEngine != null) {
                  val moodPitchNudge = if (isLocked) 1.0f else when (step.mood) {
                    ProsodyMood.SHOCK -> 1.08f
                    ProsodyMood.QUESTION -> 1.06f
                    ProsodyMood.CURIOUS -> 1.04f
                    ProsodyMood.PARAGRAPH_END -> 0.94f
                    ProsodyMood.WARM_GENTLE -> 0.96f
                    ProsodyMood.STORY_CADENCE -> 1.00f
                  }
                  val sysPitch = if (stepClone != null) {
                    1.0f
                  } else {
                    (plan.basePitchFactor * moodPitchNudge).coerceIn(0.65f, 1.45f)
                  }
                  val sysSpeed = when {
                    isLocked && stepCal != null -> stepCal.calibratedSpeedFactor.coerceIn(0.72f, 1.40f)
                    isLocked && plan.emotion == VoiceEmotion.AUTO -> step.line.speed.coerceIn(0.75f, 1.35f)
                    else -> plan.speedFactor.coerceIn(0.60f, 1.55f)
                  }

                  val sysAttempt = runCatching {
                    systemEngine.synthesizeToMonoFloat(
                      text = cleanText,
                      voiceName = stepSysVoice,
                      pitch = sysPitch,
                      speechRate = sysSpeed,
                      targetSampleRate = outputSampleRate,
                    )
                  }.recoverCatching {
                    // Retry once so a brief binder blip doesn't flip mid-sentence to a different engine
                    systemEngine.synthesizeToMonoFloat(
                      text = cleanText,
                      voiceName = stepSysVoice,
                      pitch = sysPitch,
                      speechRate = sysSpeed,
                      targetSampleRate = outputSampleRate,
                    )
                  }

                  rawSamples = sysAttempt.getOrElse { err ->
                    if (engineType == TtsEngineType.HYBRID_AUTO && sherpaReady && !hasProducedSystemSpeech) {
                      stepBackend = TtsEngineType.SHERPA_OFFLINE
                      activeDefaultBackend = TtsEngineType.SHERPA_OFFLINE
                      null
                    } else if (engineType == TtsEngineType.HYBRID_AUTO && sherpaReady) {
                      stepBackend = TtsEngineType.SHERPA_OFFLINE
                      activeDefaultBackend = TtsEngineType.SHERPA_OFFLINE
                      null
                    } else {
                      throw err
                    }
                  }
                  if (rawSamples != null) {
                    hasProducedSystemSpeech = true
                    actualSr = outputSampleRate
                  }
                }

                val baseKey: String
                if (rawSamples == null) {
                  val sherpaVoice = voice
                    ?: throw IllegalStateException("Model lokal Sherpa-ONNX tidak tersedia.")
                  val fixedNoise = if (isLocked) 0.72f else plan.noiseScale
                  val fixedNoiseW = if (isLocked) 0.88f else plan.noiseScaleW
                  val tts = getOrCreateTts(
                    voice = sherpaVoice,
                    noiseScale = fixedNoise,
                    noiseScaleW = fixedNoiseW,
                  )
                  actualSr = tts.sampleRate().takeIf { it > 0 } ?: 22050
                  outputSampleRate = actualSr
                  val sherpaSpeed = when {
                    isLocked && stepCal != null -> stepCal.calibratedSpeedFactor.coerceIn(0.70f, 1.42f)
                    isLocked && plan.emotion == VoiceEmotion.AUTO -> step.line.speed.coerceIn(0.72f, 1.40f)
                    else -> plan.speedFactor.coerceIn(0.58f, 1.65f)
                  }
                  val generated = tts.generate(text = cleanText, sid = 0, speed = sherpaSpeed)
                  rawSamples = trimTrailingSilence(generated.samples, actualSr)
                  stepBackend = TtsEngineType.SHERPA_OFFLINE
                  baseKey = "sherpa|${sherpaVoice.spec.id}|$fixedNoise|$fixedNoiseW"
                } else {
                  baseKey = "sys|${stepSysVoice ?: "default_id"}"
                }

                pass1Items.add(
                  Pass1Item.RawSpeech(
                    step = step,
                    backendUsed = stepBackend,
                    baseVoiceKey = baseKey,
                    effectiveClone = stepClone,
                    rawSamples = rawSamples,
                    sampleRate = actualSr,
                    isVoiceLocked = isLocked,
                  )
                )
              }

              if (step.postClausePauseMs > 0) {
                if (plan.includeBreathBeforeNext && step.postClausePauseMs >= 260) {
                  val pre = (step.postClausePauseMs * 0.30f).toInt()
                  val post = (step.postClausePauseMs * 0.35f).toInt()
                  pass1Items.add(Pass1Item.ReadySegment(AudioPostProcessor.createSilence(outputSampleRate, pre), false))
                  pass1Items.add(Pass1Item.ReadySegment(AudioPostProcessor.createBreathSample(outputSampleRate, 150), false))
                  pass1Items.add(Pass1Item.ReadySegment(AudioPostProcessor.createSilence(outputSampleRate, post), false))
                } else {
                  pass1Items.add(
                    Pass1Item.ReadySegment(
                      AudioPostProcessor.createSilence(outputSampleRate, step.postClausePauseMs),
                      allowCrossfade = false,
                    )
                  )
                }
              }
            }
          }
        }
      }

      // Pause & optional breath between dialogue cards
      if (idx < expandedPerLine.lastIndex) {
        if (line.includeBreath && line.pauseAfterMs >= 180 && lineHasSpeech) {
          val preSilence = AudioPostProcessor.createSilence(outputSampleRate, (line.pauseAfterMs * 0.35f).toInt())
          val breath = AudioPostProcessor.createBreathSample(outputSampleRate, durationMs = 200)
          val postSilence = AudioPostProcessor.createSilence(outputSampleRate, (line.pauseAfterMs * 0.45f).toInt())
          pass1Items.add(Pass1Item.ReadySegment(preSilence, false))
          pass1Items.add(Pass1Item.ReadySegment(breath, false))
          pass1Items.add(Pass1Item.ReadySegment(postSilence, false))
        } else if (line.pauseAfterMs > 0) {
          pass1Items.add(
            Pass1Item.ReadySegment(AudioPostProcessor.createSilence(outputSampleRate, line.pauseAfterMs), false)
          )
        }
      } else if (line.pauseAfterMs > 0) {
        pass1Items.add(
          Pass1Item.ReadySegment(
            AudioPostProcessor.createSilence(outputSampleRate, minOf(line.pauseAfterMs, 500)),
            allowCrossfade = false,
          )
        )
      }
    }

    // CALIBRATION STEP: Measure base source F0 & 8-band spectral signature ONCE per baseVoiceKey
    // across all aggregated utterances so every sentence & profile shares a rock-solid anchor!
    onProgress(0.68f, "Mengkalibrasi identitas & stabilitas logat profil suara…")
    val speechByKey = pass1Items.filterIsInstance<Pass1Item.RawSpeech>()
      .filter { it.backendUsed != TtsEngineType.CLONE_ZERO_SHOT && it.effectiveClone != null }
      .groupBy { it.baseVoiceKey }

    speechByKey.forEach { (baseKey, items) ->
      val maxCalibSamples = outputSampleRate * 8
      val combinedList = ArrayList<Float>(minOf(maxCalibSamples, items.sumOf { it.rawSamples.size }))
      for (it in items) {
        val normSr = if (it.sampleRate != outputSampleRate) {
          AudioPostProcessor.resampleCubic(it.rawSamples, it.sampleRate, outputSampleRate)
        } else {
          it.rawSamples
        }
        for (s in normSr) {
          if (combinedList.size >= maxCalibSamples) break
          combinedList.add(s)
        }
        if (combinedList.size >= maxCalibSamples) break
      }
      val calibBuf = combinedList.toFloatArray()
      val existing = baseSourceProfileCache[baseKey]
      if (existing == null || calibBuf.size >= outputSampleRate) {
        if (calibBuf.size >= 512) {
          baseSourceProfileCache[baseKey] = AudioFileDecoder.analyzeAcousticProfile(calibBuf, outputSampleRate)
        }
      }
    }

    // PASS 2: Apply locked pitch alignment, locked 8-band vocal-tract transfer & DSP
    onProgress(0.75f, "Menerapkan penguncian karakter & transfer 8-band…")
    val segments = mutableListOf<Pair<FloatArray, Boolean>>()
    val totalItems = pass1Items.size.coerceAtLeast(1)

    pass1Items.forEachIndexed { itemIdx, item ->
      when (item) {
        is Pass1Item.ReadySegment -> segments.add(item.samples to item.allowCrossfade)
        is Pass1Item.RawSpeech -> {
          val p = 0.75f + 0.16f * (itemIdx.toFloat() / totalItems.toFloat())
          onProgress(p, "Memantapkan suara (${itemIdx + 1}/$totalItems)…")

          val normalizedRaw = if (item.sampleRate != outputSampleRate) {
            AudioPostProcessor.resampleCubic(item.rawSamples, item.sampleRate, outputSampleRate)
          } else {
            item.rawSamples
          }
          val plan = item.step.prosodyPlan
          val expressiveness = ((plan.noiseScale - 0.25f) / 0.75f).coerceIn(0.40f, 1.0f)
          val clone = item.effectiveClone

          val processed = when {
            item.backendUsed == TtsEngineType.CLONE_ZERO_SHOT -> {
              val presetOffset = if (item.isVoiceLocked) {
                1.0f
              } else {
                (item.step.line.pitchFactor / item.step.line.preset.pitchFactor.coerceAtLeast(0.5f)).coerceIn(0.75f, 1.35f)
              }
              val cal = clone?.let {
                AudioPostProcessor.calibrateCharacterEmotion(
                  profile = it.toAcousticProfile(),
                  emotion = plan.emotion,
                  baseSpeed = item.step.line.speed,
                  responsiveness = it.emotionResponsiveness,
                  fallbackPreset = item.step.line.preset,
                )
              }
              val emotionOffset = cal?.emotionPitchMultiplier ?: if (plan.emotion == VoiceEmotion.AUTO) {
                1.0f
              } else {
                Math.pow(2.0, (plan.emotion.pitchSemitones / 12.0)).toFloat()
              }
              val hasPunctInflection = item.step.mood == ProsodyMood.QUESTION ||
                item.step.mood == ProsodyMood.SHOCK ||
                item.step.mood == ProsodyMood.WARM_GENTLE
              val flat = item.isVoiceLocked && plan.emotion == VoiceEmotion.AUTO && !hasPunctInflection
              AudioPostProcessor.processLine(
                rawSamples = normalizedRaw,
                sampleRate = outputSampleRate,
                pitchFactor = (presetOffset * emotionOffset).coerceIn(0.72f, 1.38f),
                eqPreset = if (item.isVoiceLocked) EqPreset.NATURAL else item.step.line.eqPreset,
                reverbAmount = item.step.line.reverbAmount,
                prosodyMood = item.step.mood,
                expressiveness = if (item.isVoiceLocked) 0.42f else expressiveness,
                usePitchContour = !flat,
                intonationRange = if (item.isVoiceLocked) {
                  ((cal?.calibratedIntonationRange ?: 0.7f) * 0.65f).coerceIn(0.45f, 1.05f)
                } else {
                  plan.intonationRange
                },
                emphasisSpans = if (item.isVoiceLocked) emptyList() else plan.emphasisSpans,
                energyGain = cal?.calibratedEnergyGain ?: plan.energyGain,
                flatPitchShiftOnly = flat,
              )
            }
            clone != null -> {
              val targetProfile = clone.toAcousticProfile()
              val lockedSourceProfile = baseSourceProfileCache[item.baseVoiceKey]
                ?: AudioFileDecoder.analyzeAcousticProfile(normalizedRaw, outputSampleRate)
              val clonePitchMul = AudioPostProcessor.computeClonedPitchMultiplier(
                profile = targetProfile,
                sourceNominalF0Hz = lockedSourceProfile.estimatedF0Hz,
              )
              val cal = AudioPostProcessor.calibrateCharacterEmotion(
                profile = targetProfile,
                emotion = plan.emotion,
                baseSpeed = item.step.line.speed,
                responsiveness = clone.emotionResponsiveness,
                fallbackPreset = item.step.line.preset,
              )
              val hasPunctInflection = item.step.mood == ProsodyMood.QUESTION ||
                item.step.mood == ProsodyMood.SHOCK ||
                item.step.mood == ProsodyMood.WARM_GENTLE
              val flatUniformShift = item.isVoiceLocked && plan.emotion == VoiceEmotion.AUTO && !hasPunctInflection
              val eqForLine = if (item.isVoiceLocked) EqPreset.NATURAL else item.step.line.eqPreset
              val totalPitchMul = (clonePitchMul * cal.emotionPitchMultiplier).coerceIn(0.66f, 1.44f)
              val contourRange = if (item.isVoiceLocked) {
                val punctFactor = if (plan.emotion == VoiceEmotion.AUTO) 0.58f else 0.72f
                (cal.calibratedIntonationRange * punctFactor).coerceIn(0.45f, 1.15f)
              } else {
                (cal.calibratedIntonationRange * 0.75f).coerceIn(0.45f, 1.35f)
              }
              val shifted = AudioPostProcessor.processLine(
                rawSamples = normalizedRaw,
                sampleRate = outputSampleRate,
                pitchFactor = totalPitchMul,
                eqPreset = eqForLine,
                reverbAmount = item.step.line.reverbAmount,
                prosodyMood = item.step.mood,
                expressiveness = if (item.isVoiceLocked) 0.45f else expressiveness,
                usePitchContour = !flatUniformShift,
                intonationRange = contourRange,
                emphasisSpans = if (item.isVoiceLocked) emptyList() else plan.emphasisSpans,
                energyGain = cal.calibratedEnergyGain,
                flatPitchShiftOnly = flatUniformShift,
              )
              // Re-lock 8-band vocal-tract formants accounting for pitch-shift warp so throat/mouth
              // identity stays rock-solid even at peak/low emotional expressions!
              AudioPostProcessor.applyAcousticVoiceProfile(
                samples = shifted,
                sampleRate = outputSampleRate,
                profile = targetProfile,
                sourceProfile = lockedSourceProfile,
                appliedPitchMultiplier = totalPitchMul,
              )
            }
            else -> {
              val useSystem = item.backendUsed == TtsEngineType.SYSTEM_NEURAL
              AudioPostProcessor.processLine(
                rawSamples = normalizedRaw,
                sampleRate = outputSampleRate,
                pitchFactor = if (useSystem) 1.0f else plan.basePitchFactor,
                eqPreset = item.step.line.eqPreset,
                reverbAmount = item.step.line.reverbAmount,
                prosodyMood = item.step.mood,
                expressiveness = expressiveness,
                usePitchContour = !useSystem,
                intonationRange = plan.intonationRange,
                emphasisSpans = plan.emphasisSpans,
                energyGain = plan.energyGain,
              )
            }
          }
          segments.add(processed to (item.step.postClausePauseMs == 0))
        }
      }
    }

    onProgress(0.92f, "Menyambung frasa (crossfade) & menulis WAV…")
    val combined = AudioPostProcessor.concatSegmentsWithCrossfade(segments, outputSampleRate, crossfadeMs = 16)

    val outDir = File(context.filesDir, "tts_outputs").apply { mkdirs() }
    outDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
    val fileName = "studiaw_tts_${System.currentTimeMillis() / 1000}.wav"
    val outFile = File(outDir, fileName)
    AudioPostProcessor.writeWavFile(combined, outputSampleRate, outFile)

    val durationMs = ((combined.size.toDouble() / outputSampleRate.toDouble()) * 1000.0).toLong()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    onProgress(1f, "Suara dialog selesai (${String.format(java.util.Locale.US, "%.1f", durationMs / 1000f)} dtk)")

    val cloneTag = when {
      usedCloneNames.size > 1 -> " • ${usedCloneNames.size} Profil Terkunci (${usedCloneNames.joinToString(", ")})"
      usedCloneNames.size == 1 -> " • Profil Terkunci: ${usedCloneNames.first()}"
      else -> ""
    }
    val engineUsedLabel = when {
      !needsSpeechModel -> "Sintesis DSP"
      activeDefaultBackend == TtsEngineType.CLONE_ZERO_SHOT ->
        "Pocket AI (Inggris)$cloneTag"
      engineType == TtsEngineType.HYBRID_AUTO && activeDefaultBackend == TtsEngineType.SHERPA_OFFLINE ->
        "Hibrida • Lokal (${voice?.spec?.name ?: "Sherpa"})$cloneTag"
      engineType == TtsEngineType.HYBRID_AUTO ->
        "Hibrida • Google Indo$cloneTag"
      activeDefaultBackend == TtsEngineType.SHERPA_OFFLINE ->
        "${voice?.spec?.name ?: "Sherpa Indo"}$cloneTag"
      else -> "Google Indo HP$cloneTag"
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

  /**
   * Jalur Notasi Intonasi + Voice Changer Penyatu (L4 & L5 + L7 Eksternal HTTP + Cadangan P5).
   * Memakai satu kontrak MesinSuara, menyimpan cache deterministik per kata/kalimat,
   * memproses setiap tokoh melewati VoiceChangerPenyatu agar setara -16 LUFS & satu ruang.
   */
  suspend fun synthesizeNotationDialogueToWav(
    allVoices: List<InstalledVoiceState>,
    defaultVoice: InstalledVoiceState?,
    lines: List<DialogueLine>,
    profiles: List<CharacterVoiceProfile>,
    emotionPatterns: Map<String, EmotionPattern>,
    notationConfig: NotationSystemConfig,
    notationRepo: NotationRepository,
    systemEngine: AndroidSystemTtsEngine?,
    systemVoiceName: String?,
    onProgress: (Float, String) -> Unit,
  ): SynthesisResult {
    val validLines = lines.filter { it.text.isNotBlank() }
    require(validLines.isNotEmpty()) { "Tuliskan minimal satu baris teks dialog." }

    val sr = 22050
    val sherpaAdapter = SherpaMesinAdapter(this) { reqId ->
      if (!reqId.isNullOrBlank()) {
        allVoices.firstOrNull { it.spec.id == reqId && it.isInstalled }
      } else {
        null
      } ?: defaultVoice?.takeIf { it.isInstalled } ?: allVoices.firstOrNull { it.isInstalled }
    }
    val eksternalAdapter = EksternalHttpMesinAdapter { notationConfig.externalEngine }
    val hpAdapter = GoogleHpMesinAdapter(systemEngine) { systemVoiceName }

    val clips = mutableListOf<MixerTimeline.KlipAudioTimeline>()
    var activeProfiles = profiles
    var usedEngineLabel = "Jalur Notasi"
    var fallbackNotified = false

    for ((idx, line) in validLines.withIndex()) {
      val baseProg = idx.toFloat() / validLines.size.coerceAtLeast(1).toFloat()
      val sfxTag = extractSfxTag(line)
      if (sfxTag != null) {
        onProgress(baseProg, "Merender SFX ($sfxTag) di timeline…")
        val sfxSamples = AudioPostProcessor.synthesizeSfx(
          sfxTag = sfxTag,
          sampleRate = sr,
          pitchFactor = line.pitchFactor,
          speed = line.speed,
          eqPreset = line.eqPreset,
          reverbAmount = maxOf(line.reverbAmount, notationConfig.ruangBersamaWet),
        )
        clips.add(MixerTimeline.KlipAudioTimeline(sfxSamples, sr, line.pauseAfterMs))
        continue
      }

      val (profilTokoh, updatedProfiles) = notationRepo.findOrCreateProfileForSpeaker(line.speakerName, activeProfiles)
      activeProfiles = updatedProfiles

      val emKey = NotationDefaults.mapVoiceEmotionToNotationKey(line.emotion)
      val pola = emotionPatterns[emKey]
        ?: emotionPatterns["datar"]
        ?: NotationDefaults.DEFAULT_EMOTION_PATTERNS.getValue("datar")

      val cleanText = TtsScriptParser.cleanSpokenText(line.text)
      if (cleanText.isBlank()) continue

      val parsedManual = line.customNotationJson?.let { NotasiKalimat.fromJsonString(it) }
      val notasi = if (parsedManual != null && parsedManual.kata.isNotEmpty()) {
        parsedManual
      } else {
        PenyusunNotasi.buat(
          teks = cleanText,
          emosi = emKey,
          bobot = line.weight,
          seed = line.seed,
          polaMap = emotionPatterns,
        )
      }

      val chosenMesin: MesinSuara = when {
        eksternalAdapter.tersedia() && (profilTokoh.mesin == "eksternal" || notationConfig.externalEngine.enabled) -> eksternalAdapter
        sherpaAdapter.tersedia() -> sherpaAdapter
        hpAdapter.tersedia() -> hpAdapter
        else -> throw IllegalStateException("Tidak ada mesin Sherpa terpasang maupun TTS sistem HP.")
      }

      val cacheKey = notationRepo.audioCache.computeKey(
        teks = notasi.teks,
        emosi = notasi.emosi,
        bobot = notasi.bobot,
        profil = profilTokoh.copy(
          pitchDasarSt = profilTokoh.pitchDasarSt,
          ruang = notationConfig.ruangBersamaWet,
        ),
        seed = notasi.seed,
        versiMesin = "${chosenMesin.id}_v1_p${line.pitchFactor}_s${line.speed}_${line.eqPreset.name}",
        notasiJsonCompact = notasi.toJsonString(pretty = false),
      )

      val cached = notationRepo.audioCache.getCachedWav(cacheKey)
      if (cached != null) {
        onProgress(baseProg + 0.05f, "Memakai cache suara [${profilTokoh.nama}] (${notasi.emosi})…")
        val durMs = ((cached.first.size.toDouble() / cached.second.toDouble()) * 1000.0).toLong()
        val words = notasi.kata.map { it.k }
        clips.add(
          MixerTimeline.KlipAudioTimeline(
            samples = cached.first,
            sampleRate = cached.second,
            jedaSesudahMs = line.pauseAfterMs,
            tandaKata = buildProportionalWordMarkers(words, 0L, durMs),
          ),
        )
        continue
      }

      onProgress(
        baseProg,
        "Menyintesis [${profilTokoh.nama} • ${notasi.emosi}/${line.weight.id}]: ${cleanText.take(24)}…",
      )

      var processedSamples: FloatArray
      var wordMarkers: List<TandaKata>
      var mesinDipakai: MesinSuara = chosenMesin

      val primaryAttempt = runCatching {
        if (mesinDipakai.id == "eksternal") {
          val extRes = mesinDipakai.sintesis(
            teks = cleanText,
            idSuara = profilTokoh.idSuara,
            opsi = OpsiSintesisMesin(notasi = notasi, profil = profilTokoh, targetSampleRate = sr),
          )
          val unified = VoiceChangerPenyatu.proses(
            audio = extRes.audio,
            sampleRate = extRes.sr,
            profilTokoh = profilTokoh,
            bobot = line.weight,
            ruangBersamaWet = notationConfig.ruangBersamaWet,
            eqOverride = line.eqPreset,
            extraReverbAmount = line.reverbAmount,
          )
          unified to extRes.tanda
        } else if (mesinDipakai.bisaDiolah) {
          val (rawWordMixed, markers) = PenerapNotasi.terapkan(
            mesin = mesinDipakai,
            notasi = notasi,
            profilTokoh = profilTokoh,
            bobot = line.weight,
            polaEmosi = pola,
            legacyPitchMul = line.pitchFactor / line.preset.pitchFactor.coerceAtLeast(0.5f),
            legacySpeedMul = line.speed / line.preset.speed.coerceAtLeast(0.5f),
          )
          val unified = VoiceChangerPenyatu.proses(
            audio = rawWordMixed,
            sampleRate = sr,
            profilTokoh = profilTokoh,
            bobot = line.weight,
            ruangBersamaWet = notationConfig.ruangBersamaWet,
            eqOverride = line.eqPreset,
            extraReverbAmount = line.reverbAmount,
          )
          unified to markers
        } else {
          // Mesin HP (bisaDiolah = false -> tidak dipaksa voice changer sesuai aturan Cetak Biru)
          val hpRes = mesinDipakai.sintesis(
            teks = cleanText,
            idSuara = systemVoiceName,
            opsi = OpsiSintesisMesin(
              pitch = line.pitchFactor,
              speed = line.speed * pola.tempo,
              targetSampleRate = sr,
            ),
          )
          hpRes.audio to hpRes.tanda
        }
      }

      if (primaryAttempt.isSuccess) {
        val pair = primaryAttempt.getOrThrow()
        processedSamples = pair.first
        wordMarkers = pair.second
        usedEngineLabel = "Notasi • ${mesinDipakai.nama}"
      } else {
        // P5: Kegagalan mesin baru / eksternal SELALU jatuh aman ke Sherpa lalu Google HP
        fallbackNotified = true
        val fallbackMesin = if (mesinDipakai.id != "sherpa" && sherpaAdapter.tersedia()) {
          sherpaAdapter
        } else {
          hpAdapter
        }
        mesinDipakai = fallbackMesin
        if (fallbackMesin.bisaDiolah) {
          val (rawWordMixed, markers) = PenerapNotasi.terapkan(
            mesin = fallbackMesin,
            notasi = notasi,
            profilTokoh = profilTokoh,
            bobot = line.weight,
            polaEmosi = pola,
          )
          processedSamples = VoiceChangerPenyatu.proses(
            audio = rawWordMixed,
            sampleRate = sr,
            profilTokoh = profilTokoh,
            bobot = line.weight,
            ruangBersamaWet = notationConfig.ruangBersamaWet,
          )
          wordMarkers = markers
        } else {
          val hpRes = hpAdapter.sintesis(
            teks = cleanText,
            idSuara = systemVoiceName,
            opsi = OpsiSintesisMesin(pitch = line.pitchFactor, speed = line.speed, targetSampleRate = sr),
          )
          processedSamples = hpRes.audio
          wordMarkers = hpRes.tanda
        }
        usedEngineLabel = "Cadangan: ${fallbackMesin.nama}"
      }

      if (mesinDipakai.bisaDiolah) {
        notationRepo.audioCache.putCachedWav(cacheKey, processedSamples, sr)
      }
      clips.add(MixerTimeline.KlipAudioTimeline(processedSamples, sr, line.pauseAfterMs, wordMarkers))
    }

    onProgress(0.92f, "Menyusun timeline & menulis WAV notasi…")
    val (mixed, finalMarkers) = MixerTimeline.susun(clips, targetSampleRate = sr)

    val outDir = File(context.filesDir, "tts_outputs").apply { mkdirs() }
    outDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
    val fileName = "studiaw_notasi_${System.currentTimeMillis() / 1000}.wav"
    val outFile = File(outDir, fileName)
    AudioPostProcessor.writeWavFile(mixed, sr, outFile)

    val durationMs = ((mixed.size.toDouble() / sr.toDouble()) * 1000.0).toLong()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val statusNote = if (fallbackNotified) " ($usedEngineLabel)" else " ($usedEngineLabel)"
    onProgress(1f, "Audio Notasi selesai$statusNote")

    return SynthesisResult(
      uri = uri,
      file = outFile,
      fileName = fileName,
      durationMs = durationMs,
      sizeBytes = outFile.length(),
      engineUsedLabel = if (fallbackNotified) "Fallback • $usedEngineLabel" else usedEngineLabel,
      wordMarkers = finalMarkers,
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
