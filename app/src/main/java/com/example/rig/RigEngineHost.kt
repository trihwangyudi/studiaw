package com.example.rig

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
import com.example.render.PreviewTelemetry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class BoneDragEvent(
  val boneId: RigBoneId,
  val u: Float,
  val v: Float,
  val positionChanged: Boolean,
)

class RigEngineHost private constructor(private val appContext: Context) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private val contextWrapper = MutableContextWrapper(appContext)
  private var webView: WebView? = null
  private var hostLoaded = false

  private val _engineReady = MutableStateFlow(false)
  val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

  private val _telemetry = MutableStateFlow(PreviewTelemetry())
  val telemetry: StateFlow<PreviewTelemetry> = _telemetry.asStateFlow()

  private val _boneEvents = MutableSharedFlow<BoneDragEvent>(extraBufferCapacity = 32)
  val boneEvents: SharedFlow<BoneDragEvent> = _boneEvents.asSharedFlow()

  private var pendingConfigJson: String? = null
  private var pendingPlaying: Boolean = true
  private val pendingSvgTasks = ConcurrentHashMap<String, CompletableDeferred<ByteArray>>()
  private val queuedSvgCalls = mutableListOf<() -> Unit>()

  private val batchesDir by lazy { File(appContext.cacheDir, "rig_render_batches") }
  private val completedBatchFiles = mutableListOf<File>()
  private var streamFile: File? = null
  private var streamRaf: RandomAccessFile? = null
  private val streamLock = Any()

  var renderCallbacks: RenderCallbacks? = null

  interface RenderCallbacks {
    fun onProgress(progress: Float, frame: Int, total: Int)
    fun onBatchesReady(batchFiles: List<File>, ext: String)
    fun onError(message: String)
    fun onCancelled()
  }

  val rigAssetsDir: File by lazy { File(appContext.filesDir, "rig_assets").apply { mkdirs() } }

  @SuppressLint("SetJavaScriptEnabled")
  fun ensureWebView(): WebView {
    webView?.let { return it }
    val wv = WebView(contextWrapper).apply {
      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        cacheMode = WebSettings.LOAD_NO_CACHE
      }
      setBackgroundColor(0xFF101222.toInt())
      addJavascriptInterface(RigBridge(), "RigBridge")
      webChromeClient = object : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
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

          val rawPath = url.path?.trimStart('/') ?: return notFound("empty")

          if (rawPath.startsWith("rig_assets/")) {
            val fileName = rawPath.removePrefix("rig_assets/")
            if (fileName.contains("..") || fileName.contains("/") || fileName.isBlank()) {
              return notFound("invalid file")
            }
            val file = File(rigAssetsDir, fileName)
            if (!file.exists()) return notFound("missing $fileName")
            val lower = fileName.lowercase(Locale.ROOT)
            val mime = when {
              lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
              lower.endsWith(".webp") -> "image/webp"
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
                  "Cache-Control" to "no-store",
                  "Content-Length" to file.length().toString(),
                ),
                file.inputStream(),
              )
            }.getOrElse { notFound(it.message ?: "io error") }
          }

          if (rawPath.startsWith("starter/")) {
            val resId = when (rawPath) {
              "starter/mascot.jpg" -> R.drawable.img_mascot_creature_1796972703706
              "starter/forest_bg.jpg" -> R.drawable.img_forest_bg_1796972703130
              else -> 0
            }
            if (resId != 0) {
              return runCatching {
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
                  appContext.resources.openRawResource(resId),
                )
              }.getOrElse { notFound("drawable error") }
            }
          }

          val assetPath = if (rawPath.startsWith("assets/")) rawPath.removePrefix("assets/") else rawPath
          if (assetPath.isBlank()) return notFound("blank")
          return try {
            val stream = appContext.assets.open(assetPath)
            val lower = assetPath.lowercase(Locale.ROOT)
            val (mime, enc) = when {
              lower.endsWith(".html") -> "text/html" to "UTF-8"
              lower.endsWith(".js") -> "application/javascript" to "UTF-8"
              lower.endsWith(".svg") -> "image/svg+xml" to "UTF-8"
              else -> "application/octet-stream" to null
            }
            WebResourceResponse(
              mime,
              enc,
              200,
              "OK",
              mapOf(
                "Access-Control-Allow-Origin" to "*",
                "Cross-Origin-Resource-Policy" to "same-origin",
                "Cache-Control" to "no-cache",
              ),
              stream,
            )
          } catch (e: Exception) {
            notFound("asset missing: $assetPath")
          }
        }

        private fun notFound(detail: String): WebResourceResponse {
          return WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Not Found",
            mapOf("Cache-Control" to "no-store"),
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
    wv.loadUrl(RIG_ENGINE_URL)
    return true
  }

  fun attachPreviewContainer(container: FrameLayout, activityContext: Context) {
    mainHandler.post {
      contextWrapper.baseContext = activityContext
      val wv = ensureWebView()
      val parent = wv.parent as? ViewGroup
      if (parent !== container) {
        parent?.removeView(wv)
        if (container.childCount > 0) container.removeAllViews()
        container.addView(
          wv,
          FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
          ),
        )
      }
      wv.onResume()
      wv.resumeTimers()
      ensureHostLoaded(wv)
    }
  }

  fun onActivityForegrounded(activityContext: Context) {
    mainHandler.post {
      contextWrapper.baseContext = activityContext
      webView?.onResume()
      webView?.resumeTimers()
    }
  }

  fun onActivityBackgrounded() {
    mainHandler.post {
      webView?.onPause()
    }
  }

  fun applyConfig(config: RigCharacterConfig) {
    val json = config.toEngineConfigJson()
    pendingConfigJson = json
    mainHandler.post {
      val wv = ensureWebView()
      if (ensureHostLoaded(wv) || !_engineReady.value) return@post
      wv.evaluateJavascript(
        "window.RigEngine && window.RigEngine.applyConfig(${JSONObject.quote(json)});",
        null,
      )
    }
  }

  fun setPlaying(playing: Boolean) {
    pendingPlaying = playing
    mainHandler.post {
      val wv = webView ?: return@post
      if (!_engineReady.value) return@post
      wv.evaluateJavascript(
        "window.RigEngine && window.RigEngine.setPlaying($playing);",
        null,
      )
    }
  }

  fun startRigRender(width: Int, height: Int, fps: Int, durationSec: Int, includeBones: Boolean) {
    mainHandler.post {
      val wv = ensureWebView()
      wv.onResume()
      wv.resumeTimers()
      if (!_engineReady.value) {
        renderCallbacks?.onError("Engine WebGL belum siap.")
        return@post
      }
      wv.evaluateJavascript(
        "window.RigEngine && window.RigEngine.startRigRender($width, $height, $fps, $durationSec, $includeBones);",
        null,
      )
    }
  }

  fun cancelRigRender() {
    mainHandler.post {
      webView?.evaluateJavascript(
        "window.RigEngine && window.RigEngine.cancelRender();",
        null,
      )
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
      ensureHostLoaded(wv)
      val call = {
        wv.evaluateJavascript(
          "window.RigEngine && window.RigEngine.rasterizeSvg(${JSONObject.quote(reqId)}, ${JSONObject.quote(b64)}, $maxDim);",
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

  private fun cleanupBatchesLocked() {
    synchronized(streamLock) {
      try { streamRaf?.close() } catch (_: Exception) {}
      streamRaf = null
      streamFile = null
      completedBatchFiles.forEach { runCatching { it.delete() } }
      completedBatchFiles.clear()
      batchesDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
  }

  private inner class RigBridge {
    @JavascriptInterface
    fun onEngineReady() {
      mainHandler.post {
        _engineReady.value = true
        if (queuedSvgCalls.isNotEmpty()) {
          val calls = queuedSvgCalls.toList()
          queuedSvgCalls.clear()
          calls.forEach { it.invoke() }
        }
        pendingConfigJson?.let { json ->
          webView?.evaluateJavascript(
            "window.RigEngine && window.RigEngine.applyConfig(${JSONObject.quote(json)});",
            null,
          )
        }
        webView?.evaluateJavascript(
          "window.RigEngine && window.RigEngine.setPlaying($pendingPlaying);",
          null,
        )
      }
    }

    @JavascriptInterface
    fun onSvgRasterized(requestId: String, pngBase64: String, error: String) {
      val task = pendingSvgTasks.remove(requestId) ?: return
      if (error.isNotBlank() || pngBase64.isBlank()) {
        task.completeExceptionally(IllegalStateException(error.ifBlank { "Gagal rasterisasi SVG" }))
      } else {
        runCatching { Base64.decode(pngBase64, Base64.DEFAULT) }
          .onSuccess { task.complete(it) }
          .onFailure { task.completeExceptionally(it) }
      }
    }

    @JavascriptInterface
    fun onBoneSelected(boneId: String) {
      val b = RigBoneId.fromId(boneId) ?: return
      _boneEvents.tryEmit(BoneDragEvent(b, b.defaultU, b.defaultV, positionChanged = false))
    }

    @JavascriptInterface
    fun onBoneDragged(boneId: String, u: Float, v: Float) {
      val b = RigBoneId.fromId(boneId) ?: return
      _boneEvents.tryEmit(BoneDragEvent(b, u, v, positionChanged = true))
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
        val outFile = File(batchesDir, String.format(Locale.US, "rig_batch_%04d.%s", batchIndex, cleanExt))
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
        if (position >= 0L) raf.seek(position)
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
        renderCallbacks?.onBatchesReady(files, ext)
      } else {
        renderCallbacks?.onError("Hasil render video kosong.")
      }
    }

    @JavascriptInterface
    fun onRenderProgress(progress: Float, frame: Int, total: Int) {
      renderCallbacks?.onProgress(progress.coerceIn(0f, 1f), frame, total)
    }

    @JavascriptInterface
    fun onRenderError(message: String) {
      cleanupBatchesLocked()
      renderCallbacks?.onError(message)
    }

    @JavascriptInterface
    fun onRenderCancelled() {
      cleanupBatchesLocked()
      renderCallbacks?.onCancelled()
    }
  }

  companion object {
    private const val ASSET_HOST = "appassets.androidplatform.net"
    private const val RIG_ENGINE_URL = "https://$ASSET_HOST/assets/engine/rig_engine.html"

    @Volatile
    private var instance: RigEngineHost? = null

    fun get(context: Context): RigEngineHost {
      return instance ?: synchronized(this) {
        instance ?: RigEngineHost(context.applicationContext).also { instance = it }
      }
    }
  }
}
