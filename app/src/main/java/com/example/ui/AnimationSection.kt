package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.render.AnimationSourceType
import com.example.render.BatchSizeOption
import com.example.render.FpsOption
import com.example.render.GodotContentKind
import com.example.render.LottieBgOption
import com.example.render.LottieMeta
import com.example.render.RenderMode
import com.example.render.SavedScript
import com.example.render.SsaaOption
import com.example.render.VideoResolution
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimationSectionCard(
  uiState: StudioUiState,
  isRendering: Boolean,
  onCodeChange: (String) -> Unit,
  onRunScene: () -> Unit,
  onImportGodot: () -> Unit,
  onImportScript: () -> Unit,
  onImportLottie: () -> Unit,
  onSelectSourceType: (AnimationSourceType) -> Unit,
  onSelectLottieBg: (LottieBgOption) -> Unit,
  onMatchDurationToLottie: () -> Unit,
  onExportScript: () -> Unit,
  onResetDefault: () -> Unit,
  onSaveToLibrary: (String) -> Unit,
  onLoadFromLibrary: (SavedScript) -> Unit,
  onDeleteFromLibrary: (String) -> Unit,
  onSelectResolution: (VideoResolution) -> Unit,
  onSelectFps: (FpsOption) -> Unit,
  onSelectSsaa: (SsaaOption) -> Unit,
  onDurationChanged: (String) -> Unit,
  onDurationCommit: () -> Unit,
  onSelectMode: (RenderMode) -> Unit,
  onSelectBatchSize: (BatchSizeOption) -> Unit,
) {
  val focusManager = LocalFocusManager.current
  var isCodeExpanded by rememberSaveable { mutableStateOf(false) }
  var isSettingsExpanded by rememberSaveable { mutableStateOf(false) }
  var showLibraryDialog by remember { mutableStateOf(false) }
  var showSaveDialog by remember { mutableStateOf(false) }
  var scriptTitle by remember { mutableStateOf("") }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Animation, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
          Text("Mesin Animasi (Godot 4 Resmi, Three.js & Lottie)", style = MaterialTheme.typography.titleMedium)
          Text(
            "Runtime resmi Godot 4.4.1 (WebGL2 WASM • .gd/.tscn/.pck), Three.js 2.5D, atau Lottie (.json)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Active source switcher (Godot 4 Resmi vs Three.js vs Lottie JSON)
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AnimationSourceType.entries.forEach { src ->
          FilterChip(
            selected = uiState.sourceType == src,
            onClick = { onSelectSourceType(src) },
            enabled = !isRendering,
            label = { Text(src.label) },
            modifier = Modifier.testTag("source_chip_${src.code}"),
          )
        }
      }

      // Primary import buttons for all 3 animation engines
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onImportGodot,
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("import_godot_button"),
        ) {
          Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Impor Godot (.gd/.tscn/.pck)", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
          onClick = onImportScript,
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("import_script_button"),
        ) {
          Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Impor Three.js", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
          onClick = onImportLottie,
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("import_lottie_button"),
        ) {
          Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Impor Lottie", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }

      // Secondary file actions
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onExportScript,
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("export_script_button"),
        ) {
          Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            when (uiState.sourceType) {
              AnimationSourceType.LOTTIE -> "Ekspor .json"
              AnimationSourceType.GODOT_2D -> if (uiState.godotContentKind == GodotContentKind.TSCN) "Ekspor .tscn" else "Ekspor .gd"
              AnimationSourceType.THREEJS -> "Ekspor .js"
            },
          )
        }
        OutlinedButton(
          onClick = { showLibraryDialog = true },
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("open_library_button"),
        ) {
          Icon(Icons.Default.Bookmarks, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Pustaka (${uiState.savedScripts.size})")
        }
        OutlinedButton(
          onClick = onResetDefault,
          enabled = !isRendering,
          modifier = Modifier.heightIn(min = 48.dp).testTag("reset_default_button"),
        ) {
          Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Reset")
        }
      }

      if (uiState.sourceType == AnimationSourceType.LOTTIE) {
        val meta = uiState.lottieMeta
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = meta?.name ?: "Lottie JSON",
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (meta != null) {
                  Text(
                    text = String.format(
                      Locale.US,
                      "%dx%d • %.0f FPS asli • %.1f dtk/siklus (Loop)",
                      meta.width,
                      meta.height,
                      meta.fps,
                      meta.cycleSec,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              if (meta != null) {
                TextButton(
                  onClick = onMatchDurationToLottie,
                  enabled = !isRendering,
                  modifier = Modifier.testTag("match_lottie_duration_button"),
                ) {
                  Text("1 Siklus (${ceil(meta.cycleSec).toInt()}d)")
                }
              }
            }
            Text("Latar Kanvas Lottie", style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              LottieBgOption.entries.forEach { bg ->
                FilterChip(
                  selected = uiState.lottieBgOption == bg,
                  onClick = { onSelectLottieBg(bg) },
                  enabled = !isRendering,
                  label = { Text(bg.label) },
                )
              }
            }
          }
        }
      }

      if (uiState.sourceType == AnimationSourceType.GODOT_2D) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = if (uiState.godotContentKind == GodotContentKind.PCK) {
                "Godot 4.4.1 Pack Aktif: ${uiState.godotPackName}"
              } else {
                "Godot Engine 4.4.1 Resmi Aktif (WebGL2 WASM)"
              },
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "Terpisah dari Three.js/Lottie • Menjalankan SceneTree asli Godot 4, GDScript (.gd), .tscn, .pck, & shader canvas_item.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Expandable Code / JSON Editor Header
      val activeText = uiState.activeContent
      val isLottie = uiState.sourceType == AnimationSourceType.LOTTIE
      val isGodot2d = uiState.sourceType == AnimationSourceType.GODOT_2D
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
          .fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .clickable { isCodeExpanded = !isCodeExpanded }
          .testTag("toggle_code_expand_button"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
              Text(
                when {
                  isLottie -> "Data Lottie JSON"
                  isGodot2d -> if (uiState.godotContentKind == GodotContentKind.TSCN) "Scene Godot (.tscn)" else "Kode GDScript (.gd)"
                  else -> "Kode Skrip Three.js"
                },
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                "${activeText.lines().size} baris • Ketuk untuk ${if (isCodeExpanded) "tutup" else "lihat/edit"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Icon(
            imageVector = if (isCodeExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (isCodeExpanded) "Tutup editor kode" else "Buka editor kode",
          )
        }
      }

      AnimatedVisibility(visible = isCodeExpanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = activeText,
            onValueChange = onCodeChange,
            enabled = !isRendering,
            textStyle = TextStyle(
              fontFamily = JetBrainsMonoFamily,
              fontSize = 12.sp,
              lineHeight = 17.sp,
            ),
            minLines = 10,
            maxLines = 20,
            label = {
              Text(
                when (uiState.sourceType) {
                  AnimationSourceType.LOTTIE -> "Data Animasi Lottie (.json)"
                  AnimationSourceType.GODOT_2D -> "Kode GDScript (.gd) atau Scene (.tscn)"
                  AnimationSourceType.THREEJS -> "Kode JavaScript Three.js (t, i)"
                }
              )
            },
            modifier = Modifier.fillMaxWidth().testTag("code_editor_input"),
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = onRunScene,
              enabled = !isRendering,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("editor_run_button"),
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (isLottie) "Muat Ulang Lottie" else "Jalankan Kode")
            }
            OutlinedButton(
              onClick = { showSaveDialog = true },
              enabled = !isRendering,
              modifier = Modifier.heightIn(min = 48.dp).testTag("save_library_button"),
            ) {
              Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Simpan")
            }
          }
        }
      }

      // Expandable Animation Render Settings
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
          .fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .clickable { isSettingsExpanded = !isSettingsExpanded }
          .testTag("toggle_settings_expand_button"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column {
              Text("Pengaturan Kualitas & Durasi", style = MaterialTheme.typography.titleSmall)
              Text(
                "${uiState.resolution.shortLabel} • ${uiState.fpsOption.fps} FPS • ${uiState.durationSec} dtk • ${uiState.ssaaOption.value}x",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Icon(
            imageVector = if (isSettingsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (isSettingsExpanded) "Tutup pengaturan" else "Buka pengaturan",
          )
        }
      }

      AnimatedVisibility(visible = isSettingsExpanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Resolusi", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoResolution.entries.forEach { res ->
              FilterChip(
                selected = uiState.resolution == res,
                onClick = { onSelectResolution(res) },
                enabled = !isRendering,
                label = { Text(res.shortLabel) },
              )
            }
          }

          Text("Frame Rate", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FpsOption.entries.forEach { opt ->
              FilterChip(
                selected = uiState.fpsOption == opt,
                onClick = { onSelectFps(opt) },
                enabled = !isRendering,
                label = { Text("${opt.fps} FPS") },
              )
            }
          }

          Text("Detail & Anti-Aliasing (SSAA)", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SsaaOption.entries.forEach { opt ->
              FilterChip(
                selected = uiState.ssaaOption == opt,
                onClick = { onSelectSsaa(opt) },
                enabled = !isRendering,
                label = { Text(opt.label) },
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = uiState.durationSecText,
              onValueChange = onDurationChanged,
              enabled = !isRendering,
              label = { Text("Durasi (detik)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
              keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                onDurationCommit()
              }),
              modifier = Modifier.weight(1f).testTag("duration_input"),
            )
            FilledTonalButton(
              onClick = {
                focusManager.clearFocus()
                onDurationCommit()
              },
              enabled = !isRendering,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Terapkan")
            }
          }

          val totalFrames = uiState.durationSec * uiState.fpsOption.fps
          val batchFrames = uiState.batchSizeOption.frames
          val totalBatches = if (batchFrames > 0) ceil(totalFrames.toDouble() / batchFrames).toInt().coerceAtLeast(1) else 1
          val mins = uiState.durationSec / 60
          val remSecs = uiState.durationSec % 60
          Text(
            text = "Total: $mins mnt $remSecs dtk • $totalFrames frame • $totalBatches batch",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )

          Text("Mode Encode", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RenderMode.entries.forEach { mode ->
              FilterChip(
                selected = uiState.renderMode == mode,
                onClick = { onSelectMode(mode) },
                enabled = !isRendering,
                label = { Text(mode.label) },
              )
            }
          }

          if (uiState.renderMode == RenderMode.OFFLINE_MP4) {
            Text("Pembagian Batch Render (Hemat RAM)", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              BatchSizeOption.entries.forEach { opt ->
                FilterChip(
                  selected = uiState.batchSizeOption == opt,
                  onClick = { onSelectBatchSize(opt) },
                  enabled = !isRendering,
                  label = { Text(opt.label) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showSaveDialog) {
    AlertDialog(
      onDismissRequest = { showSaveDialog = false },
      title = { Text("Simpan ke Pustaka") },
      text = {
        OutlinedTextField(
          value = scriptTitle,
          onValueChange = { scriptTitle = it },
          label = { Text("Nama adegan") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onSaveToLibrary(scriptTitle)
          scriptTitle = ""
          showSaveDialog = false
        }) {
          Text("Simpan")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSaveDialog = false }) { Text("Batal") }
      },
    )
  }

  if (showLibraryDialog) {
    AlertDialog(
      onDismissRequest = { showLibraryDialog = false },
      title = { Text("Pustaka Adegan Tersimpan") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (uiState.savedScripts.isEmpty()) {
            Text(
              "Belum ada adegan tersimpan. Buka 'Kode Skrip Adegan' lalu ketuk Simpan.",
              style = MaterialTheme.typography.bodySmall,
            )
          } else {
            uiState.savedScripts.forEach { item ->
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                shape = MaterialTheme.shapes.medium,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${item.sourceType.label} • ${item.code.lines().size} baris", style = MaterialTheme.typography.labelSmall)
                  }
                  TextButton(onClick = {
                    onLoadFromLibrary(item)
                    showLibraryDialog = false
                  }) { Text("Muat") }
                  IconButton(onClick = { onDeleteFromLibrary(item.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus ${item.title}")
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showLibraryDialog = false }) { Text("Tutup") }
      },
    )
  }
}
