package com.example

import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun defaultLottieJson_isBalancedAnd40Seconds() {
    val file = java.io.File("src/main/assets/engine/default_lottie.json")
    assertTrue("default_lottie.json missing at ${file.absolutePath}", file.exists())
    val text = file.readText()
    assertTrue(text.contains("\"fr\": 30"))
    assertTrue(text.contains("\"op\": 1200"))
    assertTrue(text.contains("\"w\": 1280"))
    assertTrue(text.contains("\"h\": 720"))
    // Verify balanced braces/brackets outside strings
    var inStr = false
    var escaped = false
    val stack = ArrayDeque<Char>()
    for (ch in text) {
      if (escaped) { escaped = false; continue }
      if (ch == '\\' && inStr) { escaped = true; continue }
      if (ch == '"') { inStr = !inStr; continue }
      if (inStr) continue
      when (ch) {
        '{', '[' -> stack.addLast(ch)
        '}' -> {
          assertFalse("Unexpected }", stack.isEmpty())
          assertEquals('{', stack.removeLast())
        }
        ']' -> {
          assertFalse("Unexpected ]", stack.isEmpty())
          assertEquals('[', stack.removeLast())
        }
      }
    }
    assertTrue("Unclosed JSON delimiters: $stack", stack.isEmpty())
  }

  @Test
  fun parseScriptLines_parsesInlineParamsAndSfxTags() {
    val script = """
      [SFX | pitch=1.25 | speed=0.95 | reverb=0.22 | eq=BRIGHT | pause=800 | breath=false]: @sfx:cat_shock_leap
      [Kucing Hitam | pitch=1.30 | speed=1.10]: Meong!
      [Narator]: Di meja kayu dekat jendela, seberkas cahaya pagi menyinari sebungkus biskuit.
      Teks polos tanpa label
    """.trimIndent()

    val lines = com.example.ui.StudioViewModel.parseScriptLines(script)
    assertEquals(4, lines.size)

    val sfx = lines[0]
    assertEquals("SFX", sfx.speakerName)
    assertEquals("@sfx:cat_shock_leap", sfx.text)
    assertEquals(1.25f, sfx.pitchFactor, 0.001f)
    assertEquals(0.95f, sfx.speed, 0.001f)
    assertEquals(0.22f, sfx.reverbAmount, 0.001f)
    assertEquals(com.example.tts.EqPreset.BRIGHT, sfx.eqPreset)
    assertEquals(800, sfx.pauseAfterMs)
    assertFalse(sfx.includeBreath)
    assertTrue(com.example.tts.SherpaTtsEngine.isSfxLine(sfx))
    assertEquals("cat_shock_leap", com.example.tts.SherpaTtsEngine.extractSfxTag(sfx))

    val cat = lines[1]
    assertEquals(com.example.tts.VoiceCharacterPreset.ANAK_KECIL, cat.preset)
    assertEquals(1.30f, cat.pitchFactor, 0.001f)
    assertEquals(1.10f, cat.speed, 0.001f)
    assertFalse(com.example.tts.SherpaTtsEngine.isSfxLine(cat))

    val narrator = lines[2]
    assertEquals("Narator", narrator.speakerName)
    assertEquals(com.example.tts.VoiceCharacterPreset.NARATOR, narrator.preset)

    val plain = lines[3]
    assertEquals("Narator", plain.speakerName)
    assertEquals("Teks polos tanpa label", plain.text)
  }

  @Test
  fun synthesizeSfx_producesValidFiniteAudioAcrossAllCatAndGhibliTags() {
    val sr = 22050
    val tags = listOf(
      "window_breeze",
      "cat_steps_sniff",
      "sachet_crinkle",
      "cat_meow_curious",
      "cat_shock_leap",
      "eye_sparkle",
      "orbit_whoosh",
      "cat_purr_hug",
    )

    for (tag in tags) {
      val pcm = com.example.tts.AudioPostProcessor.synthesizeSfx(
        sfxTag = tag,
        sampleRate = sr,
        pitchFactor = 1.15f,
        speed = 1.0f,
        eqPreset = com.example.tts.EqPreset.WARM,
        reverbAmount = 0.2f,
      )
      assertTrue("SFX $tag returned empty buffer", pcm.size > sr / 2)
      var peak = 0f
      for (s in pcm) {
        assertFalse("NaN in SFX $tag", s.isNaN())
        assertFalse("Infinite in SFX $tag", s.isInfinite())
        val a = kotlin.math.abs(s)
        if (a > peak) peak = a
      }
      assertTrue("Silent output for SFX $tag", peak > 0.01f)
    }
  }

  @Test
  fun defaultSampleDialogue_isCompactOneLineAndStoryboardIs40Seconds() {
    val compactDefault = com.example.tts.TtsModelRepository.defaultSampleDialogue()
    assertEquals(1, compactDefault.size)
    assertFalse(com.example.tts.SherpaTtsEngine.isSfxLine(compactDefault.first()))
    assertEquals(com.example.tts.VoiceCharacterPreset.COWOK_ASIK, compactDefault.first().preset)
    assertEquals(0.94f, compactDefault.first().pitchFactor, 0.01f)

    val lines = com.example.tts.TtsModelRepository.catStoryboard40sDialogue()
    assertTrue("Expected at least 8 cues in 40s storyboard", lines.size >= 8)
    assertTrue(lines.all { com.example.tts.SherpaTtsEngine.isSfxLine(it) })

    val sr = 22050
    var totalSamples = 0L
    lines.forEachIndexed { idx, line ->
      val tag = com.example.tts.SherpaTtsEngine.extractSfxTag(line)!!
      val pcm = com.example.tts.AudioPostProcessor.synthesizeSfx(
        sfxTag = tag,
        sampleRate = sr,
        pitchFactor = line.pitchFactor,
        speed = line.speed,
        eqPreset = line.eqPreset,
        reverbAmount = line.reverbAmount,
      )
      totalSamples += pcm.size
      val pauseMs = if (idx < lines.lastIndex) line.pauseAfterMs else minOf(line.pauseAfterMs, 500)
      totalSamples += (sr * pauseMs) / 1000L
    }
    val totalSeconds = totalSamples.toDouble() / sr.toDouble()
    assertTrue("Expected ~36-44s total duration, got ${totalSeconds}s", totalSeconds in 35.0..44.0)

    val parsedEmotion = com.example.tts.TtsScriptParser.parseScriptLines(
      "[Narator | emosi=kaget | pitch=0.90]: Tiba-tiba biskuit itu jatuh."
    )
    assertEquals(1, parsedEmotion.size)
    assertEquals(com.example.tts.VoiceEmotion.KAGET, parsedEmotion.first().emotion)
    assertEquals(
      com.example.tts.ProsodyMood.SHOCK,
      com.example.tts.TtsScriptParser.inferProsodyMood(parsedEmotion.first().text, parsedEmotion.first()),
    )
  }

  @Test
  fun expandLineToExecutionSteps_neverSpeaksCommandsNumbersOrSfxTags() {
    // Simulate user pasting an entire mixed script directly into Teks Ucapan of card #1
    val messyLine = com.example.tts.DialogueLine(
      speakerName = "Narator",
      text = """
        ### Opsi B
        [SFX | pitch=1.00 | speed=0.95 | reverb=0.28 | eq=WARM | pause=150]: @sfx:window_breeze
        [Narator | pitch=1.12 | speed=1.00 | eq=WARM]: Cahaya pagi masuk lewat jendela. Tiba-tiba matanya tertuju pada sachet biskuit! Kok bisa?
        [pause=500]
        // komentar script tidak boleh dibaca
        [SFX]: @sfx:cat_shock_leap
      """.trimIndent(),
    )

    assertTrue(com.example.tts.TtsScriptParser.looksLikeStructuredScript(messyLine.text))

    val steps = com.example.tts.TtsScriptParser.expandLineToExecutionSteps(messyLine)
    val sfxSteps = steps.filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Sfx>()
    val speechSteps = steps.filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Speech>()
    val pauseSteps = steps.filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Pause>()

    assertEquals(2, sfxSteps.size)
    assertEquals("window_breeze", sfxSteps[0].tag)
    assertEquals("cat_shock_leap", sfxSteps[1].tag)
    assertTrue("Expected explicit pause steps", pauseSteps.isNotEmpty())

    // Ensure speech clauses were split cleanly with NO bracket tags, NO '@sfx:', NO 'pitch=', NO markdown
    assertEquals(3, speechSteps.size)
    assertEquals(com.example.tts.ProsodyMood.STORY_CADENCE, speechSteps[0].mood)
    assertEquals(com.example.tts.ProsodyMood.SHOCK, speechSteps[1].mood)
    assertEquals(com.example.tts.ProsodyMood.QUESTION, speechSteps[2].mood)

    for (sp in speechSteps) {
      assertFalse("Command leaked to speech: ${sp.spokenText}", sp.spokenText.contains("pitch", ignoreCase = true))
      assertFalse("SFX tag leaked to speech: ${sp.spokenText}", sp.spokenText.contains("@sfx", ignoreCase = true))
      assertFalse("Bracket leaked to speech: ${sp.spokenText}", sp.spokenText.contains("["))
      assertFalse("Comment leaked to speech: ${sp.spokenText}", sp.spokenText.contains("komentar", ignoreCase = true))
    }
  }

  @Test
  fun processLine_appliesExpressivePitchContourWithoutNaN() {
    val sr = 22050
    val len = sr // 1.0 second synthetic voiced signal at ~160Hz
    val dryVoice = FloatArray(len) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 160.0 * t) * 0.45 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 320.0 * t) * 0.20).toFloat()
    }

    for (mood in com.example.tts.ProsodyMood.entries) {
      val out = com.example.tts.AudioPostProcessor.processLine(
        rawSamples = dryVoice,
        sampleRate = sr,
        pitchFactor = 1.15f,
        eqPreset = com.example.tts.EqPreset.WARM,
        reverbAmount = 0.15f,
        prosodyMood = mood,
        expressiveness = 0.85f,
        intonationRange = 1.4f,
        emphasisSpans = listOf(com.example.tts.EmphasisSpan(0.2f, 0.5f, 3.0f, 1.2f)),
        energyGain = 1.12f,
      )
      assertTrue("Output too short for $mood", out.size >= len)
      var peak = 0f
      for (s in out) {
        assertFalse("NaN for $mood", s.isNaN())
        assertFalse("Inf for $mood", s.isInfinite())
        val a = kotlin.math.abs(s)
        if (a > peak) peak = a
      }
      assertTrue("Silent output for $mood", peak > 0.05f)
    }

    // Verify smooth crossfade concatenation
    val joined = com.example.tts.AudioPostProcessor.concatSegmentsWithCrossfade(
      segments = listOf(dryVoice to true, dryVoice to true),
      sampleRate = sr,
      crossfadeMs = 16,
    )
    val expectedFade = (sr * 16) / 1000
    assertEquals(dryVoice.size * 2 - expectedFade, joined.size)
  }

  @Test
  fun parseScriptLines_mapsCowokAsikAndWavRoundTripWithCubicResample() {
    val parsed = com.example.tts.TtsScriptParser.parseScriptLines(
      "[Cowok Asik | emosi=ceria | speed=1.08]: Wah liat nih, si kucing ketemu sachet biskuit!"
    )
    assertEquals(1, parsed.size)
    assertEquals(com.example.tts.VoiceCharacterPreset.COWOK_ASIK, parsed[0].preset)
    assertEquals(com.example.tts.VoiceEmotion.CERIA, parsed[0].emotion)
    assertEquals(1.08f, parsed[0].speed, 0.001f)

    // Write 16kHz sine WAV, read back, and cubic-resample to 22050Hz
    val srcRate = 16000
    val dstRate = 22050
    val srcSamples = FloatArray(srcRate / 2) { i ->
      (kotlin.math.sin(2.0 * kotlin.math.PI * 220.0 * i / srcRate) * 0.5).toFloat()
    }
    val tmpFile = java.io.File.createTempFile("test_roundtrip_", ".wav")
    try {
      com.example.tts.AudioPostProcessor.writeWavFile(srcSamples, srcRate, tmpFile)
      val (decoded, decodedRate) = com.example.tts.AudioPostProcessor.readWavFileAsMonoFloat(tmpFile)
      assertEquals(srcRate, decodedRate)
      assertEquals(srcSamples.size, decoded.size)

      val resampled = com.example.tts.AudioPostProcessor.resampleCubic(decoded, decodedRate, dstRate)
      val expectedLen = (dstRate / 2)
      assertTrue("Resampled length ${resampled.size} out of bounds", kotlin.math.abs(resampled.size - expectedLen) <= 4)
      for (s in resampled) {
        assertFalse(s.isNaN())
        assertFalse(s.isInfinite())
      }
    } finally {
      tmpFile.delete()
    }
  }

  @Test
  fun phraseChunkerAndRuleEngine_appliesInlineEmotionsEmphasisAndDeterministicSeed() {
    val dramaticLine = com.example.tts.DialogueLine(
      speakerName = "Cowok Asik",
      preset = com.example.tts.VoiceCharacterPreset.COWOK_ASIK,
      text = "[kaget] APA?! Kok bisa? [bisik] jangan keras-keras nanti si kucing bangun lalu melompat ke atas meja dekat jendela.",
    )
    val stepsA = com.example.tts.TtsScriptParser.expandLineToExecutionSteps(dramaticLine)
      .filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Speech>()
    val stepsB = com.example.tts.TtsScriptParser.expandLineToExecutionSteps(dramaticLine)
      .filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Speech>()

    assertTrue("Expected at least 4 chunks", stepsA.size >= 4)
    assertEquals(com.example.tts.VoiceEmotion.KAGET, stepsA[0].prosodyPlan.emotion)
    assertEquals(com.example.tts.ProsodyMood.SHOCK, stepsA[0].mood)
    assertEquals(com.example.tts.ProsodyMood.QUESTION, stepsA[1].mood)
    assertTrue("Expected emphasis span on ALL-CAPS APA?!", stepsA[0].prosodyPlan.emphasisSpans.isNotEmpty())

    // Subsequent chunks should obey [bisik] and be <= 8 words each
    assertEquals(com.example.tts.VoiceEmotion.BISIK, stepsA[2].prosodyPlan.emotion)
    for (st in stepsA) {
      val wc = st.spokenText.split(Regex("\\s+")).filter { it.isNotBlank() }.size
      assertTrue("Phrase exceeded 8 words ($wc): ${st.spokenText}", wc <= 8)
      assertFalse("Inline tag leaked: ${st.spokenText}", st.spokenText.contains("kaget", ignoreCase = true))
      assertFalse("Inline tag leaked: ${st.spokenText}", st.spokenText.contains("bisik", ignoreCase = true))
    }

    // Final phrase ends paragraph with statement -> PARAGRAPH_END
    assertTrue(stepsA.last().prosodyPlan.isParagraphEnd)
    assertEquals(com.example.tts.ProsodyMood.PARAGRAPH_END, stepsA.last().mood)

    // Seeded determinism check: identical text produces identical speed & basePitchFactor
    assertEquals(stepsA.size, stepsB.size)
    stepsA.indices.forEach { i ->
      assertEquals(stepsA[i].prosodyPlan.basePitchFactor, stepsB[i].prosodyPlan.basePitchFactor, 0.0001f)
      assertEquals(stepsA[i].prosodyPlan.speedFactor, stepsB[i].prosodyPlan.speedFactor, 0.0001f)
    }
  }

  @Test
  fun audioFileDecoder_estimatesMaleAndFemaleF0AndTransfersAcousticTimbre() {
    val sr = 16000
    // 1.5s harmonic male-like wave at 120 Hz + harmonics
    val maleWave = FloatArray((sr * 1.5f).toInt()) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 120.0 * t) * 0.45 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 240.0 * t) * 0.25 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 360.0 * t) * 0.12).toFloat()
    }
    // 1.5s harmonic female-like wave at 225 Hz + harmonics
    val femaleWave = FloatArray((sr * 1.5f).toInt()) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 225.0 * t) * 0.42 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 450.0 * t) * 0.22 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 2800.0 * t) * 0.14).toFloat()
    }

    val maleFile = java.io.File.createTempFile("clone_male_", ".wav")
    try {
      com.example.tts.AudioPostProcessor.writeWavFile(maleWave, sr, maleFile)
      val decodedMale = com.example.tts.AudioFileDecoder.decodeWavFileToReferenceAudio(maleFile)
      assertEquals(24000, decodedMale.sampleRate)
      assertTrue("Male F0 out of expected range: ${decodedMale.profile.estimatedF0Hz}", decodedMale.profile.estimatedF0Hz in 108f..132f)
      val maleMul = com.example.tts.AudioPostProcessor.computeClonedPitchMultiplier(decodedMale.profile)
      assertTrue("Expected lower pitch multiplier for male F0, got $maleMul", maleMul < 0.85f)

      val decodedFemale = com.example.tts.AudioFileDecoder.prepareReferenceAudio(femaleWave, sr, 24000)
      assertTrue("Female F0 out of expected range: ${decodedFemale.profile.estimatedF0Hz}", decodedFemale.profile.estimatedF0Hz in 205f..245f)
      val femaleMul = com.example.tts.AudioPostProcessor.computeClonedPitchMultiplier(decodedFemale.profile)
      assertTrue("Expected higher pitch multiplier for female F0, got $femaleMul", femaleMul > 1.05f)

      val eqTransferred = com.example.tts.AudioPostProcessor.applyAcousticVoiceProfile(
        samples = decodedFemale.samples,
        sampleRate = 24000,
        profile = decodedFemale.profile,
      )
      assertEquals(decodedFemale.samples.size, eqTransferred.size)
      var peak = 0f
      for (s in eqTransferred) {
        assertFalse(s.isNaN())
        assertFalse(s.isInfinite())
        val a = kotlin.math.abs(s)
        if (a > peak) peak = a
      }
      assertTrue("Transferred audio silent", peak > 0.05f)
    } finally {
      maleFile.delete()
    }
  }

  @Test
  fun cloneModelCatalog_containsValidPocketTtsZeroShotFileList() {
    val models = com.example.tts.TtsModelRepository.BUILTIN_CLONE_MODELS
    assertTrue(models.isNotEmpty())
    val pocket = models.first { it.id == com.example.tts.TtsModelRepository.DEFAULT_CLONE_MODEL_ID }
    val requiredNames = setOf(
      "lm_flow.int8.onnx",
      "lm_main.int8.onnx",
      "encoder.onnx",
      "decoder.int8.onnx",
      "text_conditioner.onnx",
      "vocab.json",
      "token_scores.json",
    )
    assertEquals(requiredNames, pocket.files.map { it.fileName }.toSet())
    assertTrue(pocket.files.all { it.url.startsWith("https://huggingface.co/") })
  }

  @Test
  fun eightBandSpectralAnalysis_and_sourceToTargetTimbreTransfer_workCleanly() {
    val sr = 22050
    val len = sr // 1 second
    // Bass-heavy voice (dominant 110Hz + 230Hz)
    val bassVoice = FloatArray(len) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 110.0 * t) * 0.55 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 230.0 * t) * 0.35 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 2150.0 * t) * 0.04).toFloat()
    }
    // Bright voice (dominant 2150Hz + 3400Hz + 220Hz fundamental)
    val brightVoice = FloatArray(len) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 220.0 * t) * 0.25 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 2150.0 * t) * 0.35 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 3400.0 * t) * 0.25).toFloat()
    }

    val bassProfile = com.example.tts.AudioFileDecoder.analyzeAcousticProfile(bassVoice, sr)
    val brightProfile = com.example.tts.AudioFileDecoder.analyzeAcousticProfile(brightVoice, sr)

    assertEquals(8, bassProfile.spectralBandsDb.size)
    assertEquals(8, brightProfile.spectralBandsDb.size)
    bassProfile.spectralBandsDb.forEach { b ->
      assertFalse(b.isNaN())
      assertFalse(b.isInfinite())
    }
    // Band 0 (110Hz) should be higher than Band 6 (3400Hz) on bassVoice, and lower on brightVoice
    assertTrue(
      "Expected bass band > treble band on bassVoice: ${bassProfile.spectralBandsDb}",
      bassProfile.spectralBandsDb[0] > bassProfile.spectralBandsDb[6],
    )
    assertTrue(
      "Expected bright treble band > bass band on brightVoice: ${brightProfile.spectralBandsDb}",
      brightProfile.spectralBandsDb[6] > brightProfile.spectralBandsDb[0],
    )

    val alignedPitch = com.example.tts.AudioPostProcessor.computeClonedPitchMultiplier(
      profile = bassProfile,
      sourceNominalF0Hz = brightProfile.estimatedF0Hz,
    )
    assertTrue("Expected downward pitch multiplier toward bass F0, got $alignedPitch", alignedPitch < 0.85f)

    val matched = com.example.tts.AudioPostProcessor.applyAcousticVoiceProfile(
      samples = brightVoice,
      sampleRate = sr,
      profile = bassProfile,
      sourceProfile = brightProfile,
    )
    assertEquals(brightVoice.size, matched.size)
    var peak = 0f
    for (s in matched) {
      assertFalse(s.isNaN())
      assertFalse(s.isInfinite())
      val a = kotlin.math.abs(s)
      if (a > peak) peak = a
    }
    assertTrue("Matched audio silent", peak > 0.05f)
  }

  @Test
  fun preserveSentenceUnity_keepsMultiClauseSentenceIntactWithZeroJitter() {
    val multiClauseLine = com.example.tts.DialogueLine(
      speakerName = "Tokoh A",
      preset = com.example.tts.VoiceCharacterPreset.COWOK_ASIK,
      text = "Pagi ini aku sempat kaget melihat kucing hitam itu melompat ke meja dekat jendela, lalu dia langsung duduk santai.",
      lockVoice = true,
      clonedVoiceId = "profile_a",
    )

    val lockedSteps = com.example.tts.TtsScriptParser.expandLineToExecutionSteps(
      line = multiClauseLine,
      preserveSentenceUnity = true,
    ).filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Speech>()

    // Must remain 1 single cohesive sentence so the speaker's voice never shifts mid-sentence
    assertEquals(1, lockedSteps.size)
    val plan = lockedSteps.first().prosodyPlan
    assertEquals(com.example.tts.VoiceEmotion.AUTO, plan.emotion)
    assertEquals(0.72f, plan.noiseScale, 0.0001f)
    assertEquals(0.88f, plan.noiseScaleW, 0.0001f)
    assertTrue(plan.emphasisSpans.isEmpty())
    assertFalse(plan.hasInitialWordLift)

    // Explicit [kaget] ... [bisik] ... tags remain supported even when voice is locked
    val explicitTagLine = multiClauseLine.copy(
      text = "[kaget] Astaga benarkah itu?! [bisik] Jangan beritahu siapa pun soal ini.",
    )
    val tagSteps = com.example.tts.TtsScriptParser.expandLineToExecutionSteps(
      line = explicitTagLine,
      preserveSentenceUnity = true,
    ).filterIsInstance<com.example.tts.TtsScriptParser.ExecutionStep.Speech>()
    assertEquals(2, tagSteps.size)
    assertEquals(com.example.tts.VoiceEmotion.KAGET, tagSteps[0].prosodyPlan.emotion)
    assertEquals(com.example.tts.VoiceEmotion.BISIK, tagSteps[1].prosodyPlan.emotion)
  }

  @Test
  fun flatPitchShiftOnly_and_multiProfileLockDefaults_workCleanly() {
    val sr = 22050
    val len = sr
    val dryVoice = FloatArray(len) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 180.0 * t) * 0.45 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 360.0 * t) * 0.22).toFloat()
    }

    for (pitch in listOf(0.82f, 1.0f, 1.24f)) {
      val out = com.example.tts.AudioPostProcessor.processLine(
        rawSamples = dryVoice,
        sampleRate = sr,
        pitchFactor = pitch,
        eqPreset = com.example.tts.EqPreset.NATURAL,
        reverbAmount = 0.08f,
        usePitchContour = false,
        flatPitchShiftOnly = true,
      )
      assertTrue("Output too short for pitch $pitch", out.size >= (len * 0.9f).toInt())
      var peak = 0f
      for (s in out) {
        assertFalse("NaN in flatPitchShiftOnly ($pitch)", s.isNaN())
        assertFalse("Inf in flatPitchShiftOnly ($pitch)", s.isInfinite())
        val a = kotlin.math.abs(s)
        if (a > peak) peak = a
      }
      assertTrue("Silent output in flatPitchShiftOnly ($pitch)", peak > 0.05f)
    }

    val profile1 = com.example.tts.ClonedVoiceProfile(
      id = "p1",
      name = "Andi",
      sourceType = com.example.tts.ClonedVoiceSourceType.RECORDING,
      sourceLabel = "Mik",
      wavPath = "/tmp/p1.wav",
      estimatedF0Hz = 122f,
    )
    assertTrue(profile1.isLocked)

    val line1 = com.example.tts.DialogueLine(speakerName = "Andi", text = "Halo", clonedVoiceId = profile1.id)
    val lineNoClone = com.example.tts.DialogueLine(
      speakerName = "Narator",
      text = "Tanpa klon",
      clonedVoiceId = com.example.tts.DialogueLine.CLONE_NONE,
    )
    assertTrue(line1.lockVoice)
    assertEquals("p1", line1.clonedVoiceId)
    assertEquals(com.example.tts.DialogueLine.CLONE_NONE, lineNoClone.clonedVoiceId)
  }

  @Test
  fun calibrateCharacterEmotion_scalesSafelyAcrossRegistersAndCompensatesFormants() {
    val deepBassProfile = com.example.tts.AcousticVoiceProfile(
      estimatedF0Hz = 108f,
      warmthScore = 0.82f,
      brightnessScore = 0.30f,
    )
    val brightHighProfile = com.example.tts.AcousticVoiceProfile(
      estimatedF0Hz = 242f,
      warmthScore = 0.32f,
      brightnessScore = 0.80f,
    )

    val bassShockAuto = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = deepBassProfile,
      emotion = com.example.tts.VoiceEmotion.KAGET,
      baseSpeed = 1.0f,
      responsiveness = com.example.tts.EmotionResponsiveness.AUTO,
    )
    val bassShockSubtle = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = deepBassProfile,
      emotion = com.example.tts.VoiceEmotion.KAGET,
      baseSpeed = 1.0f,
      responsiveness = com.example.tts.EmotionResponsiveness.SUBTLE,
    )
    val bassShockExp = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = deepBassProfile,
      emotion = com.example.tts.VoiceEmotion.KAGET,
      baseSpeed = 1.0f,
      responsiveness = com.example.tts.EmotionResponsiveness.EXPRESSIVE,
    )

    // Deep bass speaker's shocked upward jump stays grounded (won't jump +4st into thin falsetto)
    assertTrue("Expected deep bass KAGET <= 2.6 st, got ${bassShockAuto.effectivePitchSemitones}",
      bassShockAuto.effectivePitchSemitones in 1.5f..2.6f)
    assertTrue(bassShockSubtle.effectivePitchSemitones < bassShockAuto.effectivePitchSemitones)
    assertTrue(bassShockAuto.effectivePitchSemitones <= bassShockExp.effectivePitchSemitones)

    val highSadAuto = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = brightHighProfile,
      emotion = com.example.tts.VoiceEmotion.SEDIH,
      baseSpeed = 1.0f,
      responsiveness = com.example.tts.EmotionResponsiveness.AUTO,
    )
    // High bright speaker's low emotion stays inside its feminine/high floor without dropping into male bass
    assertTrue("Expected high voice SEDIH >= -2.1 st, got ${highSadAuto.effectivePitchSemitones}",
      highSadAuto.effectivePitchSemitones in -2.1f..-0.8f)

    // Bright voice keeps broader melodic intonation range than deep bass voice
    val highShockAuto = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
      profile = brightHighProfile,
      emotion = com.example.tts.VoiceEmotion.KAGET,
      baseSpeed = 1.0f,
      responsiveness = com.example.tts.EmotionResponsiveness.AUTO,
    )
    assertTrue(highShockAuto.calibratedIntonationRange > bassShockAuto.calibratedIntonationRange)

    // Verify formant-compensated 8-band spectral transfer works cleanly when appliedPitchMultiplier != 1.0
    val sr = 22050
    val srcWave = FloatArray(sr) { i ->
      val t = i.toDouble() / sr
      (kotlin.math.sin(2.0 * kotlin.math.PI * 165.0 * t) * 0.45 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 330.0 * t) * 0.22 +
        kotlin.math.sin(2.0 * kotlin.math.PI * 1300.0 * t) * 0.14).toFloat()
    }
    val srcProfile = com.example.tts.AudioFileDecoder.analyzeAcousticProfile(srcWave, sr)
    for (warp in listOf(0.76f, 1.26f)) {
      val compensated = com.example.tts.AudioPostProcessor.applyAcousticVoiceProfile(
        samples = srcWave,
        sampleRate = sr,
        profile = deepBassProfile,
        sourceProfile = srcProfile,
        appliedPitchMultiplier = warp,
      )
      assertEquals(srcWave.size, compensated.size)
      var peak = 0f
      for (s in compensated) {
        assertFalse("NaN for warp=$warp", s.isNaN())
        assertFalse("Inf for warp=$warp", s.isInfinite())
        val a = kotlin.math.abs(s)
        if (a > peak) peak = a
      }
      assertTrue("Silent compensated output for warp=$warp", peak > 0.05f)
    }
  }

  @Test
  fun officialGodot4RuntimeAssets_and_isolatedHostPages_areValid() {
    val godotJs = java.io.File("src/main/assets/godot_web/godot.js")
    val godotWasm = java.io.File("src/main/assets/godot_web/godot.wasm")
    val godotPck = java.io.File("src/main/assets/godot_web/godot_host.pck")
    val worklet = java.io.File("src/main/assets/godot_web/godot.audio.worklet.js")
    val runnerHtml = java.io.File("src/main/assets/engine/godot_runner.html")
    val defaultGd = java.io.File("src/main/assets/engine/default_godot.gd")
    val rendererFile = java.io.File("src/main/assets/engine/renderer.html")
    val oldEngineJs = java.io.File("src/main/assets/engine/godot2d_engine.js")
    val oldSceneJs = java.io.File("src/main/assets/engine/default_godot2d.js")

    assertTrue("godot.js missing", godotJs.exists())
    if (godotWasm.exists()) {
      assertTrue("godot.wasm corrupt", godotWasm.length() > 10_000_000L)
    } else {
      val wfText = java.io.File("../.github/workflows/build-apk.yml").readText()
      assertTrue("build-apk.yml must download godot.wasm", wfText.contains("godot.wasm"))
    }
    assertTrue("godot_host.pck missing", godotPck.exists() && godotPck.length() > 1024L)
    assertTrue("godot.audio.worklet.js missing", worklet.exists())
    assertTrue("godot_runner.html missing", runnerHtml.exists())
    assertTrue("default_godot.gd missing", defaultGd.exists())
    assertTrue("renderer.html missing", rendererFile.exists())
    assertFalse("legacy godot2d_engine.js should be removed", oldEngineJs.exists())
    assertFalse("legacy default_godot2d.js should be removed", oldSceneJs.exists())

    // Verify godot_host.pck has valid GDPC header
    val header = ByteArray(4)
    godotPck.inputStream().use { it.read(header) }
    assertEquals("GDPC", String(header, Charsets.US_ASCII))

    // Verify godot_runner.html is purely Godot 4 WASM + Mp4Muxer and catches boot failures
    val runnerText = runnerHtml.readText()
    assertTrue(runnerText.contains("../godot_web/godot.js"))
    assertTrue(runnerText.contains("godot_host.pck"))
    assertTrue(runnerText.contains("preserveDrawingBuffer: true"))
    assertTrue(runnerText.contains("window.GodotNative"))
    assertTrue(runnerText.contains("unhandledrejection"))
    assertTrue(runnerText.contains("showFatalBootError"))
    assertFalse("godot_runner.html must not mix three.min.js", runnerText.contains("three.min.js"))
    assertFalse("godot_runner.html must not mix lottie_engine.js", runnerText.contains("lottie_engine.js"))

    // Verify godot.js handles Android WebView XHR loading, WASM fallback, and promise rejections
    val godotJsText = godotJs.readText()
    assertTrue(godotJsText.contains("loadViaXhr"))
    assertTrue(godotJsText.contains("appassets.androidplatform.net"))
    assertTrue(godotJsText.contains("fallbackInstantiate"))
    assertTrue(godotJsText.contains(".catch(reject)"))

    // Verify APK noCompress for wasm/pck and EngineHost 404 safety
    val buildGradleText = java.io.File("build.gradle.kts").readText()
    assertTrue(buildGradleText.contains("\"wasm\""))
    assertTrue(buildGradleText.contains("\"pck\""))
    val engineHostText = java.io.File("src/main/java/com/example/render/EngineHost.kt").readText()
    assertTrue(engineHostText.contains("Content-Length"))
    assertTrue(engineHostText.contains("notFoundAssetResponse"))

    // Verify default_godot.gd is pure Godot 4 GDScript
    val gdText = defaultGd.readText()
    assertTrue(gdText.contains("extends Node2D"))
    assertTrue(gdText.contains("SkyParallaxNode"))
    assertFalse("ParallaxBackground desyncs paused preview", gdText.contains("ParallaxBackground"))
    assertTrue(gdText.contains("Camera2D"))
    assertTrue(gdText.contains("func _apply_time(new_t: float)"))

    // Verify renderer.html cleanly hosts Three.js & Lottie only
    val html = rendererFile.readText()
    assertFalse(html.contains("godot2d_engine.js"))
    assertFalse(html.contains("cvGodot2d"))
    assertFalse(html.contains("loadAndRunGodot2d"))
    assertFalse(html.contains("sourceType === \"GODOT_2D\""))

    val types = com.example.render.AnimationSourceType.entries
    assertEquals(3, types.size)
    assertTrue(types.contains(com.example.render.AnimationSourceType.GODOT_2D))
    assertTrue(types.contains(com.example.render.AnimationSourceType.THREEJS))
    assertTrue(types.contains(com.example.render.AnimationSourceType.LOTTIE))
  }

  @Test
  fun godotSceneImporter_acceptsGdTscnPckAndRejectsBinaryScnOrJs() {
    val gdRes = com.example.render.GodotSceneImporter.importBytes(
      "extends Node2D\nfunc _apply_time(t: float) -> void:\n\tqueue_redraw()".toByteArray(),
      "ghibli_scene.gd",
    )
    assertTrue(gdRes is com.example.render.GodotImportResult.ReadyGdScript)
    assertTrue((gdRes as com.example.render.GodotImportResult.ReadyGdScript).gdCode.contains("extends Node2D"))

    val tscn = """
      [gd_scene load_steps=2 format=3]
      [node name="Main" type="Node2D"]
      [node name="SkyCam" type="Camera2D" parent="."]
      position = Vector2(24, -10)
    """.trimIndent()
    val tscnRes = com.example.render.GodotSceneImporter.importBytes(tscn.toByteArray(), "bukit.tscn")
    assertTrue(tscnRes is com.example.render.GodotImportResult.ReadyTscn)
    assertTrue((tscnRes as com.example.render.GodotImportResult.ReadyTscn).tscnText.contains("[gd_scene"))

    val pckHeader = "GDPC\u0002\u0000\u0000\u0000\u0004\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
    val pckRes = com.example.render.GodotSceneImporter.importBytes(pckHeader, "game.pck")
    assertTrue(pckRes is com.example.render.GodotImportResult.ReadyPckBase64)
    val pckOk = pckRes as com.example.render.GodotImportResult.ReadyPckBase64
    assertEquals("game.pck", pckOk.fileName)
    assertTrue(pckOk.base64.startsWith("R0RQQ"))

    val scnRes = com.example.render.GodotSceneImporter.importBytes(
      "RSRC\u0000\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1),
      "binary.scn",
    )
    assertTrue(scnRes is com.example.render.GodotImportResult.Unsupported)

    val jsRes = com.example.render.GodotSceneImporter.importBytes(
      "const s = new THREE.Scene(); return (t, i) => {};".toByteArray(),
      "custom_three.js",
    )
    assertTrue(jsRes is com.example.render.GodotImportResult.Unsupported)
  }

  @Test
  fun studioBotolModule_meetsSpekContractAndNoDoubleView() {
    val botolHtml = java.io.File("src/main/assets/engine/studio_botol.html")
    assertTrue("studio_botol.html missing", botolHtml.exists())
    val html = botolHtml.readText()

    // B3: Dilarang localStorage, wajib IndexedDB
    assertFalse("Must not use localStorage", html.contains("localStorage"))
    assertTrue("Must use IndexedDB", html.contains("indexedDB.open"))

    // J1: Warna gelap, aksen oranye/hijau, tombol >= 48px
    assertTrue(html.contains("#ff9f6b"))
    assertTrue(html.contains("#3d8b4f"))
    assertTrue(html.contains("min-height: 48px"))

    // C & D: Geometri LatheGeometry, 12 aksi sesuai SPEK_STUDIO_BOTOL
    assertTrue(html.contains("THREE.LatheGeometry"))
    val actions = listOf(
      "diam", "hop", "lompat", "guling", "goyang", "kaget",
      "sedih", "marah", "mengintip", "tumbang", "bicara", "berpindah"
    )
    for (act in actions) {
      assertTrue("Missing action $act", html.contains("\"$act\"") || html.contains("'$act'") || html.contains("$act:"))
    }

    // E: OrthographicCamera + 7 preset kamera sesuai SPEK_STUDIO_BOTOL
    assertTrue(html.contains("THREE.OrthographicCamera"))
    val presets = listOf(
      "lebar", "sedang", "dekat", "ikuti", "dorong", "goyang", "miring"
    )
    for (preset in presets) {
      assertTrue("Missing camera preset $preset", html.contains("\"$preset\""))
    }

    // F, H, I: 5 emosi, 7 SFX, 6 efek
    for (em in listOf("tenang", "ceria", "kaget", "sedih", "marah")) {
      assertTrue("Missing emotion $em", html.contains(em))
    }
    for (sfx in listOf("hop", "mendarat", "whoosh", "kilau", "percik", "goyang", "kerut")) {
      assertTrue("Missing SFX $sfx", html.contains("\"$sfx\""))
    }
    for (fx in listOf("debu_cahaya", "kilau", "percik", "hati", "vignette", "blur_latar")) {
      assertTrue("Missing FX $fx", html.contains("\"$fx\""))
    }

    // G, L: Suara HP, WebAudio fallback, Gemini AbortController, WebM export
    assertTrue(html.contains("AndroidBotolBridge"))
    assertTrue(html.contains("speechSynthesis"))
    assertTrue(html.contains("AbortController"))
    assertTrue(html.contains("captureStream(30)"))

    // Perbaikan bug preview bertumpuk 2
    val engineHost = java.io.File("src/main/java/com/example/render/EngineHost.kt").readText()
    assertTrue(engineHost.contains("removeAllViews()"))
    val scriptRepo = java.io.File("src/main/java/com/example/render/ScriptRepository.kt").readText()
    assertTrue(scriptRepo.contains("DEFAULT_GODOT_GD_VERSION = 2"))
    val mainActivity = java.io.File("src/main/java/com/example/MainActivity.kt").readText()
    assertTrue(mainActivity.contains("BotolStudioScreen"))
  }

  @Test
  fun pemecahSukuKataId_splitsIndonesianWordsCorrectly() {
    assertEquals(listOf("ke", "na", "pa"), com.example.tts.PemecahSukuKataId.pecahKata("kenapa"))
    assertEquals(listOf("me", "nger", "ti"), com.example.tts.PemecahSukuKataId.pecahKata("mengerti"))
    assertEquals(listOf("ma", "ta", "ha", "ri"), com.example.tts.PemecahSukuKataId.pecahKata("matahari"))
    assertEquals(listOf("ber", "main"), com.example.tts.PemecahSukuKataId.pecahKata("bermain"))
    assertEquals(listOf("pan", "tai"), com.example.tts.PemecahSukuKataId.pecahKata("pantai"))
    assertEquals(listOf("syu", "kur"), com.example.tts.PemecahSukuKataId.pecahKata("syukur"))
    assertEquals(listOf("khu", "sus"), com.example.tts.PemecahSukuKataId.pecahKata("khusus"))
    assertEquals(1, com.example.tts.PemecahSukuKataId.indeksTekanan(3))
    assertEquals(0, com.example.tts.PemecahSukuKataId.indeksTekanan(1))
  }

  @Test
  fun penyusunNotasi_enforcesSentenceRulesCapsClampingAndSeedDeterminism() {
    val a = com.example.tts.PenyusunNotasi.buat(
      teks = "Eh, apa ITU?",
      emosi = "kaget",
      bobot = com.example.tts.VoiceWeight.RINGAN,
      seed = 7,
    )
    val b = com.example.tts.PenyusunNotasi.buat(
      teks = "Eh, apa ITU?",
      emosi = "kaget",
      bobot = com.example.tts.VoiceWeight.RINGAN,
      seed = 7,
    )
    assertEquals(a.toJsonString(false), b.toJsonString(false))
    assertEquals(3, a.kata.size)
    // Kata terakhir berakhiran "?" mendapat lonjakan tanda tanya dan jeda >= 200ms
    val lastWord = a.kata.last()
    assertTrue(lastWord.jeda >= 200)
    assertTrue(lastWord.suku.last().isCaps)

    // Validasi penjepitan batas (bagian 3.5 SPEK): st [-8..8], dur [0.6..1.8], db [-8..8], jeda [0..1500]
    val extreme = com.example.tts.NotasiKalimat(
      teks = "Uji batas",
      kata = listOf(
        com.example.tts.NotasiKata(
          k = "Uji",
          suku = listOf(
            com.example.tts.NotasiSukuKata("u", listOf(-25f, 40f), dur = 5.0f, db = -30f),
          ),
          jeda = 9999,
        ),
      ),
    ).normalized()
    val normSy = extreme.kata.first().suku.first()
    assertEquals(-8f, normSy.st[0], 0.001f)
    assertEquals(8f, normSy.st[1], 0.001f)
    assertEquals(1.8f, normSy.dur, 0.001f)
    assertEquals(-8f, normSy.db, 0.001f)
    assertEquals(1500, extreme.kata.first().jeda)

    // Round-trip JSON bagian 3.2
    val parsedBack = com.example.tts.NotasiKalimat.fromJsonString(a.toJsonString(true))
    assertNotNull(parsedBack)
    assertEquals(a.kata.size, parsedBack!!.kata.size)
  }

  @Test
  fun ttsScriptParser_preservesLegacyScriptsAndParsesBobotSeedDatar() {
    val legacyAndNew = """
      [Narator | pitch=1.02 | speed=0.95 | reverb=0.16 | eq=WARM | pause=250]: Di meja kayu dekat jendela.
      [Kucing | emosi=ceria | bobot=ringan | voice=kucing1 | seed=7]: Meong, lihat apa itu!
      [Tokoh Berat | emosi=datar | bobot=berat | seed=12]: Jangan mendekat dulu.
    """.trimIndent()
    val lines = com.example.tts.TtsScriptParser.parseScriptLines(legacyAndNew)
    assertEquals(3, lines.size)

    // Baris lama tanpa emosi= tetap memetakan ke "datar" di notasi dan menjaga nilai pitch/speed/reverb/eq/pause
    assertEquals("Narator", lines[0].speakerName)
    assertEquals("datar", com.example.tts.NotationDefaults.mapVoiceEmotionToNotationKey(lines[0].emotion))
    assertEquals(com.example.tts.VoiceWeight.NORMAL, lines[0].weight)
    assertEquals(1.02f, lines[0].pitchFactor, 0.001f)
    assertEquals(0.95f, lines[0].speed, 0.001f)
    assertEquals(0.16f, lines[0].reverbAmount, 0.001f)
    assertEquals(com.example.tts.EqPreset.WARM, lines[0].eqPreset)
    assertEquals(250, lines[0].pauseAfterMs)

    // Baris baru mendukung bobot= & seed= & emosi=datar
    assertEquals(com.example.tts.VoiceEmotion.CERIA, lines[1].emotion)
    assertEquals(com.example.tts.VoiceWeight.RINGAN, lines[1].weight)
    assertEquals(7, lines[1].seed)

    assertEquals(com.example.tts.VoiceEmotion.DATAR, lines[2].emotion)
    assertEquals(com.example.tts.VoiceWeight.BERAT, lines[2].weight)
    assertEquals(12, lines[2].seed)
  }

  @Test
  fun notationAcceptanceRunner_passesAllU1ThroughU6Checks() {
    val results = com.example.tts.NotationAcceptanceRunner.runUnitLevelChecks()
    assertEquals(6, results.size)
    for (item in results) {
      assertTrue("${item.code} failed: ${item.detail}", item.passed)
    }
    // Jalur Notasi (Beta) wajib default OFF sesuai CETAK BIRU bagian 5 L1
    assertFalse(com.example.tts.NotationSystemConfig().jalurNotasiBeta)
  }
}



