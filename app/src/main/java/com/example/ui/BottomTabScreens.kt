package com.example.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.render.AnimationSourceType
import com.example.render.RenderPhase
import com.example.render.SavedScript
import com.example.render.ToonAssetCategory
import com.example.render.ToonAssetItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ToonAmber
import com.example.ui.theme.ToonBg
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonError
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPink
import com.example.ui.theme.ToonPrimary
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurface
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsScreen(
  uiState: StudioUiState,
  onCreateNewProject: (String, AnimationSourceType) -> Unit,
  onSaveProject: (String) -> Unit,
  onLoadProject: (SavedScript) -> Unit,
  onDeleteProject: (String) -> Unit,
  onImportToonProj: () -> Unit,
  onExportToonProj: () -> Unit,
) {
  var titleDraft by remember(uiState.sceneSpec.title) { mutableStateOf(uiState.sceneSpec.title) }
  var showNewProjectDialog by remember { mutableStateOf(false) }
  val scrollState = rememberScrollState()
  val df = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. New Project + .toonproj Bundle Actions
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonPrimary.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Project Workspace (.toonproj)", color = ToonText, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Berisi judul, engine mode, skrip Three.js, Lottie JSON, scene & aset PNG.",
              color = ToonTextMuted,
              fontSize = 11.sp,
            )
          }
          Button(
            onClick = { showNewProjectDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            modifier = Modifier.height(44.dp).testTag("btn_new_project"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New Project", fontSize = 12.sp)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onImportToonProj,
            modifier = Modifier.weight(1f).height(46.dp).testTag("btn_import_toonproj"),
          ) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Import .toonproj", color = ToonCyan, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onExportToonProj,
            modifier = Modifier.weight(1f).height(46.dp).testTag("btn_export_toonproj"),
          ) {
            Icon(Icons.Filled.IosShare, contentDescription = null, tint = ToonEmerald, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Export .toonproj", color = ToonEmerald, fontSize = 12.sp)
          }
        }
      }
    }

    // 2. Save Active Scene with Editable Project Title
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Save Active Project", color = ToonText, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = titleDraft,
            onValueChange = { titleDraft = it },
            label = { Text("Project Title / Judul") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("project_title_input"),
          )
          Button(
            onClick = { onSaveProject(titleDraft) },
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            modifier = Modifier.height(52.dp).testTag("btn_save_project"),
          ) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save")
          }
        }
      }
    }

    Text(
      text = "Saved Projects (${uiState.savedProjects.size})",
      color = ToonText,
      style = MaterialTheme.typography.titleSmall,
    )

    uiState.savedProjects.forEach { proj ->
      val iconVec = when (proj.sourceType) {
        AnimationSourceType.LOTTIE -> Icons.Filled.Animation
        AnimationSourceType.THREEJS_SCRIPT -> Icons.Filled.Code
        AnimationSourceType.THREEJS_2D -> Icons.Filled.Movie
      }
      val iconBg = when (proj.sourceType) {
        AnimationSourceType.LOTTIE -> Color(0xFF12382B)
        AnimationSourceType.THREEJS_SCRIPT -> Color(0xFF163547)
        AnimationSourceType.THREEJS_2D -> Color(0xFF281F54)
      }
      val iconTint = when (proj.sourceType) {
        AnimationSourceType.LOTTIE -> ToonEmerald
        AnimationSourceType.THREEJS_SCRIPT -> ToonCyan
        AnimationSourceType.THREEJS_2D -> ToonPrimaryLight
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ToonSurface,
        border = BorderStroke(1.dp, ToonOutline),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onLoadProject(proj) },
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(RoundedCornerShape(11.dp))
              .background(iconBg),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = iconVec,
              contentDescription = proj.title,
              tint = iconTint,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(proj.title, color = ToonText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              text = "${proj.sourceType.label} • ${df.format(Date(proj.updatedAt))}",
              color = ToonTextMuted,
              fontSize = 11.5.sp,
            )
          }
          IconButton(onClick = { onLoadProject(proj) }) {
            Icon(Icons.Filled.FolderOpen, contentDescription = "Open Project", tint = ToonCyan)
          }
          IconButton(onClick = { onDeleteProject(proj.id) }) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete Project", tint = ToonTextMuted)
          }
        }
      }
    }
  }

  if (showNewProjectDialog) {
    var newTitle by remember { mutableStateOf("") }
    var newMode by remember { mutableStateOf(AnimationSourceType.THREEJS_SCRIPT) }

    AlertDialog(
      onDismissRequest = { showNewProjectDialog = false },
      containerColor = ToonSurfaceVariant,
      title = { Text("Create New Project", color = ToonText, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = newTitle,
            onValueChange = { newTitle = it },
            label = { Text("Judul Project") },
            placeholder = { Text("Misal: Kejaran Kota 3D") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("new_project_title_field"),
          )
          Text("Pilih Engine Awal:", color = ToonTextMuted, fontSize = 12.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimationSourceType.entries.forEach { mode ->
              FilterChip(
                selected = newMode == mode,
                onClick = { newMode = mode },
                label = { Text(mode.label, fontSize = 11.5.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ToonPrimary,
                  selectedLabelColor = Color.White,
                ),
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val finalTitle = newTitle.trim().ifBlank { "Untitled Project" }
            onCreateNewProject(finalTitle, newMode)
            showNewProjectDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
          modifier = Modifier.testTag("btn_confirm_new_project"),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetsScreen(
  uiState: StudioUiState,
  onSelectFilter: (ToonAssetCategory?) -> Unit,
  onSelectAsset: (ToonAssetItem) -> Unit,
  onDeleteAsset: (String) -> Unit,
  onOpenImportTab: () -> Unit,
  onSelectGenCategory: (ToonAssetCategory) -> Unit,
  onToggleAssetOriginalMode: (Boolean) -> Unit,
  onGenNameChange: (String) -> Unit,
  onGenPromptChange: (String) -> Unit,
  onAttachRefImage: () -> Unit,
  onClearRefImage: () -> Unit,
  onGenerateAiAsset: () -> Unit,
  onImportCharacterPng: () -> Unit,
  onImportBackgroundPng: () -> Unit,
) {
  val scrollState = rememberScrollState()
  val filtered = if (uiState.selectedAssetCategoryFilter == null) {
    uiState.assets
  } else {
    uiState.assets.filter { it.category == uiState.selectedAssetCategoryFilter }
  }
  val aiAssetCategories = remember {
    listOf(
      ToonAssetCategory.CHARACTER,
      ToonAssetCategory.BACKGROUND,
      ToonAssetCategory.MOVING_PROP,
      ToonAssetCategory.STATIC_PROP,
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // AI Asset Studio Card (Image + Prompt -> Organic Rig Character / 3D Location Set / Prop)
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonPrimary.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "AI Asset Studio (Gambar + Prompt)",
              color = ToonText,
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Unggah gambar referensi + deskripsi detail untuk membuat Karakter Rig Organik, Set Lokasi 3D, atau Objek.",
              color = ToonTextMuted,
              fontSize = 11.sp,
            )
          }
        }

        // Category selector for AI asset generation
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          aiAssetCategories.forEach { cat ->
            FilterChip(
              selected = uiState.assetGenCategory == cat,
              onClick = { onSelectGenCategory(cat) },
              label = { Text(cat.label, fontSize = 11.5.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
              modifier = Modifier.testTag("asset_gen_cat_${cat.name.lowercase()}"),
            )
          }
        }

        // Generation Mode Toggle (AI 2D Puppet Rig vs Direct Original Image Sprite/Backdrop)
        if (uiState.assetGenCategory == ToonAssetCategory.CHARACTER || uiState.assetGenCategory == ToonAssetCategory.BACKGROUND) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = !uiState.assetUseOriginalImage,
              onClick = { onToggleAssetOriginalMode(false) },
              label = { Text("AI Rig 2D (Kartun Berlengan)", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
              modifier = Modifier.testTag("asset_mode_ai_rig"),
            )
            FilterChip(
              selected = uiState.assetUseOriginalImage,
              onClick = { onToggleAssetOriginalMode(true) },
              label = { Text("Gambar Asli (2D Sprite / Set)", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonCyan.copy(alpha = 0.25f),
                selectedLabelColor = ToonCyan,
              ),
              modifier = Modifier.testTag("asset_mode_original_image"),
            )
          }
        }

        OutlinedTextField(
          value = uiState.assetGenName,
          onValueChange = onGenNameChange,
          label = { Text("Nama Aset (Opsional)") },
          placeholder = { Text("Misal: Produser Musik / Studio Senja") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("asset_gen_name_input"),
        )

        // Attach Reference Image Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onAttachRefImage,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_asset_ref_image"),
          ) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (uiState.assetGenRefImageName.isBlank()) {
                "Lampirkan Gambar Referensi"
              } else {
                "Ref: ${uiState.assetGenRefImageName}"
              },
              color = ToonCyan,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (uiState.assetGenRefImageName.isNotBlank()) {
            IconButton(
              onClick = onClearRefImage,
              modifier = Modifier
                .size(48.dp)
                .testTag("btn_clear_asset_ref"),
            ) {
              Icon(Icons.Filled.Close, contentDescription = "Hapus Gambar Referensi", tint = ToonPink)
            }
          }
        }

        // Detailed Prompt Box (max 3000 chars)
        if (!uiState.assetUseOriginalImage) {
          OutlinedTextField(
            value = uiState.assetGenPrompt,
            onValueChange = onGenPromptChange,
            label = { Text("Detail Bentuk, Gerak, Mimik / Suasana (${uiState.assetGenPrompt.length} / 3000)") },
            placeholder = {
              Text(
                "Contoh: Pria gemuk pakai jas kotak-kotak krem, kacamata bulat hitam, rambut licin, tertawa lebar; atau latar studio musik senja...",
                fontSize = 12.sp,
              )
            },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("asset_gen_prompt_input"),
          )
        } else {
          Text(
            text = "Mode Gambar Asli menyimpan gambar unggahan Anda persis tanpa diubah oleh AI (ideal untuk mempertahankan ilustrasi/latar detail aslinya).",
            color = ToonCyan,
            fontSize = 11.sp,
          )
        }

        val canSubmitAsset = if (uiState.assetUseOriginalImage) {
          !uiState.isAssetGenBusy && uiState.assetGenRefImageName.isNotBlank()
        } else {
          !uiState.isAssetGenBusy && (uiState.assetGenPrompt.isNotBlank() || uiState.assetGenRefImageName.isNotBlank())
        }

        Button(
          onClick = onGenerateAiAsset,
          enabled = canSubmitAsset,
          colors = ButtonDefaults.buttonColors(
            containerColor = if (uiState.assetUseOriginalImage) ToonCyan else ToonPrimary,
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("btn_generate_ai_asset"),
        ) {
          Text(
            text = when {
              uiState.isAssetGenBusy -> "Memproses Aset…"
              uiState.assetUseOriginalImage -> "Simpan Gambar Asli (Aset 2D)"
              else -> "Generate Asset (AI Rig 2D)"
            },
            color = if (uiState.assetUseOriginalImage) ToonBg else Color.White,
            fontWeight = FontWeight.Bold,
          )
        }

        if (uiState.isAssetGenBusy) {
          LinearProgressIndicator(
            color = ToonPrimaryLight,
            trackColor = ToonOutline,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        HorizontalDivider(color = ToonOutline)

        // Quick PNG / SVG & Nodes Imports
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onImportCharacterPng,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_assets_import_char_png"),
          ) {
            Text("Char SVG/PNG", color = ToonText, fontSize = 11.sp, maxLines = 1)
          }
          OutlinedButton(
            onClick = onImportBackgroundPng,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_assets_import_bg_png"),
          ) {
            Text("BG SVG/PNG", color = ToonText, fontSize = 11.sp, maxLines = 1)
          }
          OutlinedButton(
            onClick = onOpenImportTab,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_assets_open_nodes"),
          ) {
            Text("Nodes", color = ToonCyan, fontSize = 11.5.sp, maxLines = 1)
          }
        }
      }
    }

    // Category Filter Chips
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      FilterChip(
        selected = uiState.selectedAssetCategoryFilter == null,
        onClick = { onSelectFilter(null) },
        label = { Text("All (${uiState.assets.size})") },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ToonPrimary, selectedLabelColor = Color.White),
      )
      ToonAssetCategory.entries.forEach { cat ->
        FilterChip(
          selected = uiState.selectedAssetCategoryFilter == cat,
          onClick = { onSelectFilter(cat) },
          label = { Text(cat.label) },
          colors = FilterChipDefaults.filterChipColors(selectedContainerColor = ToonPrimary, selectedLabelColor = Color.White),
        )
      }
    }

    // 3-Column Asset Grid
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      filtered.chunked(3).forEach { rowAssets ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          rowAssets.forEach { asset ->
            Surface(
              onClick = { onSelectAsset(asset) },
              shape = RoundedCornerShape(12.dp),
              color = ToonSurface,
              border = BorderStroke(1.dp, ToonOutline),
              modifier = Modifier.weight(1f),
            ) {
              Column {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
                ) {
                  AssetThumbnailArt(asset = asset)
                  if (!asset.isStarter) {
                    IconButton(
                      onClick = { onDeleteAsset(asset.id) },
                      modifier = Modifier.align(Alignment.TopEnd).size(36.dp),
                    ) {
                      Icon(Icons.Filled.Close, contentDescription = "Delete Asset", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                  }
                }
                Column(modifier = Modifier.padding(7.dp)) {
                  Text(asset.name, color = ToonText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(asset.category.label, color = ToonTextMuted, fontSize = 9.sp, maxLines = 1)
                  if (asset.codeCallHint.isNotBlank()) {
                    Text(
                      text = asset.codeCallHint.substringAfter("ToonAssets."),
                      color = ToonCyan,
                      fontFamily = JetBrainsMonoFamily,
                      fontSize = 8.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
          repeat(3 - rowAssets.size) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportScreen(
  uiState: StudioUiState,
  renderPhase: RenderPhase,
  onStartRender: () -> Unit,
  onCancelRender: () -> Unit,
  onDismissResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
  onSaveToMovies: (Uri, String) -> Unit,
  onImportAudio: () -> Unit,
  onClearAudio: () -> Unit,
  onImportFileForRender: () -> Unit,
  onExportToonProj: () -> Unit,
  onExportJson: () -> Unit,
  onSelectSourceType: (AnimationSourceType) -> Unit,
  onSelectResolution: (com.example.render.VideoResolution) -> Unit,
  onSelectFps: (com.example.render.FpsOption) -> Unit,
  onSelectRenderMode: (com.example.render.RenderMode) -> Unit,
  onSelectSsaa: (com.example.render.SsaaOption) -> Unit,
  onDurationChanged: (String) -> Unit,
  onDurationCommit: () -> Unit,
  onSelectLottieBg: (com.example.render.LottieBgOption) -> Unit,
) {
  val scrollState = rememberScrollState()
  val isRendering = renderPhase is RenderPhase.Preparing ||
    renderPhase is RenderPhase.RenderingFrames ||
    renderPhase is RenderPhase.MuxingAudio ||
    renderPhase is RenderPhase.SavingOutput

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Card 1: Direct File Import for Rendering + Audio Track
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonPrimary.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.FileOpen, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Import File untuk Render", color = ToonText, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Mendukung .toonproj, skrip Three.js (.js), Lottie (.json), dan PNG.",
              color = ToonTextMuted,
              fontSize = 11.sp,
            )
          }
        }

        Button(
          onClick = onImportFileForRender,
          colors = ButtonDefaults.buttonColors(containerColor = ToonSurfaceVariant),
          border = BorderStroke(1.dp, ToonCyan.copy(alpha = 0.65f)),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("btn_render_import_file"),
        ) {
          Icon(Icons.Filled.FileOpen, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Import File (.toonproj / .js / Lottie / JSON)", color = ToonCyan, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
        }

        Text("Engine Target:", color = ToonTextMuted, fontSize = 11.5.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AnimationSourceType.entries.forEach { src ->
            FilterChip(
              selected = uiState.sourceType == src,
              onClick = { onSelectSourceType(src) },
              label = { Text(src.label, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
              modifier = Modifier.testTag("render_engine_chip_${src.name.lowercase()}"),
            )
          }
        }

        HorizontalDivider(color = ToonOutline)

        ExportSpecRow(
          "Audio Track",
          if (uiState.audioConfig.uri != null) uiState.audioConfig.displayName else "Silent (No Audio)",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onImportAudio,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_render_attach_audio"),
          ) {
            Text("Attach Audio", color = ToonCyan)
          }
          if (uiState.audioConfig.uri != null) {
            OutlinedButton(
              onClick = onClearAudio,
              modifier = Modifier
                .height(48.dp)
                .testTag("btn_render_clear_audio"),
            ) {
              Text("Clear Audio", color = ToonPink)
            }
          }
        }
      }
    }

    // Card 2: Inline Render Settings
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Konfigurasi Render Video", color = ToonText, style = MaterialTheme.typography.titleSmall)

        Text("Resolusi & Aspek", color = ToonTextMuted, fontSize = 11.5.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          com.example.render.VideoResolution.entries.forEach { res ->
            FilterChip(
              selected = uiState.resolution == res,
              onClick = { onSelectResolution(res) },
              label = { Text(res.shortLabel + " • " + res.aspectLabel, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
        }

        Text("Framerate (FPS)", color = ToonTextMuted, fontSize = 11.5.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          com.example.render.FpsOption.entries.forEach { fpsOpt ->
            FilterChip(
              selected = uiState.fpsOption == fpsOpt,
              onClick = { onSelectFps(fpsOpt) },
              label = { Text("${fpsOpt.fps} FPS", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
        }

        Text("Mode & Anti-Aliasing (SSAA)", color = ToonTextMuted, fontSize = 11.5.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          com.example.render.RenderMode.entries.forEach { mode ->
            FilterChip(
              selected = uiState.renderMode == mode,
              onClick = { onSelectRenderMode(mode) },
              label = { Text(mode.label, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
          com.example.render.SsaaOption.entries.forEach { ssaa ->
            FilterChip(
              selected = uiState.ssaaOption == ssaa,
              onClick = { onSelectSsaa(ssaa) },
              label = { Text("SSAA ${ssaa.value}x", fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonEmerald.copy(alpha = 0.25f),
                selectedLabelColor = ToonEmerald,
              ),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = uiState.durationText,
            onValueChange = onDurationChanged,
            label = { Text("Durasi (detik, 3–180)") },
            singleLine = true,
            modifier = Modifier
              .weight(1f)
              .testTag("render_duration_input"),
          )
          OutlinedButton(
            onClick = onDurationCommit,
            modifier = Modifier
              .height(52.dp)
              .testTag("btn_apply_render_duration"),
          ) {
            Text("Terapkan", color = ToonCyan)
          }
        }

        if (uiState.sourceType == AnimationSourceType.LOTTIE) {
          Text("Latar Belakang Lottie", color = ToonTextMuted, fontSize = 11.5.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.example.render.LottieBgOption.entries.forEach { bgOpt ->
              FilterChip(
                selected = uiState.lottieBg == bgOpt,
                onClick = { onSelectLottieBg(bgOpt) },
                label = { Text(bgOpt.label, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ToonPrimary,
                  selectedLabelColor = Color.White,
                ),
              )
            }
          }
        }
      }
    }

    // Card 3: MP4 Video Render & Project Bundle Export
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.VideoFile, contentDescription = null, tint = ToonPrimaryLight, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Ekspor MP4 & File Proyek", color = ToonText, style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider(color = ToonOutline)
        ExportSpecRow("Project", uiState.sceneSpec.title)
        ExportSpecRow("Engine", uiState.sourceType.label)
        ExportSpecRow("Resolution", uiState.resolution.label)
        ExportSpecRow("Framerate", uiState.fpsOption.label)
        ExportSpecRow("Duration", "${uiState.durationSec} detik (${uiState.durationSec * uiState.fpsOption.fps} frames)")
        ExportSpecRow("Mode / SSAA", "${uiState.renderMode.label} • ${uiState.ssaaOption.value}x")

        if (!isRendering) {
          Button(
            onClick = onStartRender,
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("btn_start_mp4_export"),
          ) {
            Text("Export MP4 Video", color = Color.White, fontWeight = FontWeight.Bold)
          }
        } else {
          OutlinedButton(
            onClick = onCancelRender,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_cancel_export"),
          ) {
            Text("Cancel Render", color = ToonError)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onExportToonProj,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_render_export_toonproj"),
          ) {
            Icon(Icons.Filled.IosShare, contentDescription = null, tint = ToonEmerald, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Export .toonproj", color = ToonEmerald, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onExportJson,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("btn_render_export_json"),
          ) {
            Icon(Icons.Filled.Code, contentDescription = null, tint = ToonAmber, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = if (uiState.sourceType == AnimationSourceType.THREEJS_SCRIPT) "Export .js" else "Export JSON",
              color = ToonAmber,
              fontSize = 12.sp,
            )
          }
        }
      }
    }

    when (renderPhase) {
      RenderPhase.Idle -> Unit
      is RenderPhase.Preparing -> {
        RenderStatusCard(title = "Preparing…", subtitle = renderPhase.message, progress = null)
      }
      is RenderPhase.RenderingFrames -> {
        val pct = (renderPhase.progress * 100).toInt()
        val eta = if (renderPhase.etaSeconds >= 0) " • ~${renderPhase.etaSeconds}s remaining" else ""
        RenderStatusCard(
          title = "Rendering Frames ($pct%)",
          subtitle = "Frame ${renderPhase.currentFrame} / ${renderPhase.totalFrames}$eta",
          progress = renderPhase.progress,
        )
      }
      is RenderPhase.MuxingAudio -> {
        RenderStatusCard(
          title = "Muxing MP4 & AAC Audio",
          subtitle = renderPhase.message,
          progress = renderPhase.progress,
        )
      }
      is RenderPhase.SavingOutput -> {
        RenderStatusCard(title = "Saving Video", subtitle = renderPhase.message, progress = null)
      }
      is RenderPhase.Completed -> {
        val sizeMb = String.format(Locale.US, "%.2f MB", renderPhase.fileSizeBytes / (1024f * 1024f))
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xFF0E2920),
          border = BorderStroke(1.dp, ToonEmerald),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ToonEmerald)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Render Complete!", color = ToonText, style = MaterialTheme.typography.titleMedium)
            }
            Text(
              text = "${renderPhase.fileName} ($sizeMb)\n${renderPhase.locationLabel}",
              color = ToonTextMuted,
              fontSize = 12.5.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { onPlayVideo(renderPhase.outputUri) },
                colors = ButtonDefaults.buttonColors(containerColor = ToonEmerald),
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ToonBg)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", color = ToonBg, fontWeight = FontWeight.Bold)
              }
              OutlinedButton(
                onClick = { onShareVideo(renderPhase.outputUri, renderPhase.fileName) },
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Share", color = ToonCyan)
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onSaveToMovies(renderPhase.outputUri, renderPhase.fileName) },
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Text("Save to Movies", fontSize = 12.sp)
              }
              OutlinedButton(
                onClick = { onSaveVideoAs(renderPhase.outputUri, renderPhase.fileName) },
                modifier = Modifier.weight(1f).height(48.dp),
              ) {
                Text("Save As…", fontSize = 12.sp)
              }
            }
            OutlinedButton(onClick = onDismissResult, modifier = Modifier.fillMaxWidth()) {
              Text("Dismiss")
            }
          }
        }
      }
      RenderPhase.Cancelled -> {
        RenderStatusCard(title = "Render Cancelled", subtitle = "Export stopped by user.", progress = 0f, isError = true)
      }
      is RenderPhase.Error -> {
        RenderStatusCard(title = "Render Failed", subtitle = renderPhase.message, progress = 0f, isError = true)
      }
    }
  }
}

@Composable
private fun ExportSpecRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, color = ToonTextMuted, fontSize = 12.5.sp)
    Text(value, color = ToonText, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun RenderStatusCard(
  title: String,
  subtitle: String,
  progress: Float?,
  isError: Boolean = false,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (isError) Color(0xFF33141C) else ToonSurfaceVariant,
    border = BorderStroke(1.dp, if (isError) ToonError else ToonPrimary),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, color = if (isError) ToonError else ToonText, fontWeight = FontWeight.Bold)
      Text(subtitle, color = ToonTextMuted, fontSize = 12.sp)
      if (!isError) {
        if (progress != null) {
          LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = ToonPrimaryLight,
            trackColor = ToonOutline,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          LinearProgressIndicator(
            color = ToonPrimaryLight,
            trackColor = ToonOutline,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}
