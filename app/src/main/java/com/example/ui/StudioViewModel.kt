package com.example.ui

import android.app.Application
import android.net.Uri
import android.widget.FrameLayout
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.render.AnimationSourceType
import com.example.render.AudioBundleConfig
import com.example.render.AudioPreviewPlayer
import com.example.render.BatchSizeOption
import com.example.render.EngineHost
import com.example.render.FpsOption
import com.example.render.GodotContentKind
import com.example.render.GodotImportResult
import com.example.render.GodotSceneImporter
import com.example.render.LottieBgOption
import com.example.render.LottieMeta
import com.example.render.RenderForegroundService
import com.example.render.RenderMode
import com.example.render.RenderPhase
import com.example.render.SavedScript
import com.example.render.ScriptRepository
import com.example.render.SsaaOption
import com.example.render.VideoResolution
import com.example.tts.AndroidSystemTtsEngine
import com.example.tts.CharacterVoiceProfile
import com.example.tts.ClonedVoiceProfile
import com.example.tts.DialogueLine
import com.example.tts.EmotionPattern
import com.example.tts.ExternalEngineSettings
import com.example.tts.InstalledCloneModelState
import com.example.tts.InstalledVoiceState
import com.example.tts.ModelDownloadPhase
import com.example.tts.NotasiKalimat
import com.example.tts.NotationAcceptanceRunner
import com.example.tts.NotationDefaults
import com.example.tts.NotationRepository
import com.example.tts.NotationSystemConfig
import com.example.tts.PenyusunNotasi
import com.example.tts.SFX_CATALOG
import com.example.tts.SherpaTtsEngine
import com.example.tts.SystemVoiceInfo
import com.example.tts.TtsEngineType
import com.example.tts.TtsModelRepository
import com.example.tts.TtsScriptParser
import com.example.tts.TtsSynthesisPhase
import com.example.tts.VoiceCharacterPreset
import com.example.tts.VoiceSampleRecorder
import com.example.tts.VoiceWeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.roundToInt

data class TtsUiState(
  val engineType: TtsEngineType = TtsEngineType.SYSTEM_NEURAL,
  val systemVoices: List<SystemVoiceInfo> = emptyList(),
  val selectedSystemVoiceName: String? = null,
  val systemTtsLoading: Boolean = true,
  val voices: List<InstalledVoiceState> = emptyList(),
  val selectedVoiceId: String = TtsModelRepository.DEFAULT_VOICE_ID,
  val cloneModels: List<InstalledCloneModelState> = emptyList(),
  val selectedCloneModelId: String = TtsModelRepository.DEFAULT_CLONE_MODEL_ID,
  val clonedVoices: List<ClonedVoiceProfile> = emptyList(),
  val selectedClonedVoiceId: String? = null,
  val recordingStatus: VoiceSampleRecorder.RecordingStatus = VoiceSampleRecorder.RecordingStatus(),
  val playingClonedVoiceId: String? = null,
  val cloneImporting: Boolean = false,
  val downloadPhase: ModelDownloadPhase = ModelDownloadPhase.Idle,
  val dialogueLines: List<DialogueLine> = emptyList(),
  val synthesisPhase: TtsSynthesisPhase = TtsSynthesisPhase.Idle,
  val isPreviewPlaying: Boolean = false,
  val pendingCustomOnnxUri: Uri? = null,
  val pendingCustomOnnxName: String = "",
  val pendingCustomTokensUri: Uri? = null,
  val pendingCustomTokensName: String = "",
  val notationConfig: NotationSystemConfig = NotationSystemConfig(),
  val characterProfiles: List<CharacterVoiceProfile> = NotationDefaults.defaultCharacterProfiles(),
  val emotionPatterns: Map<String, EmotionPattern> = NotationDefaults.DEFAULT_EMOTION_PATTERNS,
  val activeNotationLineId: String? = null,
  val notationCacheStats: Pair<Int, Long> = 0 to 0L,
  val acceptanceResults: List<NotationAcceptanceRunner.AcceptanceItem> = emptyList(),
) {
  val selectedVoice: InstalledVoiceState?
    get() = voices.firstOrNull { it.spec.id == selectedVoiceId } ?: voices.firstOrNull()

  val selectedCloneModel: InstalledCloneModelState?
    get() = cloneModels.firstOrNull { it.spec.id == selectedCloneModelId } ?: cloneModels.firstOrNull()

  val selectedClonedVoice: ClonedVoiceProfile?
    get() = selectedClonedVoiceId?.let { id -> clonedVoices.firstOrNull { it.id == id } }

  val hasIndonesianSystemVoice: Boolean
    get() = systemVoices.any {
      it.localeTag.startsWith("id", ignoreCase = true) ||
        it.localeTag.startsWith("in", ignoreCase = true)
    }

  val selectedSystemVoice: SystemVoiceInfo?
    get() = systemVoices.firstOrNull { it.name == selectedSystemVoiceName }
      ?: systemVoices.firstOrNull {
        it.localeTag.startsWith("id", ignoreCase = true) ||
          it.localeTag.startsWith("in", ignoreCase = true)
      }
}

data class StudioUiState(
  val sourceType: AnimationSourceType = AnimationSourceType.GODOT_2D,
  val godot2dCode: String = "",
  val godotContentKind: GodotContentKind = GodotContentKind.GDSCRIPT,
  val godotPackBase64: String = "",
  val godotPackName: String = "",
  val code: String = "",
  val lottieJson: String = "",
  val lottieBgOption: LottieBgOption = LottieBgOption.WHITE,
  val lottieMeta: LottieMeta? = null,
  val customExtensionCode: String = "",
  val resolution: VideoResolution = VideoResolution.FHD_1080,
  val fpsOption: FpsOption = FpsOption.FPS_24,
  val ssaaOption: SsaaOption = SsaaOption.SMOOTH_135X,
  val durationSecText: String = "24",
  val renderMode: RenderMode = RenderMode.OFFLINE_MP4,
  val batchSizeOption: BatchSizeOption = BatchSizeOption.BALANCED_5000,
  val isPreviewPlaying: Boolean = false,
  val audioConfig: AudioBundleConfig = AudioBundleConfig(),
  val savedScripts: List<SavedScript> = emptyList(),
  val toastMessage: String? = null,
) {
  val durationSec: Int
    get() = (durationSecText.toIntOrNull() ?: 24).coerceIn(1, 7200)

  val activeContent: String
    get() = when (sourceType) {
      AnimationSourceType.GODOT_2D -> godot2dCode
      AnimationSourceType.LOTTIE -> lottieJson
      AnimationSourceType.THREEJS -> code
    }

  val activeGodotPayload: String
    get() = if (godotContentKind == GodotContentKind.PCK) godotPackBase64 else godot2dCode
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val repo = ScriptRepository(appContext)
  private val ttsRepo = TtsModelRepository(appContext)
  private val notationRepo = NotationRepository(appContext)
  private val ttsEngine = SherpaTtsEngine(appContext)
  private val systemTtsEngine = AndroidSystemTtsEngine(appContext)
  private val voiceRecorder = VoiceSampleRecorder()
  private val engineHost = EngineHost.get(appContext)
  private val audioPreview = AudioPreviewPlayer(appContext)
  private var synthesisJob: Job? = null

  private val initialGodot2d = repo.loadCurrentGodot2d()
  private val initialLottie = repo.loadCurrentLottie()
  private val initialLottieMeta = repo.parseLottieMeta(initialLottie)
  private val initialSourceType = repo.loadSourceType()
  private val initialDurationText = if (initialSourceType == AnimationSourceType.LOTTIE && initialLottieMeta != null) {
    ceil(initialLottieMeta.cycleSec).toInt().coerceIn(1, 7200).toString()
  } else {
    "24"
  }
  private val _uiState = MutableStateFlow(
    StudioUiState(
      sourceType = initialSourceType,
      godot2dCode = initialGodot2d,
      godotContentKind = if (initialGodot2d.trimStart().startsWith("[gd_scene")) {
        GodotContentKind.TSCN
      } else {
        GodotContentKind.GDSCRIPT
      },
      code = repo.loadCurrentCode(),
      lottieJson = initialLottie,
      lottieBgOption = LottieBgOption.DARK,
      lottieMeta = initialLottieMeta,
      customExtensionCode = repo.loadCustomExtension(),
      durationSecText = initialDurationText,
      savedScripts = repo.getSavedScripts(),
    )
  )
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  private val initialClonedVoices = ttsRepo.getClonedVoices()
  private val initialDialogueLines = ttsRepo.loadDialogueDraft()
  private val _ttsState = MutableStateFlow(
    TtsUiState(
      engineType = ttsRepo.getEngineType(),
      selectedSystemVoiceName = ttsRepo.getSelectedSystemVoiceName(),
      voices = ttsRepo.getAllVoiceStates(),
      selectedVoiceId = ttsRepo.getSelectedVoiceId(),
      cloneModels = ttsRepo.getAllCloneModelStates(),
      selectedCloneModelId = ttsRepo.getSelectedCloneModelId(),
      clonedVoices = initialClonedVoices,
      selectedClonedVoiceId = ttsRepo.getSelectedClonedVoiceId(),
      dialogueLines = initialDialogueLines,
      notationConfig = notationRepo.loadConfig(),
      characterProfiles = notationRepo.loadProfiles(initialClonedVoices),
      emotionPatterns = notationRepo.loadEmotionPatterns(),
      activeNotationLineId = initialDialogueLines.firstOrNull { !SherpaTtsEngine.isSfxLine(it) }?.id,
      notationCacheStats = notationRepo.audioCache.statsSummary(),
    )
  )
  val ttsState: StateFlow<TtsUiState> = _ttsState.asStateFlow()

  init {
    refreshSystemVoices()
    viewModelScope.launch {
      voiceRecorder.status.collect { rec ->
        _ttsState.update { it.copy(recordingStatus = rec) }
      }
    }
  }

  val engineReady: StateFlow<Boolean> = engineHost.engineReady
  val sceneStatus: StateFlow<String> = engineHost.sceneStatus
  val sceneHasError: StateFlow<Boolean> = engineHost.sceneHasError
  val renderPhase: StateFlow<RenderPhase> = engineHost.renderPhase
  val previewTimeSec: StateFlow<Float> = engineHost.previewTimeSec

  fun attachPreviewContainer(container: FrameLayout, activityContext: android.content.Context) {
    engineHost.attachActivityContainer(container, activityContext)
    val s = _uiState.value
    engineHost.runScene(
      sourceType = s.sourceType,
      code = if (s.sourceType == AnimationSourceType.GODOT_2D) s.activeGodotPayload else s.activeContent,
      extCode = s.customExtensionCode,
      lottieBgHex = s.lottieBgOption.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
      godotKind = s.godotContentKind,
      godotPackName = s.godotPackName,
    )
  }

  fun onActivityStart(activityContext: android.content.Context) {
    engineHost.onActivityForegrounded(activityContext)
  }

  fun onActivityStop() {
    if (_uiState.value.isPreviewPlaying) {
      togglePreview()
    }
    engineHost.onActivityBackgrounded()
  }

  fun seekPreview(timeSec: Float) {
    engineHost.seekPreviewTime(timeSec)
  }

  fun setSourceType(type: AnimationSourceType) {
    if (_uiState.value.sourceType == type) return
    _uiState.update { it.copy(sourceType = type) }
    repo.saveSourceType(type)
    runScene()
  }

  fun setLottieBg(option: LottieBgOption) {
    _uiState.update { it.copy(lottieBgOption = option) }
    if (_uiState.value.sourceType == AnimationSourceType.LOTTIE) {
      runScene()
    }
  }

  fun matchDurationToLottie() {
    val meta = _uiState.value.lottieMeta ?: return
    val sec = ceil(meta.cycleSec).toInt().coerceIn(1, 7200)
    _uiState.update { it.copy(durationSecText = sec.toString()) }
    runScene()
    showMessage("Durasi disamakan dengan 1 siklus Lottie ($sec detik).")
  }

  fun updateCode(newText: String) {
    when (_uiState.value.sourceType) {
      AnimationSourceType.LOTTIE -> {
        val meta = repo.parseLottieMeta(newText)
        _uiState.update { it.copy(lottieJson = newText, lottieMeta = meta) }
        repo.saveCurrentLottie(newText)
      }
      AnimationSourceType.GODOT_2D -> {
        val kind = if (newText.trimStart().startsWith("[gd_scene")) {
          GodotContentKind.TSCN
        } else {
          GodotContentKind.GDSCRIPT
        }
        _uiState.update {
          it.copy(
            godot2dCode = newText,
            godotContentKind = kind,
            godotPackBase64 = "",
            godotPackName = "",
          )
        }
        repo.saveCurrentGodot2d(newText)
      }
      AnimationSourceType.THREEJS -> {
        _uiState.update { it.copy(code = newText) }
        repo.saveCurrentCode(newText)
      }
    }
  }

  fun updateExtensionCode(newExt: String) {
    _uiState.update { it.copy(customExtensionCode = newExt) }
    repo.saveCustomExtension(newExt)
  }

  fun applyAndRunExtension() {
    runScene()
    showMessage("Ekstensi engine diterapkan dan adegan dijalankan ulang.")
  }

  fun setResolution(res: VideoResolution) {
    _uiState.update { it.copy(resolution = res) }
    runScene()
  }

  fun setFps(fps: FpsOption) {
    _uiState.update { it.copy(fpsOption = fps) }
    runScene()
  }

  fun setSsaa(ssaa: SsaaOption) {
    _uiState.update { it.copy(ssaaOption = ssaa) }
    runScene()
  }

  fun setDurationText(text: String) {
    val filtered = text.filter { it.isDigit() }.take(4)
    _uiState.update { it.copy(durationSecText = filtered) }
  }

  fun commitDurationAndRun() {
    val clamped = _uiState.value.durationSec.toString()
    _uiState.update { it.copy(durationSecText = clamped) }
    runScene()
  }

  fun setRenderMode(mode: RenderMode) {
    _uiState.update { it.copy(renderMode = mode) }
  }

  fun setBatchSize(option: BatchSizeOption) {
    _uiState.update { it.copy(batchSizeOption = option) }
  }

  fun runScene() {
    stopPreviewOnly()
    val s = _uiState.value
    when (s.sourceType) {
      AnimationSourceType.LOTTIE -> repo.saveCurrentLottie(s.lottieJson)
      AnimationSourceType.GODOT_2D -> repo.saveCurrentGodot2d(s.godot2dCode)
      AnimationSourceType.THREEJS -> repo.saveCurrentCode(s.code)
    }
    engineHost.runScene(
      sourceType = s.sourceType,
      code = if (s.sourceType == AnimationSourceType.GODOT_2D) s.activeGodotPayload else s.activeContent,
      extCode = s.customExtensionCode,
      lottieBgHex = s.lottieBgOption.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
      godotKind = s.godotContentKind,
      godotPackName = s.godotPackName,
    )
  }

  fun togglePreview() {
    stopTtsPreview()
    val s = _uiState.value
    val nextPlay = !s.isPreviewPlaying
    _uiState.update { it.copy(isPreviewPlaying = nextPlay) }
    engineHost.setPlaying(nextPlay, s.durationSec, s.fpsOption.fps)
    if (nextPlay && s.audioConfig.uri != null && s.audioConfig.syncPreviewAudio) {
      audioPreview.start(s.audioConfig.uri, s.audioConfig.loopIfShorter)
    } else {
      audioPreview.stop()
    }
  }

  private fun stopPreviewOnly() {
    stopTtsPreview()
    if (_uiState.value.isPreviewPlaying) {
      _uiState.update { it.copy(isPreviewPlaying = false) }
      engineHost.setPlaying(false, _uiState.value.durationSec, _uiState.value.fpsOption.fps)
      audioPreview.stop()
    }
  }

  fun resetToDefaultScene() {
    when (_uiState.value.sourceType) {
      AnimationSourceType.LOTTIE -> {
        val defLottie = repo.loadDefaultLottie()
        val defMeta = repo.parseLottieMeta(defLottie)
        updateCode(defLottie)
        if (defMeta != null) {
          val sec = ceil(defMeta.cycleSec).toInt().coerceIn(1, 7200)
          _uiState.update { it.copy(durationSecText = sec.toString()) }
        }
        runScene()
        showMessage("Contoh Lottie bawaan dimuat.")
      }
      AnimationSourceType.GODOT_2D -> {
        val defGodot = repo.loadDefaultGodot2d()
        _uiState.update {
          it.copy(
            godot2dCode = defGodot,
            godotContentKind = GodotContentKind.GDSCRIPT,
            godotPackBase64 = "",
            godotPackName = "",
            durationSecText = "24",
          )
        }
        repo.saveCurrentGodot2d(defGodot)
        runScene()
        showMessage("Adegan default Godot 4.4.1 Resmi (Ghibli Valley) dimuat.")
      }
      AnimationSourceType.THREEJS -> {
        val defCode = repo.loadDefaultScene()
        updateCode(defCode)
        runScene()
        showMessage("Adegan default Three.js dimuat.")
      }
    }
  }

  fun importGodotFromUri(uri: Uri) {
    try {
      val (bytes, fileName) = repo.readBytesAndNameFromUri(uri)
      when (val result = GodotSceneImporter.importBytes(bytes, fileName)) {
        is GodotImportResult.ReadyGdScript -> {
          _uiState.update {
            it.copy(
              sourceType = AnimationSourceType.GODOT_2D,
              godot2dCode = result.gdCode,
              godotContentKind = GodotContentKind.GDSCRIPT,
              godotPackBase64 = "",
              godotPackName = "",
            )
          }
          repo.saveSourceType(AnimationSourceType.GODOT_2D)
          repo.saveCurrentGodot2d(result.gdCode)
          runScene()
          showMessage(result.summaryMessage)
        }
        is GodotImportResult.ReadyTscn -> {
          _uiState.update {
            it.copy(
              sourceType = AnimationSourceType.GODOT_2D,
              godot2dCode = result.tscnText,
              godotContentKind = GodotContentKind.TSCN,
              godotPackBase64 = "",
              godotPackName = "",
            )
          }
          repo.saveSourceType(AnimationSourceType.GODOT_2D)
          repo.saveCurrentGodot2d(result.tscnText)
          runScene()
          showMessage(result.summaryMessage)
        }
        is GodotImportResult.ReadyPckBase64 -> {
          _uiState.update {
            it.copy(
              sourceType = AnimationSourceType.GODOT_2D,
              godotContentKind = GodotContentKind.PCK,
              godotPackBase64 = result.base64,
              godotPackName = result.fileName,
            )
          }
          repo.saveSourceType(AnimationSourceType.GODOT_2D)
          runScene()
          showMessage(result.summaryMessage)
        }
        is GodotImportResult.Unsupported -> {
          showMessage(result.reason)
        }
      }
    } catch (e: Exception) {
      showMessage("Gagal mengimpor file Godot: ${e.message}")
    }
  }

  fun importScriptFromUri(uri: Uri) {
    try {
      val text = repo.readTextFromUri(uri)
      val trimmed = text.trimStart()
      if (trimmed.startsWith("[gd_scene") ||
        Regex("""^\s*(extends\s+\w+|class_name\s+\w+|func\s+_ready|func\s+_apply_time)\b""", RegexOption.MULTILINE)
          .containsMatchIn(trimmed)
      ) {
        val kind = if (trimmed.startsWith("[gd_scene")) GodotContentKind.TSCN else GodotContentKind.GDSCRIPT
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.GODOT_2D,
            godot2dCode = text,
            godotContentKind = kind,
            godotPackBase64 = "",
            godotPackName = "",
          )
        }
        repo.saveSourceType(AnimationSourceType.GODOT_2D)
        repo.saveCurrentGodot2d(text)
        runScene()
        showMessage("Skrip Godot (.gd/.tscn) berhasil diimpor dan dijalankan.")
      } else {
        _uiState.update { it.copy(sourceType = AnimationSourceType.THREEJS, code = text) }
        repo.saveSourceType(AnimationSourceType.THREEJS)
        repo.saveCurrentCode(text)
        runScene()
        showMessage("Skrip Three.js (.js) berhasil diimpor dan dijalankan.")
      }
    } catch (e: Exception) {
      showMessage("Gagal mengimpor skrip: ${e.message}")
    }
  }

  fun importLottieFromUri(uri: Uri) {
    try {
      val text = repo.readTextFromUri(uri)
      val meta = repo.parseLottieMeta(text)
        ?: throw IllegalArgumentException("File bukan format Lottie JSON yang valid.")
      _uiState.update {
        it.copy(
          sourceType = AnimationSourceType.LOTTIE,
          lottieJson = text,
          lottieMeta = meta,
        )
      }
      repo.saveSourceType(AnimationSourceType.LOTTIE)
      repo.saveCurrentLottie(text)
      runScene()
      showMessage("Lottie '${meta.name}' (${meta.width}x${meta.height}) dimuat.")
    } catch (e: Exception) {
      showMessage("Gagal mengimpor Lottie: ${e.message}")
    }
  }

  fun exportScriptToUri(uri: Uri) {
    try {
      repo.writeTextToUri(uri, _uiState.value.activeContent)
      val label = when (_uiState.value.sourceType) {
        AnimationSourceType.LOTTIE -> "Lottie .json"
        AnimationSourceType.GODOT_2D -> if (_uiState.value.godotContentKind == GodotContentKind.TSCN) {
          "Scene Godot .tscn"
        } else {
          "Skrip GDScript .gd"
        }
        AnimationSourceType.THREEJS -> "Skrip Three.js .js"
      }
      showMessage("$label berhasil diekspor.")
    } catch (e: Exception) {
      showMessage("Gagal mengekspor file: ${e.message}")
    }
  }

  fun importExtensionFromUri(uri: Uri) {
    try {
      val text = repo.readTextFromUri(uri)
      updateExtensionCode(text)
      runScene()
      showMessage("Ekstensi engine .js dimuat.")
    } catch (e: Exception) {
      showMessage("Gagal memuat ekstensi: ${e.message}")
    }
  }

  fun saveToLocalLibrary(title: String) {
    val s = _uiState.value
    val updated = repo.saveScriptToLibrary(title, s.activeContent, s.sourceType)
    _uiState.update { it.copy(savedScripts = updated) }
    showMessage("Disimpan ke pustaka adegan.")
  }

  fun loadFromLocalLibrary(item: SavedScript) {
    when (item.sourceType) {
      AnimationSourceType.LOTTIE -> {
        val meta = repo.parseLottieMeta(item.code)
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.LOTTIE,
            lottieJson = item.code,
            lottieMeta = meta,
          )
        }
        repo.saveSourceType(AnimationSourceType.LOTTIE)
        repo.saveCurrentLottie(item.code)
      }
      AnimationSourceType.GODOT_2D -> {
        val kind = if (item.code.trimStart().startsWith("[gd_scene")) {
          GodotContentKind.TSCN
        } else {
          GodotContentKind.GDSCRIPT
        }
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.GODOT_2D,
            godot2dCode = item.code,
            godotContentKind = kind,
            godotPackBase64 = "",
            godotPackName = "",
          )
        }
        repo.saveSourceType(AnimationSourceType.GODOT_2D)
        repo.saveCurrentGodot2d(item.code)
      }
      AnimationSourceType.THREEJS -> {
        _uiState.update { it.copy(sourceType = AnimationSourceType.THREEJS, code = item.code) }
        repo.saveSourceType(AnimationSourceType.THREEJS)
        repo.saveCurrentCode(item.code)
      }
    }
    runScene()
    showMessage("Adegan '${item.title}' dimuat.")
  }

  fun deleteFromLocalLibrary(id: String) {
    val updated = repo.deleteScriptFromLibrary(id)
    _uiState.update { it.copy(savedScripts = updated) }
  }

  fun importAudioFromUri(uri: Uri) {
    val info = repo.inspectAudioUri(uri)
    _uiState.update { state ->
      state.copy(
        audioConfig = state.audioConfig.copy(
          uri = info.uri,
          displayName = info.displayName,
          durationMs = info.durationMs,
          isTtsGenerated = false,
        )
      )
    }
    showMessage("Audio '${info.displayName}' siap digabungkan.")
  }

  fun clearAudio() {
    audioPreview.stop()
    _uiState.update { it.copy(audioConfig = AudioBundleConfig()) }
  }

  fun setAudioLoop(loop: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(loopIfShorter = loop)) }
  }

  fun setAudioFadeOut(fade: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(fadeOutEnd = fade)) }
  }

  fun setSyncPreviewAudio(sync: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(syncPreviewAudio = sync)) }
    if (!sync) audioPreview.stop()
  }

  fun matchDurationToAudio() {
    val durMs = _uiState.value.audioConfig.durationMs
    if (durMs <= 0L) return
    val sec = (durMs / 1000.0).roundToInt().coerceIn(1, 7200)
    _uiState.update { it.copy(durationSecText = sec.toString()) }
    runScene()
    showMessage("Durasi video disamakan dengan audio ($sec detik).")
  }

  fun startBackgroundRender() {
    stopPreviewOnly()
    val s = _uiState.value
    when (s.sourceType) {
      AnimationSourceType.LOTTIE -> repo.saveCurrentLottie(s.lottieJson)
      AnimationSourceType.GODOT_2D -> repo.saveCurrentGodot2d(s.godot2dCode)
      AnimationSourceType.THREEJS -> repo.saveCurrentCode(s.code)
    }
    RenderForegroundService.startRender(
      context = appContext,
      sourceType = s.sourceType,
      code = if (s.sourceType == AnimationSourceType.GODOT_2D) s.activeGodotPayload else s.activeContent,
      extCode = s.customExtensionCode,
      lottieBgHex = s.lottieBgOption.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
      modeCode = s.renderMode.code,
      batchSizeFrames = s.batchSizeOption.frames,
      audioConfig = if (s.audioConfig.uri != null) s.audioConfig else null,
      godotKind = s.godotContentKind,
      godotPackName = s.godotPackName,
    )
  }

  fun cancelBackgroundRender() {
    RenderForegroundService.cancelRender(appContext)
  }

  fun dismissRenderResult() {
    engineHost.resetRenderPhaseToIdle()
  }

  fun exportCompletedVideoToUri(sourceUri: Uri, destUri: Uri) {
    try {
      appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
        appContext.contentResolver.openOutputStream(destUri)?.use { output ->
          input.copyTo(output)
        }
      }
      showMessage("Video MP4 berhasil disalin ke folder pilihan.")
    } catch (e: Exception) {
      showMessage("Gagal menyalin video: ${e.message}")
    }
  }

  // --- Dual Engine TTS Studio (Google / Sistem HP Neural & Sherpa-ONNX Offline) ---

  fun selectTtsEngineType(type: TtsEngineType) {
    ttsRepo.saveEngineType(type)
    _ttsState.update { it.copy(engineType = type) }
    if (type != TtsEngineType.SHERPA_OFFLINE && _ttsState.value.systemVoices.isEmpty()) {
      refreshSystemVoices()
    }
  }

  fun selectSystemVoice(voiceName: String) {
    ttsRepo.saveSelectedSystemVoiceName(voiceName)
    _ttsState.update { it.copy(selectedSystemVoiceName = voiceName) }
  }

  private fun isIndonesianLocale(localeTag: String): Boolean {
    return localeTag.startsWith("id", ignoreCase = true) ||
      localeTag.startsWith("in", ignoreCase = true)
  }

  fun refreshSystemVoices() {
    _ttsState.update { it.copy(systemTtsLoading = true) }
    viewModelScope.launch(Dispatchers.IO) {
      val loaded = runCatching { systemTtsEngine.loadAvailableVoices() }.getOrDefault(emptyList())
      val stored = _ttsState.value.selectedSystemVoiceName
      val storedVoice = stored?.let { name -> loaded.firstOrNull { it.name == name } }
      val chosen = if (storedVoice != null && isIndonesianLocale(storedVoice.localeTag)) {
        storedVoice.name
      } else {
        loaded.firstOrNull { isIndonesianLocale(it.localeTag) && it.isLocal && it.isLikelyMale }?.name
          ?: loaded.firstOrNull { isIndonesianLocale(it.localeTag) && it.isLikelyMale }?.name
          ?: loaded.firstOrNull { isIndonesianLocale(it.localeTag) && it.isLocal }?.name
          ?: loaded.firstOrNull { isIndonesianLocale(it.localeTag) }?.name
      }
      ttsRepo.saveSelectedSystemVoiceName(chosen)
      _ttsState.update { state ->
        val fallbackToSherpa = loaded.isEmpty() &&
          state.engineType == TtsEngineType.SYSTEM_NEURAL &&
          state.selectedVoice?.isInstalled == true
        state.copy(
          systemVoices = loaded,
          selectedSystemVoiceName = chosen,
          systemTtsLoading = false,
          engineType = if (fallbackToSherpa) TtsEngineType.SHERPA_OFFLINE else state.engineType,
        )
      }
    }
  }

  fun selectTtsVoice(voiceId: String) {
    ttsRepo.saveSelectedVoiceId(voiceId)
    _ttsState.update { it.copy(selectedVoiceId = voiceId) }
  }

  fun downloadTtsVoice(voiceId: String) {
    if (_ttsState.value.downloadPhase is ModelDownloadPhase.Downloading) return
    val target = _ttsState.value.voices.firstOrNull { it.spec.id == voiceId } ?: return
    viewModelScope.launch(Dispatchers.IO) {
      _ttsState.update {
        it.copy(downloadPhase = ModelDownloadPhase.Downloading(voiceId, "Menyiapkan unduhan…", 0.02f))
      }
      try {
        ttsRepo.downloadBuiltInVoice(target.spec) { progress, label ->
          _ttsState.update {
            it.copy(downloadPhase = ModelDownloadPhase.Downloading(voiceId, label, progress))
          }
        }
        ttsRepo.saveSelectedVoiceId(voiceId)
        _ttsState.update {
          it.copy(
            voices = ttsRepo.getAllVoiceStates(),
            selectedVoiceId = voiceId,
            downloadPhase = ModelDownloadPhase.Idle,
          )
        }
        showMessage("Model suara '${target.spec.name}' siap dipakai offline!")
      } catch (e: Exception) {
        _ttsState.update {
          it.copy(
            voices = ttsRepo.getAllVoiceStates(),
            downloadPhase = ModelDownloadPhase.Error(
              "Gagal mengunduh model: ${e.message ?: "Periksa koneksi internet Anda."}"
            ),
          )
        }
      }
    }
  }

  fun setPendingCustomOnnxUri(uri: Uri) {
    val label = uri.lastPathSegment?.substringAfterLast('/') ?: "model.onnx"
    _ttsState.update { it.copy(pendingCustomOnnxUri = uri, pendingCustomOnnxName = label) }
  }

  fun setPendingCustomTokensUri(uri: Uri) {
    val label = uri.lastPathSegment?.substringAfterLast('/') ?: "tokens.txt"
    _ttsState.update { it.copy(pendingCustomTokensUri = uri, pendingCustomTokensName = label) }
  }

  fun clearPendingCustomModel() {
    _ttsState.update {
      it.copy(
        pendingCustomOnnxUri = null,
        pendingCustomOnnxName = "",
        pendingCustomTokensUri = null,
        pendingCustomTokensName = "",
      )
    }
  }

  fun importCustomTtsModel(onnxUri: Uri, tokensUri: Uri, displayName: String) {
    if (_ttsState.value.downloadPhase is ModelDownloadPhase.Downloading) return
    clearPendingCustomModel()
    viewModelScope.launch(Dispatchers.IO) {
      _ttsState.update {
        it.copy(downloadPhase = ModelDownloadPhase.Downloading("custom", "Mengimpor model lokal…", 0.1f))
      }
      try {
        val spec = ttsRepo.importCustomModel(onnxUri, tokensUri, displayName) { p, label ->
          _ttsState.update {
            it.copy(downloadPhase = ModelDownloadPhase.Downloading("custom", label, p))
          }
        }
        ttsRepo.saveSelectedVoiceId(spec.id)
        _ttsState.update {
          it.copy(
            voices = ttsRepo.getAllVoiceStates(),
            selectedVoiceId = spec.id,
            downloadPhase = ModelDownloadPhase.Idle,
          )
        }
        showMessage("Model kustom '${spec.name}' siap dipakai offline!")
      } catch (e: Exception) {
        _ttsState.update {
          it.copy(
            downloadPhase = ModelDownloadPhase.Error("Gagal impor model: ${e.message ?: "Kesalahan file"}"),
          )
        }
      }
    }
  }

  fun deleteTtsVoice(voiceId: String) {
    ttsEngine.release()
    ttsRepo.deleteVoice(voiceId)
    val updated = ttsRepo.getAllVoiceStates()
    val nextSelected = if (_ttsState.value.selectedVoiceId == voiceId) {
      updated.firstOrNull { it.isInstalled }?.spec?.id ?: TtsModelRepository.DEFAULT_VOICE_ID
    } else {
      _ttsState.value.selectedVoiceId
    }
    ttsRepo.saveSelectedVoiceId(nextSelected)
    _ttsState.update { it.copy(voices = updated, selectedVoiceId = nextSelected) }
    showMessage("File model suara dihapus.")
  }

  fun dismissTtsDownloadError() {
    _ttsState.update { it.copy(downloadPhase = ModelDownloadPhase.Idle) }
  }

  // --- Voice Cloning (Mic Recording, Multi-Format Audio Import & Pocket TTS Model) ---

  fun downloadCloneModel(modelId: String) {
    if (_ttsState.value.downloadPhase is ModelDownloadPhase.Downloading) return
    val target = _ttsState.value.cloneModels.firstOrNull { it.spec.id == modelId } ?: return
    viewModelScope.launch(Dispatchers.IO) {
      _ttsState.update {
        it.copy(downloadPhase = ModelDownloadPhase.Downloading(modelId, "Menyiapkan unduhan model kloning…", 0.02f))
      }
      try {
        ttsRepo.downloadCloneModel(target.spec) { progress, label ->
          _ttsState.update {
            it.copy(downloadPhase = ModelDownloadPhase.Downloading(modelId, label, progress))
          }
        }
        ttsRepo.saveSelectedCloneModelId(modelId)
        _ttsState.update {
          it.copy(
            cloneModels = ttsRepo.getAllCloneModelStates(),
            selectedCloneModelId = modelId,
            downloadPhase = ModelDownloadPhase.Idle,
          )
        }
        showMessage("Model kloning '${target.spec.name}' siap digunakan!")
      } catch (e: Exception) {
        _ttsState.update {
          it.copy(
            cloneModels = ttsRepo.getAllCloneModelStates(),
            downloadPhase = ModelDownloadPhase.Error(
              "Gagal mengunduh model kloning: ${e.message ?: "Periksa koneksi internet Anda."}"
            ),
          )
        }
      }
    }
  }

  fun deleteCloneModel(modelId: String) {
    ttsEngine.release()
    ttsRepo.deleteCloneModel(modelId)
    _ttsState.update { it.copy(cloneModels = ttsRepo.getAllCloneModelStates()) }
    showMessage("Model kloning suara dihapus.")
  }

  fun startCloneRecording(onAutoStop: () -> Unit = {}) {
    stopTtsPreview()
    voiceRecorder.startRecording(
      scope = viewModelScope,
      maxDurationMs = 14_000L,
      onAutoStopReady = onAutoStop,
      onError = { err -> showMessage(err) },
    )
  }

  fun stopAndSaveCloneRecording(profileName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val tempWav = ttsRepo.createTempRecordingWavFile()
        val decoded = voiceRecorder.stopAndWriteWav(tempWav)
        val saved = ttsRepo.saveRecordedClonedVoice(tempWav, decoded, profileName)
        _ttsState.update {
          it.copy(
            clonedVoices = ttsRepo.getClonedVoices(),
            selectedClonedVoiceId = saved.id,
          )
        }
        showMessage("Suara kloning '${saved.name}' (~${saved.estimatedF0Hz.toInt()} Hz) tersimpan & aktif.")
      } catch (e: Exception) {
        showMessage("Gagal menyimpan rekaman suara: ${e.message ?: "Pastikan berbicara minimal 1 detik"}")
      }
    }
  }

  fun cancelCloneRecording() {
    voiceRecorder.cancelRecording()
  }

  fun importClonedVoiceFromUri(uri: Uri, customName: String? = null) {
    if (_ttsState.value.cloneImporting) return
    _ttsState.update { it.copy(cloneImporting = true) }
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val saved = ttsRepo.saveClonedVoiceFromUri(uri, customName)
        _ttsState.update {
          it.copy(
            cloneImporting = false,
            clonedVoices = ttsRepo.getClonedVoices(),
            selectedClonedVoiceId = saved.id,
          )
        }
        showMessage("Audio '${saved.name}' (~${saved.estimatedF0Hz.toInt()} Hz) diimpor & aktif untuk dubbing!")
      } catch (e: Exception) {
        _ttsState.update { it.copy(cloneImporting = false) }
        showMessage("Gagal impor audio referensi: ${e.message ?: "Format tidak terbaca"}")
      }
    }
  }

  fun selectClonedVoice(voiceId: String?) {
    val nextId = if (_ttsState.value.selectedClonedVoiceId == voiceId) null else voiceId
    ttsRepo.saveSelectedClonedVoiceId(nextId)
    _ttsState.update { it.copy(selectedClonedVoiceId = nextId) }
    if (nextId != null) {
      val name = _ttsState.value.clonedVoices.firstOrNull { it.id == nextId }?.name ?: "Kloning"
      showMessage("Profil suara global '$name' aktif (terkunci stabil untuk dubbing).")
    } else {
      showMessage("Profil global dinonaktifkan (kartu tetap memakai profil terkunci masing-masing jika dipilih).")
    }
  }

  fun toggleClonedVoiceLock(voiceId: String) {
    val updated = ttsRepo.toggleClonedVoiceLock(voiceId) ?: return
    _ttsState.update { it.copy(clonedVoices = ttsRepo.getClonedVoices()) }
    showMessage(
      if (updated.isLocked) {
        "Profil '${updated.name}' dikunci stabil: 1 profil = 1 suara & logat konsisten per kalimat."
      } else {
        "Kunci '${updated.name}' dibuka (izinkan variasi intonasi bebas)."
      },
    )
  }

  fun setClonedVoiceEmotionResponsiveness(
    voiceId: String,
    mode: com.example.tts.EmotionResponsiveness,
  ) {
    val updated = ttsRepo.setClonedVoiceEmotionResponsiveness(voiceId, mode) ?: return
    _ttsState.update { it.copy(clonedVoices = ttsRepo.getClonedVoices()) }
    val cal = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = updated.toAcousticProfile(),
      emotion = com.example.tts.VoiceEmotion.KAGET,
      responsiveness = mode,
    )
    showMessage(
      String.format(
        java.util.Locale.US,
        "Emosi '${updated.name}': %s (batas %+.1f s/d %+.1f st, timbre tetap terkunci).",
        mode.label,
        cal.maxDownSemitones,
        cal.maxUpSemitones,
      ),
    )
  }

  fun selectLineClonedVoice(lineId: String, clonedVoiceId: String?) {
    updateDialogueLine(lineId) { it.copy(clonedVoiceId = clonedVoiceId) }
    val msg = when (clonedVoiceId) {
      null -> "Baris mengikuti profil global."
      com.example.tts.DialogueLine.CLONE_NONE -> "Baris memakai suara preset biasa (tanpa kloning)."
      else -> {
        val name = _ttsState.value.clonedVoices.firstOrNull { it.id == clonedVoiceId }?.name ?: "Profil"
        "Baris dikunci ke suara '$name' secara stabil."
      }
    }
    showMessage(msg)
  }

  fun deleteClonedVoice(voiceId: String) {
    stopTtsPreview()
    ttsRepo.deleteClonedVoice(voiceId)
    val updatedLines = _ttsState.value.dialogueLines.map { line ->
      if (line.clonedVoiceId == voiceId) line.copy(clonedVoiceId = null) else line
    }
    ttsRepo.saveDialogueDraft(updatedLines)
    _ttsState.update {
      it.copy(
        clonedVoices = ttsRepo.getClonedVoices(),
        selectedClonedVoiceId = ttsRepo.getSelectedClonedVoiceId(),
        dialogueLines = updatedLines,
      )
    }
    showMessage("Profil suara kloning dihapus.")
  }

  fun togglePlayClonedVoice(profile: ClonedVoiceProfile) {
    if (_ttsState.value.playingClonedVoiceId == profile.id) {
      audioPreview.stop()
      _ttsState.update { it.copy(playingClonedVoiceId = null) }
    } else {
      stopPreviewOnly()
      val uri = Uri.fromFile(File(profile.wavPath))
      _ttsState.update { it.copy(playingClonedVoiceId = profile.id, isPreviewPlaying = false) }
      audioPreview.start(uri, looping = false) {
        _ttsState.update { it.copy(playingClonedVoiceId = null) }
      }
    }
  }

  fun addDialogueLine(preset: VoiceCharacterPreset = VoiceCharacterPreset.NARATOR) {
    val updated = _ttsState.value.dialogueLines + DialogueLine(
      id = UUID.randomUUID().toString(),
      speakerName = preset.defaultTag,
      preset = preset,
    )
    saveAndPublishDialogue(updated)
  }

  fun addSfxLine() {
    val cue = SFX_CATALOG[2] // Meong Tanya as inviting default SFX
    val updated = _ttsState.value.dialogueLines + DialogueLine(
      id = UUID.randomUUID().toString(),
      speakerName = "SFX • ${cue.label}",
      preset = VoiceCharacterPreset.NARATOR,
      text = "@sfx:${cue.tag}",
      speed = cue.defaultSpeed,
      pitchFactor = cue.defaultPitch,
      reverbAmount = cue.defaultReverb,
      eqPreset = cue.defaultEq,
      pauseAfterMs = cue.defaultPauseMs,
      includeBreath = false,
    )
    saveAndPublishDialogue(updated)
  }

  fun removeDialogueLine(lineId: String) {
    val current = _ttsState.value.dialogueLines
    if (current.size <= 1) {
      showMessage("Minimal harus ada 1 baris dialog.")
      return
    }
    saveAndPublishDialogue(current.filterNot { it.id == lineId })
  }

  fun moveDialogueLine(lineId: String, direction: Int) {
    val current = _ttsState.value.dialogueLines.toMutableList()
    val idx = current.indexOfFirst { it.id == lineId }
    if (idx < 0) return
    val targetIdx = idx + direction
    if (targetIdx !in current.indices) return
    val item = current.removeAt(idx)
    current.add(targetIdx, item)
    saveAndPublishDialogue(current)
  }

  fun updateDialogueLine(lineId: String, transform: (DialogueLine) -> DialogueLine) {
    val current = _ttsState.value.dialogueLines
    var autoSplitCount = 0
    val updated = buildList {
      for (line in current) {
        if (line.id != lineId) {
          add(line)
        } else {
          val next = transform(line)
          if (next.text != line.text && TtsScriptParser.looksLikeStructuredScript(next.text)) {
            val parsed = TtsScriptParser.parseScriptLines(next.text)
            if (parsed.size >= 2) {
              addAll(parsed)
              autoSplitCount = parsed.size
              continue
            }
          }
          add(next)
        }
      }
    }
    saveAndPublishDialogue(updated)
    if (autoSplitCount > 0) {
      showMessage("Skrip otomatis dipisahkan menjadi $autoSplitCount baris perintah & ucapan.")
    }
  }

  fun applyDialoguePreset(lineId: String, preset: VoiceCharacterPreset) {
    updateDialogueLine(lineId) { it.withPreset(preset) }
  }

  fun resetSampleDialogue() {
    saveAndPublishDialogue(TtsModelRepository.catStoryboard40sDialogue())
    showMessage("Skrip suara adegan kucing 40 detik dimuat.")
  }

  fun importScriptToDialogueLines(scriptText: String) {
    val parsed = parseScriptLines(scriptText)
    if (parsed.isEmpty()) {
      showMessage("Teks skrip kosong.")
      return
    }
    val profiles = _ttsState.value.clonedVoices
    val bound = if (profiles.isEmpty()) {
      parsed
    } else {
      parsed.map { line ->
        val matched = profiles.firstOrNull { p ->
          p.name.equals(line.speakerName.trim(), ignoreCase = true)
        }
        if (matched != null) line.copy(clonedVoiceId = matched.id, lockVoice = true) else line
      }
    }
    saveAndPublishDialogue(bound)
    showMessage("${bound.size} baris suara berhasil dimuat beserta penguncian profil & kontrol efek.")
  }

  private fun saveAndPublishDialogue(lines: List<DialogueLine>) {
    _ttsState.update { it.copy(dialogueLines = lines) }
    ttsRepo.saveDialogueDraft(lines)
  }

  fun generateDialogueAudio() {
    val state = _ttsState.value
    if (state.synthesisPhase is TtsSynthesisPhase.Generating) return
    val validLines = state.dialogueLines.filter { it.text.isNotBlank() }
    if (validLines.isEmpty()) {
      _ttsState.update {
        it.copy(synthesisPhase = TtsSynthesisPhase.Error("Tuliskan minimal satu baris teks atau @sfx:."))
      }
      return
    }
    val voice = state.selectedVoice
    val cloneModel = state.selectedCloneModel
    val clonedVoice = state.selectedClonedVoice
    val isSherpaOnly = state.engineType == TtsEngineType.SHERPA_OFFLINE
    val isCloneOnly = state.engineType == TtsEngineType.CLONE_ZERO_SHOT
    val needsSpeechModel = validLines.any { !SherpaTtsEngine.isSfxLine(it) }
    if (needsSpeechModel && isSherpaOnly && (voice == null || !voice.isInstalled)) {
      _ttsState.update {
        it.copy(synthesisPhase = TtsSynthesisPhase.Error("Unduh atau pilih model suara Sherpa-ONNX terlebih dahulu, atau ganti ke Hibrida / Google HP."))
      }
      return
    }
    val hasAnyLineClone = clonedVoice != null || validLines.any { line ->
      !SherpaTtsEngine.isSfxLine(line) &&
        line.clonedVoiceId != null &&
        line.clonedVoiceId != DialogueLine.CLONE_NONE &&
        state.clonedVoices.any { it.id == line.clonedVoiceId }
    }
    if (needsSpeechModel && isCloneOnly) {
      if (cloneModel == null || !cloneModel.isInstalled) {
        _ttsState.update {
          it.copy(synthesisPhase = TtsSynthesisPhase.Error("Unduh Model Kloning AI (Pocket TTS) terlebih dahulu di bagian Kloning Suara."))
        }
        return
      }
      if (!hasAnyLineClone) {
        _ttsState.update {
          it.copy(synthesisPhase = TtsSynthesisPhase.Error("Rekam atau impor audio referensi (.wav/.mp3/.m4a) dan aktifkan profil kloning."))
        }
        return
      }
    }

    stopPreviewOnly()
    synthesisJob?.cancel()
    val useNotationBeta = state.notationConfig.jalurNotasiBeta &&
      state.engineType != TtsEngineType.CLONE_ZERO_SHOT
    synthesisJob = viewModelScope.launch(Dispatchers.IO) {
      _ttsState.update {
        it.copy(
          isPreviewPlaying = false,
          playingClonedVoiceId = null,
          synthesisPhase = TtsSynthesisPhase.Generating(
            0.05f,
            when {
              !needsSpeechModel -> "Menyiapkan sintesis suara DSP…"
              useNotationBeta -> "Menjalankan Jalur Notasi Suku Kata & Voice Changer Penyatu…"
              isCloneOnly -> "Menyiapkan kloning zero-shot Pocket TTS…"
              state.engineType == TtsEngineType.HYBRID_AUTO -> "Menyiapkan sintesis Hibrida (suara terkunci stabil)…"
              isSherpaOnly -> "Memuat mesin lokal Sherpa-ONNX…"
              else -> "Menyintesis kalimat dengan suara Google Indo HP…"
            },
          ),
        )
      }
      try {
        val result = if (useNotationBeta) {
          ttsEngine.synthesizeNotationDialogueToWav(
            allVoices = state.voices,
            defaultVoice = voice,
            lines = validLines,
            profiles = state.characterProfiles,
            emotionPatterns = state.emotionPatterns,
            notationConfig = state.notationConfig,
            notationRepo = notationRepo,
            systemEngine = systemTtsEngine,
            systemVoiceName = state.selectedSystemVoiceName,
          ) { progress, detail ->
            _ttsState.update {
              it.copy(synthesisPhase = TtsSynthesisPhase.Generating(progress, detail))
            }
          }
        } else {
          ttsEngine.synthesizeDialogueToWav(
            voice = voice,
            lines = validLines,
            engineType = state.engineType,
            systemEngine = systemTtsEngine,
            systemVoiceName = state.selectedSystemVoiceName,
            cloneModel = cloneModel,
            clonedVoice = clonedVoice,
            allClonedVoices = state.clonedVoices,
          ) { progress, detail ->
            _ttsState.update {
              it.copy(synthesisPhase = TtsSynthesisPhase.Generating(progress, detail))
            }
          }
        }
        _ttsState.update {
          it.copy(
            characterProfiles = if (useNotationBeta) notationRepo.loadProfiles(it.clonedVoices) else it.characterProfiles,
            notationCacheStats = notationRepo.audioCache.statsSummary(),
            synthesisPhase = TtsSynthesisPhase.Ready(
              wavUri = result.uri,
              fileName = result.fileName,
              durationMs = result.durationMs,
              sizeBytes = result.sizeBytes,
              voiceName = result.engineUsedLabel,
              lineCount = validLines.size,
            ),
          )
        }
      } catch (_: CancellationException) {
        _ttsState.update { it.copy(synthesisPhase = TtsSynthesisPhase.Idle) }
      } catch (e: Exception) {
        _ttsState.update {
          it.copy(
            synthesisPhase = TtsSynthesisPhase.Error(
              "Gagal memproses suara: ${e.message ?: "Kesalahan sintesis"}"
            )
          )
        }
      }
    }
  }

  fun cancelDialogueSynthesis() {
    synthesisJob?.cancel()
    synthesisJob = null
    _ttsState.update { it.copy(synthesisPhase = TtsSynthesisPhase.Idle) }
    showMessage("Pembuatan suara dibatalkan.")
  }

  // --- Sistem Notasi Suara & Voice Changer Penyatu (L1-L7, additive default OFF) ---

  fun setJalurNotasiBeta(enabled: Boolean) {
    val updated = _ttsState.value.notationConfig.copy(jalurNotasiBeta = enabled)
    notationRepo.saveConfig(updated)
    _ttsState.update { it.copy(notationConfig = updated) }
    showMessage(
      if (enabled) {
        "Jalur Notasi (Beta) aktif: kontrol suku kata, bobot suara & ruang bersama -16 LUFS."
      } else {
        "Jalur Notasi (Beta) dimatikan: kembali ke jalur suara klasik 100%."
      },
    )
  }

  fun setRuangBersamaWet(wet: Float) {
    val updated = _ttsState.value.notationConfig.copy(ruangBersamaWet = wet.coerceIn(0.10f, 0.20f))
    notationRepo.saveConfig(updated)
    _ttsState.update { it.copy(notationConfig = updated) }
  }

  fun updateExternalEngineSettings(ext: ExternalEngineSettings) {
    val updated = _ttsState.value.notationConfig.copy(externalEngine = ext)
    notationRepo.saveConfig(updated)
    _ttsState.update { it.copy(notationConfig = updated) }
    showMessage(
      if (ext.enabled && ext.endpointUrl.isNotBlank()) {
        "Adaptor mesin eksternal HTTP diaktifkan (cadangan otomatis ke Sherpa/HP)."
      } else {
        "Setelan mesin eksternal disimpan."
      },
    )
  }

  fun clearNotationCache() {
    notationRepo.audioCache.clearAll()
    _ttsState.update { it.copy(notationCacheStats = notationRepo.audioCache.statsSummary()) }
    showMessage("Cache audio notasi dibersihkan.")
  }

  fun upsertCharacterProfile(profile: CharacterVoiceProfile) {
    val list = _ttsState.value.characterProfiles.toMutableList()
    val idx = list.indexOfFirst { it.id == profile.id }
    if (idx >= 0) list[idx] = profile else list.add(profile)
    notationRepo.saveProfiles(list)
    _ttsState.update { it.copy(characterProfiles = list) }
    showMessage("Profil tokoh '${profile.nama}' disimpan.")
  }

  fun deleteCharacterProfile(profileId: String) {
    val current = _ttsState.value.characterProfiles
    if (current.size <= 1) {
      showMessage("Minimal harus tersisa 1 profil tokoh.")
      return
    }
    val updated = current.filterNot { it.id == profileId }
    notationRepo.saveProfiles(updated)
    _ttsState.update { it.copy(characterProfiles = updated) }
    showMessage("Profil tokoh dihapus.")
  }

  fun updateEmotionPattern(pattern: EmotionPattern) {
    val updated = _ttsState.value.emotionPatterns.toMutableMap()
    updated[pattern.nama] = pattern
    notationRepo.saveEmotionPatterns(updated)
    _ttsState.update { it.copy(emotionPatterns = updated) }
  }

  fun resetEmotionPatterns() {
    val defaults = NotationDefaults.DEFAULT_EMOTION_PATTERNS
    notationRepo.saveEmotionPatterns(defaults)
    _ttsState.update { it.copy(emotionPatterns = defaults) }
    showMessage("Pola 6 emosi dikembalikan ke setelan bawaan.")
  }

  fun selectLineForNotationEditor(lineId: String?) {
    _ttsState.update { it.copy(activeNotationLineId = lineId) }
  }

  fun updateLineNotation(lineId: String, notasi: NotasiKalimat) {
    val cleanJson = notasi.copy(isManualEdited = true).toJsonString(pretty = false)
    updateDialogueLine(lineId) { it.copy(customNotationJson = cleanJson) }
  }

  fun resetLineNotationToAuto(lineId: String) {
    updateDialogueLine(lineId) { it.copy(customNotationJson = null) }
    showMessage("Notasi baris dikembalikan ke penyusun otomatis.")
  }

  fun runNotationAcceptanceSuite() {
    viewModelScope.launch(Dispatchers.Default) {
      val results = NotationAcceptanceRunner.runUnitLevelChecks()
      _ttsState.update { it.copy(acceptanceResults = results) }
      val passCount = results.count { it.passed }
      showMessage("Uji Notasi U1–U6 selesai: $passCount/${results.size} lolos.")
    }
  }

  fun togglePlayGeneratedTts() {
    val ready = _ttsState.value.synthesisPhase as? TtsSynthesisPhase.Ready ?: return
    if (_ttsState.value.isPreviewPlaying) {
      audioPreview.stop()
      _ttsState.update { it.copy(isPreviewPlaying = false) }
    } else {
      stopPreviewOnly()
      _ttsState.update { it.copy(isPreviewPlaying = true, playingClonedVoiceId = null) }
      audioPreview.start(ready.wavUri, looping = false) {
        _ttsState.update { it.copy(isPreviewPlaying = false) }
      }
    }
  }

  fun stopTtsPreview() {
    if (_ttsState.value.isPreviewPlaying || _ttsState.value.playingClonedVoiceId != null) {
      audioPreview.stop()
      _ttsState.update { it.copy(isPreviewPlaying = false, playingClonedVoiceId = null) }
    }
  }

  fun applyGeneratedTtsToStudio(matchVideoDuration: Boolean) {
    val ready = _ttsState.value.synthesisPhase as? TtsSynthesisPhase.Ready ?: return
    stopTtsPreview()
    val durSec = (ready.durationMs / 1000.0).roundToInt().coerceIn(1, 7200)
    _uiState.update { state ->
      state.copy(
        durationSecText = if (matchVideoDuration) durSec.toString() else state.durationSecText,
        audioConfig = state.audioConfig.copy(
          uri = ready.wavUri,
          displayName = "${ready.fileName} (TTS)",
          durationMs = ready.durationMs,
          loopIfShorter = false,
          fadeOutEnd = true,
          syncPreviewAudio = true,
          isTtsGenerated = true,
        ),
      )
    }
    if (matchVideoDuration) {
      runScene()
      showMessage("Suara TTS terpasang & durasi video disesuaikan ke $durSec dtk.")
    } else {
      showMessage("Suara TTS siap digabungkan di tab Studio.")
    }
  }

  fun exportTtsWavToUri(sourceUri: Uri, destUri: Uri) {
    try {
      appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
        appContext.contentResolver.openOutputStream(destUri)?.use { output ->
          input.copyTo(output)
        }
      }
      showMessage("File audio WAV berhasil disimpan.")
    } catch (e: Exception) {
      showMessage("Gagal menyimpan audio WAV: ${e.message}")
    }
  }

  fun showMessage(msg: String) {
    _uiState.update { it.copy(toastMessage = msg) }
  }

  fun clearMessage() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  override fun onCleared() {
    synthesisJob?.cancel()
    voiceRecorder.cancelRecording()
    audioPreview.stop()
    ttsEngine.release()
    systemTtsEngine.release()
    super.onCleared()
  }

  companion object {
    fun parseScriptLines(scriptText: String): List<DialogueLine> {
      return TtsScriptParser.parseScriptLines(scriptText)
    }
  }
}
