package com.example.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.tts.AudioPostProcessor
import com.example.tts.CharacterVoiceProfile
import com.example.tts.EqPreset
import com.example.tts.NotasiKalimat
import com.example.tts.NotationRepository
import com.example.tts.PenerapNotasi
import com.example.tts.PenyusunNotasi
import com.example.tts.SherpaMesinAdapter
import com.example.tts.SherpaTtsEngine
import com.example.tts.TtsModelRepository
import com.example.tts.VoiceChangerPenyatu
import com.example.tts.VoiceWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

private const val BOTOL_ASSET_HOST = "appassets.androidplatform.net"
private const val BOTOL_URL = "https://$BOTOL_ASSET_HOST/assets/engine/studio_botol.html"

private data class PendingBotolExport(
  val bytes: ByteArray,
  val fileName: String,
)

/**
 * Host WebView khusus modul Studio Botol 2.5D lengkap dengan jembatan
 * pemilih berkas Android (SAF/Photo), simpan ekspor WebM/JSON, dan TTS id-ID.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BotolStudioScreen(
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val mainHandler = remember { Handler(Looper.getMainLooper()) }

  var fileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingExport by remember { mutableStateOf<PendingBotolExport?>(null) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  // Pemilih multi-gambar atau JSON lewat SAF tanpa izin penyimpanan luas
  val pickMultipleLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris ->
    val cb = fileChooserCallback
    fileChooserCallback = null
    if (cb != null) {
      if (uris.isNotEmpty()) cb.onReceiveValue(uris.toTypedArray()) else cb.onReceiveValue(null)
    }
  }

  val saveExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*"),
  ) { destUri ->
    val data = pendingExport
    pendingExport = null
    if (destUri != null && data != null) {
      runCatching {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
          out.write(data.bytes)
        }
      }.onSuccess {
        onShowMessage("Berkas ${data.fileName} berhasil disimpan.")
      }.onFailure { err ->
        onShowMessage("Gagal menyimpan berkas: ${err.message}")
      }
    }
  }

  val ttsRepo = remember(context) { TtsModelRepository(context.applicationContext) }
  val notationRepo = remember(context) { NotationRepository(context.applicationContext) }
  val sherpaEngine = remember(context) { SherpaTtsEngine(context.applicationContext) }

  // Mesin TextToSpeech Android id-ID sebagai adaptor suara HP di dalam WebView
  val ttsController = remember(context) {
    BotolAndroidTtsController(
      appContext = context.applicationContext,
      onPhraseCompleted = {
        mainHandler.post {
          webViewRef?.evaluateJavascript(
            "window.__onAndroidTtsDone && window.__onAndroidTtsDone();",
            null,
          )
        }
      },
    )
  }

  DisposableEffect(lifecycleOwner, ttsController) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) {
        ttsController.stop()
        webViewRef?.evaluateJavascript(
          "window.__pauseBotolPlayback && window.__pauseBotolPlayback();",
          null,
        )
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      ttsController.release()
      sherpaEngine.release()
      fileChooserCallback?.onReceiveValue(null)
      fileChooserCallback = null
      webViewRef?.destroy()
      webViewRef = null
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("studio_botol_container"),
  ) {
    AndroidView(
      factory = { ctx ->
        WebView(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
          settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
          }
          setBackgroundColor(0xFF101311.toInt())

          addJavascriptInterface(
            object {
              @JavascriptInterface
              fun getIdVoicesJson(): String = ttsController.getIdVoicesJson()

              @JavascriptInterface
              fun speakId(text: String, pitch: Float, rate: Float, voiceName: String): Boolean {
                return ttsController.speak(text, pitch, rate, voiceName)
              }

              @JavascriptInterface
              fun stopSpeakId() {
                ttsController.stop()
              }

              @JavascriptInterface
              fun saveExportedFile(filename: String, mimeType: String, base64Data: String) {
                mainHandler.post {
                  runCatching {
                    val decoded = Base64.decode(base64Data, Base64.DEFAULT)
                    pendingExport = PendingBotolExport(bytes = decoded, fileName = filename)
                    saveExportLauncher.launch(filename)
                  }.onFailure { err ->
                    onShowMessage("Gagal menyiapkan ekspor: ${err.message}")
                  }
                }
              }

              @JavascriptInterface
              fun isSherpaNotationReady(): Boolean {
                return ttsRepo.getAllVoiceStates().any { it.isInstalled }
              }

              @JavascriptInterface
              fun listSherpaVoicesJson(): String {
                val arr = JSONArray()
                ttsRepo.getAllVoiceStates().filter { it.isInstalled }.forEach { v ->
                  arr.put(
                    JSONObject().apply {
                      put("id", v.spec.id)
                      put("name", v.spec.name)
                    },
                  )
                }
                return arr.toString()
              }

              @JavascriptInterface
              fun renderNotationWithNativeSherpa(
                teks: String,
                emosi: String,
                bobot: String,
                pitchDasarSt: Float,
                formantRasio: Float,
                eqName: String,
                ruangWet: Float,
                seed: Int,
                customNotasiJson: String,
              ): String {
                return runCatching {
                  val voices = ttsRepo.getAllVoiceStates()
                  val installedDefault = voices.firstOrNull { it.spec.id == ttsRepo.getSelectedVoiceId() && it.isInstalled }
                    ?: voices.firstOrNull { it.isInstalled }
                    ?: return ""
                  val adapter = SherpaMesinAdapter(sherpaEngine) { reqId ->
                    voices.firstOrNull { it.spec.id == reqId && it.isInstalled } ?: installedDefault
                  }
                  val patterns = notationRepo.loadEmotionPatterns()
                  val emKey = emosi.trim().lowercase().ifBlank { "datar" }
                  val weight = VoiceWeight.fromId(bobot)
                  val parsedCustom = customNotasiJson.takeIf { it.isNotBlank() }?.let {
                    NotasiKalimat.fromJsonString(it)
                  }
                  val notasi = parsedCustom ?: PenyusunNotasi.buat(
                    teks = teks,
                    emosi = emKey,
                    bobot = weight,
                    seed = seed,
                    polaMap = patterns,
                  )
                  val eqPreset = EqPreset.entries.firstOrNull { it.name.equals(eqName, ignoreCase = true) }
                    ?: EqPreset.NATURAL
                  val profil = CharacterVoiceProfile(
                    id = "botol_bridge",
                    nama = "Botol",
                    idSuara = installedDefault.spec.id,
                    pitchDasarSt = pitchDasarSt.coerceIn(-6f, 6f),
                    formantRasio = formantRasio.coerceIn(0.85f, 1.15f),
                    eqPreset = eqPreset,
                    ruang = ruangWet.coerceIn(0.10f, 0.20f),
                    seedDefault = seed,
                  )
                  val pola = patterns[emKey] ?: patterns.getValue("datar")
                  val sr = 22050
                  val key = notationRepo.audioCache.computeKey(
                    teks = notasi.teks,
                    emosi = notasi.emosi,
                    bobot = notasi.bobot,
                    profil = profil,
                    seed = notasi.seed,
                    versiMesin = "bridge_sherpa_v1",
                    notasiJsonCompact = notasi.toJsonString(false),
                  )
                  val cached = notationRepo.audioCache.getCachedWav(key)
                  val finalPcm = if (cached != null) {
                    cached.first
                  } else {
                    val (rawPcm, _) = runBlocking(Dispatchers.IO) {
                      PenerapNotasi.terapkan(
                        mesin = adapter,
                        notasi = notasi,
                        profilTokoh = profil,
                        bobot = weight,
                        polaEmosi = pola,
                      )
                    }
                    val unified = VoiceChangerPenyatu.proses(
                      audio = rawPcm,
                      sampleRate = sr,
                      profilTokoh = profil,
                      bobot = weight,
                      ruangBersamaWet = ruangWet.coerceIn(0.10f, 0.20f),
                    )
                    notationRepo.audioCache.putCachedWav(key, unified, sr)
                    unified
                  }

                  val tmpWav = File.createTempFile("botol_notasi_", ".wav", context.cacheDir)
                  val wavB64 = try {
                    AudioPostProcessor.writeWavFile(finalPcm, sr, tmpWav)
                    Base64.encodeToString(tmpWav.readBytes(), Base64.NO_WRAP)
                  } finally {
                    tmpWav.delete()
                  }
                  JSONObject().apply {
                    put("wav_base64", wavB64)
                    put("sr", sr)
                  }.toString()
                }.getOrDefault("")
              }
            },
            "AndroidBotolBridge",
          )

          webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
              webView: WebView?,
              filePathCallback: ValueCallback<Array<Uri>>?,
              fileChooserParams: FileChooserParams?,
            ): Boolean {
              fileChooserCallback?.onReceiveValue(null)
              fileChooserCallback = filePathCallback
              val accepts = fileChooserParams?.acceptTypes?.filter { it.isNotBlank() }?.toTypedArray()
              val mimeFilter = if (accepts != null && accepts.any { it.contains("image") }) {
                arrayOf("image/*")
              } else {
                arrayOf("application/json", "text/plain", "*/*")
              }
              pickMultipleLauncher.launch(mimeFilter)
              return true
            }
          }

          webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val url = request?.url ?: return null
              if (!url.host.equals(BOTOL_ASSET_HOST, ignoreCase = true)) {
                return super.shouldInterceptRequest(view, request)
              }
              val rawPath = url.path?.trimStart('/') ?: return null
              val assetPath = if (rawPath.startsWith("assets/")) rawPath.removePrefix("assets/") else rawPath
              return runCatching {
                val stream = ctx.assets.open(assetPath)
                val lower = assetPath.lowercase(Locale.ROOT)
                val (mime, enc) = when {
                  lower.endsWith(".html") -> "text/html" to "UTF-8"
                  lower.endsWith(".js") -> "application/javascript" to "UTF-8"
                  lower.endsWith(".json") -> "application/json" to "UTF-8"
                  lower.endsWith(".css") -> "text/css" to "UTF-8"
                  else -> "application/octet-stream" to null
                }
                val headers = mapOf(
                  "Access-Control-Allow-Origin" to "*",
                  "Cache-Control" to "no-cache",
                )
                WebResourceResponse(mime, enc, 200, "OK", headers, stream)
              }.getOrElse {
                WebResourceResponse(
                  "text/plain",
                  "UTF-8",
                  404,
                  "Not Found",
                  mapOf("Cache-Control" to "no-store"),
                  "Asset missing: $assetPath".byteInputStream(Charsets.UTF_8),
                )
              }
            }
          }

          loadUrl(BOTOL_URL)
          webViewRef = this
        }
      },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

private class BotolAndroidTtsController(
  appContext: android.content.Context,
  private val onPhraseCompleted: () -> Unit,
) : TextToSpeech.OnInitListener {
  @Volatile
  private var ready = false
  private val tts = TextToSpeech(appContext, this)

  init {
    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(utteranceId: String?) = Unit
      override fun onDone(utteranceId: String?) = onPhraseCompleted()
      @Deprecated("Deprecated in Java")
      override fun onError(utteranceId: String?) = onPhraseCompleted()
      override fun onError(utteranceId: String?, errorCode: Int) = onPhraseCompleted()
    })
  }

  override fun onInit(status: Int) {
    if (status == TextToSpeech.SUCCESS) {
      val res = tts.setLanguage(Locale.forLanguageTag("id-ID"))
      ready = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
      if (!ready) {
        ready = true
      }
    }
  }

  fun getIdVoicesJson(): String {
    if (!ready) return "[]"
    return runCatching {
      val arr = JSONArray()
      val voices = tts.voices.orEmpty()
        .filter { v ->
          val lang = v.locale?.language?.lowercase(Locale.ROOT).orEmpty()
          lang == "id" || lang == "in" || lang == "ms"
        }
        .sortedBy { it.name }
      voices.forEach { v ->
        arr.put(
          JSONObject().apply {
            put("name", v.name)
            put("label", "HP Android (${v.name})")
          },
        )
      }
      arr.toString()
    }.getOrDefault("[]")
  }

  fun speak(text: String, pitch: Float, rate: Float, voiceName: String): Boolean {
    if (!ready || text.isBlank()) return false
    return runCatching {
      if (voiceName.isNotBlank()) {
        tts.voices?.firstOrNull { it.name == voiceName }?.let { tts.voice = it }
      }
      tts.setPitch(pitch.coerceIn(0.5f, 2.0f))
      tts.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
      val uid = UUID.randomUUID().toString()
      val rc = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, uid)
      rc == TextToSpeech.SUCCESS
    }.getOrDefault(false)
  }

  fun stop() {
    runCatching { tts.stop() }
  }

  fun release() {
    runCatching {
      tts.stop()
      tts.shutdown()
    }
  }
}
