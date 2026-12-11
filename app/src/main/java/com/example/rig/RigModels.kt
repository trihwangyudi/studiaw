package com.example.rig

import org.json.JSONArray
import org.json.JSONObject

enum class RigMotionPreset(val id: String, val label: String) {
  BERGOYANG("bergoyang", "Bergoyang"),
  JALAN("jalan", "Jalan"),
  LARI("lari", "Lari"),
  LOMPAT("lompat", "Lompat"),
  CERIA("ceria", "Ceria"),
  SEDIH("sedih", "Sedih"),
}

enum class RigExpressionOverlay(val id: String, val label: String) {
  NONE("none", "Asli"),
  SPARKLE("sparkle", "Kilau Ceria"),
  SWEAT_DROP("sweat_drop", "Keringat / Sedih"),
  ANGRY_VEIN("angry_vein", "Kesal / Marah"),
  MUSIC_NOTES("music_notes", "Nada Musik"),
  HEART("heart", "Suka / Hati"),
}

enum class CutoutMode(val id: String, val label: String, val subtitle: String) {
  AUTO_BORDER("auto_border", "Auto Hapus Latar", "Hapus latar tepi & sekitar tokoh"),
  CHROMA_GLOBAL("chroma_global", "Hapus Latar Polos (+Sela)", "Hapus semua latar warna senada termasuk sela tangan/kaki"),
  TRANSPARENT_AS_IS("transparent", "PNG / SVG Asli", "Pertahankan transparansi bawaan file"),
  FULL_IMAGE("full_image", "Utuh Tanpa Potong", "Tampilkan seluruh gambar persegi apa adanya"),
}

enum class RigBackdropMode(val id: String, val label: String, val hex: String) {
  STUDIO_GRID("studio_grid", "Grid Rig", "#101222"),
  DARK_STAGE("dark_stage", "Gelap", "#0B0A14"),
  LIGHT_PAPER("light_paper", "Putih", "#F4F5F8"),
  GREEN_SCREEN("green_screen", "Green Screen", "#16A34A"),
  CUSTOM_IMAGE("custom_image", "Gambar Latar", "#101222"),
}

enum class RigBoneId(val id: String, val label: String, val defaultU: Float, val defaultV: Float) {
  HEAD("head", "Kepala", 0.50f, 0.80f),
  CHEST("chest", "Dada", 0.50f, 0.58f),
  HIP("hip", "Pinggul", 0.50f, 0.42f),
  SHOULDER_L("shoulderL", "Bahu Kiri", 0.36f, 0.62f),
  HAND_L("handL", "Tangan Kiri", 0.24f, 0.44f),
  SHOULDER_R("shoulderR", "Bahu Kanan", 0.64f, 0.62f),
  HAND_R("handR", "Tangan Kanan", 0.76f, 0.44f),
  KNEE_L("kneeL", "Lutut Kiri", 0.42f, 0.25f),
  FOOT_L("footL", "Kaki Kiri", 0.41f, 0.08f),
  KNEE_R("kneeR", "Lutut Kanan", 0.58f, 0.25f),
  FOOT_R("footR", "Kaki Kanan", 0.59f, 0.08f);

  companion object {
    fun fromId(id: String): RigBoneId? = entries.firstOrNull { it.id == id }
  }
}

data class RigBonePoint(
  val bone: RigBoneId,
  val u: Float,
  val v: Float,
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", bone.id)
    put("u", u.coerceIn(0.02f, 0.98f).toDouble())
    put("v", v.coerceIn(0.02f, 0.98f).toDouble())
  }
}

data class RigTuningParams(
  val speed: Float = 1.0f,
  val breathAmp: Float = 0.85f,
  val headAmp: Float = 0.90f,
  val armAmp: Float = 0.90f,
  val legAmp: Float = 0.90f,
  val meshFlexibility: Float = 0.82f,
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("speed", speed.toDouble())
    put("breathAmp", breathAmp.toDouble())
    put("headAmp", headAmp.toDouble())
    put("armAmp", armAmp.toDouble())
    put("legAmp", legAmp.toDouble())
    put("meshFlexibility", meshFlexibility.toDouble())
  }
}

data class RigCharacterConfig(
  val characterName: String = "Hero Anime",
  val characterUrl: String = "",
  val backdropUrl: String = "",
  val imageWidth: Int = 512,
  val imageHeight: Int = 768,
  val cutoutMode: CutoutMode = CutoutMode.AUTO_BORDER,
  val cutoutThreshold: Int = 42,
  val motion: RigMotionPreset = RigMotionPreset.JALAN,
  val expression: RigExpressionOverlay = RigExpressionOverlay.NONE,
  val backdropMode: RigBackdropMode = RigBackdropMode.STUDIO_GRID,
  val showBones: Boolean = true,
  val editPinsMode: Boolean = false,
  val selectedBone: RigBoneId = RigBoneId.HEAD,
  val bones: Map<RigBoneId, RigBonePoint> = defaultBonesMap(),
  val tuning: RigTuningParams = RigTuningParams(),
  val hasAlphaDetected: Boolean = true,
) {
  fun toEngineConfigJson(): String {
    val boneArr = JSONArray()
    RigBoneId.entries.forEach { b ->
      val pt = bones[b] ?: RigBonePoint(b, b.defaultU, b.defaultV)
      boneArr.put(pt.toJson())
    }
    return JSONObject().apply {
      put("characterUrl", characterUrl)
      put("backdropUrl", backdropUrl)
      put("imageWidth", imageWidth)
      put("imageHeight", imageHeight)
      put("motion", motion.id)
      put("expression", expression.id)
      put("backdropMode", backdropMode.id)
      put("backdropHex", backdropMode.hex)
      put("showBones", showBones)
      put("editPinsMode", editPinsMode)
      put("selectedBone", selectedBone.id)
      put("bones", boneArr)
      put("tuning", tuning.toJson())
    }.toString()
  }

  companion object {
    fun defaultBonesMap(): Map<RigBoneId, RigBonePoint> =
      RigBoneId.entries.associateWith { RigBonePoint(it, it.defaultU, it.defaultV) }
  }
}

enum class RigControlSection(val label: String) {
  MOTION("Gerak"),
  BONES("Tulang"),
  CUTOUT("Cutout"),
  RENDER("Render"),
}

sealed interface RigRenderState {
  data object Idle : RigRenderState
  data class Rendering(val progress: Float, val frame: Int, val totalFrames: Int, val status: String) : RigRenderState
  data class Finalizing(val status: String) : RigRenderState
  data class Completed(
    val uri: android.net.Uri,
    val fileName: String,
    val sizeBytes: Long,
    val locationLabel: String,
  ) : RigRenderState
  data class Error(val message: String) : RigRenderState
}

data class RigUiState(
  val config: RigCharacterConfig = RigCharacterConfig(),
  val activeSection: RigControlSection = RigControlSection.MOTION,
  val isPlaying: Boolean = true,
  val isProcessingImage: Boolean = false,
  val statusMessage: String = "Siap merigging gambar",
  val toastMessage: String? = null,
  val renderDurationSec: Int = 5,
  val renderFps: Int = 30,
  val includeBonesInRender: Boolean = false,
  val renderState: RigRenderState = RigRenderState.Idle,
)
