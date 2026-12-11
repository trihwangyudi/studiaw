package com.example.render

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

enum class VideoResolution(
  val label: String,
  val shortLabel: String,
  val aspectLabel: String,
  val width: Int,
  val height: Int,
  val isLandscape: Boolean,
) {
  HD_720("1280×720 (HD 16:9)", "720p", "16:9", 1280, 720, true),
  FHD_1080("1920×1080 (Full HD 16:9)", "1080p", "16:9", 1920, 1080, true),
  SHORTS_720("720×1280 (Shorts 9:16)", "720p V", "9:16", 720, 1280, false),
  SHORTS_1080("1080×1920 (Full HD 9:16)", "1080p V", "9:16", 1080, 1920, false),
}

enum class FpsOption(val fps: Int, val label: String) {
  FPS_24(24, "24 FPS (Anime Classic)"),
  FPS_30(30, "30 FPS (Smooth)"),
  FPS_60(60, "60 FPS (Real-time Ultra)"),
}

enum class SsaaOption(val value: Float, val label: String) {
  FAST_1X(1.0f, "1.0x (Fast & Low RAM)"),
  SMOOTH_135X(1.35f, "1.35x (Crisp Anti-Alias)"),
}

enum class RenderMode(val code: String, val label: String) {
  OFFLINE_MP4("off", "Offline MP4 (Frame-by-Frame)"),
  REALTIME("rt", "Real-time (Canvas Capture)"),
}

enum class AnimationSourceType(val code: String, val label: String) {
  THREEJS_2D("THREEJS_2D", "Three.js Scene"),
  THREEJS_SCRIPT("THREEJS_SCRIPT", "Three.js Script (GhibliEngine)"),
  LOTTIE("LOTTIE", "Lottie (.json)"),
}

enum class LottieBgOption(val hex: String, val label: String) {
  DARK("#0B0A14", "Obsidian"),
  WHITE("#FFFFFF", "White"),
  CREAM("#F6F3EB", "Cream"),
}

data class LottieMeta(
  val name: String = "Lottie",
  val width: Int = 500,
  val height: Int = 500,
  val fps: Double = 30.0,
  val cycleSec: Double = 3.0,
)

enum class BatchSizeOption(val frames: Int, val label: String) {
  BALANCED_5000(5000, "5,000 frames/batch"),
  ULTRA_LOW_RAM_2500(2500, "2,500 frames/batch (Low RAM)"),
  OFF(0, "Single Batch"),
}

data class AudioBundleConfig(
  val uri: Uri? = null,
  val displayName: String = "",
  val durationMs: Long = 0L,
  val loopIfShorter: Boolean = true,
  val fadeOutEnd: Boolean = true,
  val syncPreviewAudio: Boolean = true,
  val isTtsGenerated: Boolean = false,
  val waveformBars: List<Float> = emptyList(),
)

enum class ToonStyle(val id: String, val label: String) {
  TOON("Toon", "Toon"),
  PAINTERLY("Painterly", "Painterly"),
  NEON("Neon", "Neon"),
  CHIBI("Chibi", "Chibi"),
}

enum class ToonMotion(val id: String, val label: String) {
  WALK_CYCLE("Walk Cycle", "Walk Cycle"),
  SPRINT_RUN("Sprint Run", "Sprint Run"),
  IDLE_BOUNCE("Idle Bounce", "Idle Bounce"),
  ACTION_LEAP("Action Leap", "Action Leap"),
  MYSTIC_FLOAT("Mystic Float", "Mystic Float"),
}

enum class ToonAssetCategory(val label: String) {
  CHARACTER("Characters"),
  BACKGROUND("Location Sets"),
  MOVING_PROP("Moving"),
  STATIC_PROP("Static"),
  EFFECT("Effects"),
  LOTTIE("Lottie"),
  AUDIO("Audio"),
}

data class ToonAssetItem(
  val id: String,
  val name: String,
  val category: ToonAssetCategory,
  val assetUrl: String = "",
  val drawableResName: String = "",
  val isStarter: Boolean = true,
  val isPngCutout: Boolean = false,
  val fxType: String = "",
  val lottieJson: String = "",
  val codeCallHint: String = "",
  val customSpecJson: String = "",
  val accentHex: String = "",
)

enum class TimelineTrackType(val label: String) {
  BACKGROUND("Background"),
  CHARACTER("Character"),
  EFFECTS("Effects"),
  AUDIO("Audio"),
}

data class TimelineClip(
  val id: String,
  val track: TimelineTrackType,
  val title: String,
  val startSec: Float,
  val endSec: Float,
  val assetId: String = "",
  val actionTag: String = "",
  val hasKeyframe: Boolean = false,
)

data class ToonNodeGraph(
  val parallaxDepth: Float = 0.65f,
  val cameraPanZoom: Float = 0.45f,
  val bounceAmplitude: Float = 0.72f,
  val particleDensity: Float = 0.60f,
  val outlineGlow: Float = 0.35f,
  val cameraFovDeg: Float = 42f,
  val enableVignette: Boolean = true,
  val enableSparkles: Boolean = true,
  val enableWindFx: Boolean = true,
  val cameraOrbit360: Boolean = false,
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("parallaxDepth", parallaxDepth.toDouble())
    put("cameraPanZoom", cameraPanZoom.toDouble())
    put("bounceAmplitude", bounceAmplitude.toDouble())
    put("particleDensity", particleDensity.toDouble())
    put("outlineGlow", outlineGlow.toDouble())
    put("cameraFovDeg", cameraFovDeg.toDouble())
    put("enableVignette", enableVignette)
    put("enableSparkles", enableSparkles)
    put("enableWindFx", enableWindFx)
    put("cameraOrbit360", cameraOrbit360)
  }

  companion object {
    fun fromJson(obj: JSONObject?): ToonNodeGraph {
      if (obj == null) return ToonNodeGraph()
      return ToonNodeGraph(
        parallaxDepth = obj.optDouble("parallaxDepth", 0.65).toFloat().coerceIn(0f, 1f),
        cameraPanZoom = obj.optDouble("cameraPanZoom", 0.45).toFloat().coerceIn(0f, 1f),
        bounceAmplitude = obj.optDouble("bounceAmplitude", 0.72).toFloat().coerceIn(0f, 1.5f),
        particleDensity = obj.optDouble("particleDensity", 0.60).toFloat().coerceIn(0f, 1f),
        outlineGlow = obj.optDouble("outlineGlow", 0.35).toFloat().coerceIn(0f, 1f),
        cameraFovDeg = obj.optDouble("cameraFovDeg", 42.0).toFloat().coerceIn(24f, 65f),
        enableVignette = obj.optBoolean("enableVignette", true),
        enableSparkles = obj.optBoolean("enableSparkles", true),
        enableWindFx = obj.optBoolean("enableWindFx", true),
        cameraOrbit360 = obj.optBoolean("cameraOrbit360", false),
      )
    }
  }
}

data class ToonSceneSpec(
  val title: String = "Forest Walk 2D",
  val prompt: String = "Cute black and silver fluffy creature walking on stone path in green forest, side view, soft daylight, 2D animation",
  val durationSec: Int = 8,
  val styleId: String = ToonStyle.TOON.id,
  val motionId: String = ToonMotion.WALK_CYCLE.id,
  val characterAssetId: String = "starter_creature_01",
  val characterUrl: String = "",
  val characterMode: String = "procedural",
  val backgroundAssetId: String = "starter_forest_bg",
  val backgroundUrl: String = "https://appassets.androidplatform.net/starter/forest_bg.jpg",
  val movingPropId: String = "",
  val staticPropId: String = "",
  val fxTypes: List<String> = listOf("sparkle", "wind"),
  val emotion: String = "happy",
  val cameraMode: String = "side_track",
  val speechLine: String = "",
  val keyframes: List<Float> = listOf(1.2f, 3.6f, 6.0f),
  val nodeGraph: ToonNodeGraph = ToonNodeGraph(),
) {
  fun toJsonString(): String {
    return JSONObject().apply {
      put("title", title)
      put("prompt", prompt)
      put("durationSec", durationSec)
      put("styleId", styleId)
      put("motionId", motionId)
      put("characterAssetId", characterAssetId)
      put("characterUrl", characterUrl)
      put("characterMode", characterMode)
      put("backgroundAssetId", backgroundAssetId)
      put("backgroundUrl", backgroundUrl)
      put("movingPropId", movingPropId)
      put("staticPropId", staticPropId)
      put("fxTypes", JSONArray(fxTypes))
      put("emotion", emotion)
      put("cameraMode", cameraMode)
      put("speechLine", speechLine)
      put("keyframes", JSONArray(keyframes.map { it.toDouble() }))
      put("nodeGraph", nodeGraph.toJson())
    }.toString()
  }

  companion object {
    const val MAX_PROMPT_LENGTH = 3000

    fun fromJsonString(raw: String): ToonSceneSpec? {
      return try {
        val obj = JSONObject(raw)
        val fxArr = obj.optJSONArray("fxTypes")
        val fx = buildList {
          if (fxArr != null) {
            for (i in 0 until fxArr.length()) {
              val s = fxArr.optString(i)
              if (s.isNotBlank()) add(s)
            }
          }
        }.ifEmpty { listOf("sparkle") }

        val kfArr = obj.optJSONArray("keyframes")
        val kfs = buildList {
          if (kfArr != null) {
            for (i in 0 until kfArr.length()) {
              add(kfArr.optDouble(i, 1.0).toFloat())
            }
          }
        }.ifEmpty { listOf(1.2f, 3.6f, 6.0f) }

        ToonSceneSpec(
          title = obj.optString("title", "Forest Walk 2D"),
          prompt = obj.optString("prompt", ""),
          durationSec = obj.optInt("durationSec", 8).coerceIn(3, 180),
          styleId = obj.optString("styleId", ToonStyle.TOON.id),
          motionId = obj.optString("motionId", ToonMotion.WALK_CYCLE.id),
          characterAssetId = obj.optString("characterAssetId", "starter_creature_01"),
          characterUrl = obj.optString("characterUrl", ""),
          characterMode = obj.optString("characterMode", "procedural"),
          backgroundAssetId = obj.optString("backgroundAssetId", "starter_forest_bg"),
          backgroundUrl = obj.optString("backgroundUrl", "https://appassets.androidplatform.net/starter/forest_bg.jpg"),
          movingPropId = obj.optString("movingPropId", ""),
          staticPropId = obj.optString("staticPropId", ""),
          fxTypes = fx,
          emotion = obj.optString("emotion", "happy"),
          cameraMode = obj.optString("cameraMode", "side_track"),
          speechLine = obj.optString("speechLine", ""),
          keyframes = kfs,
          nodeGraph = ToonNodeGraph.fromJson(obj.optJSONObject("nodeGraph")),
        )
      } catch (_: Exception) {
        null
      }
    }
  }
}

/**
 * Portable ToonForge Studio Project File (.toonproj)
 * Stores project title, active engine mode, scene spec, custom GhibliEngine Three.js script,
 * Lottie JSON, render configuration, and embedded custom PNG sprite assets.
 */
data class ToonProjectFile(
  val format: String = PROJECT_FORMAT_VERSION,
  val title: String,
  val engineMode: AnimationSourceType = AnimationSourceType.THREEJS_2D,
  val updatedAt: Long = System.currentTimeMillis(),
  val durationSec: Int = 8,
  val resolutionCode: String = VideoResolution.FHD_1080.name,
  val fps: Int = 60,
  val lottieBgHex: String = LottieBgOption.DARK.hex,
  val sceneSpec: ToonSceneSpec = ToonSceneSpec(),
  val threeJsScript: String = "",
  val lottieJson: String = "",
  val customPngAssetsBase64: Map<String, String> = emptyMap(),
  val customAssetCatalogJson: String = "",
) {
  fun toJsonString(): String {
    val assetsObj = JSONObject()
    customPngAssetsBase64.forEach { (k, v) -> assetsObj.put(k, v) }
    return JSONObject().apply {
      put("format", format)
      put("title", title)
      put("engineMode", engineMode.code)
      put("updatedAt", updatedAt)
      put("durationSec", durationSec)
      put("resolutionCode", resolutionCode)
      put("fps", fps)
      put("lottieBgHex", lottieBgHex)
      put("sceneSpec", JSONObject(sceneSpec.toJsonString()))
      put("threeJsScript", threeJsScript)
      put("lottieJson", lottieJson)
      put("customPngAssetsBase64", assetsObj)
      put("customAssetCatalogJson", customAssetCatalogJson)
    }.toString(2)
  }

  companion object {
    const val PROJECT_EXTENSION = ".toonproj"
    const val PROJECT_FORMAT_VERSION = "toonforge-project/v1"

    fun fromJsonString(raw: String): ToonProjectFile? {
      return try {
        val obj = JSONObject(raw)
        if (!obj.has("format") && !obj.has("sceneSpec")) return null
        val modeCode = obj.optString("engineMode", AnimationSourceType.THREEJS_2D.code)
        val engine = AnimationSourceType.entries.firstOrNull { it.code == modeCode }
          ?: AnimationSourceType.THREEJS_2D
        val specObj = obj.optJSONObject("sceneSpec")
        val spec = specObj?.let { ToonSceneSpec.fromJsonString(it.toString()) } ?: ToonSceneSpec(
          title = obj.optString("title", "Imported Project"),
        )
        val assetsMap = mutableMapOf<String, String>()
        val assetsObj = obj.optJSONObject("customPngAssetsBase64")
        if (assetsObj != null) {
          val keys = assetsObj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            assetsMap[k] = assetsObj.optString(k, "")
          }
        }
        ToonProjectFile(
          format = obj.optString("format", PROJECT_FORMAT_VERSION),
          title = obj.optString("title", spec.title).ifBlank { "Imported Project" },
          engineMode = engine,
          updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
          durationSec = obj.optInt("durationSec", spec.durationSec).coerceIn(3, 180),
          resolutionCode = obj.optString("resolutionCode", VideoResolution.FHD_1080.name),
          fps = obj.optInt("fps", 60),
          lottieBgHex = obj.optString("lottieBgHex", LottieBgOption.DARK.hex),
          sceneSpec = spec,
          threeJsScript = obj.optString("threeJsScript", ""),
          lottieJson = obj.optString("lottieJson", ""),
          customPngAssetsBase64 = assetsMap,
          customAssetCatalogJson = obj.optString("customAssetCatalogJson", ""),
        )
      } catch (_: Exception) {
        null
      }
    }
  }
}

data class SavedScript(
  val id: String,
  val title: String,
  val code: String,
  val updatedAt: Long,
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS_2D,
)

sealed interface RenderPhase {
  data object Idle : RenderPhase

  data class Preparing(val message: String = "Preparing WebGL/Lottie render engine…") : RenderPhase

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

  data class SavingOutput(val message: String = "Saving MP4 to Gallery…") : RenderPhase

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
