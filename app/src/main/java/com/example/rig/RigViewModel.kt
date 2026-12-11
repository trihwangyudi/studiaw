package com.example.rig

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.FrameLayout
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.render.PreviewTelemetry
import com.example.render.ScriptRepository
import com.example.render.VideoAudioMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class RigViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application
  private val engineHost = RigEngineHost.get(application)
  private val repo = ScriptRepository(application)

  private val _uiState = MutableStateFlow(RigUiState())
  val uiState: StateFlow<RigUiState> = _uiState.asStateFlow()

  val engineReady: StateFlow<Boolean> = engineHost.engineReady
  val telemetry: StateFlow<PreviewTelemetry> = engineHost.telemetry

  private var lastSourceCharacterBytes: ByteArray? = null
  private var lastSourceCharacterName: String = "Hero Anime"

  init {
    engineHost.renderCallbacks = object : RigEngineHost.RenderCallbacks {
      override fun onProgress(progress: Float, frame: Int, total: Int) {
        _uiState.update {
          it.copy(
            renderState = RigRenderState.Rendering(
              progress = progress,
              frame = frame,
              totalFrames = total,
              status = "Merender frame $frame / $total (${(progress * 100).toInt()}%)…",
            ),
          )
        }
      }

      override fun onBatchesReady(batchFiles: List<File>, ext: String) {
        val dur = _uiState.value.renderDurationSec
        val fps = _uiState.value.renderFps
        _uiState.update {
          it.copy(renderState = RigRenderState.Finalizing("Menyusun file video $ext…"))
        }
        viewModelScope.launch(Dispatchers.IO) {
          runCatching {
            VideoAudioMuxer.finalizeAndExport(
              context = app,
              rawVideoBatches = batchFiles,
              rawExt = ext,
              audioConfig = null,
              targetDurationSec = dur,
              width = 720,
              height = 960,
              fps = fps,
              onStatus = { _, msg ->
                _uiState.update { st -> st.copy(renderState = RigRenderState.Finalizing(msg)) }
              },
            )
          }.onSuccess { result ->
            batchFiles.forEach { runCatching { it.delete() } }
            _uiState.update {
              it.copy(
                renderState = RigRenderState.Completed(
                  uri = result.uri,
                  fileName = result.fileName,
                  sizeBytes = result.sizeBytes,
                  locationLabel = result.locationLabel,
                ),
                toastMessage = "Render selesai: ${result.fileName}",
              )
            }
          }.onFailure { err ->
            batchFiles.forEach { runCatching { it.delete() } }
            _uiState.update {
              it.copy(
                renderState = RigRenderState.Error(err.message ?: "Gagal menyimpan video hasil render."),
              )
            }
          }
        }
      }

      override fun onError(message: String) {
        _uiState.update { it.copy(renderState = RigRenderState.Error(message)) }
      }

      override fun onCancelled() {
        _uiState.update {
          it.copy(renderState = RigRenderState.Idle, toastMessage = "Render dibatalkan.")
        }
      }
    }

    viewModelScope.launch {
      engineHost.boneEvents.collect { ev ->
        _uiState.update { cur ->
          val nextBones = if (ev.positionChanged) {
            cur.config.bones + (ev.boneId to RigBonePoint(ev.boneId, ev.u, ev.v))
          } else {
            cur.config.bones
          }
          cur.copy(
            config = cur.config.copy(
              selectedBone = ev.boneId,
              bones = nextBones,
            ),
          )
        }
      }
    }

    loadStarterHeroPreset()
  }

  fun attachPreviewContainer(container: FrameLayout, activityContext: Context) {
    engineHost.attachPreviewContainer(container, activityContext)
  }

  fun onActivityStart(activityContext: Context) {
    engineHost.onActivityForegrounded(activityContext)
  }

  fun onActivityStop() {
    engineHost.onActivityBackgrounded()
  }

  fun loadStarterHeroPreset() {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true, statusMessage = "Menyiapkan Hero SVG…") }
      runCatching {
        val svgBytes = withContext(Dispatchers.IO) {
          app.assets.open("engine/starter_rig_hero.svg").use { it.readBytes() }
        }
        val pngBytes = engineHost.rasterizeSvgToPng(
          ScriptRepository.prepareSvgWithExplicitSize(svgBytes),
          maxDim = 1024,
        )
        processAndApplyCharacterBytes(
          rawImageBytes = pngBytes,
          name = "Hero Anime",
          cutoutMode = CutoutMode.TRANSPARENT_AS_IS,
          threshold = _uiState.value.config.cutoutThreshold,
          autoDetectBones = true,
        )
      }.onFailure { err ->
        _uiState.update {
          it.copy(isProcessingImage = false, toastMessage = "Gagal memuat starter rig: ${err.message}")
        }
      }
    }
  }

  fun loadStarterMascotPreset() {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true, statusMessage = "Auto-cutout Maskot…") }
      runCatching {
        val jpgBytes = withContext(Dispatchers.IO) {
          app.resources.openRawResource(R.drawable.img_mascot_creature_1796972703706).use { it.readBytes() }
        }
        processAndApplyCharacterBytes(
          rawImageBytes = jpgBytes,
          name = "Maskot Serigala",
          cutoutMode = CutoutMode.AUTO_BORDER,
          threshold = 42,
          autoDetectBones = true,
        )
      }.onFailure { err ->
        _uiState.update {
          it.copy(isProcessingImage = false, toastMessage = "Gagal memuat maskot: ${err.message}")
        }
      }
    }
  }

  fun importCharacterFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true, statusMessage = "Menghapus latar & merigging…") }
      runCatching {
        val (initialBytes, rawName) = withContext(Dispatchers.IO) {
          repo.readBytesAndNameFromUri(uri)
        }
        val cleanName = (rawName ?: "Karakter").substringBeforeLast('.').take(18).ifBlank { "Karakter" }
        val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull()
        val isSvg = ScriptRepository.isSvgFile(initialBytes, rawName, mime)
        val decodedBytes = if (isSvg) {
          engineHost.rasterizeSvgToPng(
            ScriptRepository.prepareSvgWithExplicitSize(initialBytes),
            maxDim = 1024,
          )
        } else {
          initialBytes
        }

        val mode = if (isSvg) CutoutMode.TRANSPARENT_AS_IS else CutoutMode.AUTO_BORDER
        processAndApplyCharacterBytes(
          rawImageBytes = decodedBytes,
          name = cleanName,
          cutoutMode = mode,
          threshold = _uiState.value.config.cutoutThreshold,
          autoDetectBones = true,
        )
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isProcessingImage = false,
            statusMessage = "Gagal impor gambar",
            toastMessage = err.message ?: "Format gambar tidak didukung.",
          )
        }
      }
    }
  }

  fun importBackdropFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true, statusMessage = "Memuat latar…") }
      runCatching {
        val (initialBytes, rawName) = withContext(Dispatchers.IO) {
          repo.readBytesAndNameFromUri(uri)
        }
        val mime = runCatching { app.contentResolver.getType(uri) }.getOrNull()
        val bytes = if (ScriptRepository.isSvgFile(initialBytes, rawName, mime)) {
          engineHost.rasterizeSvgToPng(ScriptRepository.prepareSvgWithExplicitSize(initialBytes), 1280)
        } else {
          initialBytes
        }
        val outFile = withContext(Dispatchers.IO) {
          val bmp = decodeScaledBitmap(bytes, 1280)
          val file = File(engineHost.rigAssetsDir, "active_backdrop.png")
          file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 92, it) }
          bmp.recycle()
          file
        }
        val url = "https://appassets.androidplatform.net/rig_assets/${outFile.name}?v=${System.currentTimeMillis()}"
        updateConfig {
          it.copy(backdropMode = RigBackdropMode.CUSTOM_IMAGE, backdropUrl = url)
        }
        _uiState.update {
          it.copy(
            isProcessingImage = false,
            statusMessage = "Latar terpasang",
            toastMessage = "Gambar latar terpasang di belakang karakter.",
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(isProcessingImage = false, toastMessage = "Gagal impor latar: ${err.message}")
        }
      }
    }
  }

  fun reprocessCutout(mode: CutoutMode, threshold: Int) {
    val bytes = lastSourceCharacterBytes ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true) }
      runCatching {
        processAndApplyCharacterBytes(
          rawImageBytes = bytes,
          name = lastSourceCharacterName,
          cutoutMode = mode,
          threshold = threshold,
          autoDetectBones = false,
        )
      }.onFailure { err ->
        _uiState.update { it.copy(isProcessingImage = false, toastMessage = err.message) }
      }
    }
  }

  fun autoDetectBonesFromActiveCharacter() {
    val bytes = lastSourceCharacterBytes ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isProcessingImage = true) }
      runCatching {
        processAndApplyCharacterBytes(
          rawImageBytes = bytes,
          name = lastSourceCharacterName,
          cutoutMode = _uiState.value.config.cutoutMode,
          threshold = _uiState.value.config.cutoutThreshold,
          autoDetectBones = true,
        )
        _uiState.update { it.copy(toastMessage = "Tulang otomatis diselaraskan ke siluet.") }
      }.onFailure { err ->
        _uiState.update { it.copy(isProcessingImage = false, toastMessage = err.message) }
      }
    }
  }

  fun exportCutoutPngToUri(destUri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val srcFile = File(engineHost.rigAssetsDir, "active_character.png")
      if (!srcFile.exists()) {
        showToast("Belum ada gambar karakter aktif.")
        return@launch
      }
      runCatching {
        app.contentResolver.openOutputStream(destUri)?.use { out ->
          srcFile.inputStream().use { inp -> inp.copyTo(out) }
        } ?: throw IllegalStateException("Tidak dapat menulis PNG.")
      }.onSuccess {
        showToast("PNG tanpa latar berhasil diekspor!")
      }.onFailure { err ->
        showToast("Gagal ekspor PNG: ${err.message}")
      }
    }
  }

  fun startRenderVideo() {
    val st = _uiState.value
    if (st.renderState is RigRenderState.Rendering || st.renderState is RigRenderState.Finalizing) return
    _uiState.update {
      it.copy(
        activeSection = RigControlSection.RENDER,
        renderState = RigRenderState.Rendering(0f, 0, st.renderDurationSec * st.renderFps, "Menyiapkan render…"),
      )
    }
    engineHost.startRigRender(
      width = 720,
      height = 960,
      fps = st.renderFps,
      durationSec = st.renderDurationSec,
      includeBones = st.includeBonesInRender,
    )
  }

  fun cancelRenderVideo() {
    engineHost.cancelRigRender()
  }

  fun dismissRenderResult() {
    _uiState.update { it.copy(renderState = RigRenderState.Idle) }
  }

  fun saveVideoToUri(srcUri: Uri, destUri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        app.contentResolver.openInputStream(srcUri)?.use { inp ->
          app.contentResolver.openOutputStream(destUri)?.use { out ->
            inp.copyTo(out)
          } ?: throw IllegalStateException("Gagal membuka tujuan.")
        } ?: throw IllegalStateException("File hasil render tidak ditemukan.")
      }.onSuccess {
        showToast("Video berhasil disimpan.")
      }.onFailure { err ->
        showToast("Gagal menyimpan video: ${err.message}")
      }
    }
  }

  fun setRenderDuration(sec: Int) {
    _uiState.update { it.copy(renderDurationSec = sec.coerceIn(2, 20)) }
  }

  fun setRenderFps(fps: Int) {
    _uiState.update { it.copy(renderFps = fps) }
  }

  fun toggleIncludeBonesInRender() {
    _uiState.update { it.copy(includeBonesInRender = !it.includeBonesInRender) }
  }

  private suspend fun processAndApplyCharacterBytes(
    rawImageBytes: ByteArray,
    name: String,
    cutoutMode: CutoutMode,
    threshold: Int,
    autoDetectBones: Boolean,
  ) {
    lastSourceCharacterBytes = rawImageBytes
    lastSourceCharacterName = name

    val (outFile, width, height, result) = withContext(Dispatchers.Default) {
      val bmp = decodeScaledBitmap(rawImageBytes, 1024)
      val cutout = BitmapCutoutProcessor.processCharacterBitmap(bmp, cutoutMode, threshold)
      bmp.recycle()

      val file = File(engineHost.rigAssetsDir, "active_character.png")
      val baos = ByteArrayOutputStream()
      cutout.bitmap.compress(Bitmap.CompressFormat.PNG, 95, baos)
      file.writeBytes(baos.toByteArray())
      val w = cutout.bitmap.width
      val h = cutout.bitmap.height
      cutout.bitmap.recycle()

      Quadruple(file, w, h, cutout)
    }

    val effectiveMode = if (result.hadExistingAlpha && cutoutMode == CutoutMode.AUTO_BORDER) {
      CutoutMode.TRANSPARENT_AS_IS
    } else {
      cutoutMode
    }

    val url = "https://appassets.androidplatform.net/rig_assets/${outFile.name}?v=${System.currentTimeMillis()}"
    val status = when {
      result.hadExistingAlpha -> "$name • Transparan"
      result.removedBackgroundPixels > 0 -> "$name • Cutout OK"
      else -> "$name • Utuh"
    }

    _uiState.update { cur ->
      val nextCfg = cur.config.copy(
        characterName = name,
        characterUrl = url,
        imageWidth = width,
        imageHeight = height,
        cutoutMode = effectiveMode,
        cutoutThreshold = threshold,
        hasAlphaDetected = result.hadExistingAlpha,
        bones = if (autoDetectBones) result.estimatedBones else cur.config.bones,
      )
      engineHost.applyConfig(nextCfg)
      cur.copy(
        config = nextCfg,
        isProcessingImage = false,
        statusMessage = status,
      )
    }
  }

  private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw IllegalStateException("File gambar tidak valid.")
    }
    var sample = 1
    while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
      sample *= 2
    }
    val opts = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
      ?: throw IllegalStateException("Gagal decode bitmap.")
    val maxSide = maxOf(decoded.width, decoded.height)
    return if (maxSide > maxDim) {
      val ratio = maxDim.toFloat() / maxSide.toFloat()
      val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
      val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
      Bitmap.createScaledBitmap(decoded, w, h, true).also {
        if (it !== decoded) decoded.recycle()
      }
    } else {
      decoded
    }
  }

  fun selectSection(section: RigControlSection) {
    val enterEditPins = section == RigControlSection.BONES
    _uiState.update { cur ->
      val nextCfg = cur.config.copy(
        editPinsMode = enterEditPins,
        showBones = if (enterEditPins) true else cur.config.showBones,
      )
      engineHost.applyConfig(nextCfg)
      cur.copy(
        activeSection = section,
        config = nextCfg,
      )
    }
  }

  fun togglePlay() {
    val next = !_uiState.value.isPlaying
    _uiState.update { it.copy(isPlaying = next) }
    engineHost.setPlaying(next)
  }

  fun toggleShowBones() {
    updateConfig { it.copy(showBones = !it.showBones) }
  }

  fun toggleEditPinsMode() {
    updateConfig { cfg ->
      val next = !cfg.editPinsMode
      cfg.copy(
        editPinsMode = next,
        showBones = if (next) true else cfg.showBones,
      )
    }
  }

  fun selectMotion(motion: RigMotionPreset) {
    updateConfig {
      val autoExpression = when (motion) {
        RigMotionPreset.CERIA -> if (it.expression == RigExpressionOverlay.NONE) RigExpressionOverlay.SPARKLE else it.expression
        RigMotionPreset.SEDIH -> if (it.expression == RigExpressionOverlay.NONE || it.expression == RigExpressionOverlay.SPARKLE) RigExpressionOverlay.SWEAT_DROP else it.expression
        else -> it.expression
      }
      it.copy(motion = motion, expression = autoExpression, editPinsMode = false)
    }
    if (!_uiState.value.isPlaying) togglePlay()
  }

  fun selectExpression(exp: RigExpressionOverlay) {
    updateConfig { it.copy(expression = exp, editPinsMode = false) }
  }

  fun selectBackdrop(mode: RigBackdropMode) {
    updateConfig { it.copy(backdropMode = mode) }
  }

  fun updateTuning(transform: (RigTuningParams) -> RigTuningParams) {
    updateConfig { it.copy(tuning = transform(it.tuning)) }
  }

  fun selectBone(bone: RigBoneId) {
    updateConfig { it.copy(selectedBone = bone, showBones = true) }
  }

  fun updateSelectedBonePosition(u: Float, v: Float) {
    updateConfig { cfg ->
      val b = cfg.selectedBone
      val pt = RigBonePoint(b, u.coerceIn(0.03f, 0.97f), v.coerceIn(0.03f, 0.97f))
      cfg.copy(bones = cfg.bones + (b to pt))
    }
  }

  fun resetBonesToDefault() {
    updateConfig { it.copy(bones = RigCharacterConfig.defaultBonesMap()) }
    showToast("Posisi tulang dikembalikan ke default.")
  }

  fun clearToast() {
    _uiState.update { it.copy(toastMessage = null) }
  }

  private fun showToast(msg: String) {
    _uiState.update { it.copy(toastMessage = msg) }
  }

  private fun updateConfig(transform: (RigCharacterConfig) -> RigCharacterConfig) {
    _uiState.update { cur ->
      val next = transform(cur.config)
      engineHost.applyConfig(next)
      cur.copy(config = next)
    }
  }

  private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
