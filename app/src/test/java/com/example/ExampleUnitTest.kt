package com.example

import com.example.render.AnimationSourceType
import com.example.render.GeminiAnimationService
import com.example.render.ScriptRepository
import com.example.render.ToonAssetCategory
import com.example.render.ToonAssetItem
import com.example.render.ToonProjectFile
import com.example.render.ToonMotion
import com.example.render.ToonNodeGraph
import com.example.render.ToonSceneSpec
import com.example.render.ToonStyle
import com.example.tts.WavAudioUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ExampleUnitTest {

  @Test
  fun defaultLottieJson_isBalancedAnd40Seconds() {
    val file = File("src/main/assets/engine/default_lottie.json")
    assertTrue("default_lottie.json missing at ${file.absolutePath}", file.exists())
    val text = file.readText()
    assertTrue(text.contains("\"fr\": 30"))
    assertTrue(text.contains("\"op\": 1200"))
    assertTrue(text.contains("\"w\": 1280"))
    assertTrue(text.contains("\"h\": 720"))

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
  fun engineAssets_includeGhibliEngineToonAssetsAndLottie() {
    val renderer = File("src/main/assets/engine/renderer.html")
    val ghibliEngine = File("src/main/assets/engine/ghibli_engine.js")
    val defaultScene = File("src/main/assets/engine/default_scene.js")
    val lottieEngine = File("src/main/assets/engine/lib/lottie_engine.js")
    val threeMin = File("src/main/assets/engine/lib/three.min.js")
    val mp4Muxer = File("src/main/assets/engine/lib/mp4-muxer.js")

    assertTrue(renderer.exists())
    assertTrue(ghibliEngine.exists())
    assertTrue(defaultScene.exists())
    assertTrue(lottieEngine.exists())
    assertTrue(threeMin.exists())
    assertTrue(mp4Muxer.exists())

    val html = renderer.readText()
    assertTrue(html.contains("loadAndRunToonScene"))
    assertTrue(html.contains("loadAndRunScript"))
    assertTrue(html.contains("loadAndRunLottie"))
    assertTrue(html.contains("ghibli_engine.js"))
    assertFalse(html.contains("godot_runner.html"))

    val ghibli = ghibliEngine.readText()
    assertTrue(ghibli.contains("createCharacter"))
    assertTrue(ghibli.contains("createSet"))
    assertTrue(ghibli.contains("createMovingProp"))
    assertTrue(ghibli.contains("createStaticProp"))
    assertTrue(ghibli.contains("registerCustomAssets"))
    assertTrue(ghibli.contains("createCustomCharacter"))
    assertTrue(ghibli.contains("createCustomSet"))
    assertTrue(html.contains("registerCustomAssets"))
    assertTrue(html.contains("custom_dna"))

    val types = AnimationSourceType.entries
    assertEquals(3, types.size)
    assertTrue(types.contains(AnimationSourceType.THREEJS_2D))
    assertTrue(types.contains(AnimationSourceType.THREEJS_SCRIPT))
    assertTrue(types.contains(AnimationSourceType.LOTTIE))

    assertTrue(ToonAssetCategory.entries.contains(ToonAssetCategory.MOVING_PROP))
    assertTrue(ToonAssetCategory.entries.contains(ToonAssetCategory.STATIC_PROP))
    assertEquals(3000, ToonSceneSpec.MAX_PROMPT_LENGTH)
    assertEquals(".toonproj", ToonProjectFile.PROJECT_EXTENSION)
    assertEquals("toonforge-project/v1", ToonProjectFile.PROJECT_FORMAT_VERSION)
  }

  @Test
  fun toonProjectFile_preservesCustomAssetCatalogJsonAndAccentHex() {
    val customItem = ToonAssetItem(
      id = "custom_fox_01",
      name = "Rubah Syal",
      category = ToonAssetCategory.CHARACTER,
      isStarter = false,
      codeCallHint = """ToonAssets.createCharacter("custom_fox_01")""",
      customSpecJson = """{"archetype":"quadruped","primaryHex":"#EA580C"}""",
      accentHex = "#EA580C",
    )
    assertEquals("#EA580C", customItem.accentHex)
    assertTrue(customItem.customSpecJson.contains("quadruped"))

    val bundle = ToonProjectFile(
      title = "Petualangan Rubah",
      customAssetCatalogJson = """[{"id":"custom_fox_01","name":"Rubah Syal","category":"CHARACTER","accentHex":"#EA580C","spec":{"archetype":"quadruped"}}]""",
    )
    assertEquals("Petualangan Rubah", bundle.title)
    assertTrue(bundle.customAssetCatalogJson.contains("custom_fox_01"))

    val renderState = File("src/main/java/com/example/render/RenderState.kt").readText()
    assertTrue(renderState.contains("customAssetCatalogJson"))
    assertTrue(renderState.contains("customSpecJson"))
    val repoSrc = File("src/main/java/com/example/render/ScriptRepository.kt").readText()
    assertTrue(repoSrc.contains("buildCustomCatalogJson"))
    assertTrue(repoSrc.contains("readCompressedReferenceImage"))
  }

  @Test
  fun geminiModelNormalization_handlesPrefixesUrlsSpacesAndApiKeyGuard() {
    assertEquals("gemini-3.5-flash-lite", GeminiAnimationService.normalizeGeminiModelName(""))
    assertEquals("gemini-3.5-flash-lite", GeminiAnimationService.normalizeGeminiModelName("models/gemini-3.5-flash-lite"))
    assertEquals("gemini-3.5-flash-lite", GeminiAnimationService.normalizeGeminiModelName("gemini-2.5-flash"))
    assertEquals(
      "gemini-3-flash-preview",
      GeminiAnimationService.normalizeGeminiModelName(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3-flash-preview:generateContent",
      ),
    )
    assertEquals(
      "gemini-3.5-flash-lite",
      GeminiAnimationService.normalizeGeminiModelName("  Gemini 3.5 Flash Lite  "),
    )

    var threwForApiKey = false
    try {
      GeminiAnimationService.normalizeGeminiModelName("AIzaSyDummyApiKeyValue1234567890123456789")
    } catch (_: IllegalArgumentException) {
      threwForApiKey = true
    }
    assertTrue("API key pasted into model field must be rejected", threwForApiKey)
  }

  @Test
  fun toonSceneSpec_defaultsAndNodeGraphValuesAreValid() {
    val spec = ToonSceneSpec(
      title = "Spirit Run",
      prompt = "Wolf sprinting through glowing twilight forest",
      durationSec = 14,
      styleId = ToonStyle.NEON.id,
      motionId = ToonMotion.SPRINT_RUN.id,
      characterAssetId = "starter_creature_01",
      backgroundAssetId = "starter_forest_alt",
      fxTypes = listOf("sparkle", "wind"),
      emotion = "curious",
      cameraMode = "orbit_2d",
      keyframes = listOf(1.5f, 6.2f, 11.0f),
      nodeGraph = ToonNodeGraph(
        parallaxDepth = 0.85f,
        cameraPanZoom = 0.62f,
        bounceAmplitude = 1.15f,
        particleDensity = 0.90f,
        cameraFovDeg = 48f,
        cameraOrbit360 = true,
      ),
    )

    assertEquals("Spirit Run", spec.title)
    assertEquals(14, spec.durationSec)
    assertEquals(ToonStyle.NEON.id, spec.styleId)
    assertEquals(ToonMotion.SPRINT_RUN.id, spec.motionId)
    assertEquals(listOf("sparkle", "wind"), spec.fxTypes)
    assertEquals(3, spec.keyframes.size)
    assertEquals(0.85f, spec.nodeGraph.parallaxDepth, 0.001f)
    assertEquals(1.15f, spec.nodeGraph.bounceAmplitude, 0.001f)
    assertTrue(spec.nodeGraph.cameraOrbit360)
    assertEquals("procedural", ToonSceneSpec().characterMode)
  }

  @Test
  fun wavAudioUtils_roundTripResampleAndWaveformExtractionWorkCleanly() {
    val srcRate = 16000
    val dstRate = 22050
    val srcSamples = FloatArray(srcRate / 2) { i ->
      (sin(2.0 * PI * 220.0 * i / srcRate) * 0.55).toFloat()
    }
    val tmpFile = File.createTempFile("toonforge_wav_", ".wav")
    try {
      WavAudioUtils.writeWavFile(srcSamples, srcRate, tmpFile)
      val (decoded, decodedRate) = WavAudioUtils.readWavAsMonoFloat(tmpFile)
      assertEquals(srcRate, decodedRate)
      assertEquals(srcSamples.size, decoded.size)

      val resampled = WavAudioUtils.resampleCubic(decoded, decodedRate, dstRate)
      assertTrue(abs(resampled.size - (dstRate / 2)) <= 4)

      val bars = WavAudioUtils.downsampleWaveform(resampled, 48)
      assertEquals(48, bars.size)
      bars.forEach { b ->
        assertFalse(b.isNaN())
        assertTrue(b in 0.10f..1.0f)
      }
    } finally {
      tmpFile.delete()
    }
  }

  @Test
  fun svgHelpers_detectSvgAndInjectViewBoxDimensions() {
    val rawSvg = """<svg viewBox="0 0 320 480" width="100%" height="100%"><circle cx="160" cy="240" r="90"/></svg>""".toByteArray()
    assertTrue(ScriptRepository.isSvgFile(rawSvg, "hero.svg", null))
    assertTrue(ScriptRepository.isSvgFile(rawSvg, null, "image/svg+xml"))
    assertTrue(ScriptRepository.isSvgFile(rawSvg, "unknown_file", null))
    assertFalse(ScriptRepository.isSvgFile("{\"v\":\"5.7\"}".toByteArray(), "anim.json", "application/json"))

    val longCommentSvg = ("<?xml version=\"1.0\"?>\n<!-- " + "x".repeat(700) + " -->\n<!DOCTYPE svg>\n<svg viewBox=\"0 0 200 300\"></svg>").toByteArray()
    assertTrue(ScriptRepository.isSvgFile(longCommentSvg, "vector_no_ext", null))

    val prepared = ScriptRepository.prepareSvgWithExplicitSize(rawSvg).toString(Charsets.UTF_8)
    assertTrue(prepared.contains("""xmlns="http://www.w3.org/2000/svg""""))
    assertTrue(prepared.contains("""width="320""""))
    assertTrue(prepared.contains("""height="480""""))
    assertFalse(prepared.contains("100%"))

    val html = File("src/main/assets/engine/renderer.html").readText()
    assertTrue(html.contains("rasterizeSvg("))
    assertTrue(html.contains("onSvgRasterized"))
    val host = File("src/main/java/com/example/render/EngineHost.kt").readText()
    assertTrue(host.contains("rasterizeSvgToPng"))
    assertTrue(host.contains("image/svg+xml"))
  }

  @Test
  fun illustrated2DPuppetAndSchema_markersArePresent() {
    val ghibli = File("src/main/assets/engine/ghibli_engine.js").readText()
    assertTrue(ghibli.contains("createIllustrated2DCharacter"))
    assertTrue(ghibli.contains("is2DPuppet"))
    assertTrue(ghibli.contains("plaid"))
    assertTrue(ghibli.contains("slicked_back") || ghibli.contains("slick"))
    assertTrue(ghibli.contains("round_thick") || ghibli.contains("glassesStyle"))
    assertTrue(ghibli.contains("laughing"))

    val gemini = File("src/main/java/com/example/render/GeminiAnimationService.kt").readText()
    assertTrue(gemini.contains("bodyBuild"))
    assertTrue(gemini.contains("outfit"))
    assertTrue(gemini.contains("glassesStyle"))
    assertTrue(gemini.contains("hairStyle"))

    val vm = File("src/main/java/com/example/ui/StudioViewModel.kt").readText()
    assertTrue(vm.contains("assetUseOriginalImage"))
    assertTrue(vm.contains("setAssetUseOriginalImage"))
  }

  @Test
  fun rigEngineAssetsAndConfigSerialization_areValid() {
    val rigHtml = File("src/main/assets/engine/rig_engine.html")
    val starterSvg = File("src/main/assets/engine/starter_rig_hero.svg")
    assertTrue("rig_engine.html must exist", rigHtml.exists())
    assertTrue("starter_rig_hero.svg must exist", starterSvg.exists())

    val html = rigHtml.readText()
    assertTrue(html.contains("recomputeSkinWeights"))
    assertTrue(html.contains("computeAnimatedPose"))
    assertTrue(html.contains("SEGMENTS"))
    assertTrue(html.contains("onBoneDragged"))
    assertTrue(html.contains("rasterizeSvg"))
    assertTrue(html.contains("startRigRender"))
    assertTrue(html.contains("mp4-muxer.js"))

    val presets = com.example.rig.RigMotionPreset.entries.map { it.id }
    assertEquals(listOf("bergoyang", "jalan", "lari", "lompat", "ceria", "sedih"), presets)
    assertTrue(com.example.rig.CutoutMode.entries.contains(com.example.rig.CutoutMode.CHROMA_GLOBAL))

    val cfg = com.example.rig.RigCharacterConfig(
      characterName = "Tester",
      motion = com.example.rig.RigMotionPreset.CERIA,
      expression = com.example.rig.RigExpressionOverlay.SWEAT_DROP,
    )
    assertEquals("ceria", cfg.motion.id)
    assertEquals("sweat_drop", cfg.expression.id)
    assertEquals(11, cfg.bones.size)
    assertTrue(cfg.bones.containsKey(com.example.rig.RigBoneId.SHOULDER_L))
    assertTrue(cfg.bones.containsKey(com.example.rig.RigBoneId.FOOT_R))
    val modelsSrc = File("src/main/java/com/example/rig/RigModels.kt").readText()
    assertTrue(modelsSrc.contains("toEngineConfigJson"))
    assertTrue(modelsSrc.contains("RigRenderState"))
  }

  @Test
  fun silhouetteBoneEstimator_detectsOrderedHumanoidAnatomy() {
    val w = 100
    val h = 200
    val mask = BooleanArray(w * h)
    // Paint synthetic humanoid silhouette: head (y 20..50, x 38..62), torso/arms (y 50..120, x 20..80), legs (y 120..185, x 34..46 & 54..66)
    for (y in 20 until 50) {
      for (x in 38 until 62) mask[y * w + x] = true
    }
    for (y in 50 until 120) {
      for (x in 20 until 80) mask[y * w + x] = true
    }
    for (y in 120 until 185) {
      for (x in 34 until 46) mask[y * w + x] = true
      for (x in 54 until 66) mask[y * w + x] = true
    }

    val bones = com.example.rig.BitmapCutoutProcessor.estimateBonesFromOpaqueMask(mask, w, h)
    val head = bones[com.example.rig.RigBoneId.HEAD]!!
    val chest = bones[com.example.rig.RigBoneId.CHEST]!!
    val hip = bones[com.example.rig.RigBoneId.HIP]!!
    val kneeL = bones[com.example.rig.RigBoneId.KNEE_L]!!
    val footL = bones[com.example.rig.RigBoneId.FOOT_L]!!
    val handL = bones[com.example.rig.RigBoneId.HAND_L]!!
    val handR = bones[com.example.rig.RigBoneId.HAND_R]!!
    val footR = bones[com.example.rig.RigBoneId.FOOT_R]!!

    assertTrue("Head should be above chest", head.v > chest.v)
    assertTrue("Chest should be above hip", chest.v > hip.v)
    assertTrue("Hip should be above knee", hip.v > kneeL.v)
    assertTrue("Knee should be above foot", kneeL.v > footL.v)
    assertTrue("Left hand should be left of chest", handL.u < chest.u)
    assertTrue("Right hand should be right of chest", handR.u > chest.u)
    assertTrue("Left foot should be left of right foot", footL.u < footR.u)
  }
}
