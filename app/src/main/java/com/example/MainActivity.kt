package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.render.AnimationSourceType
import com.example.ui.BotolStudioScreen
import com.example.ui.ExtensionScreen
import com.example.ui.StudioScreen
import com.example.ui.StudioViewModel
import com.example.ui.TtsStudioScreen
import com.example.ui.theme.GhibliStudioTheme

class MainActivity : ComponentActivity() {
  private val viewModel: StudioViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      GhibliStudioTheme {
        GhibliStudioApp(viewModel = viewModel)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GhibliStudioApp(viewModel: StudioViewModel) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
  val engineReady by viewModel.engineReady.collectAsStateWithLifecycle()
  val sceneStatus by viewModel.sceneStatus.collectAsStateWithLifecycle()
  val sceneHasError by viewModel.sceneHasError.collectAsStateWithLifecycle()
  val renderPhase by viewModel.renderPhase.collectAsStateWithLifecycle()
  val previewTimeSec by viewModel.previewTimeSec.collectAsStateWithLifecycle()

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  BackHandler(enabled = selectedTab != 0) {
    viewModel.stopTtsPreview()
    selectedTab = 0
  }
  val snackbarHostState = remember { SnackbarHostState() }

  var pendingExportVideoUri by remember { mutableStateOf<Uri?>(null) }
  var pendingExportWavUri by remember { mutableStateOf<Uri?>(null) }

  var notificationsGranted by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    notificationsGranted = granted
  }

  val importGodotLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importGodotFromUri(it) } }

  val importScriptLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importScriptFromUri(it) } }

  val importLottieLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importLottieFromUri(it) } }

  val exportScriptLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*"),
  ) { uri -> uri?.let { viewModel.exportScriptToUri(it) } }

  val importExtLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importExtensionFromUri(it) } }

  val pickAudioLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importAudioFromUri(it) } }

  val pickCustomOnnxLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.setPendingCustomOnnxUri(it) } }

  val pickCustomTokensLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.setPendingCustomTokensUri(it) } }

  val pickCloneAudioLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri -> uri?.let { viewModel.importClonedVoiceFromUri(it) } }

  val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      viewModel.startCloneRecording(
        onAutoStop = { viewModel.showMessage("Durasi maksimal 14 detik tercapai — tekan Simpan.") },
      )
    } else {
      viewModel.showMessage("Izin mikrofon diperlukan untuk merekam sampel suara kloning.")
    }
  }

  val saveVideoAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/mp4"),
  ) { destUri ->
    val src = pendingExportVideoUri
    if (destUri != null && src != null) {
      viewModel.exportCompletedVideoToUri(src, destUri)
    }
    pendingExportVideoUri = null
  }

  val saveWavAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("audio/wav"),
  ) { destUri ->
    val src = pendingExportWavUri
    if (destUri != null && src != null) {
      viewModel.exportTtsWavToUri(src, destUri)
    }
    pendingExportWavUri = null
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

  val tabs = listOf(
    Triple(stringResource(R.string.tab_studio), Icons.Filled.Movie, Icons.Outlined.Movie),
    Triple(stringResource(R.string.tab_botol), Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    Triple(stringResource(R.string.tab_tts), Icons.Filled.RecordVoiceOver, Icons.Outlined.RecordVoiceOver),
    Triple(stringResource(R.string.tab_engine), Icons.Filled.Extension, Icons.Outlined.Extension),
  )

  val onTabSelect: (Int) -> Unit = { idx ->
    if (idx != 2) viewModel.stopTtsPreview()
    selectedTab = idx
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 840.dp
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
              )
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = when (uiState.sourceType) {
                    AnimationSourceType.GODOT_2D -> "Godot 4"
                    AnimationSourceType.LOTTIE -> "Lottie"
                    AnimationSourceType.THREEJS -> "Three.js"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
              if (uiState.audioConfig.uri != null) {
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = RoundedCornerShape(8.dp),
                ) {
                  Text(
                    text = if (uiState.audioConfig.isTtsGenerated) "+ TTS" else "+ Audio",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
        )
      },
      snackbarHost = { SnackbarHost(snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            tabs.forEachIndexed { idx, (label, activeIcon, inactiveIcon) ->
              NavigationBarItem(
                selected = selectedTab == idx,
                onClick = { onTabSelect(idx) },
                icon = {
                  Icon(
                    imageVector = if (selectedTab == idx) activeIcon else inactiveIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("nav_tab_$idx"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail {
            tabs.forEachIndexed { idx, (label, activeIcon, inactiveIcon) ->
              NavigationRailItem(
                selected = selectedTab == idx,
                onClick = { onTabSelect(idx) },
                icon = {
                  Icon(
                    imageVector = if (selectedTab == idx) activeIcon else inactiveIcon,
                    contentDescription = label,
                  )
                },
                label = { Text(label) },
                modifier = Modifier.testTag("rail_tab_$idx"),
              )
            }
          }
        }
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          when (selectedTab) {
            0 -> StudioScreen(
              uiState = uiState,
              engineReady = engineReady,
              sceneStatus = sceneStatus,
              sceneHasError = sceneHasError,
              renderPhase = renderPhase,
              previewTimeSec = previewTimeSec,
              onAttachPreview = { container, ctx -> viewModel.attachPreviewContainer(container, ctx) },
              onSeekPreview = { viewModel.seekPreview(it) },
              onCodeChange = { viewModel.updateCode(it) },
              onRunScene = { viewModel.runScene() },
              onTogglePreview = { viewModel.togglePreview() },
              onImportGodot = { importGodotLauncher.launch(arrayOf("*/*")) },
              onImportScript = { importScriptLauncher.launch(arrayOf("*/*")) },
              onImportLottie = { importLottieLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
              onSelectSourceType = { viewModel.setSourceType(it) },
              onSelectLottieBg = { viewModel.setLottieBg(it) },
              onMatchDurationToLottie = { viewModel.matchDurationToLottie() },
              onExportScript = {
                val extName = when (uiState.sourceType) {
                  AnimationSourceType.LOTTIE -> "animasi_lottie.json"
                  AnimationSourceType.GODOT_2D -> if (uiState.godotContentKind == com.example.render.GodotContentKind.TSCN) {
                    "scene_godot.tscn"
                  } else {
                    "skrip_godot.gd"
                  }
                  AnimationSourceType.THREEJS -> "animasi_threejs.js"
                }
                exportScriptLauncher.launch(extName)
              },
              onResetDefault = { viewModel.resetToDefaultScene() },
              onSaveToLibrary = { viewModel.saveToLocalLibrary(it) },
              onLoadFromLibrary = { viewModel.loadFromLocalLibrary(it) },
              onDeleteFromLibrary = { viewModel.deleteFromLocalLibrary(it) },
              onSelectResolution = { viewModel.setResolution(it) },
              onSelectFps = { viewModel.setFps(it) },
              onSelectSsaa = { viewModel.setSsaa(it) },
              onDurationChanged = { viewModel.setDurationText(it) },
              onDurationCommit = { viewModel.commitDurationAndRun() },
              onSelectMode = { viewModel.setRenderMode(it) },
              onSelectBatchSize = { viewModel.setBatchSize(it) },
              onPickAudio = { pickAudioLauncher.launch(arrayOf("audio/*")) },
              onOpenTtsTab = { onTabSelect(1) },
              onClearAudio = { viewModel.clearAudio() },
              onMatchDurationToAudio = { viewModel.matchDurationToAudio() },
              onAudioLoopChanged = { viewModel.setAudioLoop(it) },
              onAudioFadeChanged = { viewModel.setAudioFadeOut(it) },
              onSyncPreviewAudioChanged = { viewModel.setSyncPreviewAudio(it) },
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
                  .onFailure { viewModel.showMessage("Tidak ada pemutar video tersedia.") }
              },
              onShareVideo = { uri, name ->
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "video/*"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  putExtra(Intent.EXTRA_SUBJECT, name)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Bagikan Video Render"))
              },
              onSaveVideoAs = { uri, name ->
                pendingExportVideoUri = uri
                saveVideoAsLauncher.launch(name)
              },
            )
            1 -> BotolStudioScreen(
              onShowMessage = { viewModel.showMessage(it) },
            )
            2 -> TtsStudioScreen(
              ttsState = ttsState,
              onSelectEngineType = { viewModel.selectTtsEngineType(it) },
              onSelectSystemVoice = { viewModel.selectSystemVoice(it) },
              onRefreshSystemVoices = { viewModel.refreshSystemVoices() },
              onOpenSystemTtsSettings = {
                val installIntent = Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                val launchedInstall = runCatching { context.startActivity(installIntent) }.isSuccess
                if (!launchedInstall) {
                  val ttsSettings = Intent("com.android.settings.TTS_SETTINGS")
                  val launchedSettings = runCatching { context.startActivity(ttsSettings) }.isSuccess
                  if (!launchedSettings) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                    viewModel.showMessage("Buka Setelan > Bahasa & Masukan > Output Text-to-Speech untuk unduh Bahasa Indonesia.")
                  }
                }
              },
              onSelectVoice = { viewModel.selectTtsVoice(it) },
              onDownloadVoice = { viewModel.downloadTtsVoice(it) },
              onDeleteVoice = { viewModel.deleteTtsVoice(it) },
              onDismissDownloadError = { viewModel.dismissTtsDownloadError() },
              onPickCustomOnnx = { pickCustomOnnxLauncher.launch(arrayOf("*/*")) },
              onPickCustomTokens = { pickCustomTokensLauncher.launch(arrayOf("text/*", "*/*")) },
              onConfirmImportCustomModel = { name ->
                val onnx = ttsState.pendingCustomOnnxUri
                val tokens = ttsState.pendingCustomTokensUri
                if (onnx != null && tokens != null) {
                  viewModel.importCustomTtsModel(onnx, tokens, name)
                }
              },
              onClearPendingCustomFiles = { viewModel.clearPendingCustomModel() },
              onStartCloneRecording = {
                val hasMic = ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                  viewModel.startCloneRecording(
                    onAutoStop = { viewModel.showMessage("Durasi maksimal 14 detik tercapai — tekan Simpan.") },
                  )
                } else {
                  recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
              },
              onStopAndSaveCloneRecording = { name -> viewModel.stopAndSaveCloneRecording(name) },
              onCancelCloneRecording = { viewModel.cancelCloneRecording() },
              onPickCloneAudioFile = {
                pickCloneAudioLauncher.launch(
                  arrayOf("audio/*", "application/ogg", "application/x-flac"),
                )
              },
              onSelectClonedVoice = { id -> viewModel.selectClonedVoice(id) },
              onToggleLockClonedVoice = { id -> viewModel.toggleClonedVoiceLock(id) },
              onSetClonedVoiceEmotionMode = { id, mode -> viewModel.setClonedVoiceEmotionResponsiveness(id, mode) },
              onSelectLineClonedVoice = { lineId, cloneId -> viewModel.selectLineClonedVoice(lineId, cloneId) },
              onDeleteClonedVoice = { id -> viewModel.deleteClonedVoice(id) },
              onTogglePlayClonedVoice = { profile -> viewModel.togglePlayClonedVoice(profile) },
              onDownloadCloneModel = { id -> viewModel.downloadCloneModel(id) },
              onDeleteCloneModel = { id -> viewModel.deleteCloneModel(id) },
              onAddLine = { viewModel.addDialogueLine(it) },
              onAddSfxLine = { viewModel.addSfxLine() },
              onRemoveLine = { viewModel.removeDialogueLine(it) },
              onMoveLine = { id, dir -> viewModel.moveDialogueLine(id, dir) },
              onUpdateLine = { id, transform -> viewModel.updateDialogueLine(id, transform) },
              onApplyPreset = { id, preset -> viewModel.applyDialoguePreset(id, preset) },
              onResetSample = { viewModel.resetSampleDialogue() },
              onImportQuickScript = { viewModel.importScriptToDialogueLines(it) },
              onGenerateAudio = { viewModel.generateDialogueAudio() },
              onCancelGenerateAudio = { viewModel.cancelDialogueSynthesis() },
              onTogglePlayAudio = { viewModel.togglePlayGeneratedTts() },
              onApplyToStudio = { matchDuration ->
                viewModel.applyGeneratedTtsToStudio(matchDuration)
                selectedTab = 0
              },
              onShareWav = { uri, name ->
                val share = Intent(Intent.ACTION_SEND).apply {
                  type = "audio/wav"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  putExtra(Intent.EXTRA_SUBJECT, name)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "Bagikan Suara Dialog WAV"))
              },
              onSaveWavAs = { uri, name ->
                pendingExportWavUri = uri
                saveWavAsLauncher.launch(name)
              },
              onToggleNotationBeta = { viewModel.setJalurNotasiBeta(it) },
              onChangeRoomWet = { viewModel.setRuangBersamaWet(it) },
              onClearNotationCache = { viewModel.clearNotationCache() },
              onSaveExternalEngine = { viewModel.updateExternalEngineSettings(it) },
              onRunNotationAcceptance = { viewModel.runNotationAcceptanceSuite() },
              onUpsertCharacterProfile = { viewModel.upsertCharacterProfile(it) },
              onDeleteCharacterProfile = { viewModel.deleteCharacterProfile(it) },
              onUpdateEmotionPattern = { viewModel.updateEmotionPattern(it) },
              onResetEmotionPatterns = { viewModel.resetEmotionPatterns() },
              onSelectNotationLine = { viewModel.selectLineForNotationEditor(it) },
              onSaveManualNotation = { id, notasi -> viewModel.updateLineNotation(id, notasi) },
              onResetLineNotation = { id -> viewModel.resetLineNotationToAuto(id) },
            )
            else -> ExtensionScreen(
              extensionCode = uiState.customExtensionCode,
              notificationsGranted = notificationsGranted,
              onExtensionCodeChange = { viewModel.updateExtensionCode(it) },
              onApplyExtension = {
                viewModel.applyAndRunExtension()
                selectedTab = 0
              },
              onImportExtension = { importExtLauncher.launch(arrayOf("*/*")) },
              onClearExtension = {
                viewModel.updateExtensionCode("")
                viewModel.runScene()
              },
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onOpenBatterySettings = {
                runCatching {
                  context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }.onFailure {
                  context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
              },
            )
          }
        }
      }
    }
  }
}
