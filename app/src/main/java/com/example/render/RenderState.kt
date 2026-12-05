package com.example.render

import android.net.Uri

enum class VideoResolution(
  val label: String,
  val shortLabel: String,
  val width: Int,
  val height: Int,
  val isLandscape: Boolean,
) {
  HD_720("1280×720 (HD 16:9)", "720p", 1280, 720, true),
  FHD_1080("1920×1080 (Full HD 16:9)", "1080p", 1920, 1080, true),
  SHORTS_720("720×1280 (Shorts 9:16)", "720p Vert", 720, 1280, false),
  SHORTS_1080("1080×1920 (Full HD 9:16)", "1080p Vert", 1080, 1920, false),
}

enum class FpsOption(val fps: Int, val label: String) {
  FPS_24(24, "24 FPS (Anime Klasik)"),
  FPS_30(30, "30 FPS (Mulus)"),
  FPS_60(60, "60 FPS (Ultra Mulus)"),
}

enum class SsaaOption(val value: Float, val label: String) {
  FAST_1X(1.0f, "1.0x (Cepat & Hemat RAM)"),
  SMOOTH_135X(1.35f, "1.35x (Halus 2.5D + DOF)"),
}

enum class RenderMode(val code: String, val label: String) {
  OFFLINE_MP4("off", "Offline MP4 (Frame demi frame)"),
  REALTIME("rt", "Real-time (Rekam kanvas)"),
}

enum class AnimationSourceType(val code: String, val label: String) {
  GODOT_2D("GODOT_2D", "Godot 4 (Resmi)"),
  THREEJS("THREEJS", "Three.js (.js)"),
  LOTTIE("LOTTIE", "Lottie (.json)"),
}

enum class GodotContentKind {
  GDSCRIPT,
  TSCN,
  PCK,
}

enum class LottieBgOption(val hex: String, val label: String) {
  WHITE("#FFFFFF", "Putih"),
  DARK("#0D0F0E", "Gelap"),
  CREAM("#F6F3EB", "Krem"),
}

data class LottieMeta(
  val name: String = "Lottie",
  val width: Int = 500,
  val height: Int = 500,
  val fps: Double = 30.0,
  val cycleSec: Double = 3.0,
)

enum class BatchSizeOption(val frames: Int, val label: String) {
  BALANCED_5000(5000, "5.000 frame/batch (Standar)"),
  ULTRA_LOW_RAM_2500(2500, "2.500 frame/batch (Hemat RAM)"),
  OFF(0, "Tanpa Batch (1 file)"),
}

data class AudioBundleConfig(
  val uri: Uri? = null,
  val displayName: String = "",
  val durationMs: Long = 0L,
  val loopIfShorter: Boolean = true,
  val fadeOutEnd: Boolean = true,
  val syncPreviewAudio: Boolean = true,
  val isTtsGenerated: Boolean = false,
)

data class SavedScript(
  val id: String,
  val title: String,
  val code: String,
  val updatedAt: Long,
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS,
)

sealed interface RenderPhase {
  data object Idle : RenderPhase

  data class Preparing(val message: String = "Menyiapkan mesin render…") : RenderPhase

  data class RenderingFrames(
    val progress: Float,
    val currentFrame: Int,
    val totalFrames: Int,
    val etaSeconds: Int,
    val currentBatch: Int = 1,
    val totalBatches: Int = 1,
  ) : RenderPhase

  data class MuxingAudio(
    val progress: Float,
    val message: String,
  ) : RenderPhase

  data class SavingOutput(val message: String = "Menyimpan MP4 ke Galeri…") : RenderPhase

  data class Completed(
    val outputUri: Uri,
    val fileName: String,
    val fileSizeBytes: Long,
    val hasAudio: Boolean,
    val locationLabel: String,
  ) : RenderPhase

  data object Cancelled : RenderPhase

  data class Error(val message: String) : RenderPhase
}
