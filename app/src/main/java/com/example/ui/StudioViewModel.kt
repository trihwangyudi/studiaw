package com.example.ui

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.FrameLayout
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.render.AnimationSourceType
import com.example.render.AudioBundleConfig
import com.example.render.AudioPreviewPlayer
import com.example.render.BatchSizeOption
import com.example.render.EngineHost
import com.example.render.FpsOption
import com.example.render.GeminiAnimationService
import com.example.render.LottieBgOption
import com.example.render.LottieMeta
import com.example.render.PreviewTelemetry
import com.example.render.RenderForegroundService
import com.example.render.RenderMode
import com.example.render.RenderPhase
import com.example.render.SavedScript
import com.example.render.ScriptRepository
import com.example.render.SsaaOption
import com.example.render.TimelineClip
import com.example.render.TimelineTrackType
import com.example.render.ToonAssetCategory
import com.example.render.ToonAssetItem
import com.example.render.ToonMotion
import com.example.render.ToonNodeGraph
import com.example.render.ToonSceneSpec
import com.example.render.ToonStyle
import com.example.render.VideoResolution
import com.example.tts.AndroidSystemTtsEngine
import com.example.tts.SystemVoiceInfo
import com.example.tts.WavAudioUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class TopStudioTab(val label: String) {
  CREATE("Create"),
  NODES("Nodes"),
  SETTINGS("Settings"),
}

enum class BottomNavTab(val label: String) {
  PROJECTS("Projects"),
  CREATE("Create"),
  ASSETS("Assets"),
  EXPORT("Export"),
}

data class StudioUiState(
  val topTab: TopStudioTab = TopStudioTab.CREATE,
  val bottomTab: BottomNavTab = BottomNavTab.CREATE,
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS_2D,
  val sceneSpec: ToonSceneSpec = ToonSceneSpec(),
  val lottieJson: String = "",
  val lottieMeta: LottieMeta? = null,
  val lottieBg: LottieBgOption = LottieBgOption.DARK,
  val assets: List<ToonAssetItem> = emptyList(),
  val selectedAssetCategoryFilter: ToonAssetCategory? = null,
  val savedProjects: List<SavedScript> = emptyList(),
  val timelineClips: List<TimelineClip> = emptyList(),
  val timelineZoom: Float = 1.0f,
  val timelineSnap: Boolean = true,
  val resolution: VideoResolution = VideoResolution.FHD_1080,
  val fpsOption: FpsOption = FpsOption.FPS_60,
  val ssaaOption: SsaaOption = SsaaOption.FAST_1X,
  val durationText: String = "8",
  val renderMode: RenderMode = RenderMode.OFFLINE_MP4,
  val batchSizeOption: BatchSizeOption = BatchSizeOption.BALANCED_5000,
  val audioConfig: AudioBundleConfig = AudioBundleConfig(
    waveformBars = WavAudioUtils.defaultOrganicWaveform(56),
  ),
  val geminiApiKey: String = "",
  val geminiModelName: String = GeminiAnimationService.DEFAULT_MODEL,
  val isAiBusy: Boolean = false,
  val aiBusyLabel: String = "",
  val systemVoices: List<SystemVoiceInfo> = emptyList(),
  val selectedSystemVoiceName: String = "",
  val ttsSpeechText: String = "Halo, aku siap berpetualang di hutan ajaib!",
  val ttsPitch: Float = 1.05f,
  val ttsRate: Float = 1.0f,
  val isTtsBusy: Boolean = false,
  val isPreviewPlaying: Boolean = false,
  val isCloudSaved: Boolean = true,
  val toastMessage: String? = null,
) {
  val durationSec: Int
    get() = durationText.toIntOrNull()?.coerceIn(3, 180) ?: sceneSpec.durationSec.coerceIn(3, 180)

  val selectedStyle: ToonStyle
    get() = ToonStyle.entries.firstOrNull { it.id.equals(sceneSpec.styleId, ignoreCase = true) } ?: ToonStyle.TOON

  val selectedMotion: ToonMotion
    get() = ToonMotion.entries.firstOrNull { it.id.equals(sceneSpec.motionId, ignoreCase = true) } ?: ToonMotion.WALK_CYCLE

  val activeRenderPayload: String
    get() = if (sourceType == AnimationSourceType.LOTTIE) lottieJson else sceneSpec.toJsonString()
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val repo = ScriptRepository(appContext)
  private val engineHost = EngineHost.get(appContext)
  private val audioPlayer = AudioPreviewPlayer(appContext)
  private val ttsEngine = AndroidSystemTtsEngine(appContext)

  val engineReady: StateFlow<Boolean> = engineHost.engineReady
  val sceneStatus: StateFlow<String> = engineHost.sceneStatus
  val sceneHasError: StateFlow<Boolean> = engineHost.sceneHasError
  val renderPhase: StateFlow<RenderPhase> = engineHost.renderPhase
  val previewTimeSec: StateFlow<Float> = engineHost.previewTimeSec
  val telemetry: StateFlow<PreviewTelemetry> = engineHost.telemetry

  private val _uiState = MutableStateFlow(StudioUiState())
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

  init {
    val initialSource = repo.loadSourceType()
    val initialSpec = repo.loadToonScene()
    val initialLottie = repo.loadCurrentLottie()
    val initialMeta = repo.parseLottieMeta(initialLottie)
    val dur = if (initialSource == AnimationSourceType.LOTTIE && initialMeta != null) {
      initialMeta.cycleSec.toInt().coerceIn(4, 180)
    } else {
      initialSpec.durationSec
    }

    _uiState.value = StudioUiState(
      sourceType = initialSource,
      sceneSpec = initialSpec,
      lottieJson = initialLottie,
      lottieMeta = initialMeta,
      assets = repo.getAllAssets(),
      savedProjects = repo.getSavedScripts(),
      timelineClips = buildTimelineFromSpec(initialSpec, dur, null),
      durationText = dur.toString(),
      geminiApiKey = repo.loadGeminiApiKey(),
      geminiModelName = repo.loadGeminiModelName(),
      ttsSpeechText = initialSpec.speechLine.ifBlank { "Halo, ayo jalan santai di jalur hutan!" },
    )
    refreshSystemVoices()
  }

  private fun buildTimelineFromSpec(
    spec: ToonSceneSpec,
    durSec: Int,
    audioName: String?,
  ): List<TimelineClip> {
    val d = durSec.coerceAtLeast(4).toFloat()
    val bgTitle = when {
      spec.backgroundAssetId.contains("alt", ignoreCase = true) -> "Forest_Alt"
      else -> "Forest_BG"
    }
    val charTitle = if (spec.characterMode == "sprite") "Custom PNG" else spec.characterAssetId.removePrefix("starter_")
    return listOf(
      TimelineClip("bg_1", TimelineTrackType.BACKGROUND, bgTitle, 0f, d, spec.backgroundAssetId),
      TimelineClip("ch_1", TimelineTrackType.CHARACTER, charTitle, 0.2f, d * 0.96f, spec.characterAssetId, spec.motionId, hasKeyframe = true),
      TimelineClip("fx_1", TimelineTrackType.EFFECTS, spec.fxTypes.joinToString("+").ifBlank { "sparkle" }, 0.4f, d * 0.92f, "fx"),
      TimelineClip("au_1", TimelineTrackType.AUDIO, audioName ?: "Ambient Track", 0f, d, "audio"),
    )
  }

  fun selectTopTab(tab: TopStudioTab) {
    _uiState.update { it.copy(bottomTab = BottomNavTab.CREATE, topTab = tab) }
  }

  fun selectBottomTab(tab: BottomNavTab) {
    _uiState.update { it.copy(bottomTab = tab) }
  }

  fun attachPreviewContainer(container: FrameLayout, activityContext: Context) {
    engineHost.attachActivityContainer(container, activityContext)
    runScene()
  }

  fun onActivityStart(activityContext: Context) {
    engineHost.onActivityForegrounded(activityContext)
  }

  fun onActivityStop() {
    if (_uiState.value.isPreviewPlaying) {
      audioPlayer.stop()
      _uiState.update { it.copy(isPreviewPlaying = false) }
      engineHost.setPlaying(false, _uiState.value.durationSec, _uiState.value.fpsOption.fps)
    }
    engineHost.onActivityBackgrounded()
  }

  fun updatePrompt(text: String) {
    val clamped = text.take(300)
    _uiState.update {
      it.copy(
        sceneSpec = it.sceneSpec.copy(prompt = clamped),
        isCloudSaved = false,
      )
    }
  }

  fun selectStyle(style: ToonStyle) {
    _uiState.update {
      val updated = it.sceneSpec.copy(styleId = style.id)
      repo.saveToonScene(updated)
      it.copy(sceneSpec = updated, isCloudSaved = false)
    }
    runScene()
  }

  fun selectMotion(motion: ToonMotion) {
    _uiState.update {
      val updated = it.sceneSpec.copy(motionId = motion.id)
      repo.saveToonScene(updated)
      it.copy(sceneSpec = updated, isCloudSaved = false)
    }
    runScene()
  }

  fun cycleCameraMode() {
    val modes = listOf("side_track", "pan_zoom", "closeup", "top_angle", "orbit_2d")
    val current = _uiState.value.sceneSpec.cameraMode
    val next = modes[(modes.indexOf(current) + 1) % modes.size]
    _uiState.update {
      val updated = it.sceneSpec.copy(cameraMode = next)
      repo.saveToonScene(updated)
      it.copy(
        sceneSpec = updated,
        toastMessage = "Camera: ${next.replace('_', ' ').uppercase()}",
      )
    }
    runScene()
  }

  fun updateNodeGraph(transform: (ToonNodeGraph) -> ToonNodeGraph) {
    _uiState.update {
      val updated = it.sceneSpec.copy(nodeGraph = transform(it.sceneSpec.nodeGraph))
      repo.saveToonScene(updated)
      it.copy(sceneSpec = updated, isCloudSaved = false)
    }
    runScene()
  }

  fun setSourceType(type: AnimationSourceType) {
    repo.saveSourceType(type)
    _uiState.update {
      val newDur = if (type == AnimationSourceType.LOTTIE && it.lottieMeta != null) {
        it.lottieMeta.cycleSec.toInt().coerceIn(4, 180)
      } else {
        it.sceneSpec.durationSec
      }
      it.copy(
        sourceType = type,
        durationText = newDur.toString(),
        isPreviewPlaying = false,
      )
    }
    audioPlayer.stop()
    runScene()
  }

  fun setLottieBg(bg: LottieBgOption) {
    _uiState.update { it.copy(lottieBg = bg) }
    runScene()
  }

  fun runScene() {
    val s = _uiState.value
    engineHost.runScene(
      sourceType = s.sourceType,
      code = s.activeRenderPayload,
      lottieBgHex = s.lottieBg.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
    )
    if (s.isPreviewPlaying) {
      engineHost.setPlaying(true, s.durationSec, s.fpsOption.fps)
    }
  }

  fun togglePreview() {
    val s = _uiState.value
    val next = !s.isPreviewPlaying
    _uiState.update { it.copy(isPreviewPlaying = next) }
    engineHost.setPlaying(next, s.durationSec, s.fpsOption.fps)
    val uri = s.audioConfig.uri
    if (next && uri != null && s.audioConfig.syncPreviewAudio) {
      audioPlayer.start(uri, looping = s.audioConfig.loopIfShorter)
    } else {
      audioPlayer.stop()
    }
  }

  fun seekPreview(timeSec: Float) {
    val clamped = timeSec.coerceIn(0f, _uiState.value.durationSec.toFloat())
    engineHost.seekPreviewTime(clamped)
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
    val filtered = text.filter { it.isDigit() }.take(3)
    _uiState.update { it.copy(durationText = filtered) }
  }

  fun commitDurationAndRun() {
    val d = _uiState.value.durationSec
    _uiState.update {
      val spec = it.sceneSpec.copy(durationSec = d)
      repo.saveToonScene(spec)
      it.copy(
        durationText = d.toString(),
        sceneSpec = spec,
        timelineClips = buildTimelineFromSpec(spec, d, it.audioConfig.displayName.ifBlank { null }),
      )
    }
    runScene()
  }

  fun setRenderMode(mode: RenderMode) {
    _uiState.update { it.copy(renderMode = mode) }
  }

  fun setBatchSize(batch: BatchSizeOption) {
    _uiState.update { it.copy(batchSizeOption = batch) }
  }

  // --- Asset Library Actions ---
  fun selectAssetFilter(category: ToonAssetCategory?) {
    _uiState.update { it.copy(selectedAssetCategoryFilter = category) }
  }

  fun applyAsset(asset: ToonAssetItem) {
    when (asset.category) {
      ToonAssetCategory.CHARACTER -> {
        val isSprite = asset.isPngCutout && asset.assetUrl.isNotBlank()
        _uiState.update {
          val updated = it.sceneSpec.copy(
            characterAssetId = asset.id,
            characterUrl = asset.assetUrl,
            characterMode = if (isSprite) "sprite" else "procedural",
          )
          repo.saveToonScene(updated)
          it.copy(
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = updated,
            timelineClips = buildTimelineFromSpec(updated, it.durationSec, it.audioConfig.displayName.ifBlank { null }),
            toastMessage = "Character: ${asset.name}",
          )
        }
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        runScene()
      }
      ToonAssetCategory.BACKGROUND -> {
        _uiState.update {
          val updated = it.sceneSpec.copy(
            backgroundAssetId = asset.id,
            backgroundUrl = asset.assetUrl,
          )
          repo.saveToonScene(updated)
          it.copy(
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = updated,
            timelineClips = buildTimelineFromSpec(updated, it.durationSec, it.audioConfig.displayName.ifBlank { null }),
            toastMessage = "Background: ${asset.name}",
          )
        }
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        runScene()
      }
      ToonAssetCategory.EFFECT -> {
        val fxKey = asset.fxType.ifBlank { "sparkle" }
        _uiState.update {
          val currentFx = it.sceneSpec.fxTypes.toMutableList()
          val added: Boolean
          if (currentFx.contains(fxKey)) {
            currentFx.remove(fxKey)
            added = false
          } else {
            currentFx.add(fxKey)
            added = true
          }
          val updated = it.sceneSpec.copy(
            fxTypes = currentFx,
            nodeGraph = it.sceneSpec.nodeGraph.copy(
              enableSparkles = currentFx.contains("sparkle") || currentFx.contains("glow"),
              enableWindFx = currentFx.contains("wind"),
            ),
          )
          repo.saveToonScene(updated)
          it.copy(
            sceneSpec = updated,
            timelineClips = buildTimelineFromSpec(updated, it.durationSec, it.audioConfig.displayName.ifBlank { null }),
            toastMessage = if (added) "${asset.name} enabled" else "${asset.name} disabled",
          )
        }
        runScene()
      }
      ToonAssetCategory.LOTTIE -> {
        val json = asset.lottieJson.ifBlank { repo.loadDefaultLottie() }
        val meta = repo.parseLottieMeta(json)
        repo.saveCurrentLottie(json)
        repo.saveSourceType(AnimationSourceType.LOTTIE)
        val dur = meta?.cycleSec?.toInt()?.coerceIn(4, 180) ?: _uiState.value.durationSec
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.LOTTIE,
            lottieJson = json,
            lottieMeta = meta,
            durationText = dur.toString(),
            isPreviewPlaying = false,
            toastMessage = "Lottie loaded: ${meta?.name ?: asset.name}",
          )
        }
        runScene()
      }
      ToonAssetCategory.AUDIO -> {
        showMessage("Gunakan tombol Import Audio atau TTS untuk mengganti trek audio.")
      }
    }
  }

  fun importPngFromUri(uri: Uri, asBackground: Boolean = false) {
    viewModelScope.launch {
      try {
        val cat = if (asBackground) ToonAssetCategory.BACKGROUND else ToonAssetCategory.CHARACTER
        val item = withContext(Dispatchers.IO) { repo.importPngAssetFromUri(uri, cat) }
        val allAssets = repo.getAllAssets()
        _uiState.update { it.copy(assets = allAssets) }
        applyAsset(item)
      } catch (e: Exception) {
        showMessage("Failed to import PNG: ${e.message}")
      }
    }
  }

  fun saveCurrentAssetSnapshot() {
    val s = _uiState.value
    val label = "${s.selectedStyle.label}_${s.selectedMotion.label.take(6)}"
    val item = ToonAssetItem(
      id = "preset_${UUID.randomUUID().toString().take(8)}",
      name = label,
      category = if (s.sourceType == AnimationSourceType.LOTTIE) ToonAssetCategory.LOTTIE else ToonAssetCategory.CHARACTER,
      assetUrl = s.sceneSpec.characterUrl,
      drawableResName = "img_mascot_creature_1796972703706",
      isStarter = false,
      isPngCutout = s.sceneSpec.characterMode == "sprite",
      lottieJson = if (s.sourceType == AnimationSourceType.LOTTIE) s.lottieJson else "",
    )
    val updated = repo.saveCustomAssetItem(item)
    _uiState.update {
      it.copy(
        assets = updated,
        isCloudSaved = true,
        toastMessage = "Saved '$label' to Asset Library",
      )
    }
  }

  fun deleteUserAsset(id: String) {
    val updated = repo.deleteUserAsset(id)
    _uiState.update { it.copy(assets = updated, toastMessage = "Asset removed.") }
  }

  // --- Timeline Actions ---
  fun addKeyframeAtPlayhead() {
    val t = previewTimeSec.value.coerceIn(0.2f, _uiState.value.durationSec - 0.2f)
    val snapped = if (_uiState.value.timelineSnap) (kotlin.math.round(t * 2f) / 2f) else t
    _uiState.update {
      val nextKfs = (it.sceneSpec.keyframes + snapped).distinct().sorted()
      val updated = it.sceneSpec.copy(keyframes = nextKfs)
      repo.saveToonScene(updated)
      it.copy(
        sceneSpec = updated,
        toastMessage = "Keyframe ◆ added at ${String.format("%.1fs", snapped)}",
      )
    }
    runScene()
  }

  fun adjustTimelineZoom(delta: Float) {
    _uiState.update {
      it.copy(timelineZoom = (it.timelineZoom + delta).coerceIn(0.6f, 2.2f))
    }
  }

  fun toggleTimelineSnap() {
    _uiState.update {
      val next = !it.timelineSnap
      it.copy(timelineSnap = next, toastMessage = if (next) "Timeline Snap ON" else "Timeline Snap OFF")
    }
  }

  // --- Gemini AI Actions ---
  fun updateGeminiSettings(apiKey: String, modelName: String) {
    repo.saveGeminiApiKey(apiKey)
    repo.saveGeminiModelName(modelName)
    _uiState.update {
      it.copy(
        geminiApiKey = apiKey.trim(),
        geminiModelName = modelName.trim().ifBlank { GeminiAnimationService.DEFAULT_MODEL },
        toastMessage = "Gemini settings saved.",
      )
    }
  }

  fun enhancePromptWithAi() {
    val s = _uiState.value
    if (s.isAiBusy) return
    if (s.geminiApiKey.isBlank()) {
      _uiState.update { it.copy(bottomTab = BottomNavTab.CREATE, topTab = TopStudioTab.SETTINGS, toastMessage = "Enter Gemini API Key in Settings first.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAiBusy = true, aiBusyLabel = "Enhancing prompt…") }
      try {
        val enhanced = GeminiAnimationService.enhancePrompt(
          apiKey = s.geminiApiKey,
          modelInput = s.geminiModelName,
          rawPrompt = s.sceneSpec.prompt,
          style = s.selectedStyle,
          motion = s.selectedMotion,
        )
        _uiState.update {
          val updated = it.sceneSpec.copy(prompt = enhanced)
          repo.saveToonScene(updated)
          it.copy(sceneSpec = updated, isAiBusy = false, toastMessage = "Prompt enhanced by Gemini.")
        }
      } catch (e: Exception) {
        _uiState.update { it.copy(isAiBusy = false, toastMessage = e.message ?: "Enhance failed.") }
      }
    }
  }

  fun generateAnimationWithAi() {
    val s = _uiState.value
    if (s.isAiBusy) return
    if (s.geminiApiKey.isBlank()) {
      _uiState.update {
        it.copy(
          bottomTab = BottomNavTab.CREATE,
          topTab = TopStudioTab.SETTINGS,
          toastMessage = "Enter your Gemini API Key in Settings to run AI Generation.",
        )
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAiBusy = true, aiBusyLabel = "Generating 2D scene…") }
      try {
        val res = GeminiAnimationService.generateScene(
          apiKey = s.geminiApiKey,
          modelInput = s.geminiModelName,
          prompt = s.sceneSpec.prompt,
          style = s.selectedStyle,
          motion = s.selectedMotion,
          currentSpec = s.sceneSpec,
        )
        repo.saveToonScene(res.sceneSpec)
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = res.sceneSpec,
            durationText = res.sceneSpec.durationSec.toString(),
            timelineClips = buildTimelineFromSpec(
              res.sceneSpec,
              res.sceneSpec.durationSec,
              it.audioConfig.displayName.ifBlank { null },
            ),
            ttsSpeechText = res.sceneSpec.speechLine.ifBlank { it.ttsSpeechText },
            isAiBusy = false,
            isCloudSaved = false,
            toastMessage = res.summary,
          )
        }
        runScene()
        if (!s.isPreviewPlaying) {
          togglePreview()
        }
      } catch (e: Exception) {
        _uiState.update { it.copy(isAiBusy = false, toastMessage = e.message ?: "AI generation failed.") }
      }
    }
  }

  // --- Projects & Lottie I/O ---
  fun saveCurrentProject(title: String) {
    val s = _uiState.value
    val updated = repo.saveScriptToLibrary(title, s.activeRenderPayload, s.sourceType)
    _uiState.update {
      it.copy(
        savedProjects = updated,
        isCloudSaved = true,
        toastMessage = "Project '$title' saved.",
      )
    }
  }

  fun loadProject(item: SavedScript) {
    audioPlayer.stop()
    if (item.sourceType == AnimationSourceType.LOTTIE) {
      val meta = repo.parseLottieMeta(item.code)
      repo.saveCurrentLottie(item.code)
      repo.saveSourceType(AnimationSourceType.LOTTIE)
      val dur = meta?.cycleSec?.toInt()?.coerceIn(4, 180) ?: 12
      _uiState.update {
        it.copy(
          bottomTab = BottomNavTab.CREATE,
          topTab = TopStudioTab.CREATE,
          sourceType = AnimationSourceType.LOTTIE,
          lottieJson = item.code,
          lottieMeta = meta,
          durationText = dur.toString(),
          isPreviewPlaying = false,
          toastMessage = "Loaded Lottie: ${item.title}",
        )
      }
    } else {
      val spec = ToonSceneSpec.fromJsonString(item.code) ?: ToonSceneSpec(title = item.title)
      repo.saveToonScene(spec)
      repo.saveSourceType(AnimationSourceType.THREEJS_2D)
      _uiState.update {
        it.copy(
          bottomTab = BottomNavTab.CREATE,
          topTab = TopStudioTab.CREATE,
          sourceType = AnimationSourceType.THREEJS_2D,
          sceneSpec = spec,
          durationText = spec.durationSec.toString(),
          timelineClips = buildTimelineFromSpec(spec, spec.durationSec, it.audioConfig.displayName.ifBlank { null }),
          isPreviewPlaying = false,
          toastMessage = "Loaded: ${item.title}",
        )
      }
    }
    runScene()
  }

  fun deleteProject(id: String) {
    val updated = repo.deleteScriptFromLibrary(id)
    _uiState.update { it.copy(savedProjects = updated, toastMessage = "Project deleted.") }
  }

  fun importLottieFromUri(uri: Uri) {
    viewModelScope.launch {
      try {
        val text = withContext(Dispatchers.IO) { repo.readTextFromUri(uri) }
        val meta = repo.parseLottieMeta(text)
          ?: throw IllegalArgumentException("File JSON bukan animasi Lottie yang valid.")
        repo.saveCurrentLottie(text)
        repo.saveSourceType(AnimationSourceType.LOTTIE)
        val asset = ToonAssetItem(
          id = "lottie_${UUID.randomUUID().toString().take(8)}",
          name = meta.name.take(18),
          category = ToonAssetCategory.LOTTIE,
          isStarter = false,
          lottieJson = text,
        )
        val allAssets = repo.saveCustomAssetItem(asset)
        val dur = meta.cycleSec.toInt().coerceIn(4, 180)
        _uiState.update {
          it.copy(
            sourceType = AnimationSourceType.LOTTIE,
            lottieJson = text,
            lottieMeta = meta,
            assets = allAssets,
            durationText = dur.toString(),
            isPreviewPlaying = false,
            toastMessage = "Lottie '${meta.name}' (${dur}s) loaded.",
          )
        }
        runScene()
      } catch (e: Exception) {
        showMessage("Failed to import Lottie: ${e.message}")
      }
    }
  }

  fun exportActiveJsonToUri(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        repo.writeTextToUri(uri, _uiState.value.activeRenderPayload)
        withContext(Dispatchers.Main) { showMessage("Scene/Lottie JSON exported.") }
      }.onFailure {
        withContext(Dispatchers.Main) { showMessage("Export failed: ${it.message}") }
      }
    }
  }

  fun resetToDefaultScene() {
    audioPlayer.stop()
    val defSpec = ToonSceneSpec()
    repo.saveToonScene(defSpec)
    repo.saveSourceType(AnimationSourceType.THREEJS_2D)
    _uiState.update {
      it.copy(
        sourceType = AnimationSourceType.THREEJS_2D,
        sceneSpec = defSpec,
        durationText = defSpec.durationSec.toString(),
        timelineClips = buildTimelineFromSpec(defSpec, defSpec.durationSec, it.audioConfig.displayName.ifBlank { null }),
        isPreviewPlaying = false,
        toastMessage = "Reset to Forest Walk 2D starter scene.",
      )
    }
    runScene()
  }

  // --- Audio & System TTS ---
  fun importAudioFromUri(uri: Uri) {
    viewModelScope.launch {
      try {
        val cfg = withContext(Dispatchers.IO) { repo.inspectAudioUri(uri) }
        _uiState.update {
          it.copy(
            audioConfig = cfg.copy(
              loopIfShorter = it.audioConfig.loopIfShorter,
              fadeOutEnd = it.audioConfig.fadeOutEnd,
              syncPreviewAudio = it.audioConfig.syncPreviewAudio,
            ),
            timelineClips = buildTimelineFromSpec(it.sceneSpec, it.durationSec, cfg.displayName),
            toastMessage = "Audio imported: ${cfg.displayName}",
          )
        }
      } catch (e: Exception) {
        showMessage("Failed to import audio: ${e.message}")
      }
    }
  }

  fun clearAudio() {
    audioPlayer.stop()
    _uiState.update {
      it.copy(
        audioConfig = AudioBundleConfig(waveformBars = WavAudioUtils.defaultOrganicWaveform(56)),
        timelineClips = buildTimelineFromSpec(it.sceneSpec, it.durationSec, null),
        toastMessage = "Audio track cleared.",
      )
    }
  }

  fun setSyncPreviewAudio(sync: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(syncPreviewAudio = sync)) }
    if (!sync) audioPlayer.stop()
  }

  fun setAudioLoop(loop: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(loopIfShorter = loop)) }
  }

  fun setAudioFadeOut(fade: Boolean) {
    _uiState.update { it.copy(audioConfig = it.audioConfig.copy(fadeOutEnd = fade)) }
  }

  fun refreshSystemVoices() {
    viewModelScope.launch {
      val voices = ttsEngine.loadAvailableVoices()
      _uiState.update {
        val chosen = it.selectedSystemVoiceName.ifBlank { voices.firstOrNull()?.name.orEmpty() }
        it.copy(systemVoices = voices, selectedSystemVoiceName = chosen)
      }
    }
  }

  fun selectSystemVoice(name: String) {
    _uiState.update { it.copy(selectedSystemVoiceName = name) }
  }

  fun updateTtsSpeechParams(text: String? = null, pitch: Float? = null, rate: Float? = null) {
    _uiState.update {
      it.copy(
        ttsSpeechText = text ?: it.ttsSpeechText,
        ttsPitch = pitch ?: it.ttsPitch,
        ttsRate = rate ?: it.ttsRate,
      )
    }
  }

  fun synthesizeTtsToTimeline() {
    val s = _uiState.value
    if (s.isTtsBusy) return
    val text = s.ttsSpeechText.trim()
    if (text.isBlank()) {
      showMessage("Enter voiceover dialogue text first.")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isTtsBusy = true) }
      try {
        val outFile = File(appContext.filesDir, "tts_voiceover_${System.currentTimeMillis()}.wav")
        val (wavFile, bars) = ttsEngine.synthesizeToWavFile(
          text = text,
          voiceName = s.selectedSystemVoiceName.ifBlank { null },
          pitch = s.ttsPitch,
          speechRate = s.ttsRate,
          outFile = outFile,
        )
        val uri = Uri.fromFile(wavFile)
        val inspected = withContext(Dispatchers.IO) { repo.inspectAudioUri(uri) }
        _uiState.update {
          it.copy(
            isTtsBusy = false,
            audioConfig = AudioBundleConfig(
              uri = uri,
              displayName = "TTS Voiceover",
              durationMs = inspected.durationMs,
              loopIfShorter = false,
              fadeOutEnd = true,
              syncPreviewAudio = true,
              isTtsGenerated = true,
              waveformBars = bars,
            ),
            timelineClips = buildTimelineFromSpec(it.sceneSpec, it.durationSec, "TTS Voiceover"),
            toastMessage = "TTS Voiceover added to Audio track!",
          )
        }
        audioPlayer.start(uri, looping = false)
      } catch (e: Exception) {
        _uiState.update { it.copy(isTtsBusy = false, toastMessage = e.message ?: "TTS synthesis failed.") }
      }
    }
  }

  // --- MP4 Render / Export ---
  fun startBackgroundRender() {
    val s = _uiState.value
    if (s.isPreviewPlaying) {
      audioPlayer.stop()
      _uiState.update { it.copy(isPreviewPlaying = false) }
      engineHost.setPlaying(false, s.durationSec, s.fpsOption.fps)
    }
    RenderForegroundService.startRender(
      context = appContext,
      sourceType = s.sourceType,
      code = s.activeRenderPayload,
      lottieBgHex = s.lottieBg.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
      modeCode = s.renderMode.code,
      batchSizeFrames = s.batchSizeOption.frames,
      audioConfig = if (s.audioConfig.uri != null) s.audioConfig else null,
    )
  }

  fun cancelBackgroundRender() {
    RenderForegroundService.cancelRender(appContext)
  }

  fun dismissRenderResult() {
    engineHost.resetRenderPhaseToIdle()
  }

  fun exportCompletedVideoToUri(sourceUri: Uri, destUri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
          appContext.contentResolver.openOutputStream(destUri)?.use { output ->
            input.copyTo(output)
          }
        }
        withContext(Dispatchers.Main) { showMessage("Video saved to selected folder.") }
      }.onFailure {
        withContext(Dispatchers.Main) { showMessage("Save failed: ${it.message}") }
      }
    }
  }

  fun saveVideoToMovies(sourceUri: Uri, fileName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/studiaw inc")
          }
          val outUri = appContext.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
          if (outUri != null) {
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
              appContext.contentResolver.openOutputStream(outUri)?.use { output ->
                input.copyTo(output)
              }
            }
          }
        }
        withContext(Dispatchers.Main) { showMessage("Saved to Movies/studiaw inc") }
      }.onFailure {
        withContext(Dispatchers.Main) { showMessage("Gallery save error: ${it.message}") }
      }
    }
  }

  fun showMessage(msg: String) {
    _uiState.update { it.copy(toastMessage = msg) }
  }

  fun clearMessage() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  override fun onCleared() {
    audioPlayer.stop()
    ttsEngine.release()
    super.onCleared()
  }
}
