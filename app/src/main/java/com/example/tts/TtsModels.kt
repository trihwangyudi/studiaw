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

enum class VoiceEmotion(
  val label: String,
  val mood: ProsodyMood?,
  val pitchSemitones: Float,
  val pitchRangeMul: Float,
  val speedMul: Float,
  val noiseScaleTarget: Float,
  val noiseScaleWTarget: Float,
  val energyGain: Float,
) {
  AUTO("Otomatis (! ?)", null, 0f, 1.30f, 1.00f, 0.86f, 0.96f, 1.00f),
  DATAR("Datar (Netral)", ProsodyMood.STORY_CADENCE, 0f, 0.40f, 0.95f, 0.72f, 0.88f, 1.00f),
  CERIA("Ceria (+2st)", ProsodyMood.CURIOUS, +2.0f, 1.40f, 1.10f, 0.90f, 1.00f, 1.06f),
  KAGET("Kaget! (+4st)", ProsodyMood.SHOCK, +4.0f, 1.60f, 1.20f, 0.96f, 1.08f, 1.16f),
  SEDIH("Sedih (-2st)", ProsodyMood.WARM_GENTLE, -2.0f, 0.60f, 0.85f, 0.56f, 0.74f, 0.84f),
  MARAH("Marah (-1st)", ProsodyMood.SHOCK, -1.0f, 1.50f, 1.10f, 0.88f, 1.06f, 1.18f),
  RAGU("Ragu...", ProsodyMood.WARM_GENTLE, 0.0f, 1.15f, 0.90f, 0.76f, 0.94f, 0.95f),
  BISIK("Bisik", ProsodyMood.WARM_GENTLE, -1.0f, 0.75f, 0.90f, 0.58f, 0.78f, 0.70f),
  TENANG("Tenang", ProsodyMood.STORY_CADENCE, 0.0f, 0.80f, 0.95f, 0.68f, 0.86f, 0.96f),
  ;

  companion object {
    fun fromSerializedName(raw: String?): VoiceEmotion {
      val clean = raw?.trim()?.uppercase().orEmpty()
      entries.firstOrNull { it.name == clean }?.let { return it }
      return when (clean) {
        "EXCITED" -> KAGET
        "CURIOUS" -> CERIA
        "WARM" -> TENANG
        "QUESTION" -> RAGU
        else -> AUTO
      }
    }
  }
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
  val clonedVoiceId: String? = null,
  val lockVoice: Boolean = true,
  val weight: VoiceWeight = VoiceWeight.NORMAL,
  val seed: Int = 7,
  val customNotationJson: String? = null,
) {
  companion object {
    const val CLONE_NONE = "__NONE__"
  }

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
  HYBRID_AUTO("Hibrida Indo"),
  SYSTEM_NEURAL("Google Indo (HP)"),
  SHERPA_OFFLINE("Sherpa Indo (Lokal)"),
  CLONE_ZERO_SHOT("Pocket AI (Inggris)"),
}

data class AcousticVoiceProfile(
  val estimatedF0Hz: Float = 165f,
  val warmthScore: Float = 0.50f,
  val brightnessScore: Float = 0.50f,
  val rmsLevel: Float = 0.16f,
  val spectralBandsDb: List<Float> = DEFAULT_SPECTRAL_BANDS_DB,
) {
  companion object {
    val BAND_FREQUENCIES_HZ = floatArrayOf(110f, 230f, 440f, 780f, 1300f, 2150f, 3400f, 5200f)
    val DEFAULT_SPECTRAL_BANDS_DB = listOf(-4f, 0f, 1.5f, 0f, -1.5f, -4f, -8f, -12f)
  }
}

enum class ClonedVoiceSourceType(val label: String) {
  RECORDING("Rekaman Mik"),
  FILE("File Audio"),
}

enum class EmotionResponsiveness(
  val label: String,
  val shortLabel: String,
  val multiplier: Float,
) {
  AUTO("Otomatis (Pas Karakter)", "Otomatis", 1.0f),
  SUBTLE("Halus / Terkendali", "Halus", 0.65f),
  EXPRESSIVE("Ekspresif / Lincah", "Ekspresif", 1.30f),
}

data class CharacterEmotionCalibration(
  val baselineF0Hz: Float,
  val effectivePitchSemitones: Float,
  val emotionPitchMultiplier: Float,
  val maxDownSemitones: Float,
  val maxUpSemitones: Float,
  val calibratedIntonationRange: Float,
  val calibratedSpeedFactor: Float,
  val calibratedEnergyGain: Float,
)

data class ClonedVoiceProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val sourceType: ClonedVoiceSourceType,
  val sourceLabel: String,
  val wavPath: String,
  val sampleRate: Int = 24000,
  val durationMs: Long = 0L,
  val estimatedF0Hz: Float = 165f,
  val warmthScore: Float = 0.50f,
  val brightnessScore: Float = 0.50f,
  val rmsLevel: Float = 0.16f,
  val spectralBandsDb: List<Float> = AcousticVoiceProfile.DEFAULT_SPECTRAL_BANDS_DB,
  val isLocked: Boolean = true,
  val emotionResponsiveness: EmotionResponsiveness = EmotionResponsiveness.AUTO,
  val lockedEngineType: TtsEngineType? = null,
  val lockedSystemVoiceName: String? = null,
  val createdAtMs: Long = System.currentTimeMillis(),
) {
  fun toAcousticProfile(): AcousticVoiceProfile = AcousticVoiceProfile(
    estimatedF0Hz = estimatedF0Hz,
    warmthScore = warmthScore,
    brightnessScore = brightnessScore,
    rmsLevel = rmsLevel,
    spectralBandsDb = if (spectralBandsDb.size == AcousticVoiceProfile.BAND_FREQUENCIES_HZ.size) {
      spectralBandsDb
    } else {
      AcousticVoiceProfile.DEFAULT_SPECTRAL_BANDS_DB
    },
  )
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

data class TtsCloneModelFile(
  val fileName: String,
  val url: String,
  val approxSizeMb: Float,
)

data class TtsCloneModelSpec(
  val id: String,
  val name: String,
  val architectureLabel: String,
  val description: String,
  val approxSizeMb: Int,
  val files: List<TtsCloneModelFile>,
)

data class InstalledCloneModelState(
  val spec: TtsCloneModelSpec,
  val isInstalled: Boolean,
  val installDir: String,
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
  STORY_CADENCE,   // Pernyataan (.): turun +-2 st di akhir, normal, 250ms
  CURIOUS,         // Frasa lincah / ceria (,)
  SHOCK,           // Seru / Kaget (!): naik di awal, tekanan kuat, +10%, 200ms
  QUESTION,        // Tanya (?): naik +-4 st di akhir, normal, 300ms
  WARM_GENTLE,     // Ragu / Sedih / Bisik (...): melandai bergelombang, -10%, 400ms
  PARAGRAPH_END,   // Akhir paragraf: turun dalam (-4 st), -15% speed, 500ms
}

data class EmphasisSpan(
  val startRatio: Float,
  val endRatio: Float,
  val extraSemitones: Float = 3.0f,
  val durationStretch: Float = 1.20f,
)

data class PhraseProsodyPlan(
  val mood: ProsodyMood,
  val emotion: VoiceEmotion,
  val basePitchFactor: Float,
  val intonationRange: Float,
  val speedFactor: Float,
  val noiseScale: Float,
  val noiseScaleW: Float,
  val energyGain: Float,
  val pauseAfterMs: Int,
  val includeBreathBeforeNext: Boolean,
  val isParagraphEnd: Boolean,
  val hasInitialWordLift: Boolean = true,
  val emphasisSpans: List<EmphasisSpan> = emptyList(),
)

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

