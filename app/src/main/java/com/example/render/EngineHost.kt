package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

data class PendingRenderJob(
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS,
  val godotKind: GodotContentKind = GodotContentKind.GDSCRIPT,
  val godotPackName: String = "",
  val code: String,
  val extCode: String,
  val lottieBgHex: String = "#FFFFFF",
  val width: Int,
  val height: Int,
  val ssaa: Float,
  val durationSec: Int,
  val fps: Int,
  val modeCode: String,
  val batchSizeFrames: Int,
  val audioConfig: AudioBundleConfig?,
)

class EngineHost private constructor(private val appContext: Context) {

  private enum class HostPage {
    THREE_LOTTIE,
    GODOT_WEB,
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val contextWrapper = MutableContextWrapper(appContext)
  private var webView: WebView? = null
  private var activeHostPage: HostPage? = null

  private var activityContainer: FrameLayout? = null
  private var offscreenContainer: FrameLayout? = null
  private var isActivityVisible = false

  private val _engineReady = MutableStateFlow(false)
  val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

  private val _sceneStatus = MutableStateFlow("Menyiapkan mesin animasi…")
  val sceneStatus: StateFlow<String> = _sceneStatus.asStateFlow()

  private val _sceneHasError = MutableStateFlow(false)
  val sceneHasError: StateFlow<Boolean> = _sceneHasError.asStateFlow()

  private val _renderPhase = MutableStateFlow<RenderPhase>(RenderPhase.Idle)
  val renderPhase: StateFlow<RenderPhase> = _renderPhase.asStateFlow()

  private val _previewTimeSec = MutableStateFlow(0f)
  val previewTimeSec: StateFlow<Float> = _previewTimeSec.asStateFlow()

  private var pendingRunPayload: RunPayload? = null
  private var queuedRenderJob: PendingRenderJob? = null

  @Volatile
  var pendingRenderJob: PendingRenderJob? = null

  private val batchesDir by lazy { File(appContext.cacheDir, "render_batches") }
  private val completedBatchFiles = mutableListOf<File>()
  private var streamFile: File? = null
  private var streamRaf: RandomAccessFile? = null
  private val streamLock = Any()

  var renderCallbacks: RenderCallbacks? = null

  interface RenderCallbacks {
    fun onProgress(progress: Float, frame: Int, total: Int, etaSec: Int, currentBatch: Int, totalBatches: Int)
    fun onVideoBatchesReady(batchFiles: List<File>, ext: String)
    fun onError(message: String)
    fun onCancelled()
  }

  private data class RunPayload(
    val sourceType: AnimationSourceType,
    val godotKind: GodotContentKind,
    val godotPackName: String,
    val code: String,
    val extCode: String,
    val lottieBgHex: String,
    val width: Int,
    val height: Int,
    val ssaa: Float,
    val durationSec: Int,
    val fps: Int,
  )

  @SuppressLint("SetJavaScriptEnabled")
  fun ensureWebView(): WebView {
    webView?.let { return it }
    val wv = WebView(contextWrapper).apply {
      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        mediaPlaybackRequiresUserGesture = false
        allowFileAccess = false
        allowContentAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        cacheMode = WebSettings.LOAD_DEFAULT
      }
      setBackgroundColor(0xFF0D0F0E.toInt())
      addJavascriptInterface(AndroidBridge(), "AndroidBridge")
      webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
          if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
            val msg = consoleMessage.message() ?: "Kesalahan eksekusi"
            if (msg.contains("Uncaught", ignoreCase = true)) {
              _sceneHasError.value = true
              _sceneStatus.value = msg
            }
          }
          return super.onConsoleMessage(consoleMessage)
        }
      }
      webViewClient = object : WebViewClient() {
        override fun shouldInterceptRequest(
          view: WebView?,
          request: WebResourceRequest?,
        ): WebResourceResponse? {
          val url = request?.url ?: return null
          if (url.host.equals(ASSET_HOST, ignoreCase = true)) {
            val rawPath = url.path?.trimStart('/') ?: return notFoundAssetResponse("path kosong")
            val assetPath = if (rawPath.startsWith("assets/")) {
              rawPath.removePrefix("assets/")
            } else {
              rawPath
            }
            if (assetPath.isBlank()) {
              return notFoundAssetResponse("path aset kosong")
            }
            return try {
              val contentLength = runCatching {
                appContext.assets.openFd(assetPath).use { it.length }
              }.getOrDefault(-1L)
              val stream = appContext.assets.open(assetPath)
              val lower = assetPath.lowercase(Locale.ROOT)
              val (mime, encoding) = when {
                lower.endsWith(".html") -> "text/html" to "UTF-8"
                lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript" to "UTF-8"
                lower.endsWith(".css") -> "text/css" to "UTF-8"
                lower.endsWith(".json") -> "application/json" to "UTF-8"
                lower.endsWith(".gd") || lower.endsWith(".tscn") || lower.endsWith(".escn") || lower.endsWith(".gdshader") ->
                  "text/plain" to "UTF-8"
                lower.endsWith(".wasm") -> "application/wasm" to null
                else -> "application/octet-stream" to null
              }
              val headers = buildMap {
                put("Access-Control-Allow-Origin", "*")
                put("Cross-Origin-Resource-Policy", "same-origin")
                put("Cache-Control", "no-cache")
                if (contentLength > 0L) {
                  put("Content-Length", contentLength.toString())
                }
              }
              WebResourceResponse(mime, encoding, 200, "OK", headers, stream)
            } catch (e: Exception) {
              if (assetPath.endsWith("godot.wasm") ||
                assetPath.endsWith("godot_host.pck") ||
                assetPath.endsWith("godot.js")
              ) {
                mainHandler.post {
                  _sceneHasError.value = true
                  _sceneStatus.value = "Aset Godot tidak ditemukan di APK: $assetPath"
                }
              }
              notFoundAssetResponse("Asset not found: $assetPath (${e.javaClass.simpleName})")
            }
          }
          return super.shouldInterceptRequest(view, request)
        }

        private fun notFoundAssetResponse(detail: String): WebResourceResponse {
          val headers = mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Cache-Control" to "no-store",
          )
          return WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Not Found",
            headers,
            detail.byteInputStream(Charsets.UTF_8),
          )
        }
      }
    }
    webView = wv
    return wv
  }

  private fun hostPageFor(sourceType: AnimationSourceType): HostPage {
    return if (sourceType == AnimationSourceType.GODOT_2D) HostPage.GODOT_WEB else HostPage.THREE_LOTTIE
  }

  private fun switchHostPageIfNeeded(wv: WebView, targetPage: HostPage): Boolean {
    if (activeHostPage == targetPage) return false
    activeHostPage = targetPage
    _engineReady.value = false
    _sceneHasError.value = false
    _sceneStatus.value = when (targetPage) {
      HostPage.GODOT_WEB -> "Memuat Godot Engine 4.4.1 Resmi (WebAssembly)…"
      HostPage.THREE_LOTTIE -> "Memuat Three.js & Lottie…"
    }
    wv.loadUrl(if (targetPage == HostPage.GODOT_WEB) GODOT_URL else THREE_LOTTIE_URL)
    return true
  }

  fun attachActivityContainer(container: FrameLayout, activityContext: Context) {
    mainHandler.post {
      activityContainer = container
      isActivityVisible = true
      contextWrapper.baseContext = activityContext
      reparentWebView(container)
    }
  }

  fun onActivityForegrounded(activityContext: Context) {
    mainHandler.post {
      isActivityVisible = true
      contextWrapper.baseContext = activityContext
      val container = activityContainer
      if (container != null) {
        reparentWebView(container)
      } else {
        webView?.onResume()
        webView?.resumeTimers()
      }
    }
  }

  fun onActivityBackgrounded() {
    mainHandler.post {
      isActivityVisible = false
      val offscreen = offscreenContainer
      if (offscreen != null) {
        contextWrapper.baseContext = appContext
        reparentWebView(offscreen)
      } else {
        webView?.onPause()
      }
    }
  }

  fun attachOffscreenContainer(container: FrameLayout?) {
    mainHandler.post {
      offscreenContainer = container
      if (!isActivityVisible && container != null) {
        contextWrapper.baseContext = appContext
        reparentWebView(container)
      } else if (container == null && isActivityVisible && activityContainer != null) {
        reparentWebView(activityContainer!!)
      }
    }
  }

  private fun reparentWebView(target: FrameLayout) {
    val wv = ensureWebView()
    val parent = wv.parent as? ViewGroup
    if (parent !== target) {
      parent?.removeView(wv)
      if (target.childCount > 0) {
        target.removeAllViews()
      }
      target.addView(
        wv,
        FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.MATCH_PARENT,
          FrameLayout.LayoutParams.MATCH_PARENT,
        ),
      )
    }
    wv.onResume()
    wv.resumeTimers()
    wv.requestLayout()
    wv.invalidate()
  }

  fun runScene(
    sourceType: AnimationSourceType,
    code: String,
    extCode: String,
    lottieBgHex: String,
    width: Int,
    height: Int,
    ssaa: Float,
    durationSec: Int,
    fps: Int,
    godotKind: GodotContentKind = GodotContentKind.GDSCRIPT,
    godotPackName: String = "",
  ) {
    val payload = RunPayload(
      sourceType = sourceType,
      godotKind = godotKind,
      godotPackName = godotPackName,
      code = code,
      extCode = extCode,
      lottieBgHex = lottieBgHex,
      width = width,
      height = height,
      ssaa = ssaa,
      durationSec = durationSec,
      fps = fps,
    )
    pendingRunPayload = payload
    mainHandler.post {
      val wv = ensureWebView()
      wv.onResume()
      wv.resumeTimers()
      val targetPage = hostPageFor(sourceType)
      if (switchHostPageIfNeeded(wv, targetPage) || !_engineReady.value) {
        return@post
      }
      val js = when (sourceType) {
        AnimationSourceType.LOTTIE -> {
          "window.AndroidStudio && window.AndroidStudio.loadAndRunLottie(" +
            "${JSONObject.quote(code)}, ${JSONObject.quote(lottieBgHex)}, " +
            "$width, $height, $ssaa, $durationSec, $fps, true);"
        }
        AnimationSourceType.GODOT_2D -> {
          when (godotKind) {
            GodotContentKind.PCK -> {
              "window.AndroidStudio && window.AndroidStudio.loadAndRunGodotPck(" +
                "${JSONObject.quote(code)}, ${JSONObject.quote(godotPackName)}, " +
                "$width, $height, $durationSec, $fps, true);"
            }
            GodotContentKind.TSCN -> {
              "window.AndroidStudio && window.AndroidStudio.loadAndRunGodotTscn(" +
                "${JSONObject.quote(code)}, $width, $height, $durationSec, $fps, true);"
            }
            GodotContentKind.GDSCRIPT -> {
              "window.AndroidStudio && window.AndroidStudio.loadAndRunGodotGd(" +
                "${JSONObject.quote(code)}, $width, $height, $durationSec, $fps, true);"
            }
          }
        }
        AnimationSourceType.THREEJS -> {
          "window.AndroidStudio && window.AndroidStudio.loadAndRun(" +
            "${JSONObject.quote(code)}, ${JSONObject.quote(extCode)}, " +
            "$width, $height, $ssaa, $durationSec, $fps, true);"
        }
      }
      wv.evaluateJavascript(js, null)
    }
  }

  fun setPlaying(playing: Boolean, durationSec: Int, fps: Int) {
    mainHandler.post {
      val wv = ensureWebView()
      wv.onResume()
      wv.resumeTimers()
      wv.evaluateJavascript(
        "window.AndroidStudio && window.AndroidStudio.setPlaying($playing, $durationSec, $fps);",
        null,
      )
    }
  }

  fun seekPreviewTime(timeSec: Float) {
    mainHandler.post {
      val wv = ensureWebView()
      wv.onResume()
      wv.resumeTimers()
      wv.evaluateJavascript(
        "window.AndroidStudio && window.AndroidStudio.seekTime($timeSec);",
        null,
      )
    }
  }

  fun startRenderInWebView(job: PendingRenderJob) {
    mainHandler.post {
      try {
        val wv = ensureWebView()
        wv.onResume()
        wv.resumeTimers()
        val targetPage = hostPageFor(job.sourceType)
        if (switchHostPageIfNeeded(wv, targetPage) || !_engineReady.value) {
          queuedRenderJob = job
          return@post
        }
        queuedRenderJob = null
        val sourceCode = when (job.sourceType) {
          AnimationSourceType.GODOT_2D -> when (job.godotKind) {
            GodotContentKind.PCK -> "GODOT_PCK"
            GodotContentKind.TSCN -> "GODOT_TSCN"
            GodotContentKind.GDSCRIPT -> "GODOT_GD"
          }
          else -> job.sourceType.code
        }
        val fourthArg = if (job.sourceType == AnimationSourceType.GODOT_2D) {
          job.godotPackName
        } else {
          job.lottieBgHex
        }
        val js = "window.AndroidStudio && window.AndroidStudio.startRender(" +
          "${JSONObject.quote(sourceCode)}, ${JSONObject.quote(job.code)}, " +
          "${JSONObject.quote(job.extCode)}, ${JSONObject.quote(fourthArg)}, " +
          "${job.width}, ${job.height}, ${job.ssaa}, ${job.durationSec}, ${job.fps}, " +
          "${JSONObject.quote(job.modeCode)}, ${job.batchSizeFrames});"
        wv.evaluateJavascript(js, null)
      } catch (t: Throwable) {
        _renderPhase.value = RenderPhase.Error("Gagal memulai render WebView: ${t.message}")
        renderCallbacks?.onError("Gagal memulai render WebView: ${t.message}")
      }
    }
  }

  fun cancelRenderInWebView() {
    mainHandler.post {
      queuedRenderJob = null
      ensureWebView().evaluateJavascript(
        "window.AndroidStudio && window.AndroidStudio.cancelRender();",
        null,
      )
    }
  }

  fun updateRenderPhase(phase: RenderPhase) {
    _renderPhase.value = phase
  }

  fun resetRenderPhaseToIdle() {
    if (_renderPhase.value is RenderPhase.Completed ||
      _renderPhase.value is RenderPhase.Error ||
      _renderPhase.value is RenderPhase.Cancelled
    ) {
      _renderPhase.value = RenderPhase.Idle
    }
  }

  private inner class AndroidBridge {
    @JavascriptInterface
    fun onEngineReady() {
      mainHandler.post {
        _engineReady.value = true
        _sceneHasError.value = false
        _sceneStatus.value = if (activeHostPage == HostPage.GODOT_WEB) {
          "Godot Engine 4.4.1 Resmi siap."
        } else {
          "Three.js & Lottie siap."
        }
        val renderJob = queuedRenderJob
        if (renderJob != null) {
          queuedRenderJob = null
          startRenderInWebView(renderJob)
          return@post
        }
        pendingRunPayload?.let { p ->
          runScene(
            sourceType = p.sourceType,
            code = p.code,
            extCode = p.extCode,
            lottieBgHex = p.lottieBgHex,
            width = p.width,
            height = p.height,
            ssaa = p.ssaa,
            durationSec = p.durationSec,
            fps = p.fps,
            godotKind = p.godotKind,
            godotPackName = p.godotPackName,
          )
        }
      }
    }

    @JavascriptInterface
    fun onSceneStatus(ok: Boolean, message: String) {
      mainHandler.post {
        _sceneHasError.value = !ok
        _sceneStatus.value = message
      }
    }

    @JavascriptInterface
    fun onPreviewTime(timeSec: Float) {
      _previewTimeSec.value = timeSec
    }

    @JavascriptInterface
    fun beginVideoBatch(batchIndex: Int, ext: String) {
      synchronized(streamLock) {
        try { streamRaf?.close() } catch (_: Exception) {}
        streamRaf = null
        streamFile = null
        if (batchIndex == 0) {
          completedBatchFiles.clear()
          batchesDir.listFiles()?.forEach { it.delete() }
        }
        batchesDir.mkdirs()
        val cleanExt = if (ext.equals("webm", ignoreCase = true)) "webm" else "mp4"
        val outFile = File(batchesDir, String.format(Locale.US, "batch_%04d.%s", batchIndex, cleanExt))
        if (outFile.exists()) outFile.delete()
        streamFile = outFile
        streamRaf = RandomAccessFile(outFile, "rw")
      }
    }

    @JavascriptInterface
    fun writeVideoChunk(base64Data: String, position: Long) {
      synchronized(streamLock) {
        val raf = streamRaf ?: return
        val bytes = Base64.decode(base64Data, Base64.DEFAULT)
        if (position >= 0L) {
          raf.seek(position)
        }
        raf.write(bytes)
      }
    }

    @JavascriptInterface
    fun finishVideoBatch(batchIndex: Int, ext: String) {
      synchronized(streamLock) {
        try { streamRaf?.fd?.sync() } catch (_: Exception) {}
        try { streamRaf?.close() } catch (_: Exception) {}
        streamRaf = null
        val ready = streamFile
        streamFile = null
        if (ready != null && ready.exists() && ready.length() > 0L) {
          completedBatchFiles.add(ready)
        }
      }
    }

    @JavascriptInterface
    fun finishAllVideoBatches(ext: String) {
      val files = synchronized(streamLock) {
        try { streamRaf?.close() } catch (_: Exception) {}
        streamRaf = null
        streamFile = null
        completedBatchFiles.filter { it.exists() && it.length() > 0L }
      }
      if (files.isNotEmpty()) {
        renderCallbacks?.onVideoBatchesReady(files, ext)
      } else {
        renderCallbacks?.onError("File hasil render batch tidak ditemukan.")
      }
    }

    @JavascriptInterface
    fun onRenderProgress(progress: Float, frame: Int, total: Int, etaSec: Int, currentBatch: Int, totalBatches: Int) {
      val phase = RenderPhase.RenderingFrames(
        progress = progress.coerceIn(0f, 1f),
        currentFrame = frame,
        totalFrames = total,
        etaSeconds = etaSec,
        currentBatch = currentBatch.coerceAtLeast(1),
        totalBatches = totalBatches.coerceAtLeast(1),
      )
      _renderPhase.value = phase
      renderCallbacks?.onProgress(progress, frame, total, etaSec, phase.currentBatch, phase.totalBatches)
    }

    @JavascriptInterface
    fun onRenderError(message: String) {
      cleanupStreamFilesLocked()
      _renderPhase.value = RenderPhase.Error(message)
      renderCallbacks?.onError(message)
    }

    @JavascriptInterface
    fun onRenderCancelled() {
      cleanupStreamFilesLocked()
      _renderPhase.value = RenderPhase.Cancelled
      renderCallbacks?.onCancelled()
    }
  }

  private fun cleanupStreamFilesLocked() {
    synchronized(streamLock) {
      try { streamRaf?.close() } catch (_: Exception) {}
      streamRaf = null
      streamFile = null
      completedBatchFiles.forEach { runCatching { it.delete() } }
      completedBatchFiles.clear()
      batchesDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
  }

  companion object {
    private const val ASSET_HOST = "appassets.androidplatform.net"
    private const val THREE_LOTTIE_URL = "https://$ASSET_HOST/assets/engine/renderer.html"
    private const val GODOT_URL = "https://$ASSET_HOST/assets/engine/godot_runner.html"

    @Volatile
    private var instance: EngineHost? = null

    fun get(context: Context): EngineHost {
      return instance ?: synchronized(this) {
        instance ?: EngineHost(context.applicationContext).also { instance = it }
      }
    }
  }
}
