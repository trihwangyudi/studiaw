package com.example.tts

import android.net.Uri
import java.util.UUID

enum class EqPreset(val label: String) {
  NATURAL("Natural"),
  WARM("Hangat (Narator)"),
  DEEP("Berat (Bass)"),
  BRIGHT("Jernih (Tinggi)"),
  RADIO("Radio / Komunikator"),
}

enum class VoiceCharacterPreset(
  val label: String,
  val defaultTag: String,
  val speed: Float,
  val noiseScale: Float,
  val noiseScaleW: Float,
  val pitchFactor: Float,
  val reverbAmount: Float,
  val eqPreset: EqPreset,
) {
  NARATOR(
    label = "Narator",
    defaultTag = "Narator",
    speed = 0.96f,
    noiseScale = 0.78f,
    noiseScaleW = 0.90f,
    pitchFactor = 0.93f,
    reverbAmount = 0.12f,
    eqPreset = EqPreset.WARM,
  ),
  COWOK_ASIK(
    label = "Cowok Asik",
    defaultTag = "Cowok Asik",
    speed = 1.07f,
    noiseScale = 0.88f,
    noiseScaleW = 0.96f,
    pitchFactor = 0.94f,
    reverbAmount = 0.08f,
    eqPreset = EqPreset.WARM,
  ),
  CERIA_MUDA(
    label = "Ceria / Muda",
    defaultTag = "Tokoh Muda",
    speed = 1.07f,
    noiseScale = 0.88f,
    noiseScaleW = 0.98f,
    pitchFactor = 1.06f,
    reverbAmount = 0.06f,
    eqPreset = EqPreset.BRIGHT,
  ),
  BERAT_ANTAGONIS(
    label = "Berat / Tegas",
    defaultTag = "Tokoh Berat",
    speed = 0.89f,
    noiseScale = 0.72f,
    noiseScaleW = 0.82f,
    pitchFactor = 0.78f,
    reverbAmount = 0.16f,
    eqPreset = EqPreset.DEEP,
  ),
  ANAK_KECIL(
    label = "Anak Kecil",
    defaultTag = "Anak",
    speed = 1.05f,
    noiseScale = 0.86f,
    noiseScaleW = 0.95f,
    pitchFactor = 1.18f,
    reverbAmount = 0.05f,
    eqPreset = EqPreset.BRIGHT,
  ),
  BATIN_REVERB(
    label = "Batin / Gema",
    defaultTag = "Suara Batin",
    speed = 0.90f,
    noiseScale = 0.76f,
    noiseScaleW = 0.90f,
    pitchFactor = 0.90f,
    reverbAmount = 0.44f,
    eqPreset = EqPreset.WARM,
  ),
  RADIO_KOMUNIKATOR(
    label = "Radio / Mesin",
    defaultTag = "Radio",
    speed = 1.03f,
    noiseScale = 0.62f,
    noiseScaleW = 0.76f,
    pitchFactor = 0.97f,
    reverbAmount = 0.08f,
    eqPreset = EqPreset.RADIO,
  ),
}

enum class VoiceEmotion(val label: String, val mood: ProsodyMood?) {
  AUTO("Otomatis (! ?)", null),
  WARM("Hangat / Cerita", ProsodyMood.WARM_GENTLE),
  EXCITED("Kaget / Seru!", ProsodyMood.SHOCK),
  CURIOUS("Ceria / Lincah", ProsodyMood.CURIOUS),
  QUESTION("Nada Tanya?", ProsodyMood.QUESTION),
}

data class DialogueLine(
  val id: String = UUID.randomUUID().toString(),
  val speakerName: String = "Narator",
  val preset: VoiceCharacterPreset = VoiceCharacterPreset.NARATOR,
  val text: String = "",
  val speed: Float = preset.speed,
  val noiseScale: Float = preset.noiseScale,
  val noiseScaleW: Float = preset.noiseScaleW,
  val pitchFactor: Float = preset.pitchFactor,
  val reverbAmount: Float = preset.reverbAmount,
  val eqPreset: EqPreset = preset.eqPreset,
  val pauseAfterMs: Int = 350,
  val includeBreath: Boolean = true,
  val emotion: VoiceEmotion = VoiceEmotion.AUTO,
) {
  fun withPreset(newPreset: VoiceCharacterPreset): DialogueLine {
    return copy(
      preset = newPreset,
      speakerName = newPreset.defaultTag,
      speed = newPreset.speed,
      noiseScale = newPreset.noiseScale,
      noiseScaleW = newPreset.noiseScaleW,
      pitchFactor = newPreset.pitchFactor,
      reverbAmount = newPreset.reverbAmount,
      eqPreset = newPreset.eqPreset,
    )
  }
}

enum class TtsEngineType(val label: String) {
  SYSTEM_NEURAL("Google / Sistem HP"),
  SHERPA_OFFLINE("Sherpa-ONNX Offline"),
}

data class SystemVoiceInfo(
  val name: String,
  val label: String,
  val localeTag: String,
  val isLocal: Boolean,
  val isLikelyMale: Boolean,
)

data class TtsVoiceSpec(
  val id: String,
  val name: String,
  val languageLabel: String,
  val description: String,
  val approxSizeMb: Int,
  val modelFileName: String,
  val modelUrl: String,
  val tokensUrl: String,
  val requiresEspeakData: Boolean = true,
  val isCustom: Boolean = false,
)

data class InstalledVoiceState(
  val spec: TtsVoiceSpec,
  val isInstalled: Boolean,
  val modelPath: String,
  val tokensPath: String,
  val espeakDataPath: String,
  val sizeBytes: Long = 0L,
)

sealed interface ModelDownloadPhase {
  data object Idle : ModelDownloadPhase
  data class Downloading(
    val voiceId: String,
    val label: String,
    val progress: Float,
  ) : ModelDownloadPhase
  data class Error(val message: String) : ModelDownloadPhase
}

sealed interface TtsSynthesisPhase {
  data object Idle : TtsSynthesisPhase
  data class Generating(
    val progress: Float,
    val detail: String,
  ) : TtsSynthesisPhase
  data class Ready(
    val wavUri: Uri,
    val fileName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val voiceName: String,
    val lineCount: Int,
  ) : TtsSynthesisPhase
  data class Error(val message: String) : TtsSynthesisPhase
}

enum class ProsodyMood {
  STORY_CADENCE,
  CURIOUS,
  SHOCK,
  QUESTION,
  WARM_GENTLE,
}

data class SfxCueSpec(
  val tag: String,
  val label: String,
  val defaultPitch: Float = 1.0f,
  val defaultSpeed: Float = 1.0f,
  val defaultReverb: Float = 0.18f,
  val defaultEq: EqPreset = EqPreset.NATURAL,
  val defaultPauseMs: Int = 350,
)

val SFX_CATALOG = listOf(
  SfxCueSpec("window_breeze", "Angin Jendela", 1.00f, 0.90f, 0.28f, EqPreset.WARM, 250),
  SfxCueSpec("cat_steps_sniff", "Langkah & Endus", 1.02f, 1.00f, 0.14f, EqPreset.NATURAL, 450),
  SfxCueSpec("cat_meow_curious", "Meong Tanya", 1.15f, 1.00f, 0.18f, EqPreset.BRIGHT, 350),
  SfxCueSpec("sachet_crinkle", "Kresekan Sachet", 1.04f, 1.05f, 0.12f, EqPreset.BRIGHT, 200),
  SfxCueSpec("cat_shock_leap", "Lompat Kaget!", 1.25f, 0.95f, 0.22f, EqPreset.BRIGHT, 800),
  SfxCueSpec("eye_sparkle", "Mata Berbinar", 1.05f, 0.85f, 0.36f, EqPreset.WARM, 900),
  SfxCueSpec("orbit_whoosh", "Kamera Putar 360°", 1.00f, 0.82f, 0.30f, EqPreset.WARM, 1200),
  SfxCueSpec("cat_purr_hug", "Peluk & Dengkur", 1.05f, 0.78f, 0.26f, EqPreset.WARM, 350),
)

