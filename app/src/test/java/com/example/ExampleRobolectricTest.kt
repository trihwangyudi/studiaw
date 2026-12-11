package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.render.EngineHost
import com.example.render.PendingRenderJob
import com.example.render.RenderForegroundService
import com.example.render.RenderPhase
import com.example.render.ScriptRepository
import com.example.render.ToonSceneSpec
import com.example.tts.WavAudioUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name starter assets and default lottie load cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("studiaw inc", context.getString(R.string.app_name))
    val repo = ScriptRepository(context)
    val starter = repo.starterAssets()
    assertTrue(starter.any { it.name == "Creature_01" })
    assertTrue(starter.any { it.name == "Forest_BG" })
    assertTrue(starter.any { it.name == "Sparkle_FX" })
    assertTrue(starter.any { it.name == "Roh_Putih.lottie" })
    val defaultLottie = repo.loadDefaultLottie()
    assertTrue(defaultLottie.contains("\"layers\""))
  }

  @Test
  fun `foreground service starts and handles cancel without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val host = EngineHost.get(context)
    host.pendingRenderJob = PendingRenderJob(
      code = ToonSceneSpec().toJsonString(),
      width = 1280,
      height = 720,
      ssaa = 1.0f,
      durationSec = 5,
      fps = 24,
      modeCode = "off",
      batchSizeFrames = 5000,
      audioConfig = null,
    )

    val controller = Robolectric.buildService(
      RenderForegroundService::class.java,
      Intent(context, RenderForegroundService::class.java).apply {
        action = RenderForegroundService.ACTION_START
      },
    )
    val service = controller.create().startCommand(0, 0).get()
    service.onStartCommand(
      Intent(context, RenderForegroundService::class.java).apply {
        action = RenderForegroundService.ACTION_CANCEL
      },
      0,
      1,
    )
    assertTrue(host.renderPhase.value is RenderPhase.Cancelled || host.renderPhase.value is RenderPhase.Preparing)
  }

  @Test
  fun `wav audio utils writes valid riff wav and extracts waveform`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sampleRate = 22050
    val sine = FloatArray(sampleRate) { idx ->
      kotlin.math.sin(2.0 * kotlin.math.PI * 220.0 * idx / sampleRate).toFloat() * 0.45f
    }

    val wavFile = java.io.File(context.cacheDir, "test_toonforge_out.wav")
    WavAudioUtils.writeWavFile(sine, sampleRate, wavFile)
    val bytes = wavFile.readBytes()
    assertEquals(44 + sine.size * 2, bytes.size)
    assertEquals('R', bytes[0].toInt().toChar())
    assertEquals('I', bytes[1].toInt().toChar())
    assertEquals('F', bytes[2].toInt().toChar())
    assertEquals('F', bytes[3].toInt().toChar())
    assertEquals('W', bytes[8].toInt().toChar())
    assertEquals('A', bytes[9].toInt().toChar())
    assertEquals('V', bytes[10].toInt().toChar())
    assertEquals('E', bytes[11].toInt().toChar())

    val bars = WavAudioUtils.downsampleWaveform(sine, 56)
    assertEquals(56, bars.size)
    wavFile.delete()
  }
}
