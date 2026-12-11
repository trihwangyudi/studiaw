package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.rig.RigControlSection
import com.example.rig.RigStudioScreen
import com.example.rig.RigTopBar
import com.example.rig.RigViewModel
import com.example.ui.theme.GhibliStudioTheme
import com.example.ui.theme.ToonAmber
import com.example.ui.theme.ToonBg
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted

class MainActivity : ComponentActivity() {
  private val viewModel: RigViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(ToonBg.toArgb()),
      navigationBarStyle = SystemBarStyle.dark(ToonBg.toArgb()),
    )
    setContent {
      GhibliStudioTheme {
        RigLabApp(viewModel = viewModel)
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

private enum class RigImportTarget(val title: String) {
  CHARACTER("Impor Karakter (SVG / PNG / JPG)"),
  BACKDROP("Impor Latar Belakang (SVG / PNG / JPG)"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RigLabApp(viewModel: RigViewModel) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val engineReady by viewModel.engineReady.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var activeImportTarget by remember { mutableStateOf<RigImportTarget?>(null) }
  var pendingPickerTarget by remember { mutableStateOf<RigImportTarget?>(null) }
  var pendingSaveVideoUri by remember { mutableStateOf<Uri?>(null) }

  BackHandler(enabled = uiState.activeSection != RigControlSection.MOTION) {
    viewModel.selectSection(RigControlSection.MOTION)
  }

  val handlePickedUri: (Uri?, RigImportTarget?) -> Unit = { uri, target ->
    if (uri != null) {
      when (target) {
        RigImportTarget.CHARACTER -> viewModel.importCharacterFromUri(uri)
        RigImportTarget.BACKDROP -> viewModel.importBackdropFromUri(uri)
        null -> Unit
      }
    }
  }

  val openGalleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    val target = pendingPickerTarget
    pendingPickerTarget = null
    handlePickedUri(uri, target)
  }

  val openDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    val target = pendingPickerTarget
    pendingPickerTarget = null
    handlePickedUri(uri, target)
  }

  val openFileManagerChooserLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) { res ->
    val target = pendingPickerTarget
    pendingPickerTarget = null
    if (res.resultCode == Activity.RESULT_OK) {
      handlePickedUri(res.data?.data, target)
    }
  }

  val launchGetContentChooser: (RigImportTarget, String, Array<String>, String) -> Unit = { target, primaryMime, extraMimes, title ->
    pendingPickerTarget = target
    activeImportTarget = null
    val getContent = Intent(Intent.ACTION_GET_CONTENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = primaryMime
      if (extraMimes.isNotEmpty()) {
        putExtra(Intent.EXTRA_MIME_TYPES, extraMimes)
      }
    }
    openFileManagerChooserLauncher.launch(Intent.createChooser(getContent, title))
  }

  val exportPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/png"),
  ) { destUri ->
    if (destUri != null) viewModel.exportCutoutPngToUri(destUri)
  }

  val saveVideoAsLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/mp4"),
  ) { destUri ->
    val src = pendingSaveVideoUri
    pendingSaveVideoUri = null
    if (destUri != null && src != null) {
      viewModel.saveVideoToUri(src, destUri)
    }
  }

  val activity = context as? Activity
  DisposableEffect(uiState.isPlaying, activity) {
    if (uiState.isPlaying) {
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
    viewModel.clearToast()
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
        RigTopBar(
          onImportCharacter = { activeImportTarget = RigImportTarget.CHARACTER },
          onToggleBones = { viewModel.toggleShowBones() },
          showBones = uiState.config.showBones,
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      RigStudioScreen(
        uiState = uiState,
        engineReady = engineReady,
        telemetry = telemetry,
        onAttachPreview = { container, ctx -> viewModel.attachPreviewContainer(container, ctx) },
        onTogglePlay = { viewModel.togglePlay() },
        onToggleShowBones = { viewModel.toggleShowBones() },
        onToggleEditPinsMode = { viewModel.toggleEditPinsMode() },
        onSelectSection = { viewModel.selectSection(it) },
        onSelectMotion = { viewModel.selectMotion(it) },
        onSelectExpression = { viewModel.selectExpression(it) },
        onUpdateTuning = { viewModel.updateTuning(it) },
        onSelectBone = { viewModel.selectBone(it) },
        onUpdateBonePos = { u, v -> viewModel.updateSelectedBonePosition(u, v) },
        onAutoDetectBones = { viewModel.autoDetectBonesFromActiveCharacter() },
        onResetBones = { viewModel.resetBonesToDefault() },
        onImportCharacter = { activeImportTarget = RigImportTarget.CHARACTER },
        onImportBackdrop = { activeImportTarget = RigImportTarget.BACKDROP },
        onLoadStarterHero = { viewModel.loadStarterHeroPreset() },
        onLoadStarterMascot = { viewModel.loadStarterMascotPreset() },
        onReprocessCutout = { mode, thresh -> viewModel.reprocessCutout(mode, thresh) },
        onSelectBackdrop = { viewModel.selectBackdrop(it) },
        onExportCutoutPng = {
          val slug = uiState.config.characterName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "karakter" }
          exportPngLauncher.launch("${slug}_cutout.png")
        },
        onSetRenderDuration = { viewModel.setRenderDuration(it) },
        onSetRenderFps = { viewModel.setRenderFps(it) },
        onToggleIncludeBonesRender = { viewModel.toggleIncludeBonesInRender() },
        onStartRenderVideo = { viewModel.startRenderVideo() },
        onCancelRenderVideo = { viewModel.cancelRenderVideo() },
        onDismissRenderResult = { viewModel.dismissRenderResult() },
        onPlayVideo = { uri ->
          val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
          runCatching { context.startActivity(intent) }
        },
        onSaveVideoAs = { uri, name ->
          pendingSaveVideoUri = uri
          saveVideoAsLauncher.launch(name)
        },
        onShareVideo = { uri, name ->
          val share = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
          context.startActivity(Intent.createChooser(share, "Bagikan Video Rig"))
        },
      )
    }

    activeImportTarget?.let { target ->
      ModalBottomSheet(
        onDismissRequest = { activeImportTarget = null },
        containerColor = ToonSurfaceVariant,
        contentColor = ToonText,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp)
            .padding(bottom = 22.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = target.title,
              color = ToonText,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Pilih File .SVG / .PNG atau File Manager sistem agar format vektor & transparan terbaca.",
              color = ToonTextMuted,
              fontSize = 12.sp,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ImportTile(
              icon = Icons.Filled.Code,
              iconTint = ToonEmerald,
              tileBg = Color(0xFF0E382B),
              title = "File .SVG",
              subtitle = "Vektor Transparan",
              testTag = "btn_rig_import_svg",
              onClick = {
                launchGetContentChooser(
                  target,
                  "*/*",
                  arrayOf("image/svg+xml", "application/svg+xml", "text/xml", "application/xml", "*/*"),
                  "Pilih File SVG",
                )
              },
              modifier = Modifier.weight(1f),
            )
            ImportTile(
              icon = Icons.Filled.Layers,
              iconTint = ToonCyan,
              tileBg = Color(0xFF163547),
              title = "File .PNG",
              subtitle = "PNG / WebP Alpha",
              testTag = "btn_rig_import_png",
              onClick = {
                pendingPickerTarget = target
                activeImportTarget = null
                openDocumentLauncher.launch(arrayOf("image/png", "image/webp", "image/*"))
              },
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ImportTile(
              icon = Icons.Filled.FolderOpen,
              iconTint = ToonAmber,
              tileBg = Color(0xFF3D2A0D),
              title = "File Manager",
              subtitle = "Semua Format (*/*)",
              testTag = "btn_rig_file_explorer",
              onClick = {
                launchGetContentChooser(
                  target,
                  "*/*",
                  arrayOf("image/svg+xml", "image/png", "image/jpeg", "image/webp", "application/octet-stream", "*/*"),
                  "Pilih Gambar via File Manager",
                )
              },
              modifier = Modifier.weight(1f),
            )
            ImportTile(
              icon = Icons.Filled.PhotoLibrary,
              iconTint = ToonPrimaryLight,
              tileBg = Color(0xFF281F54),
              title = "Galeri Foto",
              subtitle = "JPG / PNG HP",
              testTag = "btn_rig_gallery",
              onClick = {
                pendingPickerTarget = target
                activeImportTarget = null
                openGalleryLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ImportTile(
  icon: ImageVector,
  iconTint: Color,
  tileBg: Color,
  title: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = tileBg.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, ToonOutline),
    modifier = modifier
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = tileBg,
        border = BorderStroke(1.dp, ToonOutline),
        modifier = Modifier.size(44.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(22.dp))
        }
      }
      Column {
        Text(title, color = ToonText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = ToonTextMuted, fontSize = 10.sp)
      }
    }
  }
}
