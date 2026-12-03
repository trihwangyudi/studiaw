package com.example.tts

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import kotlin.math.abs

class SherpaTtsEngine(private val context: Context) {

  private var cachedTts: OfflineTts? = null
  private var cachedKey: String = ""

  @Synchronized
  private fun getOrCreateTts(
    voice: InstalledVoiceState,
    noiseScale: Float,
    noiseScaleW: Float,
  ): OfflineTts {
    val key = "${voice.spec.id}|${voice.modelPath}|${noiseScale}|${noiseScaleW}"
    val existing = cachedTts
    if (existing != null && cachedKey == key) {
      return existing
    }

    existing?.release()
    cachedTts = null
    cachedKey = ""

    val vitsConfig = OfflineTtsVitsModelConfig(
      model = voice.modelPath,
      lexicon = "",
      tokens = voice.tokensPath,
      dataDir = voice.espeakDataPath,
      dictDir = "",
      noiseScale = noiseScale.coerceIn(0.1f, 1.2f),
      noiseScaleW = noiseScaleW.coerceIn(0.1f, 1.4f),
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
      silenceScale = 0.2f,
    )

    val created = OfflineTts(assetManager = null, config = config)
    cachedTts = created
    cachedKey = key
    return created
  }

  @Synchronized
  fun release() {
    runCatching { cachedTts?.release() }
    cachedTts = null
    cachedKey = ""
  }

  data class SynthesisResult(
    val uri: Uri,
    val file: File,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
  )

  suspend fun synthesizeDialogueToWav(
    voice: InstalledVoiceState?,
    lines: List<DialogueLine>,
    engineType: TtsEngineType = TtsEngineType.SHERPA_OFFLINE,
    systemEngine: AndroidSystemTtsEngine? = null,
    systemVoiceName: String? = null,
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
    if (needsSpeechModel && engineType == TtsEngineType.SHERPA_OFFLINE) {
      require(voice != null && voice.isInstalled) {
        "Model suara '${voice?.spec?.name ?: "offline"}' belum terpasang untuk baris ucapan."
      }
    } else if (needsSpeechModel && engineType == TtsEngineType.SYSTEM_NEURAL) {
      require(systemEngine != null) { "Mesin suara Google / Sistem HP belum siap." }
    }

    val segments = mutableListOf<FloatArray>()
    var sampleRate = 22050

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
            segments.add(sfxSamples)
          }
          is TtsScriptParser.ExecutionStep.Pause -> {
            if (step.durationMs > 0) {
              segments.add(AudioPostProcessor.createSilence(sampleRate, step.durationMs))
            }
          }
          is TtsScriptParser.ExecutionStep.Speech -> {
            onProgress(stepBase, "Menghasilkan baris ${idx + 1}/${expandedPerLine.size} (${step.line.speakerName})…")
            val cleanText = TtsScriptParser.cleanSpokenText(step.spokenText)
            if (cleanText.isNotBlank()) {
              val expressiveness = ((step.line.noiseScale - 0.2f) / 0.8f).coerceIn(0.45f, 1.0f)
              val processed = if (engineType == TtsEngineType.SYSTEM_NEURAL && systemEngine != null) {
                val moodPitchMul = when (step.mood) {
                  ProsodyMood.SHOCK -> 1.07f
                  ProsodyMood.QUESTION -> 1.05f
                  ProsodyMood.CURIOUS -> 1.04f
                  ProsodyMood.WARM_GENTLE -> 0.96f
                  ProsodyMood.STORY_CADENCE -> 1.00f
                }
                val moodRateMul = when (step.mood) {
                  ProsodyMood.SHOCK -> 1.06f
                  ProsodyMood.CURIOUS -> 1.04f
                  ProsodyMood.WARM_GENTLE -> 0.94f
                  else -> 1.00f
                }
                val rawSys = systemEngine.synthesizeToMonoFloat(
                  text = cleanText,
                  voiceName = systemVoiceName,
                  pitch = (step.line.pitchFactor * moodPitchMul).coerceIn(0.65f, 1.45f),
                  speechRate = (step.line.speed * moodRateMul).coerceIn(0.60f, 1.55f),
                  targetSampleRate = sampleRate,
                )
                AudioPostProcessor.processLine(
                  rawSamples = rawSys,
                  sampleRate = sampleRate,
                  pitchFactor = 1.0f,
                  eqPreset = step.line.eqPreset,
                  reverbAmount = step.line.reverbAmount,
                  prosodyMood = step.mood,
                  expressiveness = expressiveness,
                  usePitchContour = false,
                )
              } else {
                val tts = getOrCreateTts(
                  voice = voice!!,
                  noiseScale = step.line.noiseScale,
                  noiseScaleW = step.line.noiseScaleW,
                )
                sampleRate = tts.sampleRate().takeIf { it > 0 } ?: 22050
                val rawAudio = tts.generate(
                  text = cleanText,
                  sid = 0,
                  speed = step.line.speed.coerceIn(0.55f, 1.8f),
                )
                AudioPostProcessor.processLine(
                  rawSamples = trimTrailingSilence(rawAudio.samples, sampleRate),
                  sampleRate = sampleRate,
                  pitchFactor = step.line.pitchFactor,
                  eqPreset = step.line.eqPreset,
                  reverbAmount = step.line.reverbAmount,
                  prosodyMood = step.mood,
                  expressiveness = expressiveness,
                  usePitchContour = true,
                )
              }
              segments.add(processed)
              if (step.postClausePauseMs > 0) {
                segments.add(AudioPostProcessor.createSilence(sampleRate, step.postClausePauseMs))
              }
            }
          }
        }
      }

      // Add pause and optional soft breath before next line
      if (idx < expandedPerLine.lastIndex) {
        if (line.includeBreath && line.pauseAfterMs >= 180 && lineHasSpeech) {
          val preSilence = AudioPostProcessor.createSilence(sampleRate, (line.pauseAfterMs * 0.35f).toInt())
          val breath = AudioPostProcessor.createBreathSample(sampleRate, durationMs = 210)
          val postSilence = AudioPostProcessor.createSilence(sampleRate, (line.pauseAfterMs * 0.45f).toInt())
          segments.add(preSilence)
          segments.add(breath)
          segments.add(postSilence)
        } else if (line.pauseAfterMs > 0) {
          segments.add(AudioPostProcessor.createSilence(sampleRate, line.pauseAfterMs))
        }
      } else if (line.pauseAfterMs > 0) {
        segments.add(AudioPostProcessor.createSilence(sampleRate, minOf(line.pauseAfterMs, 500)))
      }
    }

    onProgress(0.92f, "Menulis file audio WAV…")
    val totalLen = segments.sumOf { it.size }
    val combined = FloatArray(totalLen)
    var cursor = 0
    for (seg in segments) {
      seg.copyInto(combined, destinationOffset = cursor)
      cursor += seg.size
    }

    val outDir = File(context.filesDir, "tts_outputs").apply { mkdirs() }
    // Keep only recent generated file + short timestamped name so storage stays tidy
    outDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
    val fileName = "studiaw_tts_${System.currentTimeMillis() / 1000}.wav"
    val outFile = File(outDir, fileName)
    AudioPostProcessor.writeWavFile(combined, sampleRate, outFile)

    val durationMs = ((combined.size.toDouble() / sampleRate.toDouble()) * 1000.0).toLong()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    onProgress(1f, "Suara dialog selesai (${String.format(java.util.Locale.US, "%.1f", durationMs / 1000f)} dtk)")

    return SynthesisResult(
      uri = uri,
      file = outFile,
      fileName = fileName,
      durationMs = durationMs,
      sizeBytes = outFile.length(),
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
