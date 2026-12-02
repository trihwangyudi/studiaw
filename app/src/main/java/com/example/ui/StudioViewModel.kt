package com.example.ui

import android.app.Application
import android.net.Uri
import android.widget.FrameLayout
import androidx.lifecycle.AndroidViewModel
import com.example.render.AnimationSourceType
import com.example.render.AudioBundleConfig
import com.example.render.AudioPreviewPlayer
import com.example.render.BatchSizeOption
import com.example.render.EngineHost
import com.example.render.FpsOption
import com.example.render.LottieBgOption
import com.example.render.LottieMeta
import com.example.render.RenderForegroundService
import com.example.render.RenderMode
import com.example.render.RenderPhase
import com.example.render.SavedScript
import com.example.render.ScriptRepository
import com.example.render.SsaaOption
import com.example.render.VideoResolution
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.ceil
import kotlin.math.roundToInt

data class StudioUiState(
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS,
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
    get() = if (sourceType == AnimationSourceType.LOTTIE) lottieJson else code
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val repo = ScriptRepository(appContext)
  private val engineHost = EngineHost.get(appContext)
  private val audioPreview = AudioPreviewPlayer(appContext)

  private val initialLottie = repo.loadCurrentLottie()
  private val _uiState = MutableStateFlow(
    StudioUiState(
      sourceType = repo.loadSourceType(),
      code = repo.loadCurrentCode(),
      lottieJson = initialLottie,
      lottieMeta = repo.parseLottieMeta(initialLottie),
      customExtensionCode = repo.loadCustomExtension(),
      savedScripts = repo.getSavedScripts(),
    )
  )
  val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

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
      code = s.activeContent,
      extCode = s.customExtensionCode,
      lottieBgHex = s.lottieBgOption.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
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
    if (_uiState.value.sourceType == AnimationSourceType.LOTTIE) {
      val meta = repo.parseLottieMeta(newText)
      _uiState.update { it.copy(lottieJson = newText, lottieMeta = meta) }
      repo.saveCurrentLottie(newText)
    } else {
      _uiState.update { it.copy(code = newText) }
      repo.saveCurrentCode(newText)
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
    if (s.sourceType == AnimationSourceType.LOTTIE) {
      repo.saveCurrentLottie(s.lottieJson)
    } else {
      repo.saveCurrentCode(s.code)
    }
    engineHost.runScene(
      sourceType = s.sourceType,
      code = s.activeContent,
      extCode = s.customExtensionCode,
      lottieBgHex = s.lottieBgOption.hex,
      width = s.resolution.width,
      height = s.resolution.height,
      ssaa = s.ssaaOption.value,
      durationSec = s.durationSec,
      fps = s.fpsOption.fps,
    )
  }

  fun togglePreview() {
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
    if (_uiState.value.isPreviewPlaying) {
      _uiState.update { it.copy(isPreviewPlaying = false) }
      engineHost.setPlaying(false, _uiState.value.durationSec, _uiState.value.fpsOption.fps)
      audioPreview.stop()
    }
  }

  fun resetToDefaultScene() {
    if (_uiState.value.sourceType == AnimationSourceType.LOTTIE) {
      val defLottie = repo.loadDefaultLottie()
      updateCode(defLottie)
      runScene()
      showMessage("Contoh Lottie bawaan dimuat.")
    } else {
      val defCode = repo.loadDefaultScene()
      updateCode(defCode)
      runScene()
      showMessage("Adegan default Three.js dimuat.")
    }
  }

  fun importScriptFromUri(uri: Uri) {
    try {
      val text = repo.readTextFromUri(uri)
      _uiState.update { it.copy(sourceType = AnimationSourceType.THREEJS, code = text) }
      repo.saveSourceType(AnimationSourceType.THREEJS)
      repo.saveCurrentCode(text)
      runScene()
      showMessage("Skrip Three.js (.js) berhasil diimpor dan dijalankan.")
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
      val label = if (_uiState.value.sourceType == AnimationSourceType.LOTTIE) "Lottie .json" else "Skrip .js"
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
    if (item.sourceType == AnimationSourceType.LOTTIE) {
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
    } else {
      _uiState.update { it.copy(sourceType = AnimationSourceType.THREEJS, code = item.code) }
      repo.saveSourceType(AnimationSourceType.THREEJS)
      repo.saveCurrentCode(item.code)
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
    if (s.sourceType == AnimationSourceType.LOTTIE) {
      repo.saveCurrentLottie(s.lottieJson)
    } else {
      repo.saveCurrentCode(s.code)
    }
    RenderForegroundService.startRender(
      context = appContext,
      sourceType = s.sourceType,
      code = s.activeContent,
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

  fun showMessage(msg: String) {
    _uiState.update { it.copy(toastMessage = msg) }
  }

  fun clearMessage() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  override fun onCleared() {
    audioPreview.stop()
    super.onCleared()
  }
}
