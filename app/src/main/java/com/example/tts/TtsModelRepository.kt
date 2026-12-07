package com.example.tts

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class TtsModelRepository(private val context: Context) {

  private val prefs = context.getSharedPreferences("studiaw_tts_prefs", Context.MODE_PRIVATE)
  private val modelsRoot = File(context.filesDir, "tts_models").apply { mkdirs() }
  private val cloneModelsRoot = File(context.filesDir, "tts_clone_models").apply { mkdirs() }
  private val clonedVoicesDir = File(context.filesDir, "cloned_voices").apply { mkdirs() }
  private val espeakDir = File(modelsRoot, "espeak-ng-data")
  private val customVoicesFile = File(modelsRoot, "custom_voices.json")
  private val clonedVoicesFile = File(clonedVoicesDir, "cloned_voices.json")

  fun getEspeakDataDir(): File = espeakDir

  fun isEspeakDataInstalled(): Boolean {
    return espeakDir.exists() && File(espeakDir, "phontab").exists()
  }

  fun getSelectedVoiceId(): String {
    return prefs.getString("selected_voice_id", DEFAULT_VOICE_ID) ?: DEFAULT_VOICE_ID
  }

  fun saveSelectedVoiceId(id: String) {
    prefs.edit().putString("selected_voice_id", id).apply()
  }

  fun getEngineType(): TtsEngineType {
    val raw = prefs.getString("tts_engine_type", TtsEngineType.SYSTEM_NEURAL.name)
    return TtsEngineType.entries.firstOrNull { it.name == raw } ?: TtsEngineType.SYSTEM_NEURAL
  }

  fun saveEngineType(type: TtsEngineType) {
    prefs.edit().putString("tts_engine_type", type.name).apply()
  }

  fun getSelectedSystemVoiceName(): String? {
    return prefs.getString("selected_system_voice_name", null)
  }

  fun saveSelectedSystemVoiceName(name: String?) {
    if (name.isNullOrBlank()) {
      prefs.edit().remove("selected_system_voice_name").apply()
    } else {
      prefs.edit().putString("selected_system_voice_name", name).apply()
    }
  }

  fun getSelectedCloneModelId(): String {
    return prefs.getString("selected_clone_model_id", DEFAULT_CLONE_MODEL_ID) ?: DEFAULT_CLONE_MODEL_ID
  }

  fun saveSelectedCloneModelId(id: String) {
    prefs.edit().putString("selected_clone_model_id", id).apply()
  }

  fun getSelectedClonedVoiceId(): String? {
    return prefs.getString("selected_cloned_voice_id", null)
  }

  fun saveSelectedClonedVoiceId(id: String?) {
    prefs.edit().putString("selected_cloned_voice_id", id).apply()
  }

  fun createTempRecordingWavFile(): File {
    return File(clonedVoicesDir, "rec_${System.currentTimeMillis()}.wav")
  }

  fun getClonedVoices(): List<ClonedVoiceProfile> {
    if (!clonedVoicesFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(clonedVoicesFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val wavPath = o.optString("wavPath", "")
          if (wavPath.isNotBlank() && File(wavPath).exists()) {
            val srcName = o.optString("sourceType", ClonedVoiceSourceType.FILE.name)
            val srcType = ClonedVoiceSourceType.entries.firstOrNull { it.name == srcName }
              ?: ClonedVoiceSourceType.FILE
            val bandsArr = o.optJSONArray("spectralBandsDb")
            val bands = if (bandsArr != null && bandsArr.length() == AcousticVoiceProfile.BAND_FREQUENCIES_HZ.size) {
              buildList {
                for (b in 0 until bandsArr.length()) {
                  add(bandsArr.optDouble(b, 0.0).toFloat())
                }
              }
            } else {
              runCatching {
                val (wavSamples, wavSr) = AudioPostProcessor.readWavFileAsMonoFloat(File(wavPath))
                AudioFileDecoder.analyzeAcousticProfile(wavSamples, wavSr).spectralBandsDb
              }.getOrDefault(AcousticVoiceProfile.DEFAULT_SPECTRAL_BANDS_DB)
            }
            val lockedEngineRaw = o.optString("lockedEngineType", "")
            val lockedEngine = TtsEngineType.entries.firstOrNull { it.name == lockedEngineRaw }
            val lockedSysVoice = o.optString("lockedSystemVoiceName", "").takeIf { it.isNotBlank() }
            val emoRespRaw = o.optString("emotionResponsiveness", EmotionResponsiveness.AUTO.name)
            val emoResp = EmotionResponsiveness.entries.firstOrNull { it.name == emoRespRaw }
              ?: EmotionResponsiveness.AUTO
            add(
              ClonedVoiceProfile(
                id = o.getString("id"),
                name = o.getString("name"),
                sourceType = srcType,
                sourceLabel = o.optString("sourceLabel", "Audio"),
                wavPath = wavPath,
                sampleRate = o.optInt("sampleRate", AudioFileDecoder.TARGET_CLONE_SAMPLE_RATE),
                durationMs = o.optLong("durationMs", 0L),
                estimatedF0Hz = o.optDouble("estimatedF0Hz", 165.0).toFloat(),
                warmthScore = o.optDouble("warmthScore", 0.50).toFloat(),
                brightnessScore = o.optDouble("brightnessScore", 0.50).toFloat(),
                rmsLevel = o.optDouble("rmsLevel", 0.16).toFloat(),
                spectralBandsDb = bands,
                isLocked = o.optBoolean("isLocked", true),
                emotionResponsiveness = emoResp,
                lockedEngineType = lockedEngine,
                lockedSystemVoiceName = lockedSysVoice,
                createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
              )
            )
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun saveClonedVoiceFromUri(uri: Uri, requestedName: String?): ClonedVoiceProfile {
    val fileLabel = queryFileName(uri)?.takeIf { it.isNotBlank() } ?: "audio_referensi"
    val decoded = AudioFileDecoder.decodeUriToReferenceAudio(context, uri)
    val id = "clone_${System.currentTimeMillis()}"
    val destWav = File(clonedVoicesDir, "$id.wav")
    AudioPostProcessor.writeWavFile(decoded.samples, decoded.sampleRate, destWav)

    val cleanName = requestedName?.trim()?.takeIf { it.isNotBlank() }
      ?: fileLabel.substringBeforeLast('.').take(28).ifBlank { "Suara Impor" }

    return registerClonedVoiceProfile(
      id = id,
      name = cleanName,
      sourceType = ClonedVoiceSourceType.FILE,
      sourceLabel = fileLabel,
      wavFile = destWav,
      decoded = decoded,
    )
  }

  fun saveRecordedClonedVoice(
    recordedWavFile: File,
    decoded: AudioFileDecoder.DecodedReferenceAudio,
    requestedName: String,
  ): ClonedVoiceProfile {
    val id = "clone_${System.currentTimeMillis()}"
    val destWav = File(clonedVoicesDir, "$id.wav")
    if (recordedWavFile.absolutePath != destWav.absolutePath) {
      if (!recordedWavFile.renameTo(destWav)) {
        recordedWavFile.copyTo(destWav, overwrite = true)
        recordedWavFile.delete()
      }
    }
    val cleanName = requestedName.trim().ifBlank { "Rekaman Suara" }
    return registerClonedVoiceProfile(
      id = id,
      name = cleanName,
      sourceType = ClonedVoiceSourceType.RECORDING,
      sourceLabel = "Mikrofon HP",
      wavFile = destWav,
      decoded = decoded,
    )
  }

  private fun registerClonedVoiceProfile(
    id: String,
    name: String,
    sourceType: ClonedVoiceSourceType,
    sourceLabel: String,
    wavFile: File,
    decoded: AudioFileDecoder.DecodedReferenceAudio,
  ): ClonedVoiceProfile {
    val item = ClonedVoiceProfile(
      id = id,
      name = name,
      sourceType = sourceType,
      sourceLabel = sourceLabel,
      wavPath = wavFile.absolutePath,
      sampleRate = decoded.sampleRate,
      durationMs = decoded.durationMs,
      estimatedF0Hz = decoded.profile.estimatedF0Hz,
      warmthScore = decoded.profile.warmthScore,
      brightnessScore = decoded.profile.brightnessScore,
      rmsLevel = decoded.profile.rmsLevel,
      spectralBandsDb = decoded.profile.spectralBandsDb,
    )
    val updated = listOf(item) + getClonedVoices()
    persistClonedVoices(updated)
    saveSelectedClonedVoiceId(item.id)
    return item
  }

  fun deleteClonedVoice(voiceId: String) {
    val current = getClonedVoices()
    current.firstOrNull { it.id == voiceId }?.let { runCatching { File(it.wavPath).delete() } }
    val remaining = current.filterNot { it.id == voiceId }
    persistClonedVoices(remaining)
    if (getSelectedClonedVoiceId() == voiceId) {
      saveSelectedClonedVoiceId(remaining.firstOrNull()?.id)
    }
  }

  fun toggleClonedVoiceLock(voiceId: String): ClonedVoiceProfile? {
    val current = getClonedVoices()
    var updatedItem: ClonedVoiceProfile? = null
    val updated = current.map { v ->
      if (v.id == voiceId) {
        val next = v.copy(isLocked = !v.isLocked)
        updatedItem = next
        next
      } else {
        v
      }
    }
    if (updatedItem != null) {
      persistClonedVoices(updated)
    }
    return updatedItem
  }

  fun setClonedVoiceEmotionResponsiveness(
    voiceId: String,
    mode: EmotionResponsiveness,
  ): ClonedVoiceProfile? {
    val current = getClonedVoices()
    var updatedItem: ClonedVoiceProfile? = null
    val updated = current.map { v ->
      if (v.id == voiceId) {
        val next = v.copy(emotionResponsiveness = mode)
        updatedItem = next
        next
      } else {
        v
      }
    }
    if (updatedItem != null) {
      persistClonedVoices(updated)
    }
    return updatedItem
  }

  private fun persistClonedVoices(list: List<ClonedVoiceProfile>) {
    val arr = JSONArray()
    list.forEach { v ->
      arr.put(
        JSONObject().apply {
          put("id", v.id)
          put("name", v.name)
          put("sourceType", v.sourceType.name)
          put("sourceLabel", v.sourceLabel)
          put("wavPath", v.wavPath)
          put("sampleRate", v.sampleRate)
          put("durationMs", v.durationMs)
          put("estimatedF0Hz", v.estimatedF0Hz.toDouble())
          put("warmthScore", v.warmthScore.toDouble())
          put("brightnessScore", v.brightnessScore.toDouble())
          put("rmsLevel", v.rmsLevel.toDouble())
          put(
            "spectralBandsDb",
            JSONArray().apply { v.spectralBandsDb.forEach { put(it.toDouble()) } },
          )
          put("isLocked", v.isLocked)
          put("emotionResponsiveness", v.emotionResponsiveness.name)
          v.lockedEngineType?.let { put("lockedEngineType", it.name) }
          v.lockedSystemVoiceName?.let { put("lockedSystemVoiceName", it) }
          put("createdAtMs", v.createdAtMs)
        }
      )
    }
    clonedVoicesFile.writeText(arr.toString())
  }

  fun getAllCloneModelStates(): List<InstalledCloneModelState> {
    return BUILTIN_CLONE_MODELS.map { spec ->
      val dir = File(cloneModelsRoot, spec.id)
      var totalBytes = 0L
      val allPresent = spec.files.all { f ->
        val local = File(dir, f.fileName)
        val ok = local.exists() && local.length() > 1_000L
        if (ok) totalBytes += local.length()
        ok
      }
      InstalledCloneModelState(
        spec = spec,
        isInstalled = allPresent,
        installDir = dir.absolutePath,
        sizeBytes = totalBytes,
      )
    }
  }

  fun downloadCloneModel(
    spec: TtsCloneModelSpec,
    onProgress: (Float, String) -> Unit,
  ) {
    val dir = File(cloneModelsRoot, spec.id).apply { mkdirs() }
    val totalMb = spec.files.sumOf { it.approxSizeMb.toDouble() }.toFloat().coerceAtLeast(1f)
    var completedMb = 0f

    spec.files.forEachIndexed { idx, fileSpec ->
      val dest = File(dir, fileSpec.fileName)
      if (dest.exists() && dest.length() > 1_000L) {
        completedMb += fileSpec.approxSizeMb
        onProgress((completedMb / totalMb).coerceIn(0f, 0.99f), "${fileSpec.fileName} sudah ada…")
      } else {
        val tmp = File(dir, "${fileSpec.fileName}.tmp")
        try {
          downloadUrlToFile(fileSpec.url, tmp) { p ->
            val overall = ((completedMb + fileSpec.approxSizeMb * p) / totalMb).coerceIn(0f, 0.99f)
            onProgress(
              overall,
              "Mengunduh ${spec.name} (${idx + 1}/${spec.files.size}): ${fileSpec.fileName} (${(p * 100).toInt()}%)…",
            )
          }
          if (dest.exists()) dest.delete()
          if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
          }
          completedMb += fileSpec.approxSizeMb
        } catch (t: Throwable) {
          tmp.delete()
          throw t
        }
      }
    }
    onProgress(1f, "${spec.name} siap dipakai kloning suara!")
  }

  fun deleteCloneModel(modelId: String) {
    File(cloneModelsRoot, modelId).deleteRecursively()
  }

  fun loadDialogueDraft(): List<DialogueLine> {
    val raw = prefs.getString("dialogue_draft_json", null)
    val ver = prefs.getInt("dialogue_sample_version", 0)
    val isLegacySample = raw != null && (
      raw.contains("Di balik perbukitan hijau yang berkabut") ||
        (ver < 3 && raw.contains("SFX • Jendela Pagi") && raw.contains("SFX • Pelukan & Dengkuran")) ||
        (ver < 4 && raw.contains("Di balik jendela kayu yang hangat, si kucing hitam tiba-tiba terpaku"))
      )
    if (raw.isNullOrBlank() || isLegacySample) {
      prefs.edit().putInt("dialogue_sample_version", 4).apply()
      return defaultSampleDialogue()
    }
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          val presetName = o.optString("preset", VoiceCharacterPreset.NARATOR.name)
          val preset = VoiceCharacterPreset.entries.firstOrNull { it.name == presetName }
            ?: VoiceCharacterPreset.NARATOR
          val eqName = o.optString("eqPreset", preset.eqPreset.name)
          val eq = EqPreset.entries.firstOrNull { it.name == eqName } ?: preset.eqPreset
          val emoName = o.optString("emotion", VoiceEmotion.AUTO.name)
          val emo = VoiceEmotion.fromSerializedName(emoName)
          val clonedIdRaw = o.optString("clonedVoiceId", "")
          val clonedId = clonedIdRaw.takeIf { o.has("clonedVoiceId") && it.isNotEmpty() }
          add(
            DialogueLine(
              id = o.optString("id"),
              speakerName = o.optString("speakerName", preset.defaultTag),
              preset = preset,
              text = o.optString("text", ""),
              speed = o.optDouble("speed", preset.speed.toDouble()).toFloat(),
              noiseScale = o.optDouble("noiseScale", preset.noiseScale.toDouble()).toFloat(),
              noiseScaleW = o.optDouble("noiseScaleW", preset.noiseScaleW.toDouble()).toFloat(),
              pitchFactor = o.optDouble("pitchFactor", preset.pitchFactor.toDouble()).toFloat(),
              reverbAmount = o.optDouble("reverbAmount", preset.reverbAmount.toDouble()).toFloat(),
              eqPreset = eq,
              pauseAfterMs = o.optInt("pauseAfterMs", 350),
              includeBreath = o.optBoolean("includeBreath", true),
              emotion = emo,
              clonedVoiceId = clonedId,
              lockVoice = o.optBoolean("lockVoice", true),
              weight = VoiceWeight.fromId(o.optString("weight", "normal")),
              seed = o.optInt("seed", 7),
              customNotationJson = o.optString("customNotationJson", "").takeIf { it.isNotBlank() },
            )
          )
        }
      }.ifEmpty { defaultSampleDialogue() }
    } catch (_: Exception) {
      defaultSampleDialogue()
    }
  }

  fun saveDialogueDraft(lines: List<DialogueLine>) {
    val arr = JSONArray()
    lines.forEach { line ->
      arr.put(
        JSONObject().apply {
          put("id", line.id)
          put("speakerName", line.speakerName)
          put("preset", line.preset.name)
          put("text", line.text)
          put("speed", line.speed.toDouble())
          put("noiseScale", line.noiseScale.toDouble())
          put("noiseScaleW", line.noiseScaleW.toDouble())
          put("pitchFactor", line.pitchFactor.toDouble())
          put("reverbAmount", line.reverbAmount.toDouble())
          put("eqPreset", line.eqPreset.name)
          put("pauseAfterMs", line.pauseAfterMs)
          put("includeBreath", line.includeBreath)
          put("emotion", line.emotion.name)
          line.clonedVoiceId?.let { put("clonedVoiceId", it) }
          put("lockVoice", line.lockVoice)
          put("weight", line.weight.id)
          put("seed", line.seed)
          line.customNotationJson?.let { put("customNotationJson", it) }
        }
      )
    }
    prefs.edit()
      .putString("dialogue_draft_json", arr.toString())
      .putInt("dialogue_sample_version", 4)
      .apply()
  }

  fun getAllVoiceStates(): List<InstalledVoiceState> {
    val allSpecs = BUILTIN_VOICES + loadCustomVoiceSpecs()
    val espeakOk = isEspeakDataInstalled()
    return allSpecs.map { spec ->
      val dir = File(modelsRoot, spec.id)
      val modelFile = File(dir, spec.modelFileName)
      val tokensFile = File(dir, "tokens.txt")
      val installed = modelFile.exists() && modelFile.length() > 100_000L &&
        tokensFile.exists() && tokensFile.length() > 10L &&
        (!spec.requiresEspeakData || espeakOk)
      InstalledVoiceState(
        spec = spec,
        isInstalled = installed,
        modelPath = modelFile.absolutePath,
        tokensPath = tokensFile.absolutePath,
        espeakDataPath = if (spec.requiresEspeakData) espeakDir.absolutePath else "",
        sizeBytes = if (modelFile.exists()) modelFile.length() else 0L,
      )
    }
  }

  fun ensureEspeakDataDownloaded(onProgress: (Float, String) -> Unit) {
    if (isEspeakDataInstalled()) return
    val zipFile = File(modelsRoot, "espeak-ng-data.zip.tmp")
    try {
      downloadUrlToFile(ESPEAK_DATA_ZIP_URL, zipFile) { p ->
        onProgress(p * 0.25f, "Mengunduh data fonem eSpeak-NG (sekali saja)…")
      }
      onProgress(0.26f, "Mengekstrak data fonem…")
      if (espeakDir.exists()) espeakDir.deleteRecursively()
      extractZipSafely(zipFile, modelsRoot)
      if (!isEspeakDataInstalled()) {
        throw IllegalStateException("Data fonem eSpeak-NG tidak lengkap setelah diekstrak.")
      }
    } finally {
      zipFile.delete()
    }
  }

  fun downloadBuiltInVoice(
    spec: TtsVoiceSpec,
    onProgress: (Float, String) -> Unit,
  ) {
    require(!spec.isCustom) { "Model kustom tidak memiliki URL unduhan." }
    if (spec.requiresEspeakData && !isEspeakDataInstalled()) {
      ensureEspeakDataDownloaded(onProgress)
    }

    val voiceDir = File(modelsRoot, spec.id).apply { mkdirs() }
    val tokensTmp = File(voiceDir, "tokens.txt.tmp")
    val tokensDest = File(voiceDir, "tokens.txt")
    val modelTmp = File(voiceDir, "${spec.modelFileName}.tmp")
    val modelDest = File(voiceDir, spec.modelFileName)

    try {
      onProgress(0.28f, "Mengunduh tokens ${spec.name}…")
      downloadUrlToFile(spec.tokensUrl, tokensTmp) {}
      if (tokensDest.exists()) tokensDest.delete()
      tokensTmp.renameTo(tokensDest)

      val basePct = if (spec.requiresEspeakData) 0.30f else 0.05f
      val span = 1.0f - basePct
      downloadUrlToFile(spec.modelUrl, modelTmp) { p ->
        onProgress(basePct + p * span, "Mengunduh ${spec.name} (${(p * 100).toInt()}%)…")
      }
      if (modelDest.exists()) modelDest.delete()
      if (!modelTmp.renameTo(modelDest)) {
        modelTmp.copyTo(modelDest, overwrite = true)
        modelTmp.delete()
      }
      onProgress(1f, "${spec.name} siap digunakan!")
    } catch (t: Throwable) {
      tokensTmp.delete()
      modelTmp.delete()
      throw t
    }
  }

  fun importCustomModel(
    onnxUri: Uri,
    tokensUri: Uri,
    displayName: String,
    downloadEspeakIfMissing: Boolean = true,
    onProgress: (Float, String) -> Unit,
  ): TtsVoiceSpec {
    if (downloadEspeakIfMissing && !isEspeakDataInstalled()) {
      ensureEspeakDataDownloaded(onProgress)
    }
    val id = "custom_${System.currentTimeMillis()}"
    val dir = File(modelsRoot, id).apply { mkdirs() }
    val rawName = queryFileName(onnxUri)?.takeIf { it.isNotBlank() } ?: "custom_model.onnx"
    val cleanFileName = if (rawName.endsWith(".onnx", ignoreCase = true)) rawName else "$rawName.onnx"
    val modelDest = File(dir, cleanFileName)
    val tokensDest = File(dir, "tokens.txt")

    onProgress(0.6f, "Menyalin file model .onnx…")
    context.contentResolver.openInputStream(onnxUri)?.use { input ->
      FileOutputStream(modelDest).use { out -> input.copyTo(out) }
    } ?: throw IllegalStateException("Tidak dapat membaca file .onnx")

    onProgress(0.85f, "Menyalin tokens.txt…")
    context.contentResolver.openInputStream(tokensUri)?.use { input ->
      FileOutputStream(tokensDest).use { out -> input.copyTo(out) }
    } ?: throw IllegalStateException("Tidak dapat membaca file tokens.txt")

    val cleanTitle = displayName.trim().ifBlank { cleanFileName.removeSuffix(".onnx") }
    val spec = TtsVoiceSpec(
      id = id,
      name = cleanTitle,
      languageLabel = "Kustom (.onnx)",
      description = "Model Piper/VITS impor lokal ($cleanFileName)",
      approxSizeMb = (modelDest.length() / (1024 * 1024)).toInt().coerceAtLeast(1),
      modelFileName = cleanFileName,
      modelUrl = "",
      tokensUrl = "",
      requiresEspeakData = true,
      isCustom = true,
    )
    val current = loadCustomVoiceSpecs().toMutableList()
    current.add(0, spec)
    saveCustomVoiceSpecs(current)
    onProgress(1f, "Model kustom '$cleanTitle' siap.")
    return spec
  }

  fun deleteVoice(voiceId: String) {
    File(modelsRoot, voiceId).deleteRecursively()
    val custom = loadCustomVoiceSpecs()
    if (custom.any { it.id == voiceId }) {
      saveCustomVoiceSpecs(custom.filterNot { it.id == voiceId })
    }
  }

  private fun loadCustomVoiceSpecs(): List<TtsVoiceSpec> {
    if (!customVoicesFile.exists()) return emptyList()
    return try {
      val arr = JSONArray(customVoicesFile.readText())
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            TtsVoiceSpec(
              id = o.getString("id"),
              name = o.getString("name"),
              languageLabel = o.optString("languageLabel", "Kustom"),
              description = o.optString("description", ""),
              approxSizeMb = o.optInt("approxSizeMb", 30),
              modelFileName = o.getString("modelFileName"),
              modelUrl = "",
              tokensUrl = "",
              requiresEspeakData = o.optBoolean("requiresEspeakData", true),
              isCustom = true,
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun saveCustomVoiceSpecs(list: List<TtsVoiceSpec>) {
    val arr = JSONArray()
    list.forEach { s ->
      arr.put(
        JSONObject().apply {
          put("id", s.id)
          put("name", s.name)
          put("languageLabel", s.languageLabel)
          put("description", s.description)
          put("approxSizeMb", s.approxSizeMb)
          put("modelFileName", s.modelFileName)
          put("requiresEspeakData", s.requiresEspeakData)
        }
      )
    }
    customVoicesFile.writeText(arr.toString())
  }

  private fun downloadUrlToFile(urlStr: String, destFile: File, onProgress: (Float) -> Unit) {
    var currentUrl = urlStr
    var conn: HttpURLConnection? = null
    try {
      // Follow up to 6 HTTP/HTTPS redirects (HuggingFace LFS & GitHub Releases redirect to CDN)
      for (redirect in 0 until 6) {
        conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          connectTimeout = 20_000
          readTimeout = 30_000
          setRequestProperty("User-Agent", "StudiawIncAndroid/1.0")
        }
        val code = conn.responseCode
        if (code in 300..399) {
          val loc = conn.getHeaderField("Location")
          conn.disconnect()
          if (loc.isNullOrBlank()) throw IllegalStateException("Redirect kosong dari $currentUrl")
          currentUrl = URL(URL(currentUrl), loc).toString()
          continue
        }
        if (code !in 200..299) {
          throw IllegalStateException("Gagal mengunduh (HTTP $code)")
        }
        val total = conn.contentLengthLong
        BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
          FileOutputStream(destFile).use { output ->
            val buf = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastReported = -1f
            while (true) {
              val read = input.read(buf)
              if (read < 0) break
              output.write(buf, 0, read)
              downloaded += read
              if (total > 0L) {
                val p = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                if (p - lastReported >= 0.02f) {
                  lastReported = p
                  onProgress(p)
                }
              }
            }
          }
        }
        onProgress(1f)
        return
      }
      throw IllegalStateException("Terlalu banyak pengalihan URL unduhan.")
    } finally {
      conn?.disconnect()
    }
  }

  private fun extractZipSafely(zipFile: File, targetRoot: File) {
    val canonicalRoot = targetRoot.canonicalPath
    ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val entry = zis.nextEntry ?: break
        val outFile = File(targetRoot, entry.name)
        if (!outFile.canonicalPath.startsWith(canonicalRoot + File.separator)) {
          throw SecurityException("Entri ZIP tidak valid: ${entry.name}")
        }
        if (entry.isDirectory) {
          outFile.mkdirs()
        } else {
          outFile.parentFile?.mkdirs()
          FileOutputStream(outFile).use { fos ->
            while (true) {
              val n = zis.read(buf)
              if (n < 0) break
              fos.write(buf, 0, n)
            }
          }
        }
        zis.closeEntry()
      }
    }
  }

  private fun queryFileName(uri: Uri): String? {
    return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { c ->
        if (c.moveToFirst()) {
          val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) c.getString(idx) else null
        } else null
      }
  }

  companion object {
    const val DEFAULT_VOICE_ID = "piper_id_news"
    const val DEFAULT_CLONE_MODEL_ID = "pocket_tts_int8"
    const val ESPEAK_DATA_ZIP_URL =
      "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip"

    private const val POCKET_BASE_URL =
      "https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main"

    val BUILTIN_CLONE_MODELS = listOf(
      TtsCloneModelSpec(
        id = DEFAULT_CLONE_MODEL_ID,
        name = "Pocket TTS Int8 (Zero-Shot Cloning)",
        architectureLabel = "Kyutai Pocket TTS • ONNX Int8",
        description = "Model kloning suara zero-shot ringan berbasis audio referensi 3–14 detik (WAV/MP3/M4A/Mikrofon). Sangat natural untuk Inggris & multibahasa.",
        approxSizeMb = 189,
        files = listOf(
          TtsCloneModelFile("vocab.json", "$POCKET_BASE_URL/vocab.json", 0.08f),
          TtsCloneModelFile("token_scores.json", "$POCKET_BASE_URL/token_scores.json", 0.12f),
          TtsCloneModelFile("lm_flow.int8.onnx", "$POCKET_BASE_URL/lm_flow.int8.onnx", 9.5f),
          TtsCloneModelFile("text_conditioner.onnx", "$POCKET_BASE_URL/text_conditioner.onnx", 15.63f),
          TtsCloneModelFile("decoder.int8.onnx", "$POCKET_BASE_URL/decoder.int8.onnx", 21.64f),
          TtsCloneModelFile("encoder.onnx", "$POCKET_BASE_URL/encoder.onnx", 69.34f),
          TtsCloneModelFile("lm_main.int8.onnx", "$POCKET_BASE_URL/lm_main.int8.onnx", 72.80f),
        ),
      ),
    )

    val BUILTIN_VOICES = listOf(
      TtsVoiceSpec(
        id = "piper_id_news",
        name = "Indonesia • Piper News",
        languageLabel = "Bahasa Indonesia",
        description = "Suara narator berita Bahasa Indonesia paling natural untuk cerita, edukasi, dan dialog.",
        approxSizeMb = 60,
        modelFileName = "id_ID-news_tts-medium.onnx",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-id_ID-news_tts-medium/resolve/main/id_ID-news_tts-medium.onnx",
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-id_ID-news_tts-medium/resolve/main/tokens.txt",
        requiresEspeakData = true,
      ),
      TtsVoiceSpec(
        id = "piper_en_amy",
        name = "English US • Amy",
        languageLabel = "English (Wanita)",
        description = "Suara wanita Bahasa Inggris jernih, cocok untuk animasi berbahasa Inggris atau sulih suara.",
        approxSizeMb = 60,
        modelFileName = "en_US-amy-medium.onnx",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-en_US-amy-medium/resolve/main/en_US-amy-medium.onnx",
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-en_US-amy-medium/resolve/main/tokens.txt",
        requiresEspeakData = true,
      ),
      TtsVoiceSpec(
        id = "piper_en_male",
        name = "English US • HFC Male",
        languageLabel = "English (Pria)",
        description = "Suara pria Bahasa Inggris mantap dengan artikulasi jelas.",
        approxSizeMb = 60,
        modelFileName = "en_US-hfc_male-medium.onnx",
        modelUrl = "https://huggingface.co/csukuangfj/vits-piper-en_US-hfc_male-medium/resolve/main/en_US-hfc_male-medium.onnx",
        tokensUrl = "https://huggingface.co/csukuangfj/vits-piper-en_US-hfc_male-medium/resolve/main/tokens.txt",
        requiresEspeakData = true,
      ),
    )

    /** Compact 1-line default with upbeat Cowok Asik storytelling cadence. */
    fun defaultSampleDialogue(): List<DialogueLine> = listOf(
      DialogueLine(
        speakerName = "Cowok Asik",
        preset = VoiceCharacterPreset.COWOK_ASIK,
        text = "Eh liat deh, si kucing hitam sampai melompat kaget nemu setumpuk sachet biskuit! Auto pesta besar nih si meong!",
        pauseAfterMs = 350,
        includeBreath = true,
        emotion = VoiceEmotion.CERIA,
      ),
    )

    fun catStoryboard40sDialogue(): List<DialogueLine> = listOf(
      DialogueLine(
        speakerName = "SFX • Jendela Pagi",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:window_breeze",
        speed = 0.90f,
        pitchFactor = 1.00f,
        reverbAmount = 0.28f,
        eqPreset = EqPreset.WARM,
        pauseAfterMs = 250,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Langkah Kucing",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:cat_steps_sniff",
        speed = 1.00f,
        pitchFactor = 1.02f,
        reverbAmount = 0.14f,
        eqPreset = EqPreset.NATURAL,
        pauseAfterMs = 450,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Meong Penasaran",
        preset = VoiceCharacterPreset.ANAK_KECIL,
        text = "@sfx:cat_meow_curious",
        speed = 1.00f,
        pitchFactor = 1.15f,
        reverbAmount = 0.18f,
        eqPreset = EqPreset.BRIGHT,
        pauseAfterMs = 350,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Sachet Biskuit",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:sachet_crinkle",
        speed = 1.05f,
        pitchFactor = 1.04f,
        reverbAmount = 0.12f,
        eqPreset = EqPreset.BRIGHT,
        pauseAfterMs = 200,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Lompatan Kaget",
        preset = VoiceCharacterPreset.ANAK_KECIL,
        text = "@sfx:cat_shock_leap",
        speed = 0.95f,
        pitchFactor = 1.25f,
        reverbAmount = 0.22f,
        eqPreset = EqPreset.BRIGHT,
        pauseAfterMs = 800,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Mata Berbinar",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:eye_sparkle",
        speed = 0.85f,
        pitchFactor = 1.05f,
        reverbAmount = 0.36f,
        eqPreset = EqPreset.WARM,
        pauseAfterMs = 900,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Meong Senang",
        preset = VoiceCharacterPreset.ANAK_KECIL,
        text = "@sfx:cat_meow_curious",
        speed = 0.95f,
        pitchFactor = 1.28f,
        reverbAmount = 0.20f,
        eqPreset = EqPreset.BRIGHT,
        pauseAfterMs = 1500,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Kamera Putar 360",
        preset = VoiceCharacterPreset.BATIN_REVERB,
        text = "@sfx:orbit_whoosh",
        speed = 0.82f,
        pitchFactor = 1.00f,
        reverbAmount = 0.30f,
        eqPreset = EqPreset.WARM,
        pauseAfterMs = 1200,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Lari Kecil Keliling",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:cat_steps_sniff",
        speed = 1.15f,
        pitchFactor = 1.08f,
        reverbAmount = 0.16f,
        eqPreset = EqPreset.NATURAL,
        pauseAfterMs = 450,
        includeBreath = false,
      ),
      DialogueLine(
        speakerName = "SFX • Pelukan & Dengkuran",
        preset = VoiceCharacterPreset.NARATOR,
        text = "@sfx:cat_purr_hug",
        speed = 0.78f,
        pitchFactor = 1.05f,
        reverbAmount = 0.26f,
        eqPreset = EqPreset.WARM,
        pauseAfterMs = 350,
        includeBreath = false,
      ),
    )
  }
}
