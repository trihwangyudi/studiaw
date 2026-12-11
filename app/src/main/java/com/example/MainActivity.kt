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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurface
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted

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

  var sheetImageTarget by remember { mutableStateOf<ImageImportTarget?>(null) }
  var pendingPickerTarget by remember { mutableStateOf<ImageImportTarget?>(null) }

  val handlePickedImageUri: (Uri, ImageImportTarget?) -> Unit = { uri, target ->
    when (target) {
      ImageImportTarget.CHARACTER_ASSET -> viewModel.importPngFromUri(uri, asBackground = false)
      ImageImportTarget.BACKGROUND_ASSET -> viewModel.importPngFromUri(uri, asBackground = true)
      ImageImportTarget.SCENE_REF -> viewModel.attachSceneRefImage(uri)
      ImageImportTarget.ASSET_REF -> viewModel.attachAssetRefImage(uri)
      null -> Unit
    }
  }

  val openImageGalleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    val target = pendingPickerTarget
    pendingPickerTarget = null
    if (uri != null) handlePickedImageUri(uri, target)
  }

  val openImageDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    val target = pendingPickerTarget
    pendingPickerTarget = null
    if (uri != null) handlePickedImageUri(uri, target)
  }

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
          onToggleAssetOriginalMode = { viewModel.setAssetUseOriginalImage(it) },
          onGenNameChange = { viewModel.updateAssetGenName(it) },
          onGenPromptChange = { viewModel.updateAssetGenPrompt(it) },
          onAttachRefImage = {
            sheetImageTarget = ImageImportTarget.ASSET_REF
          },
          onClearRefImage = { viewModel.clearAssetRefImage() },
          onGenerateAiAsset = { viewModel.generateCustomAssetWithAi() },
          onImportCharacterPng = {
            sheetImageTarget = ImageImportTarget.CHARACTER_ASSET
          },
          onImportBackgroundPng = {
            sheetImageTarget = ImageImportTarget.BACKGROUND_ASSET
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
              sheetImageTarget = ImageImportTarget.SCENE_REF
            },
            onClearSceneRefImage = { viewModel.clearSceneRefImage() },
          )
          TopStudioTab.NODES -> NodesScreen(
            uiState = uiState,
            onImportAnyFile = { importAnyFileLauncher.launch(arrayOf("*/*")) },
            onImportCharacterPng = {
              sheetImageTarget = ImageImportTarget.CHARACTER_ASSET
            },
            onImportBackgroundPng = {
              sheetImageTarget = ImageImportTarget.BACKGROUND_ASSET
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

    sheetImageTarget?.let { activeTarget ->
      ImageImportSourceBottomSheet(
        target = activeTarget,
        onDismiss = { sheetImageTarget = null },
        onPickFileExplorer = {
          pendingPickerTarget = activeTarget
          sheetImageTarget = null
          openImageDocumentLauncher.launch(arrayOf("*/*"))
        },
        onPickGallery = {
          pendingPickerTarget = activeTarget
          sheetImageTarget = null
          openImageGalleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
          )
        },
        onPickStudioFile = {
          sheetImageTarget = null
          importAnyFileLauncher.launch(arrayOf("*/*"))
        },
      )
    }
  }
}

private enum class ImageImportTarget(val title: String, val allowStudioFile: Boolean) {
  CHARACTER_ASSET("Impor Karakter (SVG / PNG / JPG)", true),
  BACKGROUND_ASSET("Impor Background (SVG / PNG / JPG)", true),
  SCENE_REF("Gambar Referensi AI Prompt (SVG / PNG / JPG)", false),
  ASSET_REF("Gambar Referensi Aset AI (SVG / PNG / JPG)", false),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageImportSourceBottomSheet(
  target: ImageImportTarget,
  onDismiss: () -> Unit,
  onPickFileExplorer: () -> Unit,
  onPickGallery: () -> Unit,
  onPickStudioFile: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = ToonSurfaceVariant,
    contentColor = ToonText,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 20.dp)
        .padding(bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = target.title,
          color = ToonText,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Pilih Jelajah File untuk membuka folder & file .svg, atau Foto & Galeri.",
          color = ToonTextMuted,
          fontSize = 12.sp,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
      ) {
        ImportSourceTile(
          icon = Icons.Filled.FolderOpen,
          iconTint = ToonCyan,
          tileBg = Color(0xFF163547),
          title = "Jelajah File",
          subtitle = "SVG / PNG / JPG",
          testTag = "btn_sheet_file_explorer",
          onClick = onPickFileExplorer,
          modifier = Modifier.weight(1f),
        )
        ImportSourceTile(
          icon = Icons.Filled.PhotoLibrary,
          iconTint = ToonPrimaryLight,
          tileBg = Color(0xFF281F54),
          title = "Foto & Galeri",
          subtitle = "Gambar HP",
          testTag = "btn_sheet_gallery",
          onClick = onPickGallery,
          modifier = Modifier.weight(1f),
        )
        if (target.allowStudioFile) {
          ImportSourceTile(
            icon = Icons.Filled.Description,
            iconTint = ToonEmerald,
            tileBg = Color(0xFF12382B),
            title = "File Studio",
            subtitle = ".toonproj / .js",
            testTag = "btn_sheet_studio_file",
            onClick = onPickStudioFile,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun ImportSourceTile(
  icon: ImageVector,
  iconTint: Color,
  tileBg: Color,
  title: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 6.dp, horizontal = 4.dp)
      .testTag(testTag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = tileBg,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.size(64.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = iconTint,
          modifier = Modifier.size(28.dp),
        )
      }
    }
    Text(
      text = title,
      color = ToonText,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
      textAlign = TextAlign.Center,
    )
    Text(
      text = subtitle,
      color = ToonTextMuted,
      fontSize = 10.sp,
      textAlign = TextAlign.Center,
    )
  }
}
