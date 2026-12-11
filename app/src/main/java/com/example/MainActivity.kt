package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.render.AnimationSourceType
import com.example.ui.AssetsScreen
import com.example.ui.BottomNavTab
import com.example.ui.CreateScreen
import com.example.ui.ExportScreen
import com.example.ui.NodesScreen
import com.example.ui.ProjectsScreen
import com.example.ui.SettingsScreen
import com.example.ui.StudioViewModel
import com.example.ui.TopStudioTab
import com.example.ui.ToonBottomBar
import com.example.ui.ToonStudioHeader
import com.example.ui.ToonTopModeTabs
import com.example.ui.theme.GhibliStudioTheme
import com.example.ui.theme.ToonBg

class MainActivity : ComponentActivity() {
  private val viewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(ToonBg.toArgb()),
      navigationBarStyle = SystemBarStyle.dark(ToonBg.toArgb()),
    )
    setContent {
      GhibliStudioTheme {
        ToonForgeApp(viewModel = viewModel)
      }
    }
  }

  override fun onStart() {
    super.onStart()
    viewModel.onActivityStart(this)
  }

  override fun onStop() {
    super.onStop()
    viewModel.onActivityStop()
  }
}

@Composable
private fun ToonForgeApp(viewModel: StudioViewModel) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val engineReady by viewModel.engineReady.collectAsStateWithLifecycle()
  val sceneStatus by viewModel.sceneStatus.collectAsStateWithLifecycle()
  val renderPhase by viewModel.renderPhase.collectAsStateWithLifecycle()
  val previewTimeSec by viewModel.previewTimeSec.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var pendingExportVideoUri by remember { mutableStateOf<Uri?>(null) }

  BackHandler(enabled = uiState.bottomTab != BottomNavTab.CREATE || uiState.topTab != TopStudioTab.CREATE) {
    if (uiState.bottomTab != BottomNavTab.CREATE) {
      viewModel.selectBottomTab(BottomNavTab.CREATE)
    } else {
      viewModel.selectTopTab(TopStudioTab.CREATE)
    }
  }

  var notificationsGranted by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    notificationsGranted = granted
  }

  val pickCharacterPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri -> uri?.let { viewModel.importPngFromUri(it, asBackground = false) } }

  val pickBackgroundPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri -> uri?.let { viewModel.importPngFromUri(it, asBackground = true) } }

  val pickSceneRefLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri -> uri?.let { viewModel.attachSceneRefImage(it) } }

  val pickAssetRefLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri -> uri?.let { viewModel.attachAssetRefImage(it) } }

  val importAnyFileLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importAnyFileFromUri(it) } }

  val importRenderFileLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importAnyFileFromUri(it, stayOnRenderTab = true) } }

  val importLottieLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importLottieFromUri(it) } }

  val importAudioLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importAudioFromUri(it) } }

  val exportToonProjLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { uri -> uri?.let { viewModel.exportCurrentToonProjToUri(it) } }

  val exportJsonLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri -> uri?.let { viewModel.exportActiveJsonToUri(it) } }

  val saveVideoAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/mp4"),
  ) { destUri ->
    val src = pendingExportVideoUri
    if (destUri != null && src != null) {
      viewModel.exportCompletedVideoToUri(src, destUri)
    }
    pendingExportVideoUri = null
  }

  val launchExportToonProj = {
    val slug = uiState.sceneSpec.title
      .trim()
      .lowercase()
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .ifBlank { "project" }
    exportToonProjLauncher.launch("$slug.toonproj")
  }

  val activity = context as? Activity
  DisposableEffect(uiState.isPreviewPlaying, activity) {
    if (uiState.isPreviewPlaying) {
      activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  LaunchedEffect(uiState.toastMessage) {
    val msg = uiState.toastMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearMessage()
  }

  Scaffold(
    containerColor = ToonBg,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      Column(
        modifier = Modifier
          .background(ToonBg)
          .windowInsetsPadding(WindowInsets.statusBars),
      ) {
        ToonStudioHeader(
          isCloudSaved = uiState.isCloudSaved,
          sourceType = uiState.sourceType,
          sceneStatus = sceneStatus,
          onSaveCloudClick = { viewModel.saveCurrentProject(uiState.sceneSpec.title) },
          onShowStatusInfo = { viewModel.showMessage(sceneStatus) },
          onOpenImportTab = { viewModel.selectTopTab(TopStudioTab.NODES) },
          onExportToonProj = launchExportToonProj,
          onExportJson = {
            val fname = when (uiState.sourceType) {
              AnimationSourceType.LOTTIE -> "animasi_lottie.json"
              AnimationSourceType.THREEJS_SCRIPT -> "ghibli_scene.js"
              AnimationSourceType.THREEJS_2D -> "toonforge_scene.json"
            }
            exportJsonLauncher.launch(fname)
          },
          onToggleSourceType = {
            val next = when (uiState.sourceType) {
              AnimationSourceType.THREEJS_2D -> AnimationSourceType.THREEJS_SCRIPT
              AnimationSourceType.THREEJS_SCRIPT -> AnimationSourceType.LOTTIE
              AnimationSourceType.LOTTIE -> AnimationSourceType.THREEJS_2D
            }
            viewModel.setSourceType(next)
          },
          onResetScene = { viewModel.resetToDefaultScene() },
        )

        if (uiState.bottomTab == BottomNavTab.CREATE) {
          ToonTopModeTabs(
            selectedTab = uiState.topTab,
            onSelectTab = { viewModel.selectTopTab(it) },
          )
        }
      }
    },
    bottomBar = {
      ToonBottomBar(
        selectedTab = uiState.bottomTab,
        onSelectTab = { viewModel.selectBottomTab(it) },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      when (uiState.bottomTab) {
        BottomNavTab.PROJECTS -> ProjectsScreen(
          uiState = uiState,
          onCreateNewProject = { title, mode -> viewModel.createNewProject(title, mode) },
          onSaveProject = { viewModel.saveCurrentProject(it) },
          onLoadProject = { viewModel.loadProject(it) },
          onDeleteProject = { viewModel.deleteProject(it) },
          onImportToonProj = { importAnyFileLauncher.launch(arrayOf("*/*")) },
          onExportToonProj = launchExportToonProj,
        )
        BottomNavTab.ASSETS -> AssetsScreen(
          uiState = uiState,
          onSelectFilter = { viewModel.selectAssetFilter(it) },
          onSelectAsset = { asset ->
            viewModel.applyAsset(asset)
            viewModel.selectBottomTab(BottomNavTab.CREATE)
          },
          onDeleteAsset = { viewModel.deleteUserAsset(it) },
          onOpenImportTab = { viewModel.selectTopTab(TopStudioTab.NODES) },
          onSelectGenCategory = { viewModel.selectAssetGenCategory(it) },
          onGenNameChange = { viewModel.updateAssetGenName(it) },
          onGenPromptChange = { viewModel.updateAssetGenPrompt(it) },
          onAttachRefImage = {
            pickAssetRefLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          onClearRefImage = { viewModel.clearAssetRefImage() },
          onGenerateAiAsset = { viewModel.generateCustomAssetWithAi() },
          onImportCharacterPng = {
            pickCharacterPngLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
          onImportBackgroundPng = {
            pickBackgroundPngLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
          },
        )
        BottomNavTab.EXPORT -> ExportScreen(
          uiState = uiState,
          renderPhase = renderPhase,
          onStartRender = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
              notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.startBackgroundRender()
          },
          onCancelRender = { viewModel.cancelBackgroundRender() },
          onDismissResult = { viewModel.dismissRenderResult() },
          onPlayVideo = { uri ->
            val intent = Intent(Intent.ACTION_VIEW).apply {
              setDataAndType(uri, "video/*")
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(intent) }
              .onFailure { viewModel.showMessage("No video player app available.") }
          },
          onShareVideo = { uri, name ->
            val share = Intent(Intent.ACTION_SEND).apply {
              type = "video/*"
              putExtra(Intent.EXTRA_STREAM, uri)
              putExtra(Intent.EXTRA_SUBJECT, name)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, "Share Rendered Video"))
          },
          onSaveVideoAs = { uri, name ->
            pendingExportVideoUri = uri
            saveVideoAsLauncher.launch(name)
          },
          onSaveToMovies = { uri, name -> viewModel.saveVideoToMovies(uri, name) },
          onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
          onClearAudio = { viewModel.clearAudio() },
          onImportFileForRender = { importRenderFileLauncher.launch(arrayOf("*/*")) },
          onExportToonProj = launchExportToonProj,
          onExportJson = {
            val fname = when (uiState.sourceType) {
              AnimationSourceType.LOTTIE -> "animasi_lottie.json"
              AnimationSourceType.THREEJS_SCRIPT -> "ghibli_scene.js"
              AnimationSourceType.THREEJS_2D -> "toonforge_scene.json"
            }
            exportJsonLauncher.launch(fname)
          },
          onSelectSourceType = { viewModel.setSourceType(it) },
          onSelectResolution = { viewModel.setResolution(it) },
          onSelectFps = { viewModel.setFps(it) },
          onSelectRenderMode = { viewModel.setRenderMode(it) },
          onSelectSsaa = { viewModel.setSsaa(it) },
          onDurationChanged = { viewModel.setDurationText(it) },
          onDurationCommit = { viewModel.commitDurationAndRun() },
          onSelectLottieBg = { viewModel.setLottieBg(it) },
        )
        BottomNavTab.CREATE -> when (uiState.topTab) {
          TopStudioTab.CREATE -> CreateScreen(
            uiState = uiState,
            engineReady = engineReady,
            sceneStatus = sceneStatus,
            previewTimeSec = previewTimeSec,
            telemetry = telemetry,
            onAttachPreview = { container, ctx -> viewModel.attachPreviewContainer(container, ctx) },
            onPromptChange = { viewModel.updatePrompt(it) },
            onEnhancePrompt = { viewModel.enhancePromptWithAi() },
            onSelectStyle = { viewModel.selectStyle(it) },
            onSelectMotion = { viewModel.selectMotion(it) },
            onGenerateAnimation = { viewModel.generateAnimationWithAi() },
            onOpenNodesTab = { viewModel.selectTopTab(TopStudioTab.NODES) },
            onSaveAsset = { viewModel.saveCurrentAssetSnapshot() },
            onSeeAllAssets = { viewModel.selectBottomTab(BottomNavTab.ASSETS) },
            onSelectAsset = { viewModel.applyAsset(it) },
            onTogglePlay = { viewModel.togglePreview() },
            onSeekTime = { viewModel.seekPreview(it) },
            onCycleCamera = { viewModel.cycleCameraMode() },
            onToggleSyncAudio = { viewModel.setSyncPreviewAudio(!uiState.audioConfig.syncPreviewAudio) },
            onEditDuration = { txt ->
              viewModel.setDurationText(txt)
              viewModel.commitDurationAndRun()
            },
            onAddKeyframe = { viewModel.addKeyframeAtPlayhead() },
            onZoomTimeline = { viewModel.adjustTimelineZoom(it) },
            onToggleSnap = { viewModel.toggleTimelineSnap() },
            onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
            onImportLottie = { importLottieLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
            onSynthesizeTts = { viewModel.synthesizeTtsToTimeline() },
            onUpdateTtsText = { viewModel.updateTtsSpeechParams(text = it) },
            onAttachSceneRefImage = {
              pickSceneRefLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            onClearSceneRefImage = { viewModel.clearSceneRefImage() },
          )
          TopStudioTab.NODES -> NodesScreen(
            uiState = uiState,
            onImportAnyFile = { importAnyFileLauncher.launch(arrayOf("*/*")) },
            onImportCharacterPng = {
              pickCharacterPngLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            onImportBackgroundPng = {
              pickBackgroundPngLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            onImportLottie = { importLottieLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
            onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
            onExportToonProj = launchExportToonProj,
            onSelectSourceType = { viewModel.setSourceType(it) },
            onScriptChange = { viewModel.updateThreeJsScript(it) },
            onRunScript = { viewModel.runThreeJsScript(it) },
            onLoadGhibliPreset = { viewModel.loadGhibliDefaultPreset() },
            onInsertSnippet = { viewModel.insertSnippetIntoScript(it) },
            onUpdateNodeGraph = { viewModel.updateNodeGraph(it) },
            onPreviewInCreate = { viewModel.selectTopTab(TopStudioTab.CREATE) },
          )
          TopStudioTab.SETTINGS -> SettingsScreen(
            uiState = uiState,
            onSaveGeminiSettings = { key, model -> viewModel.updateGeminiSettings(key, model) },
            onSelectSourceType = { viewModel.setSourceType(it) },
            onSelectResolution = { viewModel.setResolution(it) },
            onSelectFps = { viewModel.setFps(it) },
            onSelectSsaa = { viewModel.setSsaa(it) },
            onDurationChanged = { viewModel.setDurationText(it) },
            onDurationCommit = { viewModel.commitDurationAndRun() },
            onSelectRenderMode = { viewModel.setRenderMode(it) },
            onSelectBatchSize = { viewModel.setBatchSize(it) },
            onSelectLottieBg = { viewModel.setLottieBg(it) },
            onRefreshVoices = { viewModel.refreshSystemVoices() },
            onSelectSystemVoice = { viewModel.selectSystemVoice(it) },
            onUpdateTtsParams = { text, pitch, rate -> viewModel.updateTtsSpeechParams(text, pitch, rate) },
            onSynthesizeTts = { viewModel.synthesizeTtsToTimeline() },
          )
        }
      }
    }
  }
}
