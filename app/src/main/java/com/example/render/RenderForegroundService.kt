package com.example.render

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Presentation
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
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
  private var activeFps = 30
  private var activeDuration = 8
  private var activeAudioConfig: AudioBundleConfig? = null

  override fun onCreate() {
    super.onCreate()
    engineHost = EngineHost.get(applicationContext)
    notificationManager = getSystemService(NotificationManager::class.java)
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val initialNotif = buildProgressNotification(
      title = "Preparing MP4 Render…",
      detail = "Rendering continues smoothly in the background",
      progress = 0,
      indeterminate = true,
    )
    try {
      val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      } else {
        0
      }
      ServiceCompat.startForeground(this, NOTIF_ID_PROGRESS, initialNotif, fgsType)
    } catch (t: Throwable) {
      engineHost.updateRenderPhase(RenderPhase.Error("Failed to start background service: ${t.message}"))
      stopSelf()
      return START_NOT_STICKY
    }

    if (intent?.action == ACTION_CANCEL) {
      engineHost.cancelRenderInWebView()
      cleanupAndStop(RenderPhase.Cancelled)
      return START_NOT_STICKY
    }

    val job = engineHost.pendingRenderJob
    if (job == null) {
      cleanupAndStop(RenderPhase.Error("Render job data is unavailable. Please try again."))
      return START_NOT_STICKY
    }
    engineHost.pendingRenderJob = null

    activeWidth = job.width
    activeHeight = job.height
    activeDuration = job.durationSec
    activeFps = job.fps
    activeAudioConfig = job.audioConfig

    try {
      acquireWakeLock()
      setupVirtualDisplayHost()

      engineHost.updateRenderPhase(RenderPhase.Preparing("Preparing WebGL/Lottie canvas & encoder…"))
      engineHost.renderCallbacks = object : EngineHost.RenderCallbacks {
        override fun onProgress(
          progress: Float,
          frame: Int,
          total: Int,
          etaSec: Int,
          currentBatch: Int,
          totalBatches: Int,
        ) {
          val pct = (progress * 100).toInt().coerceIn(0, 100)
          val etaTxt = if (etaSec >= 0) " • ~${etaSec}s left" else ""
          val batchTxt = if (totalBatches > 1) "Batch $currentBatch/$totalBatches • " else ""
          runCatching {
            notificationManager.notify(
              NOTIF_ID_PROGRESS,
              buildProgressNotification(
                title = "Rendering Animation ($pct%)",
                detail = "${batchTxt}Frame $frame/$total$etaTxt",
                progress = pct,
                indeterminate = false,
              ),
            )
          }
        }

        override fun onVideoBatchesReady(batchFiles: List<File>, ext: String) {
          serviceScope.launch {
            try {
              val result = VideoAudioMuxer.finalizeAndExport(
                context = applicationContext,
                rawVideoBatches = batchFiles,
                rawExt = ext,
                audioConfig = activeAudioConfig,
                targetDurationSec = activeDuration,
                width = activeWidth,
                height = activeHeight,
                fps = activeFps,
              ) { pct, msg ->
                engineHost.updateRenderPhase(RenderPhase.MuxingAudio(pct, msg))
                runCatching {
                  notificationManager.notify(
                    NOTIF_ID_PROGRESS,
                    buildProgressNotification(
                      title = "Muxing MP4 & Audio",
                      detail = msg,
                      progress = (pct * 100).toInt(),
                      indeterminate = false,
                    ),
                  )
                }
              }
              batchFiles.forEach { runCatching { it.delete() } }
              val completed = RenderPhase.Completed(
                outputUri = result.uri,
                fileName = result.fileName,
                fileSizeBytes = result.sizeBytes,
                hasAudio = result.hasAudio,
                locationLabel = result.locationLabel,
              )
              postCompletionNotification(result.fileName, result.hasAudio)
              cleanupAndStop(completed)
            } catch (t: Throwable) {
              batchFiles.forEach { runCatching { it.delete() } }
              cleanupAndStop(RenderPhase.Error("Failed to mux MP4/Audio: ${t.message}"))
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

      engineHost.startRenderInWebView(job)
    } catch (t: Throwable) {
      cleanupAndStop(RenderPhase.Error("Failed to start render: ${t.message}"))
    }

    return START_NOT_STICKY
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(PowerManager::class.java)
    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "StudiawInc:RenderWakeLock").apply {
      setReferenceCounted(false)
      acquire(4 * 60 * 60 * 1000L)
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
        "StudiawIncOffscreen",
        w,
        h,
        160,
        reader.surface,
        0,
      )
      virtualDisplay = vd
      val displayContext = createDisplayContext(vd.display)
      val pres = OffscreenPresentation(displayContext, vd.display)
      pres.show()
      presentation = pres
      engineHost.attachOffscreenContainer(pres.container)
    } catch (_: Throwable) {
      teardownVirtualDisplayHost()
    }
  }

  private fun teardownVirtualDisplayHost() {
    engineHost.attachOffscreenContainer(null)
    runCatching { presentation?.dismiss() }
    presentation = null
    runCatching { virtualDisplay?.release() }
    virtualDisplay = null
    runCatching { imageReader?.close() }
    imageReader = null
  }

  private fun cleanupAndStop(finalPhase: RenderPhase) {
    engineHost.renderCallbacks = null
    engineHost.updateRenderPhase(finalPhase)
    teardownVirtualDisplayHost()
    runCatching {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    }
    wakeLock = null
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }
    stopSelf()
  }

  override fun onDestroy() {
    teardownVirtualDisplayHost()
    runCatching {
      if (wakeLock?.isHeld == true) wakeLock?.release()
    }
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
        "Render Complete",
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
    val audioBadge = if (hasAudio) " + Audio" else ""
    val notif = NotificationCompat.Builder(this, CHANNEL_ID_DONE)
      .setSmallIcon(android.R.drawable.stat_sys_download_done)
      .setContentTitle("Render Selesai!")
      .setContentText("$fileName$audioBadge tersimpan di Movies/studiaw inc")
      .setContentIntent(openIntent)
      .setAutoCancel(true)
      .build()
    runCatching { notificationManager.notify(NOTIF_ID_DONE, notif) }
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

    fun startRender(
      context: Context,
      sourceType: AnimationSourceType,
      code: String,
      lottieBgHex: String,
      width: Int,
      height: Int,
      ssaa: Float,
      durationSec: Int,
      fps: Int,
      modeCode: String,
      batchSizeFrames: Int,
      audioConfig: AudioBundleConfig?,
    ) {
      val host = EngineHost.get(context)
      host.pendingRenderJob = PendingRenderJob(
        sourceType = sourceType,
        code = code,
        lottieBgHex = lottieBgHex,
        width = width,
        height = height,
        ssaa = ssaa,
        durationSec = durationSec,
        fps = fps,
        modeCode = modeCode,
        batchSizeFrames = batchSizeFrames,
        audioConfig = audioConfig,
      )
      val intent = Intent(context, RenderForegroundService::class.java).apply {
        action = ACTION_START
      }
      ContextCompat.startForegroundService(context, intent)
    }

    fun cancelRender(context: Context) {
      val intent = Intent(context, RenderForegroundService::class.java).apply {
        action = ACTION_CANCEL
      }
      runCatching { context.startService(intent) }
    }
  }
}
