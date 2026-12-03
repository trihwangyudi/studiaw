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

  fun synthesizeDialogueToWav(
    voice: InstalledVoiceState,
    lines: List<DialogueLine>,
    onProgress: (Float, String) -> Unit,
  ): SynthesisResult {
    require(voice.isInstalled) { "Model suara '${voice.spec.name}' belum terpasang." }
    val validLines = lines.filter { it.text.isNotBlank() }
    require(validLines.isNotEmpty()) { "Tuliskan minimal satu baris teks dialog." }

    val segments = mutableListOf<FloatArray>()
    var sampleRate = 22050

    validLines.forEachIndexed { idx, line ->
      val stepBase = idx.toFloat() / validLines.size.toFloat()
      onProgress(stepBase, "Menghasilkan baris ${idx + 1}/${validLines.size} (${line.speakerName})…")

      val tts = getOrCreateTts(
        voice = voice,
        noiseScale = line.noiseScale,
        noiseScaleW = line.noiseScaleW,
      )
      sampleRate = tts.sampleRate().takeIf { it > 0 } ?: 22050

      val cleanText = line.text.trim().replace(Regex("\\s+"), " ")
      val rawAudio = tts.generate(
        text = cleanText,
        sid = 0,
        speed = line.speed.coerceIn(0.55f, 1.8f),
      )

      val processed = AudioPostProcessor.processLine(
        rawSamples = trimTrailingSilence(rawAudio.samples, sampleRate),
        sampleRate = sampleRate,
        pitchFactor = line.pitchFactor,
        eqPreset = line.eqPreset,
        reverbAmount = line.reverbAmount,
      )
      segments.add(processed)

      // Add pause and optional soft breath before next line
      if (idx < validLines.lastIndex) {
        if (line.includeBreath && line.pauseAfterMs >= 180) {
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
