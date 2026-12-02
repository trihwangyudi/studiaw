package com.example.render

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Presentation
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

class RenderForegroundService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var wakeLock: PowerManager.WakeLock? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null
  private var presentation: OffscreenPresentation? = null

  private lateinit var engineHost: EngineHost
  private lateinit var notificationManager: NotificationManager

  private var activeWidth = 1920
  private var activeHeight = 1080
  private var activeFps = 24
  private var activeDuration = 24
  private var activeAudioConfig: AudioBundleConfig? = null

  override fun onCreate() {
    super.onCreate()
    engineHost = EngineHost.get(applicationContext)
    notificationManager = getSystemService(NotificationManager::class.java)
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_CANCEL) {
      engineHost.cancelRenderInWebView()
      cleanupAndStop(RenderPhase.Cancelled)
      return START_NOT_STICKY
    }

    val code = intent?.getStringExtra(EXTRA_CODE) ?: return START_NOT_STICKY
    val extCode = intent.getStringExtra(EXTRA_EXT_CODE) ?: ""
    activeWidth = intent.getIntExtra(EXTRA_WIDTH, 1920)
    activeHeight = intent.getIntExtra(EXTRA_HEIGHT, 1080)
    val ssaa = intent.getFloatExtra(EXTRA_SSAA, 1.35f)
    activeDuration = intent.getIntExtra(EXTRA_DURATION, 24)
    activeFps = intent.getIntExtra(EXTRA_FPS, 24)
    val modeCode = intent.getStringExtra(EXTRA_MODE) ?: "off"

    val audioUriStr = intent.getStringExtra(EXTRA_AUDIO_URI)
    activeAudioConfig = if (!audioUriStr.isNullOrBlank()) {
      AudioBundleConfig(
        uri = Uri.parse(audioUriStr),
        displayName = intent.getStringExtra(EXTRA_AUDIO_NAME) ?: "Audio",
        loopIfShorter = intent.getBooleanExtra(EXTRA_AUDIO_LOOP, true),
        fadeOutEnd = intent.getBooleanExtra(EXTRA_AUDIO_FADE, true),
      )
    } else null

    startForeground(
      NOTIF_ID_PROGRESS,
      buildProgressNotification(
        title = "Menyiapkan Render Three.js…",
        detail = "Layar boleh dimatikan, proses berjalan di latar belakang",
        progress = 0,
        indeterminate = true,
      ),
    )

    acquireWakeLock()
    setupVirtualDisplayHost()

    engineHost.updateRenderPhase(RenderPhase.Preparing("Menyiapkan kanvas & encoder latar belakang…"))
    engineHost.renderCallbacks = object : EngineHost.RenderCallbacks {
      override fun onProgress(progress: Float, frame: Int, total: Int, etaSec: Int) {
        val pct = (progress * 100).toInt().coerceIn(0, 100)
        val etaTxt = if (etaSec >= 0) " • Sisa ~${etaSec} dtk" else ""
        notificationManager.notify(
          NOTIF_ID_PROGRESS,
          buildProgressNotification(
            title = "Merender Animasi ($pct%)",
            detail = "Frame $frame/$total$etaTxt (Layar padam aman)",
            progress = pct,
            indeterminate = false,
          ),
        )
      }

      override fun onVideoReady(rawFile: File, ext: String) {
        serviceScope.launch {
          try {
            val result = VideoAudioMuxer.finalizeAndExport(
              context = applicationContext,
              rawVideoFile = rawFile,
              rawExt = ext,
              audioConfig = activeAudioConfig,
              targetDurationSec = activeDuration,
              width = activeWidth,
              height = activeHeight,
              fps = activeFps,
            ) { pct, msg ->
              engineHost.updateRenderPhase(RenderPhase.MuxingAudio(pct, msg))
              notificationManager.notify(
                NOTIF_ID_PROGRESS,
                buildProgressNotification(
                  title = "Menggabungkan & Menyimpan MP4",
                  detail = msg,
                  progress = (pct * 100).toInt(),
                  indeterminate = false,
                ),
              )
            }
            rawFile.delete()
            val completed = RenderPhase.Completed(
              outputUri = result.uri,
              fileName = result.fileName,
              fileSizeBytes = result.sizeBytes,
              hasAudio = result.hasAudio,
              locationLabel = result.locationLabel,
            )
            postCompletionNotification(result.fileName, result.hasAudio)
            cleanupAndStop(completed)
          } catch (e: Exception) {
            cleanupAndStop(RenderPhase.Error("Gagal menggabungkan MP4/Audio: ${e.message}"))
          }
        }
      }

      override fun onError(message: String) {
        cleanupAndStop(RenderPhase.Error(message))
      }

      override fun onCancelled() {
        cleanupAndStop(RenderPhase.Cancelled)
      }
    }

    engineHost.startRenderInWebView(
      code = code,
      extCode = extCode,
      width = activeWidth,
      height = activeHeight,
      ssaa = ssaa,
      durationSec = activeDuration,
      fps = activeFps,
      modeCode = modeCode,
    )

    return START_NOT_STICKY
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(PowerManager::class.java)
    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GhibliStudio:RenderWakeLock").apply {
      setReferenceCounted(false)
      acquire(60 * 60 * 1000L) // max 60 min safety timeout
    }
  }

  private fun setupVirtualDisplayHost() {
    if (virtualDisplay != null) return
    try {
      val dm = getSystemService(DisplayManager::class.java)
      val w = 720
      val h = 720
      val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
      imageReader = reader
      val vd = dm.createVirtualDisplay(
        "GhibliStudioOffscreen",
        w,
        h,
        160,
        reader.surface,
        0,
      )
      virtualDisplay = vd
      val pres = OffscreenPresentation(this, vd.display)
      pres.show()
      presentation = pres
      engineHost.attachOffscreenContainer(pres.container)
    } catch (_: Exception) {
      // Fallback safely: PARTIAL_WAKE_LOCK + ForegroundService still keep CPU alive
    }
  }

  private fun teardownVirtualDisplayHost() {
    engineHost.attachOffscreenContainer(null)
    try { presentation?.dismiss() } catch (_: Exception) {}
    presentation = null
    try { virtualDisplay?.release() } catch (_: Exception) {}
    virtualDisplay = null
    try { imageReader?.close() } catch (_: Exception) {}
    imageReader = null
  }

  private fun cleanupAndStop(finalPhase: RenderPhase) {
    engineHost.renderCallbacks = null
    engineHost.updateRenderPhase(finalPhase)
    teardownVirtualDisplayHost()
    try {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    } catch (_: Exception) {}
    wakeLock = null
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    teardownVirtualDisplayHost()
    try {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    } catch (_: Exception) {}
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notif_channel_render_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notif_channel_render_desc)
      }
      notificationManager.createNotificationChannel(ch)

      val doneCh = NotificationChannel(
        CHANNEL_ID_DONE,
        "Render Selesai",
        NotificationManager.IMPORTANCE_DEFAULT,
      )
      notificationManager.createNotificationChannel(doneCh)
    }
  }

  private fun buildProgressNotification(
    title: String,
    detail: String,
    progress: Int,
    indeterminate: Boolean,
  ): Notification {
    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val cancelIntent = PendingIntent.getService(
      this,
      1,
      Intent(this, RenderForegroundService::class.java).apply { action = ACTION_CANCEL },
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.stat_sys_download)
      .setContentTitle(title)
      .setContentText(detail)
      .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
      .setContentIntent(openIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setProgress(100, progress, indeterminate)
      .addAction(0, getString(R.string.action_cancel), cancelIntent)
      .build()
  }

  private fun postCompletionNotification(fileName: String, hasAudio: Boolean) {
    val openIntent = PendingIntent.getActivity(
      this,
      2,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val audioBadge = if (hasAudio) " + Audio tergabung" else ""
    val notif = NotificationCompat.Builder(this, CHANNEL_ID_DONE)
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentTitle("Render Selesai!")
      .setContentText("$fileName$audioBadge tersimpan di Movies/Ghibli Studio")
      .setContentIntent(openIntent)
      .setAutoCancel(true)
      .build()
    notificationManager.notify(NOTIF_ID_DONE, notif)
  }

  private class OffscreenPresentation(
    outerContext: Context,
    display: android.view.Display,
  ) : Presentation(outerContext, display) {
    val container = FrameLayout(outerContext)
    override fun onCreate(savedInstanceState: Bundle?) {
      super.onCreate(savedInstanceState)
      setContentView(container)
    }
  }

  companion object {
    private const val CHANNEL_ID = "ghibli_render_channel"
    private const val CHANNEL_ID_DONE = "ghibli_render_done_channel"
    private const val NOTIF_ID_PROGRESS = 1001
    private const val NOTIF_ID_DONE = 1002

    const val ACTION_START = "com.example.render.START"
    const val ACTION_CANCEL = "com.example.render.CANCEL"

    const val EXTRA_CODE = "code"
    const val EXTRA_EXT_CODE = "ext_code"
    const val EXTRA_WIDTH = "width"
    const val EXTRA_HEIGHT = "height"
    const val EXTRA_SSAA = "ssaa"
    const val EXTRA_DURATION = "duration"
    const val EXTRA_FPS = "fps"
    const val EXTRA_MODE = "mode"
    const val EXTRA_AUDIO_URI = "audio_uri"
    const val EXTRA_AUDIO_NAME = "audio_name"
    const val EXTRA_AUDIO_LOOP = "audio_loop"
    const val EXTRA_AUDIO_FADE = "audio_fade"

    fun startRender(
      context: Context,
      code: String,
      extCode: String,
      width: Int,
      height: Int,
      ssaa: Float,
      durationSec: Int,
      fps: Int,
      modeCode: String,
      audioConfig: AudioBundleConfig?,
    ) {
      val intent = Intent(context, RenderForegroundService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_CODE, code)
        putExtra(EXTRA_EXT_CODE, extCode)
        putExtra(EXTRA_WIDTH, width)
        putExtra(EXTRA_HEIGHT, height)
        putExtra(EXTRA_SSAA, ssaa)
        putExtra(EXTRA_DURATION, durationSec)
        putExtra(EXTRA_FPS, fps)
        putExtra(EXTRA_MODE, modeCode)
        audioConfig?.uri?.let { uri ->
          putExtra(EXTRA_AUDIO_URI, uri.toString())
          putExtra(EXTRA_AUDIO_NAME, audioConfig.displayName)
          putExtra(EXTRA_AUDIO_LOOP, audioConfig.loopIfShorter)
          putExtra(EXTRA_AUDIO_FADE, audioConfig.fadeOutEnd)
        }
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun cancelRender(context: Context) {
      val intent = Intent(context, RenderForegroundService::class.java).apply {
        action = ACTION_CANCEL
      }
      context.startService(intent)
    }
  }
}
