package com.example.tts

import java.util.UUID

/**
 * Modul pemisah perintah skrip (metadata, parameter DSP, jeda, dan tag @sfx)
 * dari teks yang benar-benar diucapkan TTS agar kode angka/simbol tidak pernah ikut dibaca.
 */
object TtsScriptParser {

  sealed interface ExecutionStep {
    data class Sfx(val tag: String, val line: DialogueLine) : ExecutionStep
    data class Pause(val durationMs: Int) : ExecutionStep
    data class Speech(
      val spokenText: String,
      val mood: ProsodyMood,
      val line: DialogueLine,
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
    "(pitch|p|speed|s|noise|nada|rhythm|noise_w|ritme|reverb|rev|r|pause|jeda|breath|napas|eq|mood|ekspresi|emosi|emotion)\\s*[:=]\\s*([^|\\]\\s,;]+)",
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
  fun expandLineToExecutionSteps(line: DialogueLine): List<ExecutionStep> {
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
            sub.copy(pauseAfterMs = line.pauseAfterMs)
          } else {
            sub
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

      // Scan inline tokens inside sub.text
      var tunedLine = sub
      var cursor = 0
      val tokens = REGEX_INLINE_TOKEN.findAll(sub.text).toList()

      fun emitCleanSpeech(rawChunk: String) {
        val cleaned = cleanSpokenText(rawChunk)
        if (cleaned.isBlank()) return
        val clauses = splitExpressiveClauses(cleaned)
        clauses.forEachIndexed { cIdx, clause ->
          val mood = inferProsodyMood(clause, tunedLine)
          val microPause = if (cIdx < clauses.lastIndex) {
            when {
              clause.endsWith("...") -> 260
              clause.endsWith("!") || clause.endsWith("?") -> 180
              else -> 110
            }
          } else {
            0
          }
          steps.add(
            ExecutionStep.Speech(
              spokenText = clause,
              mood = mood,
              line = tunedLine,
              postClausePauseMs = microPause,
            ),
          )
        }
      }

      if (tokens.isEmpty()) {
        emitCleanSpeech(sub.text)
      } else {
        for (tok in tokens) {
          if (tok.range.first > cursor) {
            emitCleanSpeech(sub.text.substring(cursor, tok.range.first))
          }
          val tokenStr = tok.value.trim()
          val sfxTag = extractStandaloneSfxTag(tokenStr)
          val pauseMs = parsePauseMs(tokenStr)
          when {
            sfxTag != null -> steps.add(ExecutionStep.Sfx(sfxTag, tunedLine))
            pauseMs != null -> steps.add(ExecutionStep.Pause(pauseMs))
            else -> {
              // Bracketed inline directive such as [pitch=1.25] or [kaget] — apply & strip!
              tunedLine = applyInlineParamsFromChunk(tokenStr, tunedLine)
            }
          }
          cursor = tok.range.last + 1
        }
        if (cursor < sub.text.length) {
          emitCleanSpeech(sub.text.substring(cursor))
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

  fun inferProsodyMood(text: String, line: DialogueLine): ProsodyMood {
    line.emotion.mood?.let { return it }
    val trimmed = text.trim()
    val lower = trimmed.lowercase()
    return when {
      trimmed.endsWith("?") || lower.startsWith("apakah ") || lower.startsWith("kenapa ") || lower.startsWith("kok ") ->
        ProsodyMood.QUESTION
      trimmed.endsWith("!") ||
        lower.contains("kaget") ||
        lower.contains("terkejut") ||
        lower.contains("tiba-tiba") ||
        lower.contains("melompat") ||
        lower.contains("harta karun") ->
        ProsodyMood.SHOCK
      trimmed.endsWith("...") ||
        lower.contains("hangat") ||
        lower.contains("senja") ||
        lower.contains("pelan") ||
        line.preset == VoiceCharacterPreset.BATIN_REVERB ->
        ProsodyMood.WARM_GENTLE
      line.preset == VoiceCharacterPreset.CERIA_MUDA ||
        line.preset == VoiceCharacterPreset.ANAK_KECIL ->
        ProsodyMood.CURIOUS
      else -> ProsodyMood.STORY_CADENCE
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

    for (param in parts.drop(1)) {
      result = applyInlineParamsFromChunk(param, result)
    }
    return result
  }

  private fun applyInlineParamsFromChunk(chunk: String, target: DialogueLine): DialogueLine {
    var result = target
    val lower = chunk.lowercase()

    // Support mood/emotion shorthand tags like [kaget] or [tanya]
    if (lower.contains("kaget") || lower.contains("seru") || lower.contains("shock")) {
      result = result.copy(
        pitchFactor = maxOf(result.pitchFactor, 1.14f),
        noiseScale = maxOf(result.noiseScale, 0.85f),
      )
    } else if (lower.contains("pelan") || lower.contains("bisik") || lower.contains("hangat")) {
      result = result.copy(
        speed = minOf(result.speed, 0.92f),
        eqPreset = EqPreset.WARM,
      )
    }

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
          val mv = v.lowercase()
          val mapped = when {
            mv.contains("kaget") || mv.contains("seru") || mv.contains("shock") || mv.contains("excited") ->
              VoiceEmotion.EXCITED
            mv.contains("tanya") || mv.contains("question") ->
              VoiceEmotion.QUESTION
            mv.contains("hangat") || mv.contains("pelan") || mv.contains("warm") || mv.contains("cerita") ->
              VoiceEmotion.WARM
            mv.contains("ceria") || mv.contains("curious") || mv.contains("lincah") ->
              VoiceEmotion.CURIOUS
            mv == "auto" || mv == "otomatis" ->
              VoiceEmotion.AUTO
            else -> null
          }
          if (mapped != null) result = result.copy(emotion = mapped)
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

  private fun splitExpressiveClauses(text: String): List<String> {
    // Keep "..." intact by protecting it first, then split on ! ? . ;
    val placeholder = "\u0000ELLIPSIS\u0000"
    val protected = text.replace("...", placeholder)
    val chunks = Regex("[^!?;.]+(?:[!?;.]+|$)")
      .findAll(protected)
      .map { it.value.replace(placeholder, "...").trim() }
      .filter { it.any { ch -> ch.isLetterOrDigit() } }
      .toList()
    return if (chunks.isEmpty()) listOf(text) else chunks
  }
}
