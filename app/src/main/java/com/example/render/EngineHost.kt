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
import com.example.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PreviewTelemetry(
  val liveFps: Int = 60,
  val renderTimeMs: Float = 2.4f,
)

data class PendingRenderJob(
  val sourceType: AnimationSourceType = AnimationSourceType.THREEJS_2D,
  val code: String,
  val lottieBgHex: String = "#0B0A14",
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

  private val mainHandler = Handler(Looper.getMainLooper())
  private val contextWrapper = MutableContextWrapper(appContext)
  private var webView: WebView? = null
  private var hostLoaded = false

  private var activityContainer: FrameLayout? = null
  private var offscreenContainer: FrameLayout? = null
  private var isActivityVisible = false

  private val _engineReady = MutableStateFlow(false)
  val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

  private val _sceneStatus = MutableStateFlow("Loading Three.js 2D & Lottie…")
  val sceneStatus: StateFlow<String> = _sceneStatus.asStateFlow()

  private val _sceneHasError = MutableStateFlow(false)
  val sceneHasError: StateFlow<Boolean> = _sceneHasError.asStateFlow()

  private val _renderPhase = MutableStateFlow<RenderPhase>(RenderPhase.Idle)
  val renderPhase: StateFlow<RenderPhase> = _renderPhase.asStateFlow()

  private val _previewTimeSec = MutableStateFlow(0f)
  val previewTimeSec: StateFlow<Float> = _previewTimeSec.asStateFlow()

  private val _telemetry = MutableStateFlow(PreviewTelemetry())
  val telemetry: StateFlow<PreviewTelemetry> = _telemetry.asStateFlow()

  private var pendingRunPayload: RunPayload? = null
  private var queuedRenderJob: PendingRenderJob? = null
  @Volatile
  private var customAssetsCatalogJson: String = "[]"
  private val pendingSvgTasks = ConcurrentHashMap<String, CompletableDeferred<ByteArray>>()
  private val queuedSvgCalls = mutableListOf<() -> Unit>()

  @Volatile
  var pendingRenderJob: PendingRenderJob? = null

  private val batchesDir by lazy { File(appContext.cacheDir, "render_batches") }
  private val userAssetsDir by lazy { File(appContext.filesDir, "toon_assets") }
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
    val code: String,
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
      setBackgroundColor(0xFF0B0A14.toInt())
      addJavascriptInterface(AndroidBridge(), "AndroidBridge")
      webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
          if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
            val msg = consoleMessage.message() ?: "Execution error"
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
          if (!url.host.equals(ASSET_HOST, ignoreCase = true)) {
            return super.shouldInterceptRequest(view, request)
          }

          val rawPath = url.path?.trimStart('/') ?: return notFoundAssetResponse("empty path")

          // 1. Starter drawables for Three.js WebGL textures
          if (rawPath.startsWith("starter/")) {
            val resId = when (rawPath) {
              "starter/mascot.jpg" -> R.drawable.img_mascot_creature_1796972703706
              "starter/forest_bg.jpg" -> R.drawable.img_forest_bg_1796972703130
              "starter/forest_alt.jpg" -> R.drawable.img_forest_alt_1796972705025
              else -> 0
            }
            if (resId != 0) {
              return runCatching {
                val stream = appContext.resources.openRawResource(resId)
                WebResourceResponse(
                  "image/jpeg",
                  null,
                  200,
                  "OK",
                  mapOf(
                    "Access-Control-Allow-Origin" to "*",
                    "Cross-Origin-Resource-Policy" to "same-origin",
                    "Cache-Control" to "max-age=86400",
                  ),
                  stream,
                )
              }.getOrElse { notFoundAssetResponse("Drawable error: ${it.message}") }
            }
            return notFoundAssetResponse("Unknown starter asset: $rawPath")
          }

          // 2. User-imported PNG sprites & backgrounds
          if (rawPath.startsWith("user_assets/")) {
            val fileName = rawPath.removePrefix("user_assets/")
            if (fileName.contains("..") || fileName.contains("/") || fileName.isBlank()) {
              return notFoundAssetResponse("Invalid asset name")
            }
            val file = File(userAssetsDir, fileName)
            if (!file.exists()) {
              return notFoundAssetResponse("Missing user asset: $fileName")
            }
            val lower = fileName.lowercase(Locale.ROOT)
            val mime = when {
              lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
              lower.endsWith(".webp") -> "image/webp"
              lower.endsWith(".svg") -> "image/svg+xml"
              else -> "image/png"
            }
            return runCatching {
              WebResourceResponse(
                mime,
                null,
                200,
                "OK",
                mapOf(
                  "Access-Control-Allow-Origin" to "*",
                  "Cross-Origin-Resource-Policy" to "same-origin",
                  "Cache-Control" to "no-cache",
                  "Content-Length" to file.length().toString(),
                ),
                file.inputStream(),
              )
            }.getOrElse { notFoundAssetResponse("User asset error: ${it.message}") }
          }

          // 3. Bundled APK assets (renderer.html, three.min.js, lottie_engine.js, mp4-muxer.js)
          val assetPath = if (rawPath.startsWith("assets/")) {
            rawPath.removePrefix("assets/")
          } else {
            rawPath
          }
          if (assetPath.isBlank()) {
            return notFoundAssetResponse("empty asset path")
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
              lower.endsWith(".png") -> "image/png" to null
              lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg" to null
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
            notFoundAssetResponse("Asset not found: $assetPath (${e.javaClass.simpleName})")
          }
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

  private fun ensureHostLoaded(wv: WebView): Boolean {
    if (hostLoaded) return false
    hostLoaded = true
    _engineReady.value = false
    _sceneHasError.value = false
    _sceneStatus.value = "Loading Three.js 2D & Lottie WebGL…"
    wv.loadUrl(THREE_LOTTIE_URL)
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

  fun setCustomAssetsCatalogJson(catalogJson: String) {
    customAssetsCatalogJson = catalogJson.ifBlank { "[]" }
    mainHandler.post {
      val wv = webView ?: return@post
      if (_engineReady.value) {
        wv.evaluateJavascript(
          "window.AndroidStudio && window.AndroidStudio.registerCustomAssets(${JSONObject.quote(customAssetsCatalogJson)});",
          null,
        )
      }
    }
  }

  suspend fun rasterizeSvgToPng(svgBytes: ByteArray, maxDim: Int = 1024): ByteArray {
    val reqId = UUID.randomUUID().toString()
    val deferred = CompletableDeferred<ByteArray>()
    pendingSvgTasks[reqId] = deferred
    val b64 = Base64.encodeToString(svgBytes, Base64.NO_WRAP)

    mainHandler.post {
      val wv = ensureWebView()
      wv.onResume()
      wv.resumeTimers()
      if (!_engineReady.value) {
        ensureHostLoaded(wv)
      }
      val call = {
        wv.evaluateJavascript(
          "window.AndroidStudio && window.AndroidStudio.rasterizeSvg(${JSONObject.quote(reqId)}, ${JSONObject.quote(b64)}, $maxDim);",
          null,
        )
      }
      if (_engineReady.value) {
        call()
      } else {
        queuedSvgCalls.add(call)
      }
    }

    return try {
      withTimeout(12_000L) { deferred.await() }
    } finally {
      pendingSvgTasks.remove(reqId)
    }
  }

  fun runScene(
    sourceType: AnimationSourceType,
    code: String,
    lottieBgHex: String,
    width: Int,
    height: Int,
    ssaa: Float,
    durationSec: Int,
    fps: Int,
  ) {
    val payload = RunPayload(
      sourceType = sourceType,
      code = code,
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
      if (ensureHostLoaded(wv) || !_engineReady.value) {
        return@post
      }
      val regJs = "window.AndroidStudio && window.AndroidStudio.registerCustomAssets(${JSONObject.quote(customAssetsCatalogJson)});"
      val js = when (sourceType) {
        AnimationSourceType.LOTTIE -> {
          "window.AndroidStudio && window.AndroidStudio.loadAndRunLottie(" +
            "${JSONObject.quote(code)}, ${JSONObject.quote(lottieBgHex)}, " +
            "$width, $height, $ssaa, $durationSec, $fps, true);"
        }
        AnimationSourceType.THREEJS_SCRIPT -> {
          "window.AndroidStudio && window.AndroidStudio.loadAndRunScript(" +
            "${JSONObject.quote(code)}, $width, $height, $ssaa, $durationSec, $fps, true);"
        }
        AnimationSourceType.THREEJS_2D -> {
          "window.AndroidStudio && window.AndroidStudio.loadAndRunToonScene(" +
            "${JSONObject.quote(code)}, $width, $height, $ssaa, $durationSec, $fps, true);"
        }
      }
      wv.evaluateJavascript(regJs + js, null)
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
        if (ensureHostLoaded(wv) || !_engineReady.value) {
          queuedRenderJob = job
          return@post
        }
        queuedRenderJob = null
        val regJs = "window.AndroidStudio && window.AndroidStudio.registerCustomAssets(${JSONObject.quote(customAssetsCatalogJson)});"
        val js = "window.AndroidStudio && window.AndroidStudio.startRender(" +
          "${JSONObject.quote(job.sourceType.code)}, ${JSONObject.quote(job.code)}, " +
          "${JSONObject.quote(job.lottieBgHex)}, " +
          "${job.width}, ${job.height}, ${job.ssaa}, ${job.durationSec}, ${job.fps}, " +
          "${JSONObject.quote(job.modeCode)}, ${job.batchSizeFrames});"
        wv.evaluateJavascript(regJs + js, null)
      } catch (t: Throwable) {
        _renderPhase.value = RenderPhase.Error("Failed to start WebView render: ${t.message}")
        renderCallbacks?.onError("Failed to start WebView render: ${t.message}")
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
        _sceneStatus.value = "WebGL • Real-time ready"
        webView?.evaluateJavascript(
          "window.AndroidStudio && window.AndroidStudio.registerCustomAssets(${JSONObject.quote(customAssetsCatalogJson)});",
          null,
        )
        if (queuedSvgCalls.isNotEmpty()) {
          val tasks = queuedSvgCalls.toList()
          queuedSvgCalls.clear()
          tasks.forEach { it.invoke() }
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
            lottieBgHex = p.lottieBgHex,
            width = p.width,
            height = p.height,
            ssaa = p.ssaa,
            durationSec = p.durationSec,
            fps = p.fps,
          )
        }
      }
    }

    @JavascriptInterface
    fun onSvgRasterized(requestId: String, pngBase64: String, error: String) {
      val task = pendingSvgTasks.remove(requestId) ?: return
      if (error.isNotBlank() || pngBase64.isBlank()) {
        task.completeExceptionally(IllegalStateException(error.ifBlank { "Gagal merasterisasi SVG." }))
      } else {
        runCatching { Base64.decode(pngBase64, Base64.DEFAULT) }
          .onSuccess { task.complete(it) }
          .onFailure { task.completeExceptionally(it) }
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
    fun onTelemetry(fps: Int, renderMs: Float) {
      _telemetry.value = PreviewTelemetry(
        liveFps = fps.coerceIn(1, 120),
        renderTimeMs = renderMs.coerceIn(0.1f, 999f),
      )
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
        renderCallbacks?.onError("Render batch output file not found.")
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

    @Volatile
    private var instance: EngineHost? = null

    fun get(context: Context): EngineHost {
      return instance ?: synchronized(this) {
        instance ?: EngineHost(context.applicationContext).also { instance = it }
      }
    }
  }
}
