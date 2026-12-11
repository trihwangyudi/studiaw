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
import com.example.render.ToonProjectFile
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
import java.util.Locale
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
  EXPORT("Render"),
}

data class StudioUiState(
  val topTab: TopStudioTab = TopStudioTab.CREATE,
  val bottomTab: BottomNavTab = BottomNavTab.CREATE,
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS_2D,
  val sceneSpec: ToonSceneSpec = ToonSceneSpec(),
  val threeJsScript: String = "",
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
  val sceneRefImageName: String = "",
  val assetGenCategory: ToonAssetCategory = ToonAssetCategory.CHARACTER,
  val assetGenName: String = "",
  val assetGenPrompt: String = "",
  val assetGenRefImageName: String = "",
  val assetUseOriginalImage: Boolean = false,
  val isAssetGenBusy: Boolean = false,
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
    get() = when (sourceType) {
      AnimationSourceType.LOTTIE -> lottieJson
      AnimationSourceType.THREEJS_SCRIPT -> threeJsScript
      AnimationSourceType.THREEJS_2D -> sceneSpec.toJsonString()
    }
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

  private var sceneRefBytes: ByteArray? = null
  private var sceneRefMime: String = "image/jpeg"
  private var assetGenRefBytes: ByteArray? = null
  private var assetGenRefMime: String = "image/jpeg"
  private var assetGenRefUri: Uri? = null

  init {
    val initialSource = repo.loadSourceType()
    val initialSpec = repo.loadToonScene()
    val initialScript = repo.loadCurrentThreeJsScript()
    val initialLottie = repo.loadCurrentLottie()
    val initialMeta = repo.parseLottieMeta(initialLottie)
    val dur = when {
      initialSource == AnimationSourceType.LOTTIE && initialMeta != null ->
        initialMeta.cycleSec.toInt().coerceIn(4, 180)
      initialSource == AnimationSourceType.THREEJS_SCRIPT ->
        initialSpec.durationSec.coerceIn(8, 180)
      else -> initialSpec.durationSec
    }

    val syncedSpec = syncKeyframesToDuration(initialSpec, dur)
    val allAssets = repo.getAllAssets()
    engineHost.setCustomAssetsCatalogJson(repo.buildCustomCatalogJson(allAssets))
    _uiState.value = StudioUiState(
      sourceType = initialSource,
      sceneSpec = syncedSpec,
      threeJsScript = initialScript,
      lottieJson = initialLottie,
      lottieMeta = initialMeta,
      assets = allAssets,
      savedProjects = repo.getSavedScripts(),
      timelineClips = buildTimelineFromSpec(syncedSpec, dur, null),
      durationText = dur.toString(),
      geminiApiKey = repo.loadGeminiApiKey(),
      geminiModelName = repo.loadGeminiModelName(),
      ttsSpeechText = syncedSpec.speechLine.ifBlank { "Halo, ayo jalan santai di jalur hutan!" },
    )
    refreshSystemVoices()
  }

  private fun syncKeyframesToDuration(spec: ToonSceneSpec, targetDur: Int): ToonSceneSpec {
    val d = targetDur.coerceAtLeast(3).toFloat()
    val oldDur = spec.durationSec.coerceAtLeast(3).toFloat()
    val kfs = if (spec.keyframes.isEmpty()) {
      listOf(d * 0.2f, d * 0.5f, d * 0.8f)
    } else if (kotlin.math.abs(oldDur - d) >= 1f) {
      val ratio = d / oldDur
      spec.keyframes.map { (it * ratio).coerceIn(0.3f, d - 0.3f) }
    } else {
      spec.keyframes.map { it.coerceIn(0.3f, d - 0.3f) }
    }
    return spec.copy(keyframes = kfs.distinct().sorted())
  }

  private fun buildTimelineFromSpec(
    spec: ToonSceneSpec,
    durSec: Int,
    audioName: String?,
  ): List<TimelineClip> {
    val d = durSec.coerceAtLeast(4).toFloat()
    val bgTitle = when {
      spec.backgroundAssetId.contains("city", ignoreCase = true) -> "City_Street"
      spec.backgroundAssetId.contains("hill", ignoreCase = true) -> "Hill_Sea"
      spec.backgroundAssetId.contains("alt", ignoreCase = true) -> "Forest_Alt"
      spec.backgroundAssetId.startsWith("user_") || spec.backgroundAssetId.startsWith("custom_") -> "Custom_Set"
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
    val clamped = text.take(ToonSceneSpec.MAX_PROMPT_LENGTH)
    _uiState.update {
      it.copy(
        sceneSpec = it.sceneSpec.copy(prompt = clamped),
        isCloudSaved = false,
      )
    }
  }

  fun updateThreeJsScript(code: String) {
    repo.saveCurrentThreeJsScript(code)
    _uiState.update {
      it.copy(
        threeJsScript = code,
        isCloudSaved = false,
      )
    }
  }

  fun runThreeJsScript(code: String? = null) {
    val finalCode = (code ?: _uiState.value.threeJsScript).ifBlank { repo.loadDefaultThreeJsScript() }
    repo.saveCurrentThreeJsScript(finalCode)
    repo.saveSourceType(AnimationSourceType.THREEJS_SCRIPT)
    _uiState.update {
      it.copy(
        sourceType = AnimationSourceType.THREEJS_SCRIPT,
        threeJsScript = finalCode,
        isPreviewPlaying = false,
        toastMessage = "Running GhibliEngine Three.js Script…",
      )
    }
    runScene()
  }

  fun loadGhibliDefaultPreset() {
    val defCode = repo.loadDefaultThreeJsScript()
    repo.saveCurrentThreeJsScript(defCode)
    repo.saveSourceType(AnimationSourceType.THREEJS_SCRIPT)
    _uiState.update {
      val spec = syncKeyframesToDuration(it.sceneSpec.copy(title = "Bukit Angin Tepi Laut", durationSec = 24), 24)
      it.copy(
        sourceType = AnimationSourceType.THREEJS_SCRIPT,
        threeJsScript = defCode,
        sceneSpec = spec,
        durationText = "24",
        timelineClips = buildTimelineFromSpec(spec, 24, it.audioConfig.displayName.ifBlank { null }),
        isPreviewPlaying = false,
        toastMessage = "Loaded GhibliEngine preset (24s)",
      )
    }
    runScene()
  }

  fun insertSnippetIntoScript(snippet: String) {
    _uiState.update {
      val updated = if (it.threeJsScript.isBlank()) snippet else "// $snippet\n" + it.threeJsScript
      repo.saveCurrentThreeJsScript(updated)
      it.copy(
        threeJsScript = updated,
        toastMessage = "Copied asset call to Script Editor.",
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
      val newDur = when {
        type == AnimationSourceType.LOTTIE && it.lottieMeta != null ->
          it.lottieMeta.cycleSec.toInt().coerceIn(4, 180)
        type == AnimationSourceType.THREEJS_SCRIPT ->
          it.sceneSpec.durationSec.coerceAtLeast(16)
        else -> it.sceneSpec.durationSec
      }
      val syncedSpec = syncKeyframesToDuration(it.sceneSpec, newDur)
      it.copy(
        sourceType = type,
        sceneSpec = syncedSpec,
        durationText = newDur.toString(),
        timelineClips = buildTimelineFromSpec(syncedSpec, newDur, it.audioConfig.displayName.ifBlank { null }),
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
      val synced = syncKeyframesToDuration(it.sceneSpec.copy(durationSec = d), d)
      repo.saveToonScene(synced)
      it.copy(
        durationText = d.toString(),
        sceneSpec = synced,
        timelineClips = buildTimelineFromSpec(synced, d, it.audioConfig.displayName.ifBlank { null }),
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
        val isCustomDna = asset.customSpecJson.isNotBlank()
        _uiState.update {
          val updated = it.sceneSpec.copy(
            characterAssetId = asset.id,
            characterUrl = asset.assetUrl,
            characterMode = when {
              isSprite -> "sprite"
              isCustomDna -> "custom_dna"
              else -> "procedural"
            },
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
            toastMessage = "Location Set: ${asset.name}",
          )
        }
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        runScene()
      }
      ToonAssetCategory.MOVING_PROP -> {
        val propKey = if (asset.customSpecJson.isNotBlank()) asset.id else asset.fxType.ifBlank { "scooter" }
        _uiState.update {
          val nextProp = if (it.sceneSpec.movingPropId == propKey) "" else propKey
          val updated = it.sceneSpec.copy(movingPropId = nextProp)
          repo.saveToonScene(updated)
          it.copy(
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = updated,
            toastMessage = if (nextProp.isBlank()) "${asset.name} removed" else "Moving Object: ${asset.name}",
          )
        }
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        runScene()
      }
      ToonAssetCategory.STATIC_PROP -> {
        val propKey = if (asset.customSpecJson.isNotBlank()) asset.id else asset.fxType.ifBlank { "oak_tree" }
        _uiState.update {
          val nextProp = if (it.sceneSpec.staticPropId == propKey) "" else propKey
          val updated = it.sceneSpec.copy(staticPropId = nextProp)
          repo.saveToonScene(updated)
          it.copy(
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = updated,
            toastMessage = if (nextProp.isBlank()) "${asset.name} removed" else "Static Object: ${asset.name}",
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
          val synced = syncKeyframesToDuration(it.sceneSpec, dur)
          it.copy(
            sourceType = AnimationSourceType.LOTTIE,
            lottieJson = json,
            lottieMeta = meta,
            sceneSpec = synced,
            durationText = dur.toString(),
            timelineClips = buildTimelineFromSpec(synced, dur, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            toastMessage = "Lottie loaded: ${meta?.name ?: asset.name}",
          )
        }
        runScene()
      }
      ToonAssetCategory.AUDIO -> {
        showMessage("Buka Tab Nodes untuk import audio atau pakai TTS Voiceover.")
      }
    }
  }

  fun importPngFromUri(uri: Uri, asBackground: Boolean = false) {
    viewModelScope.launch {
      try {
        val cat = if (asBackground) ToonAssetCategory.BACKGROUND else ToonAssetCategory.CHARACTER
        val item = withContext(Dispatchers.IO) {
          repo.importPngAssetFromUri(
            uri = uri,
            targetCategory = cat,
            svgRasterizer = { bytes -> engineHost.rasterizeSvgToPng(bytes, 1024) },
          )
        }
        val allAssets = repo.getAllAssets()
        _uiState.update { it.copy(assets = allAssets) }
        applyAsset(item)
      } catch (e: Exception) {
        showMessage("Gagal mengimpor gambar: ${e.message}")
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
    engineHost.setCustomAssetsCatalogJson(repo.buildCustomCatalogJson(updated))
    _uiState.update { it.copy(assets = updated, toastMessage = "Asset removed.") }
  }

  // --- AI Asset Studio Actions (Dedicated Assets Tab) ---
  fun selectAssetGenCategory(cat: ToonAssetCategory) {
    _uiState.update {
      val keepOriginal = it.assetUseOriginalImage && (cat == ToonAssetCategory.CHARACTER || cat == ToonAssetCategory.BACKGROUND)
      it.copy(assetGenCategory = cat, assetUseOriginalImage = keepOriginal)
    }
  }

  fun setAssetUseOriginalImage(useOriginal: Boolean) {
    _uiState.update { s ->
      val nextCat = if (useOriginal && s.assetGenCategory != ToonAssetCategory.CHARACTER && s.assetGenCategory != ToonAssetCategory.BACKGROUND) {
        ToonAssetCategory.CHARACTER
      } else {
        s.assetGenCategory
      }
      s.copy(assetUseOriginalImage = useOriginal, assetGenCategory = nextCat)
    }
  }

  fun updateAssetGenName(name: String) {
    _uiState.update { it.copy(assetGenName = name.take(32)) }
  }

  fun updateAssetGenPrompt(prompt: String) {
    _uiState.update { it.copy(assetGenPrompt = prompt.take(ToonSceneSpec.MAX_PROMPT_LENGTH)) }
  }

  fun attachAssetRefImage(uri: Uri) {
    viewModelScope.launch {
      try {
        val (bytes, mime, name) = withContext(Dispatchers.IO) {
          repo.readCompressedReferenceImage(
            uri = uri,
            svgRasterizer = { svg -> engineHost.rasterizeSvgToPng(svg, 1024) },
          )
        }
        assetGenRefBytes = bytes
        assetGenRefMime = mime
        assetGenRefUri = uri
        _uiState.update { it.copy(assetGenRefImageName = name, toastMessage = "Gambar referensi aset siap: $name") }
      } catch (e: Exception) {
        showMessage("Gagal memuat gambar: ${e.message}")
      }
    }
  }

  fun clearAssetRefImage() {
    assetGenRefBytes = null
    assetGenRefUri = null
    _uiState.update { it.copy(assetGenRefImageName = "") }
  }

  fun attachSceneRefImage(uri: Uri) {
    viewModelScope.launch {
      try {
        val (bytes, mime, name) = withContext(Dispatchers.IO) {
          repo.readCompressedReferenceImage(
            uri = uri,
            svgRasterizer = { svg -> engineHost.rasterizeSvgToPng(svg, 1024) },
          )
        }
        sceneRefBytes = bytes
        sceneRefMime = mime
        _uiState.update { it.copy(sceneRefImageName = name, toastMessage = "Gambar referensi prompt siap: $name") }
      } catch (e: Exception) {
        showMessage("Gagal memuat gambar: ${e.message}")
      }
    }
  }

  fun clearSceneRefImage() {
    sceneRefBytes = null
    _uiState.update { it.copy(sceneRefImageName = "") }
  }

  fun generateCustomAssetWithAi() {
    val s = _uiState.value
    if (s.isAssetGenBusy) return

    if (s.assetUseOriginalImage) {
      val refUri = assetGenRefUri
      if (refUri == null) {
        showMessage("Lampirkan gambar terlebih dahulu untuk mode Gambar Asli.")
        return
      }
      val targetCat = if (s.assetGenCategory == ToonAssetCategory.BACKGROUND) {
        ToonAssetCategory.BACKGROUND
      } else {
        ToonAssetCategory.CHARACTER
      }
      viewModelScope.launch {
        _uiState.update { it.copy(isAssetGenBusy = true) }
        try {
          val item = withContext(Dispatchers.IO) {
            repo.importPngAssetFromUri(
              uri = refUri,
              targetCategory = targetCat,
              customName = s.assetGenName,
              svgRasterizer = { svg -> engineHost.rasterizeSvgToPng(svg, 1024) },
            )
          }
          val allAssets = repo.getAllAssets()
          _uiState.update {
            it.copy(
              assets = allAssets,
              selectedAssetCategoryFilter = item.category,
              assetGenName = "",
              assetGenPrompt = "",
              isAssetGenBusy = false,
              toastMessage = "Gambar asli '${item.name}' disimpan sebagai Aset 2D! (Tap kartu untuk pakai)",
            )
          }
        } catch (e: Exception) {
          _uiState.update { it.copy(isAssetGenBusy = false, toastMessage = e.message ?: "Gagal menyimpan gambar asli.") }
        }
      }
      return
    }

    if (s.geminiApiKey.isBlank()) {
      _uiState.update {
        it.copy(
          bottomTab = BottomNavTab.CREATE,
          topTab = TopStudioTab.SETTINGS,
          toastMessage = "Masukkan Gemini API Key di Settings terlebih dahulu.",
        )
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAssetGenBusy = true) }
      try {
        val res = GeminiAnimationService.generateAssetFromReference(
          apiKey = s.geminiApiKey,
          modelInput = s.geminiModelName,
          category = s.assetGenCategory,
          prompt = s.assetGenPrompt,
          customName = s.assetGenName,
          referenceImageBytes = assetGenRefBytes,
          referenceImageMime = assetGenRefMime,
        )
        val slug = res.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "asset" }
        val uniqueId = "custom_${slug}_${UUID.randomUUID().toString().take(4)}"
        val callHint = when (res.category) {
          ToonAssetCategory.CHARACTER -> """ToonAssets.createCharacter("$uniqueId")"""
          ToonAssetCategory.BACKGROUND -> """ToonAssets.createSet("$uniqueId")"""
          ToonAssetCategory.MOVING_PROP -> """ToonAssets.createMovingProp("$uniqueId")"""
          else -> """ToonAssets.createStaticProp("$uniqueId")"""
        }
        val item = ToonAssetItem(
          id = uniqueId,
          name = res.name,
          category = res.category,
          isStarter = false,
          codeCallHint = callHint,
          customSpecJson = res.customSpecJson,
          accentHex = res.accentHex,
        )
        val allAssets = repo.saveCustomAssetItem(item)
        engineHost.setCustomAssetsCatalogJson(repo.buildCustomCatalogJson(allAssets))
        _uiState.update {
          it.copy(
            assets = allAssets,
            selectedAssetCategoryFilter = res.category,
            assetGenName = "",
            assetGenPrompt = "",
            isAssetGenBusy = false,
            toastMessage = "${res.summary} (Tap kartu untuk pakai)",
          )
        }
      } catch (e: Exception) {
        _uiState.update { it.copy(isAssetGenBusy = false, toastMessage = e.message ?: "Gagal membuat aset AI.") }
      }
    }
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
        toastMessage = "Keyframe ◆ added at ${String.format(Locale.US, "%.1fs", snapped)}",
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
      val preferScript = s.sourceType == AnimationSourceType.THREEJS_SCRIPT
      _uiState.update { it.copy(isAiBusy = true, aiBusyLabel = if (preferScript) "Writing GhibliEngine…" else "Generating scene…") }
      try {
        val customHint = s.assets
          .filter { it.customSpecJson.isNotBlank() }
          .take(8)
          .joinToString(", ") { "${it.id} (${it.category.label}: ${it.name})" }
        val res = GeminiAnimationService.generateScene(
          apiKey = s.geminiApiKey,
          modelInput = s.geminiModelName,
          prompt = s.sceneSpec.prompt,
          style = s.selectedStyle,
          motion = s.selectedMotion,
          currentSpec = s.sceneSpec,
          preferScriptEngine = preferScript,
          referenceImageBytes = sceneRefBytes,
          referenceImageMime = sceneRefMime,
          customAssetsHint = customHint,
        )
        val newScript = res.threeJsScript
        val nextType = if (!newScript.isNullOrBlank()) AnimationSourceType.THREEJS_SCRIPT else AnimationSourceType.THREEJS_2D
        repo.saveToonScene(res.sceneSpec)
        if (!newScript.isNullOrBlank()) {
          repo.saveCurrentThreeJsScript(newScript)
        }
        repo.saveSourceType(nextType)
        _uiState.update {
          it.copy(
            sourceType = nextType,
            sceneSpec = res.sceneSpec,
            threeJsScript = newScript ?: it.threeJsScript,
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

  // --- Projects & .toonproj I/O ---
  fun createNewProject(title: String, mode: AnimationSourceType) {
    val cleanTitle = title.trim().ifBlank { "New Toon Project" }
    audioPlayer.stop()
    when (mode) {
      AnimationSourceType.THREEJS_SCRIPT -> {
        val defCode = repo.loadDefaultThreeJsScript()
        val newSpec = ToonSceneSpec(title = cleanTitle, durationSec = 24)
        repo.saveCurrentThreeJsScript(defCode)
        repo.saveToonScene(newSpec)
        repo.saveSourceType(AnimationSourceType.THREEJS_SCRIPT)
        val saved = repo.saveScriptToLibrary(cleanTitle, defCode, AnimationSourceType.THREEJS_SCRIPT)
        _uiState.update {
          it.copy(
            bottomTab = BottomNavTab.CREATE,
            topTab = TopStudioTab.CREATE,
            sourceType = AnimationSourceType.THREEJS_SCRIPT,
            sceneSpec = newSpec,
            threeJsScript = defCode,
            savedProjects = saved,
            durationText = "24",
            timelineClips = buildTimelineFromSpec(newSpec, 24, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            isCloudSaved = true,
            toastMessage = "Created Three.js project '$cleanTitle'",
          )
        }
      }
      AnimationSourceType.LOTTIE -> {
        val defLottie = repo.loadDefaultLottie()
        val meta = repo.parseLottieMeta(defLottie)
        val dur = meta?.cycleSec?.toInt()?.coerceIn(4, 180) ?: 12
        val newSpec = syncKeyframesToDuration(ToonSceneSpec(title = cleanTitle, durationSec = dur), dur)
        repo.saveCurrentLottie(defLottie)
        repo.saveToonScene(newSpec)
        repo.saveSourceType(AnimationSourceType.LOTTIE)
        val saved = repo.saveScriptToLibrary(cleanTitle, defLottie, AnimationSourceType.LOTTIE)
        _uiState.update {
          it.copy(
            bottomTab = BottomNavTab.CREATE,
            topTab = TopStudioTab.CREATE,
            sourceType = AnimationSourceType.LOTTIE,
            sceneSpec = newSpec,
            lottieJson = defLottie,
            lottieMeta = meta,
            savedProjects = saved,
            durationText = dur.toString(),
            timelineClips = buildTimelineFromSpec(newSpec, dur, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            isCloudSaved = true,
            toastMessage = "Created Lottie project '$cleanTitle'",
          )
        }
      }
      AnimationSourceType.THREEJS_2D -> {
        val newSpec = ToonSceneSpec(title = cleanTitle)
        val payload = newSpec.toJsonString()
        repo.saveToonScene(newSpec)
        repo.saveSourceType(AnimationSourceType.THREEJS_2D)
        val saved = repo.saveScriptToLibrary(cleanTitle, payload, AnimationSourceType.THREEJS_2D)
        _uiState.update {
          it.copy(
            bottomTab = BottomNavTab.CREATE,
            topTab = TopStudioTab.CREATE,
            sourceType = AnimationSourceType.THREEJS_2D,
            sceneSpec = newSpec,
            savedProjects = saved,
            durationText = newSpec.durationSec.toString(),
            timelineClips = buildTimelineFromSpec(newSpec, newSpec.durationSec, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            isCloudSaved = true,
            toastMessage = "Created project '$cleanTitle'",
          )
        }
      }
    }
    runScene()
  }

  fun saveCurrentProject(title: String) {
    val cleanTitle = title.trim().ifBlank { _uiState.value.sceneSpec.title }
    _uiState.update {
      val updatedSpec = it.sceneSpec.copy(title = cleanTitle)
      repo.saveToonScene(updatedSpec)
      val payload = when (it.sourceType) {
        AnimationSourceType.LOTTIE -> it.lottieJson
        AnimationSourceType.THREEJS_SCRIPT -> it.threeJsScript
        AnimationSourceType.THREEJS_2D -> updatedSpec.toJsonString()
      }
      val updatedList = repo.saveScriptToLibrary(cleanTitle, payload, it.sourceType)
      it.copy(
        sceneSpec = updatedSpec,
        savedProjects = updatedList,
        isCloudSaved = true,
        toastMessage = "Project '$cleanTitle' saved.",
      )
    }
  }

  fun loadProject(item: SavedScript) {
    audioPlayer.stop()
    when (item.sourceType) {
      AnimationSourceType.LOTTIE -> {
        val meta = repo.parseLottieMeta(item.code)
        repo.saveCurrentLottie(item.code)
        repo.saveSourceType(AnimationSourceType.LOTTIE)
        val dur = meta?.cycleSec?.toInt()?.coerceIn(4, 180) ?: 12
        _uiState.update {
          val synced = syncKeyframesToDuration(it.sceneSpec.copy(title = item.title), dur)
          it.copy(
            bottomTab = BottomNavTab.CREATE,
            topTab = TopStudioTab.CREATE,
            sourceType = AnimationSourceType.LOTTIE,
            sceneSpec = synced,
            lottieJson = item.code,
            lottieMeta = meta,
            durationText = dur.toString(),
            timelineClips = buildTimelineFromSpec(synced, dur, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            toastMessage = "Loaded Lottie: ${item.title}",
          )
        }
      }
      AnimationSourceType.THREEJS_SCRIPT -> {
        repo.saveCurrentThreeJsScript(item.code)
        repo.saveSourceType(AnimationSourceType.THREEJS_SCRIPT)
        val dur = 24
        _uiState.update {
          val synced = syncKeyframesToDuration(it.sceneSpec.copy(title = item.title), dur)
          it.copy(
            bottomTab = BottomNavTab.CREATE,
            topTab = TopStudioTab.CREATE,
            sourceType = AnimationSourceType.THREEJS_SCRIPT,
            sceneSpec = synced,
            threeJsScript = item.code,
            durationText = dur.toString(),
            timelineClips = buildTimelineFromSpec(synced, dur, it.audioConfig.displayName.ifBlank { null }),
            isPreviewPlaying = false,
            toastMessage = "Loaded Script: ${item.title}",
          )
        }
      }
      AnimationSourceType.THREEJS_2D -> {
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
    }
    runScene()
  }

  fun deleteProject(id: String) {
    val updated = repo.deleteScriptFromLibrary(id)
    _uiState.update { it.copy(savedProjects = updated, toastMessage = "Project deleted.") }
  }

  fun exportCurrentToonProjToUri(uri: Uri) {
    val s = _uiState.value
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val bundle = ToonProjectFile(
          title = s.sceneSpec.title,
          engineMode = s.sourceType,
          updatedAt = System.currentTimeMillis(),
          durationSec = s.durationSec,
          resolutionCode = s.resolution.name,
          fps = s.fpsOption.fps,
          lottieBgHex = s.lottieBg.hex,
          sceneSpec = s.sceneSpec,
          threeJsScript = s.threeJsScript,
          lottieJson = s.lottieJson,
        )
        val outText = repo.exportToonProjectBundle(bundle)
        repo.writeTextToUri(uri, outText)
        withContext(Dispatchers.Main) {
          showMessage("Exported '${s.sceneSpec.title}.toonproj'!")
        }
      }.onFailure {
        withContext(Dispatchers.Main) { showMessage("Export .toonproj failed: ${it.message}") }
      }
    }
  }

  fun importAnyFileFromUri(uri: Uri, stayOnRenderTab: Boolean = false) {
    viewModelScope.launch {
      try {
        val (bytes, displayName) = withContext(Dispatchers.IO) { repo.readBytesAndNameFromUri(uri) }
        val lower = displayName.orEmpty().lowercase(Locale.ROOT)

        val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
        val isRasterOrSvg = lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
          lower.endsWith(".webp") || ScriptRepository.isSvgFile(bytes, displayName, mimeType)

        if (isRasterOrSvg) {
          val item = withContext(Dispatchers.IO) {
            repo.importPngAssetFromUri(
              uri = uri,
              targetCategory = ToonAssetCategory.CHARACTER,
              svgRasterizer = { svg -> engineHost.rasterizeSvgToPng(svg, 1024) },
            )
          }
          val allAssets = repo.getAllAssets()
          _uiState.update { it.copy(assets = allAssets) }
          applyAsset(item)
          return@launch
        }

        if (lower.endsWith(".mp3") || lower.endsWith(".wav") || lower.endsWith(".ogg") || lower.endsWith(".m4a")) {
          importAudioFromUri(uri)
          return@launch
        }

        val text = bytes.toString(Charsets.UTF_8)

        // 1. Check .toonproj bundle
        val proj = ToonProjectFile.fromJsonString(text)
        if (proj != null) {
          withContext(Dispatchers.IO) { repo.restoreCustomPngsFromProject(proj) }
          applyImportedToonProject(proj, stayOnRenderTab = stayOnRenderTab)
          return@launch
        }

        // 2. Check Lottie JSON
        val lottieMeta = repo.parseLottieMeta(text)
        if (lottieMeta != null) {
          applyLottieText(text, lottieMeta)
          return@launch
        }

        // 3. Check Three.js / GhibliEngine script (.js)
        if (lower.endsWith(".js") || text.contains("GhibliEngine") || text.contains("ToonAssets") || text.contains("THREE.")) {
          val title = displayName?.substringBeforeLast(".")?.ifBlank { "Imported Script" } ?: "Imported Script"
          repo.saveCurrentThreeJsScript(text)
          repo.saveSourceType(AnimationSourceType.THREEJS_SCRIPT)
          val updatedList = repo.saveScriptToLibrary(title, text, AnimationSourceType.THREEJS_SCRIPT)
          _uiState.update {
            val spec = syncKeyframesToDuration(it.sceneSpec.copy(title = title), 24)
            it.copy(
              sourceType = AnimationSourceType.THREEJS_SCRIPT,
              sceneSpec = spec,
              threeJsScript = text,
              savedProjects = updatedList,
              durationText = "24",
              isPreviewPlaying = false,
              toastMessage = "Imported Three.js script '$title'",
            )
          }
          runScene()
          return@launch
        }

        // 4. Check ToonSceneSpec JSON
        val spec = ToonSceneSpec.fromJsonString(text)
        if (spec != null) {
          repo.saveToonScene(spec)
          repo.saveSourceType(AnimationSourceType.THREEJS_2D)
          val updatedList = repo.saveScriptToLibrary(spec.title, spec.toJsonString(), AnimationSourceType.THREEJS_2D)
          _uiState.update {
            it.copy(
              sourceType = AnimationSourceType.THREEJS_2D,
              sceneSpec = spec,
              savedProjects = updatedList,
              durationText = spec.durationSec.toString(),
              timelineClips = buildTimelineFromSpec(spec, spec.durationSec, it.audioConfig.displayName.ifBlank { null }),
              isPreviewPlaying = false,
              toastMessage = "Imported scene '${spec.title}'",
            )
          }
          runScene()
          return@launch
        }

        showMessage("Format file tidak dikenali. Gunakan .toonproj, .js, Lottie .json, .png, atau audio.")
      } catch (e: Exception) {
        showMessage("Import failed: ${e.message}")
      }
    }
  }

  private fun applyImportedToonProject(proj: ToonProjectFile, stayOnRenderTab: Boolean = false) {
    val res = VideoResolution.entries.firstOrNull { it.name == proj.resolutionCode } ?: _uiState.value.resolution
    val fps = FpsOption.entries.firstOrNull { it.fps == proj.fps } ?: _uiState.value.fpsOption
    val lottieBg = LottieBgOption.entries.firstOrNull { it.hex.equals(proj.lottieBgHex, ignoreCase = true) } ?: _uiState.value.lottieBg
    val meta = if (proj.lottieJson.isNotBlank()) repo.parseLottieMeta(proj.lottieJson) else null
    val syncedSpec = syncKeyframesToDuration(proj.sceneSpec.copy(title = proj.title), proj.durationSec)

    repo.saveToonScene(syncedSpec)
    if (proj.threeJsScript.isNotBlank()) repo.saveCurrentThreeJsScript(proj.threeJsScript)
    if (proj.lottieJson.isNotBlank()) repo.saveCurrentLottie(proj.lottieJson)
    repo.saveSourceType(proj.engineMode)

    val savedCode = when (proj.engineMode) {
      AnimationSourceType.LOTTIE -> proj.lottieJson
      AnimationSourceType.THREEJS_SCRIPT -> proj.threeJsScript
      AnimationSourceType.THREEJS_2D -> syncedSpec.toJsonString()
    }
    val updatedProjects = repo.saveScriptToLibrary(proj.title, savedCode, proj.engineMode)

    val allAssets = repo.getAllAssets()
    engineHost.setCustomAssetsCatalogJson(repo.buildCustomCatalogJson(allAssets))

    _uiState.update {
      it.copy(
        bottomTab = if (stayOnRenderTab) BottomNavTab.EXPORT else BottomNavTab.CREATE,
        topTab = TopStudioTab.CREATE,
        sourceType = proj.engineMode,
        sceneSpec = syncedSpec,
        threeJsScript = proj.threeJsScript.ifBlank { it.threeJsScript },
        lottieJson = proj.lottieJson.ifBlank { it.lottieJson },
        lottieMeta = meta ?: it.lottieMeta,
        lottieBg = lottieBg,
        resolution = res,
        fpsOption = fps,
        assets = allAssets,
        savedProjects = updatedProjects,
        durationText = proj.durationSec.toString(),
        timelineClips = buildTimelineFromSpec(syncedSpec, proj.durationSec, it.audioConfig.displayName.ifBlank { null }),
        isPreviewPlaying = false,
        isCloudSaved = true,
        toastMessage = "Imported project '${proj.title}.toonproj'",
      )
    }
    runScene()
  }

  private fun applyLottieText(text: String, meta: LottieMeta) {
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
      val synced = syncKeyframesToDuration(it.sceneSpec, dur)
      it.copy(
        sourceType = AnimationSourceType.LOTTIE,
        lottieJson = text,
        lottieMeta = meta,
        sceneSpec = synced,
        assets = allAssets,
        durationText = dur.toString(),
        timelineClips = buildTimelineFromSpec(synced, dur, it.audioConfig.displayName.ifBlank { null }),
        isPreviewPlaying = false,
        toastMessage = "Lottie '${meta.name}' (${dur}s) loaded.",
      )
    }
    runScene()
  }

  fun importLottieFromUri(uri: Uri) {
    viewModelScope.launch {
      try {
        val text = withContext(Dispatchers.IO) { repo.readTextFromUri(uri) }
        val meta = repo.parseLottieMeta(text)
          ?: throw IllegalArgumentException("File JSON bukan animasi Lottie yang valid.")
        applyLottieText(text, meta)
      } catch (e: Exception) {
        showMessage("Failed to import Lottie: ${e.message}")
      }
    }
  }

  fun exportActiveJsonToUri(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        repo.writeTextToUri(uri, _uiState.value.activeRenderPayload)
        withContext(Dispatchers.Main) { showMessage("Scene/Script exported.") }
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
