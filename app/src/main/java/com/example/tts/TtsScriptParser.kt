package com.example.tts

import java.util.UUID
import kotlin.math.pow
import kotlin.random.Random

/**
 * Modul pemisah perintah skrip (metadata, parameter DSP, jeda, tag emosi [kaget]/[bisik], dan @sfx)
 * sekaligus pemecah frasa (3-8 kata) & perencana aturan prosodi deterministik per frasa.
 */
object TtsScriptParser {

  sealed interface ExecutionStep {
    data class Sfx(val tag: String, val line: DialogueLine) : ExecutionStep
    data class Pause(val durationMs: Int) : ExecutionStep
    data class Speech(
      val spokenText: String,
      val mood: ProsodyMood,
      val line: DialogueLine,
      val prosodyPlan: PhraseProsodyPlan,
      val postClausePauseMs: Int = 0,
    ) : ExecutionStep
  }

  private val REGEX_BRACKET_COLON = Regex("^\\[([^\\]]{1,200})\\]\\s*:\\s*(.+)$")
  private val REGEX_BRACKET_INLINE = Regex("^\\[([^\\]]{1,200})\\]\\s+(.+)$")
  private val REGEX_BRACKET_ONLY = Regex("^\\[([^\\]]{1,200})\\]$")
  private val REGEX_PLAIN_SPEAKER = Regex("^([A-Za-z][A-Za-z0-9 _\\-•]{0,28})\\s*:\\s*(.+)$")

  private val REGEX_INLINE_TOKEN = Regex(
    "@sfx:[A-Za-z0-9_\\-]+|\\[sfx\\s*[:=]\\s*[^\\]]+\\]|\\[(?:pause|jeda)\\s*[:=]\\s*[0-9.]+\\s*(?:ms|s|d)?\\]|\\[[^\\]]{1,160}\\]",
    RegexOption.IGNORE_CASE,
  )
  private val REGEX_SFX_CAPTURE = Regex(
    "^(?:@sfx:|\\[sfx\\s*[:=]\\s*)([A-Za-z0-9_\\-]+)\\]?$",
    RegexOption.IGNORE_CASE,
  )
  private val REGEX_PAUSE_CAPTURE = Regex(
    "^\\[(?:pause|jeda)\\s*[:=]\\s*([0-9.]+)\\s*(ms|s|d)?\\]$",
    RegexOption.IGNORE_CASE,
  )
  private val REGEX_KV = Regex(
    "(pitch|p|speed|s|noise|nada|rhythm|noise_w|ritme|reverb|rev|r|pause|jeda|breath|napas|eq|mood|ekspresi|emosi|emotion|bobot|weight|voice|suara|seed)\\s*[:=]\\s*([^|\\]\\s,;]+)",
    RegexOption.IGNORE_CASE,
  )

  fun looksLikeStructuredScript(raw: String): Boolean {
    val nonBlank = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (nonBlank.size < 2) return false
    if (raw.contains("\n\n")) return true
    return nonBlank.any { line ->
      REGEX_BRACKET_COLON.matches(line) ||
        line.contains("@sfx:", ignoreCase = true) ||
        line.contains("[sfx", ignoreCase = true) ||
        line.contains("pitch=", ignoreCase = true) ||
        REGEX_PLAIN_SPEAKER.matches(line)
    }
  }

  fun parseScriptLines(scriptText: String): List<DialogueLine> {
    val rawLines = scriptText.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (rawLines.isEmpty()) return emptyList()

    val result = mutableListOf<DialogueLine>()

    for (origLine in rawLines) {
      // Skip markdown fences, headings, horizontal rules, and script comments
      if (
        origLine.startsWith("```") ||
        origLine.startsWith("#") ||
        origLine.startsWith("//") ||
        origLine.startsWith("---") ||
        (origLine.startsWith("*(") && origLine.endsWith(")*"))
      ) {
        continue
      }

      val line = origLine.replaceFirst(Regex("^(?:[-*•]|\\d+\\.)\\s+"), "").trim()
      if (line.isBlank()) continue

      // Standalone [pause=500] or [pause:0.5s] applies to previous line if available
      val standalonePause = parsePauseMs(line)
      if (standalonePause != null) {
        if (result.isNotEmpty()) {
          val prev = result.removeAt(result.lastIndex)
          result.add(prev.copy(pauseAfterMs = standalonePause.coerceIn(0, 6000)))
        }
        continue
      }

      // Standalone [sfx:tag] or @sfx:tag
      val standaloneSfx = extractStandaloneSfxTag(line)
      if (standaloneSfx != null) {
        result.add(buildSfxLineFromTag(standaloneSfx))
        continue
      }

      val mBracketColon = REGEX_BRACKET_COLON.matchEntire(line)
      val mBracketInline = if (mBracketColon == null) REGEX_BRACKET_INLINE.matchEntire(line) else null
      val mPlain = if (mBracketColon == null && mBracketInline == null) REGEX_PLAIN_SPEAKER.matchEntire(line) else null

      val header = mBracketColon?.groupValues?.get(1)
        ?: mBracketInline?.groupValues?.get(1)
        ?: mPlain?.groupValues?.get(1)
      val rawBody = (
        mBracketColon?.groupValues?.get(2)
          ?: mBracketInline?.groupValues?.get(2)
          ?: mPlain?.groupValues?.get(2)
          ?: line
        ).trim()

      // Guard against headers that are just markdown notes like "Opsi A:" without dialogue
      if (header == null && mPlain == null && REGEX_BRACKET_ONLY.matches(line)) {
        continue
      }

      val baseLine = buildLineFromHeaderAndBody(header, rawBody)

      // Split mixed body if it embeds @sfx: cues alongside speech
      val sfxInside = Regex("@sfx:[A-Za-z0-9_\\-]+|\\[sfx\\s*[:=]\\s*[A-Za-z0-9_\\-]+\\]", RegexOption.IGNORE_CASE)
      val matches = sfxInside.findAll(baseLine.text).toList()
      if (matches.isEmpty()) {
        val cleaned = stripAllCommandTokens(baseLine.text, baseLine)
        val finalLine = cleaned.first
        if (finalLine.text.isNotBlank()) {
          result.add(finalLine)
        }
      } else {
        // Split inline speech & SFX into separate crisp lines so UI shows each card accurately
        var cursor = 0
        for (m in matches) {
          if (m.range.first > cursor) {
            val speechChunk = baseLine.text.substring(cursor, m.range.first).trim()
            if (speechChunk.isNotBlank()) {
              val (cleanedLine, _) = stripAllCommandTokens(speechChunk, baseLine)
              if (cleanedLine.text.isNotBlank()) {
                result.add(cleanedLine.copy(id = UUID.randomUUID().toString(), pauseAfterMs = 150))
              }
            }
          }
          val tag = extractStandaloneSfxTag(m.value)
          if (tag != null) {
            val sfxSpec = findSfxCatalogMatch(tag)
            result.add(
              baseLine.copy(
                id = UUID.randomUUID().toString(),
                speakerName = if (baseLine.speakerName.contains("sfx", ignoreCase = true)) {
                  baseLine.speakerName
                } else {
                  sfxSpec?.let { "SFX • ${it.label}" } ?: "SFX"
                },
                text = "@sfx:$tag",
                includeBreath = false,
              ),
            )
          }
          cursor = m.range.last + 1
        }
        if (cursor < baseLine.text.length) {
          val tailChunk = baseLine.text.substring(cursor).trim()
          if (tailChunk.isNotBlank()) {
            val (cleanedLine, _) = stripAllCommandTokens(tailChunk, baseLine)
            if (cleanedLine.text.isNotBlank()) {
              result.add(cleanedLine.copy(id = UUID.randomUUID().toString()))
            }
          }
        }
      }
    }

    return result
  }

  /**
   * Compiles any DialogueLine (including multi-line or unparsed pastes typed manually into Teks Ucapan)
   * into ordered execution steps. Guarantees that metadata, [tags], and @sfx tokens are NEVER spoken aloud.
   */
  fun expandLineToExecutionSteps(
    line: DialogueLine,
    preserveSentenceUnity: Boolean = false,
  ): List<ExecutionStep> {
    val raw = line.text.trim()
    if (raw.isEmpty()) return emptyList()

    // If user pasted a multi-line script or raw [header]: body directly inside Teks Ucapan:
    val subLines = if (raw.contains('\n') || REGEX_BRACKET_COLON.matches(raw)) {
      val parsed = parseScriptLines(raw)
      if (parsed.isNotEmpty()) {
        // Carry over line's explicit UI tuning if the pasted text didn't override header
        parsed.mapIndexed { i, sub ->
          if (sub.speakerName == "Narator" && !raw.contains("Narator", ignoreCase = true)) {
            line.copy(text = sub.text)
          } else if (i == parsed.lastIndex && sub.pauseAfterMs == 350 && line.pauseAfterMs != 350) {
            sub.copy(pauseAfterMs = line.pauseAfterMs, clonedVoiceId = line.clonedVoiceId, lockVoice = line.lockVoice)
          } else {
            sub.copy(
              clonedVoiceId = sub.clonedVoiceId ?: line.clonedVoiceId,
              lockVoice = line.lockVoice,
            )
          }
        }
      } else {
        listOf(line)
      }
    } else {
      listOf(line)
    }

    val steps = mutableListOf<ExecutionStep>()
    for ((subIdx, sub) in subLines.withIndex()) {
      val directSfx = extractSfxTag(sub)
      if (directSfx != null) {
        steps.add(ExecutionStep.Sfx(directSfx, sub))
        if (subIdx < subLines.lastIndex && sub.pauseAfterMs > 0) {
          steps.add(ExecutionStep.Pause(sub.pauseAfterMs))
        }
        continue
      }

      // Scan inline tokens inside sub.text while preserving sentence unity or chunking 3-8 words
      var tunedLine = sub
      var cursor = 0
      val tokens = REGEX_INLINE_TOKEN.findAll(sub.text).toList()
      var globalPhraseIdx = 0

      val speechSegments = mutableListOf<Pair<String, DialogueLine>>()
      val pendingSfxOrPause = mutableMapOf<Int, ExecutionStep>()

      if (tokens.isEmpty()) {
        speechSegments.add(sub.text to tunedLine)
      } else {
        for (tok in tokens) {
          if (tok.range.first > cursor) {
            val rawSlice = sub.text.substring(cursor, tok.range.first)
            if (cleanSpokenText(rawSlice).isNotBlank()) {
              speechSegments.add(rawSlice to tunedLine)
            }
          }
          val tokenStr = tok.value.trim()
          val sfxTag = extractStandaloneSfxTag(tokenStr)
          val pauseMs = parsePauseMs(tokenStr)
          when {
            sfxTag != null -> pendingSfxOrPause[speechSegments.size] = ExecutionStep.Sfx(sfxTag, tunedLine)
            pauseMs != null -> pendingSfxOrPause[speechSegments.size] = ExecutionStep.Pause(pauseMs)
            else -> {
              tunedLine = applyInlineParamsFromChunk(tokenStr, tunedLine)
            }
          }
          cursor = tok.range.last + 1
        }
        if (cursor < sub.text.length) {
          val tailSlice = sub.text.substring(cursor)
          if (cleanSpokenText(tailSlice).isNotBlank()) {
            speechSegments.add(tailSlice to tunedLine)
          }
        }
      }

      fun emitPhrasesForChunk(rawChunk: String, chunkLine: DialogueLine, isLastSpeechInSub: Boolean) {
        val phrasesWithRaw = if (preserveSentenceUnity) {
          splitCohesiveSentencesWithRaw(rawChunk)
        } else {
          splitIntoNaturalPhrasesWithRaw(rawChunk)
        }
        phrasesWithRaw.forEachIndexed { pIdx, (rawPhrase, cleanPhrase) ->
          if (cleanPhrase.isBlank()) return@forEachIndexed
          val isVeryLastPhrase = isLastSpeechInSub && (pIdx == phrasesWithRaw.lastIndex) && (subIdx == subLines.lastIndex)
          val plan = buildPhraseProsodyPlan(
            rawPhrase = rawPhrase,
            cleanPhrase = cleanPhrase,
            line = chunkLine,
            phraseIndex = globalPhraseIdx++,
            isParagraphEnd = isVeryLastPhrase &&
              !cleanPhrase.trim().endsWith("?") &&
              !cleanPhrase.trim().endsWith("!"),
            isEndOfLine = pIdx == phrasesWithRaw.lastIndex,
            stableVoiceLock = preserveSentenceUnity,
          )
          val interPhrasePause = if (pIdx < phrasesWithRaw.lastIndex) plan.pauseAfterMs else 0
          steps.add(
            ExecutionStep.Speech(
              spokenText = cleanPhrase,
              mood = plan.mood,
              line = chunkLine,
              prosodyPlan = plan,
              postClausePauseMs = interPhrasePause,
            ),
          )
        }
      }

      for (segIdx in 0..speechSegments.size) {
        pendingSfxOrPause[segIdx]?.let { steps.add(it) }
        if (segIdx < speechSegments.size) {
          val (rawChunk, chunkLine) = speechSegments[segIdx]
          val isLastSpeech = (segIdx == speechSegments.lastIndex)
          emitPhrasesForChunk(rawChunk, chunkLine, isLastSpeech)
        }
      }

      if (subIdx < subLines.lastIndex && sub.pauseAfterMs > 0) {
        steps.add(ExecutionStep.Pause(sub.pauseAfterMs))
      }
    }

    return steps
  }

  fun isSfxLine(line: DialogueLine): Boolean {
    val trimmed = line.text.trim()
    if (trimmed.isEmpty()) return false
    val steps = expandLineToExecutionSteps(line)
    return steps.isNotEmpty() && steps.none { it is ExecutionStep.Speech }
  }

  fun extractSfxTag(line: DialogueLine): String? {
    val trimmed = line.text.trim()
    val standalone = extractStandaloneSfxTag(trimmed)
    if (standalone != null) return standalone
    if (line.speakerName.trim().equals("SFX", ignoreCase = true) ||
      line.speakerName.trim().startsWith("SFX ", ignoreCase = true)
    ) {
      val clean = trimmed.removePrefix("@sfx:").trim()
      if (clean.isNotBlank() && !clean.contains('\n')) return clean
    }
    return null
  }

  fun extractStandaloneSfxTag(token: String): String? {
    val t = token.trim()
    val m = REGEX_SFX_CAPTURE.matchEntire(t)
    if (m != null) {
      return m.groupValues[1].trim().ifBlank { "cat_meow_curious" }
    }
    return null
  }

  fun findSfxCatalogMatch(tag: String): SfxCueSpec? {
    val k = tag.trim().lowercase()
    return SFX_CATALOG.firstOrNull { it.tag.equals(k, ignoreCase = true) }
      ?: when {
        k.contains("breeze") || k.contains("angin") || k.contains("window") -> SFX_CATALOG[0]
        k.contains("step") || k.contains("walk") || k.contains("sniff") -> SFX_CATALOG[1]
        k.contains("curious") || k.contains("meow") || k.contains("mrrp") -> SFX_CATALOG[2]
        k.contains("crinkle") || k.contains("sachet") || k.contains("foil") -> SFX_CATALOG[3]
        k.contains("shock") || k.contains("kaget") || k.contains("leap") -> SFX_CATALOG[4]
        k.contains("sparkle") || k.contains("chime") || k.contains("eye") -> SFX_CATALOG[5]
        k.contains("orbit") || k.contains("whoosh") || k.contains("360") -> SFX_CATALOG[6]
        k.contains("purr") || k.contains("hug") || k.contains("dengkur") -> SFX_CATALOG[7]
        else -> null
      }
  }

  fun inferProsodyMood(
    text: String,
    line: DialogueLine,
    isParagraphEnd: Boolean = false,
  ): ProsodyMood {
    val trimmed = text.trim()
    val lower = trimmed.lowercase()
    // Punctuation rules take priority for phrase contour, then emotion tag overrides neutral text
    return when {
      trimmed.endsWith("?") ||
        lower.startsWith("apakah ") ||
        lower.startsWith("kenapa ") ||
        lower.startsWith("mengapa ") ||
        lower.startsWith("kok ") -> ProsodyMood.QUESTION
      trimmed.endsWith("!") -> ProsodyMood.SHOCK
      trimmed.endsWith("...") || line.emotion == VoiceEmotion.RAGU -> ProsodyMood.WARM_GENTLE
      isParagraphEnd -> ProsodyMood.PARAGRAPH_END
      else -> line.emotion.mood ?: when {
        trimmed.endsWith(",") -> ProsodyMood.CURIOUS
        lower.contains("kaget") || lower.contains("terkejut") || lower.contains("melompat") -> ProsodyMood.SHOCK
        lower.contains("hangat") || lower.contains("pelan") || line.preset == VoiceCharacterPreset.BATIN_REVERB ->
          ProsodyMood.WARM_GENTLE
        line.preset == VoiceCharacterPreset.CERIA_MUDA ||
          line.preset == VoiceCharacterPreset.ANAK_KECIL ||
          line.preset == VoiceCharacterPreset.COWOK_ASIK -> ProsodyMood.CURIOUS
        else -> ProsodyMood.STORY_CADENCE
      }
    }
  }

  fun buildPhraseProsodyPlan(
    rawPhrase: String,
    cleanPhrase: String,
    line: DialogueLine,
    phraseIndex: Int = 0,
    isParagraphEnd: Boolean = false,
    isEndOfLine: Boolean = true,
    stableVoiceLock: Boolean = false,
  ): PhraseProsodyPlan {
    val emotion = resolvePhraseEmotion(rawPhrase, cleanPhrase, line, stableVoiceLock = stableVoiceLock)
    val mood = inferProsodyMood(cleanPhrase, line.copy(emotion = emotion), isParagraphEnd = isParagraphEnd)
    val emphasisSpans = if (stableVoiceLock) emptyList() else detectEmphasisSpans(rawPhrase)

    // Deterministic per-phrase seed when not locked; locked voice uses exact 0 jitter for uniform identity
    val seed = (cleanPhrase.hashCode() * 131) + phraseIndex * 37
    val rng = Random(seed)
    val jitterSemitones = if (stableVoiceLock) 0f else (rng.nextFloat() * 2f - 1f) * 0.50f
    val jitterSpeedMul = if (stableVoiceLock) 1.0f else 1.0f + (rng.nextFloat() * 2f - 1f) * 0.03f

    // Pattern speed & pause directly from user prosody rule table
    val (patternSpeed, patternPauseMs) = when {
      stableVoiceLock && emotion == VoiceEmotion.AUTO -> 1.00f to 220
      mood == ProsodyMood.PARAGRAPH_END -> 0.85f to 500
      mood == ProsodyMood.QUESTION -> 1.00f to 300
      mood == ProsodyMood.SHOCK -> 1.10f to 200
      mood == ProsodyMood.WARM_GENTLE -> 0.90f to 400
      mood == ProsodyMood.CURIOUS -> 1.03f to 160
      else -> 1.00f to 250
    }

    val emotionPitchSt = emotion.pitchSemitones + jitterSemitones
    val emotionPitchMul = 2.0.pow(emotionPitchSt / 12.0).toFloat()
    val basePitchFactor = (line.pitchFactor * emotionPitchMul).coerceIn(0.62f, 1.48f)

    val userExpNormalized = ((line.noiseScale - 0.25f) / 0.75f).coerceIn(0.35f, 1.25f)
    val intonationRange = (emotion.pitchRangeMul * (0.72f + userExpNormalized * 0.36f)).coerceIn(0.45f, 1.85f)

    val speedFactor = (line.speed * emotion.speedMul * patternSpeed * jitterSpeedMul).coerceIn(0.62f, 1.60f)
    val noiseScale = when {
      stableVoiceLock -> 0.72f
      emotion == VoiceEmotion.AUTO -> line.noiseScale
      else -> (line.noiseScale * 0.30f + emotion.noiseScaleTarget * 0.70f).coerceIn(0.25f, 1.0f)
    }
    val noiseScaleW = when {
      stableVoiceLock -> 0.88f
      emotion == VoiceEmotion.AUTO -> line.noiseScaleW
      else -> (line.noiseScaleW * 0.30f + emotion.noiseScaleWTarget * 0.70f).coerceIn(0.25f, 1.2f)
    }

    val finalPause = if (isEndOfLine) {
      maxOf(patternPauseMs / 2, line.pauseAfterMs)
    } else {
      patternPauseMs
    }

    return PhraseProsodyPlan(
      mood = mood,
      emotion = emotion,
      basePitchFactor = basePitchFactor,
      intonationRange = intonationRange,
      speedFactor = speedFactor,
      noiseScale = noiseScale,
      noiseScaleW = noiseScaleW,
      energyGain = emotion.energyGain,
      pauseAfterMs = finalPause,
      includeBreathBeforeNext = line.includeBreath && finalPause >= 220,
      isParagraphEnd = isParagraphEnd,
      hasInitialWordLift = !stableVoiceLock,
      emphasisSpans = emphasisSpans,
    )
  }

  private fun resolvePhraseEmotion(
    rawPhrase: String,
    cleanPhrase: String,
    line: DialogueLine,
    stableVoiceLock: Boolean = false,
  ): VoiceEmotion {
    if (line.emotion != VoiceEmotion.AUTO) return line.emotion
    if (stableVoiceLock) {
      // In locked-voice mode, NEVER randomly switch vocal emotion mid-sentence unless explicit tag was applied
      return VoiceEmotion.AUTO
    }
    val lower = cleanPhrase.lowercase()
    return when {
      cleanPhrase.trim().endsWith("!") || lower.contains("kaget") || lower.contains("terkejut") ->
        VoiceEmotion.KAGET
      cleanPhrase.trim().endsWith("...") ->
        VoiceEmotion.RAGU
      rawPhrase.contains("bisik", ignoreCase = true) ->
        VoiceEmotion.BISIK
      line.preset == VoiceCharacterPreset.COWOK_ASIK || line.preset == VoiceCharacterPreset.CERIA_MUDA ->
        VoiceEmotion.CERIA
      line.preset == VoiceCharacterPreset.BATIN_REVERB ->
        VoiceEmotion.TENANG
      else -> VoiceEmotion.AUTO
    }
  }

  private fun buildLineFromHeaderAndBody(header: String?, rawBody: String): DialogueLine {
    if (header == null) {
      return DialogueLine(
        id = UUID.randomUUID().toString(),
        speakerName = "Narator",
        preset = VoiceCharacterPreset.NARATOR,
        text = rawBody,
      )
    }

    val parts = header.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    val speaker = (parts.firstOrNull() ?: "Narator").take(28)
    val lower = speaker.lowercase()
    val preset = when {
      lower.contains("sfx") -> VoiceCharacterPreset.NARATOR
      lower.contains("cowok") || lower.contains("pria") || lower.contains("host") || lower.contains("asik") ->
        VoiceCharacterPreset.COWOK_ASIK
      lower.contains("anak") || lower.contains("kucing") || lower.contains("cat") -> VoiceCharacterPreset.ANAK_KECIL
      lower.contains("muda") || lower.contains("ceria") -> VoiceCharacterPreset.CERIA_MUDA
      lower.contains("berat") || lower.contains("tegas") || lower.contains("raja") || lower.contains("antagonis") ->
        VoiceCharacterPreset.BERAT_ANTAGONIS
      lower.contains("batin") || lower.contains("gema") || lower.contains("pikiran") ->
        VoiceCharacterPreset.BATIN_REVERB
      lower.contains("radio") || lower.contains("robot") || lower.contains("mesin") ->
        VoiceCharacterPreset.RADIO_KOMUNIKATOR
      else -> VoiceCharacterPreset.NARATOR
    }

    var result = DialogueLine(
      id = UUID.randomUUID().toString(),
      speakerName = speaker,
      preset = preset,
      text = rawBody,
      eqPreset = if (lower.contains("sfx")) EqPreset.NATURAL else preset.eqPreset,
      includeBreath = !lower.contains("sfx"),
    )

    // Allow shorthand emotion right in the first header token like [kaget]: Apa?!
    result = applyEmotionKeywordIfMatched(lower, result)

    for (param in parts.drop(1)) {
      result = applyInlineParamsFromChunk(param, result)
    }
    return result
  }

  private fun applyEmotionKeywordIfMatched(textLower: String, target: DialogueLine): DialogueLine {
    val mapped = when {
      textLower.contains("kaget") || textLower.contains("seru") || textLower.contains("shock") || textLower.contains("excited") ->
        VoiceEmotion.KAGET
      textLower.contains("sedih") || textLower.contains("murung") || textLower.contains("sad") ->
        VoiceEmotion.SEDIH
      textLower.contains("marah") || textLower.contains("kesal") || textLower.contains("angry") ->
        VoiceEmotion.MARAH
      textLower.contains("ragu") || textLower.contains("bimbang") || textLower.contains("tanya") || textLower.contains("question") ->
        VoiceEmotion.RAGU
      textLower.contains("bisik") || textLower.contains("pelan") || textLower.contains("whisper") ->
        VoiceEmotion.BISIK
      textLower.contains("ceria") || textLower.contains("curious") || textLower.contains("lincah") || textLower.contains("senang") ->
        VoiceEmotion.CERIA
      textLower.contains("tenang") || textLower.contains("hangat") || textLower.contains("warm") || textLower.contains("cerita") ->
        VoiceEmotion.TENANG
      textLower.contains("datar") || textLower.contains("netral") || textLower == "flat" ->
        VoiceEmotion.DATAR
      textLower == "auto" || textLower == "otomatis" ->
        VoiceEmotion.AUTO
      else -> null
    }
    return if (mapped != null) target.copy(emotion = mapped) else target
  }

  private fun applyInlineParamsFromChunk(chunk: String, target: DialogueLine): DialogueLine {
    var result = applyEmotionKeywordIfMatched(chunk.lowercase(), target)

    for (m in REGEX_KV.findAll(chunk)) {
      val k = m.groupValues[1].lowercase()
      val v = m.groupValues[2].trim()
      when (k) {
        "pitch", "p" -> v.toFloatOrNull()?.let { f ->
          result = result.copy(pitchFactor = f.coerceIn(0.65f, 1.45f))
        }
        "speed", "s" -> v.toFloatOrNull()?.let { f ->
          result = result.copy(speed = f.coerceIn(0.65f, 1.55f))
        }
        "noise", "nada" -> v.toFloatOrNull()?.let { f ->
          result = result.copy(noiseScale = f.coerceIn(0.25f, 1.0f))
        }
        "rhythm", "noise_w", "ritme" -> v.toFloatOrNull()?.let { f ->
          result = result.copy(noiseScaleW = f.coerceIn(0.25f, 1.2f))
        }
        "reverb", "rev", "r" -> v.toFloatOrNull()?.let { f ->
          result = result.copy(reverbAmount = f.coerceIn(0f, 0.7f))
        }
        "pause", "jeda" -> parsePauseValue(v)?.let { ms ->
          result = result.copy(pauseAfterMs = ms.coerceIn(0, 6000))
        }
        "breath", "napas" -> {
          result = result.copy(includeBreath = v.equals("true", ignoreCase = true) || v == "1")
        }
        "eq" -> {
          EqPreset.entries.firstOrNull { it.name.equals(v, ignoreCase = true) }?.let { eq ->
            result = result.copy(eqPreset = eq)
          }
        }
        "mood", "ekspresi", "emosi", "emotion" -> {
          result = applyEmotionKeywordIfMatched(v.lowercase(), result)
        }
        "bobot", "weight" -> {
          result = result.copy(weight = VoiceWeight.fromId(v))
        }
        "seed" -> v.toIntOrNull()?.let { sd ->
          result = result.copy(seed = sd)
        }
        "voice", "suara" -> {
          // Simpan hint nama suara ke clonedVoiceId jika cocok nanti, atau ke speakerName jika belum ada
          if (result.speakerName == "Narator" && v.isNotBlank()) {
            result = result.copy(speakerName = v.take(28))
          }
        }
      }
    }
    return result
  }

  private fun stripAllCommandTokens(text: String, base: DialogueLine): Pair<DialogueLine, Int?> {
    var updated = base
    var explicitPause: Int? = null
    val cleaned = REGEX_INLINE_TOKEN.replace(text) { match ->
      val tok = match.value
      val p = parsePauseMs(tok)
      if (p != null) {
        explicitPause = p
      } else {
        updated = applyInlineParamsFromChunk(tok, updated)
      }
      " "
    }
    val finalText = cleanSpokenText(cleaned)
    explicitPause?.let { p ->
      updated = updated.copy(pauseAfterMs = p.coerceIn(0, 6000))
    }
    return updated.copy(text = finalText) to explicitPause
  }

  private fun parsePauseMs(token: String): Int? {
    val m = REGEX_PAUSE_CAPTURE.matchEntire(token.trim()) ?: return null
    val num = m.groupValues[1].toFloatOrNull() ?: return null
    val unit = m.groupValues[2].lowercase()
    return when {
      unit == "s" || unit == "d" -> (num * 1000f).toInt()
      unit == "ms" -> num.toInt()
      num <= 12f -> (num * 1000f).toInt()
      else -> num.toInt()
    }.coerceIn(0, 6000)
  }

  private fun parsePauseValue(raw: String): Int? {
    val clean = raw.lowercase().removeSuffix("ms").removeSuffix("s").removeSuffix("d").trim()
    val num = clean.toFloatOrNull() ?: return null
    return when {
      raw.endsWith("s", true) || raw.endsWith("d", true) -> (num * 1000f).toInt()
      raw.endsWith("ms", true) -> num.toInt()
      num <= 12f && raw.contains('.') -> (num * 1000f).toInt()
      else -> num.toInt()
    }
  }

  private fun buildSfxLineFromTag(tag: String): DialogueLine {
    val spec = findSfxCatalogMatch(tag)
    return DialogueLine(
      id = UUID.randomUUID().toString(),
      speakerName = spec?.let { "SFX • ${it.label}" } ?: "SFX",
      preset = VoiceCharacterPreset.NARATOR,
      text = "@sfx:$tag",
      speed = spec?.defaultSpeed ?: 1.0f,
      pitchFactor = spec?.defaultPitch ?: 1.0f,
      reverbAmount = spec?.defaultReverb ?: 0.18f,
      eqPreset = spec?.defaultEq ?: EqPreset.NATURAL,
      pauseAfterMs = spec?.defaultPauseMs ?: 350,
      includeBreath = false,
    )
  }

  fun cleanSpokenText(raw: String): String {
    return raw
      .replace(Regex("\\[[^\\]]*\\]"), " ")
      .replace(Regex("@[A-Za-z0-9_:\\-]+"), " ")
      .replace(Regex("[`*_#]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .trim('|', ':')
      .trim()
  }

  private val EMPHASIS_KEYWORDS = setOf(
    "apa", "buseet", "buset", "waduh", "astaga", "gila", "parah", "wah", "wow",
    "awas", "tolong", "jangan", "harus", "wajib", "pasti", "tiba-tiba", "mendadak",
    "kaget", "melompat", "gemes", "hebat", "besar", "sangat", "banget",
  )

  private val CONJUNCTION_BREAKS = setOf(
    "dan", "tapi", "tetapi", "namun", "lalu", "kemudian", "karena", "sebab",
    "supaya", "agar", "sambil", "ketika", "saat", "waktu", "padahal", "sedangkan",
    "biar", "kalau", "terus", "akhirnya", "malah", "justru",
  )

  fun detectEmphasisSpans(rawPhrase: String): List<EmphasisSpan> {
    val words = rawPhrase.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    val n = words.size.toFloat()
    val spans = mutableListOf<EmphasisSpan>()
    words.forEachIndexed { idx, w ->
      val hasStarHighlight = w.contains('*') || w.contains('_')
      val coreLetters = w.replace(Regex("[^A-Za-zÀ-ÖØ-öø-ÿ-]"), "")
      val isAllCaps = coreLetters.length >= 2 && coreLetters.all { !it.isLetter() || it.isUpperCase() }
      val isKeyword = coreLetters.lowercase() in EMPHASIS_KEYWORDS
      if (hasStarHighlight || isAllCaps || isKeyword) {
        val start = (idx / n).coerceIn(0f, 0.92f)
        val end = ((idx + 1) / n).coerceIn(start + 0.08f, 1.0f)
        spans.add(EmphasisSpan(startRatio = start, endRatio = end, extraSemitones = 3.0f, durationStretch = 1.20f))
      }
    }
    return spans
  }

  /**
   * Memecah teks mentah menjadi frasa alami 3–8 kata berdasarkan tanda baca (! ? ... . ;)
   * lalu memotong kalimat panjang di koma (,) atau kata sambung tanpa memotong kata tengah.
   * Mengembalikan pasangan (rawPhraseDenganPenekanan, cleanPhraseUntukTTS).
   */
  fun splitIntoNaturalPhrasesWithRaw(rawText: String): List<Pair<String, String>> {
    val sanitizedRaw = rawText
      .replace(Regex("\\[[^\\]]*\\]"), " ")
      .replace(Regex("@[A-Za-z0-9_:\\-]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .trim('|', ':')
      .trim()
    if (sanitizedRaw.isBlank()) return emptyList()

    val placeholder = "\u0000ELLIPSIS\u0000"
    val protected = sanitizedRaw.replace("...", placeholder)
    val sentenceChunks = Regex("[^!?;.]+(?:[!?;.]+|$)")
      .findAll(protected)
      .map { it.value.replace(placeholder, "...").trim() }
      .filter { it.any { ch -> ch.isLetterOrDigit() } }
      .toList()
      .ifEmpty { listOf(sanitizedRaw) }

    val phrases = mutableListOf<String>()
    for (sentence in sentenceChunks) {
      val commaParts = sentence.split(Regex("(?<=,)\\s+")).map { it.trim() }.filter { it.isNotBlank() }
      for (part in commaParts) {
        val words = part.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size <= 8) {
          phrases.add(part)
        } else {
          // Break long clause into balanced 3–7 word chunks at conjunctions or target size
          var startIdx = 0
          while (startIdx < words.size) {
            val remaining = words.size - startIdx
            if (remaining <= 8) {
              phrases.add(words.subList(startIdx, words.size).joinToString(" "))
              break
            }
            // Look for conjunction break between offset 3..7
            var splitOffset = -1
            for (k in 3..minOf(7, remaining - 3)) {
              val wClean = words[startIdx + k].lowercase().trim(',', '.', '!', '?')
              if (wClean in CONJUNCTION_BREAKS) {
                splitOffset = k
                break
              }
            }
            if (splitOffset < 0) {
              splitOffset = minOf(5, remaining - 3).coerceAtLeast(3)
            }
            phrases.add(words.subList(startIdx, startIdx + splitOffset).joinToString(" "))
            startIdx += splitOffset
          }
        }
      }
    }

    return phrases.mapNotNull { rawP ->
      val clean = cleanSpokenText(rawP)
      if (clean.any { it.isLetterOrDigit() }) rawP to clean else null
    }
  }

  /**
   * Keeps full sentences intact (without breaking at commas or 3-8 word limits) so a locked voice
   * profile preserves 100% consistent register, pitch, and logat across the entire sentence.
   * Only splits when a single paragraph exceeds ~26 words at natural sentence boundaries.
   */
  fun splitCohesiveSentencesWithRaw(rawText: String): List<Pair<String, String>> {
    val sanitizedRaw = rawText
      .replace(Regex("\\[[^\\]]*\\]"), " ")
      .replace(Regex("@[A-Za-z0-9_:\\-]+"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .trim('|', ':')
      .trim()
    if (sanitizedRaw.isBlank()) return emptyList()

    val totalWords = sanitizedRaw.split(Regex("\\s+")).count { it.isNotBlank() }
    if (totalWords <= 26) {
      val clean = cleanSpokenText(sanitizedRaw)
      return if (clean.any { it.isLetterOrDigit() }) listOf(sanitizedRaw to clean) else emptyList()
    }

    val placeholder = "\u0000ELLIPSIS\u0000"
    val protected = sanitizedRaw.replace("...", placeholder)
    val sentences = Regex("[^!?;.]+(?:[!?;.]+|$)")
      .findAll(protected)
      .map { it.value.replace(placeholder, "...").trim() }
      .filter { it.any { ch -> ch.isLetterOrDigit() } }
      .toList()
      .ifEmpty { listOf(sanitizedRaw) }

    val grouped = mutableListOf<String>()
    val current = StringBuilder()
    var currentWords = 0
    for (s in sentences) {
      val wc = s.split(Regex("\\s+")).count { it.isNotBlank() }
      if (currentWords > 0 && currentWords + wc > 26) {
        grouped.add(current.toString().trim())
        current.clear()
        currentWords = 0
      }
      if (current.isNotEmpty()) current.append(' ')
      current.append(s)
      currentWords += wc
    }
    if (current.isNotEmpty()) {
      grouped.add(current.toString().trim())
    }

    return grouped.mapNotNull { rawS ->
      val clean = cleanSpokenText(rawS)
      if (clean.any { it.isLetterOrDigit() }) rawS to clean else null
    }
  }
}
