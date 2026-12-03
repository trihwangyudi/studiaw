package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.render.EngineHost
import com.example.render.PendingRenderJob
import com.example.render.RenderForegroundService
import com.example.render.RenderPhase
import com.example.render.ScriptRepository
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
  fun `app name and default scene assets load cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("studiaw inc", context.getString(R.string.app_name))
    val repo = ScriptRepository(context)
    val defaultScene = repo.loadDefaultScene()
    assertTrue(defaultScene.contains("GhibliEngine"))
  }

  @Test
  fun `foreground service starts and handles cancel without crashing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val host = EngineHost.get(context)
    host.pendingRenderJob = PendingRenderJob(
      code = "return (t, i) => {};",
      extCode = "",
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
  fun `audio post processor preserves duration and writes valid wav`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sampleRate = 22050
    val sine = FloatArray(sampleRate) { idx ->
      kotlin.math.sin(2.0 * kotlin.math.PI * 220.0 * idx / sampleRate).toFloat() * 0.4f
    }
    val shiftedNoTail = com.example.tts.AudioPostProcessor.processLine(
      rawSamples = sine,
      sampleRate = sampleRate,
      pitchFactor = 1.25f,
      eqPreset = com.example.tts.EqPreset.WARM,
      reverbAmount = 0.0f,
    )
    assertEquals(sine.size, shiftedNoTail.size)

    val shifted = com.example.tts.AudioPostProcessor.processLine(
      rawSamples = sine,
      sampleRate = sampleRate,
      pitchFactor = 1.25f,
      eqPreset = com.example.tts.EqPreset.WARM,
      reverbAmount = 0.25f,
    )
    assertEquals(sine.size + (sampleRate * 0.35f).toInt(), shifted.size)

    val wavFile = java.io.File(context.cacheDir, "test_tts_out.wav")
    com.example.tts.AudioPostProcessor.writeWavFile(shifted, sampleRate, wavFile)
    val bytes = wavFile.readBytes()
    assertTrue(bytes.size == 44 + shifted.size * 2)
    assertEquals('R', bytes[0].toInt().toChar())
    assertEquals('I', bytes[1].toInt().toChar())
    assertEquals('F', bytes[2].toInt().toChar())
    assertEquals('F', bytes[3].toInt().toChar())
    assertEquals('W', bytes[8].toInt().toChar())
    assertEquals('A', bytes[9].toInt().toChar())
    assertEquals('V', bytes[10].toInt().toChar())
    assertEquals('E', bytes[11].toInt().toChar())
    wavFile.delete()
  }
}
