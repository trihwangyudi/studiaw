package com.example.ui

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonPin
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.render.AnimationSourceType
import com.example.render.PreviewTelemetry
import com.example.render.ToonAssetCategory
import com.example.render.ToonAssetItem
import com.example.render.ToonMotion
import com.example.render.ToonStyle
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ToonAmber
import com.example.ui.theme.ToonBg
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPink
import com.example.ui.theme.ToonPrimary
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurface
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted
import java.util.Locale

@Composable
fun CreateScreen(
  uiState: StudioUiState,
  engineReady: Boolean,
  sceneStatus: String,
  previewTimeSec: Float,
  telemetry: PreviewTelemetry,
  onAttachPreview: (FrameLayout, Context) -> Unit,
  onPromptChange: (String) -> Unit,
  onEnhancePrompt: () -> Unit,
  onSelectStyle: (ToonStyle) -> Unit,
  onSelectMotion: (ToonMotion) -> Unit,
  onGenerateAnimation: () -> Unit,
  onOpenNodesTab: () -> Unit,
  onSaveAsset: () -> Unit,
  onSeeAllAssets: () -> Unit,
  onSelectAsset: (ToonAssetItem) -> Unit,
  onTogglePlay: () -> Unit,
  onSeekTime: (Float) -> Unit,
  onCycleCamera: () -> Unit,
  onToggleSyncAudio: () -> Unit,
  onEditDuration: (String) -> Unit,
  onAddKeyframe: () -> Unit,
  onZoomTimeline: (Float) -> Unit,
  onToggleSnap: () -> Unit,
  onImportAudio: () -> Unit,
  onImportLottie: () -> Unit,
  onSynthesizeTts: () -> Unit,
  onUpdateTtsText: (String) -> Unit,
  onAttachSceneRefImage: () -> Unit,
  onClearSceneRefImage: () -> Unit,
) {
  var showDurationDialog by remember { mutableStateOf(false) }
  var showAddClipDialog by remember { mutableStateOf(false) }
  var showFullscreenPreview by remember { mutableStateOf(false) }

  val scrollState = rememberScrollState()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Upper 2-Column Split Workspace
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val leftWeight = if (maxWidth >= 600.dp) 0.38f else 0.43f
      val rightWeight = 1f - leftWeight

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        // LEFT COLUMN: AI Prompt + Save Look / Nodes & Import + Asset Library
        Column(
          modifier = Modifier.weight(leftWeight),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AiPromptCard(
            prompt = uiState.sceneSpec.prompt,
            refImageName = uiState.sceneRefImageName,
            selectedStyle = uiState.selectedStyle,
            selectedMotion = uiState.selectedMotion,
            isAiBusy = uiState.isAiBusy,
            aiBusyLabel = uiState.aiBusyLabel,
            onPromptChange = onPromptChange,
            onEnhancePrompt = onEnhancePrompt,
            onAttachRefImage = onAttachSceneRefImage,
            onClearRefImage = onClearSceneRefImage,
            onSelectStyle = onSelectStyle,
            onSelectMotion = onSelectMotion,
            onGenerateAnimation = onGenerateAnimation,
          )

          // Clean non-truncated action buttons (File Importer lives in Tab 2)
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickActionBar(
              icon = Icons.Filled.BookmarkAdd,
              title = "Save to Assets",
              subtitle = "Snapshot preset",
              accent = ToonPrimaryLight,
              modifier = Modifier.testTag("btn_save_asset"),
              onClick = onSaveAsset,
            )
            QuickActionBar(
              icon = Icons.Filled.AccountTree,
              title = "Import & Script",
              subtitle = "Tab 2 • Nodes",
              accent = ToonCyan,
              modifier = Modifier.testTag("btn_open_tab2_import"),
              onClick = onOpenNodesTab,
            )
          }

          AssetLibraryMiniCard(
            assets = uiState.assets,
            activeCharacterId = uiState.sceneSpec.characterAssetId,
            activeBackgroundId = uiState.sceneSpec.backgroundAssetId,
            activeMovingPropId = uiState.sceneSpec.movingPropId,
            activeStaticPropId = uiState.sceneSpec.staticPropId,
            activeFx = uiState.sceneSpec.fxTypes,
            isLottieActive = uiState.sourceType == AnimationSourceType.LOTTIE,
            onSeeAll = onSeeAllAssets,
            onSelectAsset = onSelectAsset,
          )
        }

        // RIGHT COLUMN: Render Preview + 4 Telemetry Cards
        Column(
          modifier = Modifier.weight(rightWeight),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          RenderPreviewCard(
            uiState = uiState,
            engineReady = engineReady,
            sceneStatus = sceneStatus,
            previewTimeSec = previewTimeSec,
            onAttachPreview = onAttachPreview,
            onTogglePlay = onTogglePlay,
            onSeekTime = onSeekTime,
            onCycleCamera = onCycleCamera,
            onToggleSyncAudio = onToggleSyncAudio,
            onOpenDurationEdit = { showDurationDialog = true },
            onToggleFullscreen = { showFullscreenPreview = true },
          )

          TelemetryGridRow(
            telemetry = telemetry,
            totalFrames = (uiState.durationSec * uiState.fpsOption.fps),
            resolutionLabel = uiState.resolution.shortLabel,
          )
        }
      }
    }

    // BOTTOM FULL-WIDTH TIMELINE
    TimelineSectionCard(
      uiState = uiState,
      previewTimeSec = previewTimeSec,
      onSeekTime = onSeekTime,
      onAddClipClick = { showAddClipDialog = true },
      onZoomTimeline = onZoomTimeline,
      onToggleSnap = onToggleSnap,
      onAudioTrackClick = { showAddClipDialog = true },
    )
  }

  if (showDurationDialog) {
    var tempDur by remember { mutableStateOf(uiState.durationText) }
    AlertDialog(
      onDismissRequest = { showDurationDialog = false },
      containerColor = ToonSurfaceVariant,
      title = { Text("Scene Duration (seconds)", color = ToonText) },
      text = {
        OutlinedTextField(
          value = tempDur,
          onValueChange = { tempDur = it.filter { ch -> ch.isDigit() }.take(3) },
          label = { Text("Duration (3 - 180s)") },
          singleLine = true,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onEditDuration(tempDur)
            showDurationDialog = false
          },
        ) { Text("Apply") }
      },
      dismissButton = {
        TextButton(onClick = { showDurationDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showAddClipDialog) {
    AlertDialog(
      onDismissRequest = { showAddClipDialog = false },
      containerColor = ToonSurfaceVariant,
      title = { Text("Add to Timeline", color = ToonText, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = {
              onAddKeyframe()
              showAddClipDialog = false
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
          ) {
            Text("Add Keyframe ◆ at ${String.format(Locale.US, "%.1fs", previewTimeSec)}")
          }
          OutlinedButton(
            onClick = {
              showAddClipDialog = false
              onImportAudio()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Import Audio File (MP3 / WAV / OGG)", color = ToonCyan)
          }
          OutlinedButton(
            onClick = {
              showAddClipDialog = false
              onImportLottie()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Import Lottie (.json)", color = ToonEmerald)
          }
          HorizontalDivider(color = ToonOutline)
          Text("Quick System TTS Voiceover", color = ToonText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          OutlinedTextField(
            value = uiState.ttsSpeechText,
            onValueChange = onUpdateTtsText,
            placeholder = { Text("Enter dialogue line…") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
          Button(
            onClick = {
              onSynthesizeTts()
              showAddClipDialog = false
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ToonPink),
          ) {
            Text("Generate Voiceover & Put on Audio Track")
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showAddClipDialog = false }) { Text("Close") }
      },
    )
  }

  if (showFullscreenPreview) {
    Dialog(
      onDismissRequest = { showFullscreenPreview = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Surface(color = ToonBg, modifier = Modifier.fillMaxSize()) {
        Column(
          modifier = Modifier.fillMaxSize().padding(16.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${uiState.sceneSpec.title} • ${uiState.resolution.shortLabel}",
            color = ToonText,
            style = MaterialTheme.typography.titleMedium,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
              onClick = onTogglePlay,
              colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            ) {
              Icon(if (uiState.isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (uiState.isPreviewPlaying) "Pause" else "Play")
            }
            OutlinedButton(onClick = { showFullscreenPreview = false }) {
              Text("Back to Studio")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AiPromptCard(
  prompt: String,
  refImageName: String,
  selectedStyle: ToonStyle,
  selectedMotion: ToonMotion,
  isAiBusy: Boolean,
  aiBusyLabel: String,
  onPromptChange: (String) -> Unit,
  onEnhancePrompt: () -> Unit,
  onAttachRefImage: () -> Unit,
  onClearRefImage: () -> Unit,
  onSelectStyle: (ToonStyle) -> Unit,
  onSelectMotion: (ToonMotion) -> Unit,
  onGenerateAnimation: () -> Unit,
) {
  var styleMenu by remember { mutableStateOf(false) }
  var motionMenu by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = ToonPrimaryLight,
            modifier = Modifier.size(14.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Prompt",
            color = ToonText,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Surface(
          onClick = onEnhancePrompt,
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFF28224A),
          border = BorderStroke(1.dp, ToonPrimary.copy(alpha = 0.6f)),
          modifier = Modifier.testTag("btn_enhance_prompt"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.AutoAwesome,
              contentDescription = "Enhance Prompt",
              tint = ToonPrimaryLight,
              modifier = Modifier.size(11.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "Enhance",
              color = Color(0xFFE9D5FF),
              fontSize = 10.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 92.dp, max = 160.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF0D0C18))
          .border(1.dp, ToonOutline, RoundedCornerShape(12.dp))
          .padding(9.dp),
      ) {
        BasicTextField(
          value = prompt,
          onValueChange = onPromptChange,
          textStyle = TextStyle(
            color = ToonText,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
          ),
          cursorBrush = SolidColor(ToonPrimaryLight),
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp)
            .testTag("ai_prompt_input"),
        )
        Text(
          text = "${prompt.length} / ${com.example.render.ToonSceneSpec.MAX_PROMPT_LENGTH}",
          color = ToonTextMuted,
          fontSize = 9.5.sp,
          modifier = Modifier.align(Alignment.BottomEnd),
        )
      }

      // Compact Reference Image Pill (optional Image + Prompt for AI)
      Surface(
        onClick = { if (refImageName.isBlank()) onAttachRefImage() else onClearRefImage() },
        shape = RoundedCornerShape(9.dp),
        color = if (refImageName.isBlank()) ToonSurfaceVariant else Color(0xFF172C3D),
        border = BorderStroke(1.dp, if (refImageName.isBlank()) ToonOutline else ToonCyan.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().testTag("btn_scene_ref_image"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (refImageName.isBlank()) Icons.Filled.Image else Icons.Filled.Close,
            contentDescription = "Reference Image",
            tint = if (refImageName.isBlank()) ToonTextMuted else ToonCyan,
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = if (refImageName.isBlank()) "+ Ref Image" else "Ref: $refImageName",
            color = if (refImageName.isBlank()) ToonTextMuted else ToonCyan,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Box(modifier = Modifier.weight(0.95f)) {
          Surface(
            onClick = { styleMenu = true },
            shape = RoundedCornerShape(9.dp),
            color = ToonSurfaceVariant,
            border = BorderStroke(1.dp, ToonOutline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.Brush, contentDescription = null, tint = ToonTextMuted, modifier = Modifier.size(10.dp))
              Spacer(modifier = Modifier.width(2.dp))
              Text(
                text = selectedStyle.label,
                color = ToonText,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = ToonTextMuted, modifier = Modifier.size(11.dp))
            }
          }
          DropdownMenu(
            expanded = styleMenu,
            onDismissRequest = { styleMenu = false },
            containerColor = ToonSurfaceVariant,
          ) {
            ToonStyle.entries.forEach { st ->
              DropdownMenuItem(
                text = { Text(st.label, color = ToonText) },
                onClick = {
                  styleMenu = false
                  onSelectStyle(st)
                },
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1.25f)) {
          Surface(
            onClick = { motionMenu = true },
            shape = RoundedCornerShape(9.dp),
            color = ToonSurfaceVariant,
            border = BorderStroke(1.dp, ToonOutline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Filled.DirectionsRun, contentDescription = null, tint = ToonTextMuted, modifier = Modifier.size(10.dp))
              Spacer(modifier = Modifier.width(2.dp))
              Text(
                text = selectedMotion.label,
                color = ToonText,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = ToonTextMuted, modifier = Modifier.size(11.dp))
            }
          }
          DropdownMenu(
            expanded = motionMenu,
            onDismissRequest = { motionMenu = false },
            containerColor = ToonSurfaceVariant,
          ) {
            ToonMotion.entries.forEach { mt ->
              DropdownMenuItem(
                text = { Text(mt.label, color = ToonText) },
                onClick = {
                  motionMenu = false
                  onSelectMotion(mt)
                },
              )
            }
          }
        }
      }

      Button(
        onClick = onGenerateAnimation,
        enabled = !isAiBusy,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ToonPrimary,
          disabledContainerColor = ToonPrimary.copy(alpha = 0.55f),
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("btn_generate_animation"),
      ) {
        if (isAiBusy) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = aiBusyLabel.ifBlank { "Generating…" },
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        } else {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = "Generate Animation",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun QuickActionBar(
  icon: ImageVector,
  title: String,
  subtitle: String,
  accent: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = modifier
      .fillMaxWidth()
      .height(48.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = accent,
        modifier = Modifier.size(17.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          color = ToonText,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          color = ToonTextMuted,
          fontSize = 9.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun AssetLibraryMiniCard(
  assets: List<ToonAssetItem>,
  activeCharacterId: String,
  activeBackgroundId: String,
  activeMovingPropId: String,
  activeStaticPropId: String,
  activeFx: List<String>,
  isLottieActive: Boolean,
  onSeeAll: () -> Unit,
  onSelectAsset: (ToonAssetItem) -> Unit,
) {
  val topSix = assets.take(6)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Assets",
          color = ToonText,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.width(5.dp))
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = ToonSurfaceVariant,
        ) {
          Text(
            text = "${assets.size}",
            color = ToonTextMuted,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
          text = "See all ›",
          color = ToonPrimaryLight,
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
          modifier = Modifier
            .clickable(onClick = onSeeAll)
            .padding(2.dp)
            .testTag("btn_see_all_assets"),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        topSix.chunked(3).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            rowItems.forEach { asset ->
              val isSelected = when (asset.category) {
                ToonAssetCategory.CHARACTER -> !isLottieActive && asset.id == activeCharacterId
                ToonAssetCategory.BACKGROUND -> !isLottieActive && asset.id == activeBackgroundId
                ToonAssetCategory.MOVING_PROP -> !isLottieActive && asset.fxType == activeMovingPropId
                ToonAssetCategory.STATIC_PROP -> !isLottieActive && asset.fxType == activeStaticPropId
                ToonAssetCategory.EFFECT -> activeFx.contains(asset.fxType)
                ToonAssetCategory.LOTTIE -> isLottieActive
                ToonAssetCategory.AUDIO -> false
              }
              Column(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(9.dp))
                  .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) ToonPrimaryLight else ToonOutline,
                    shape = RoundedCornerShape(9.dp),
                  )
                  .background(ToonSurfaceVariant)
                  .clickable { onSelectAsset(asset) }
                  .testTag("mini_asset_${asset.id}"),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)),
                ) {
                  AssetThumbnailArt(asset = asset)
                  if (isSelected) {
                    Box(
                      modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(ToonPrimaryLight),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Active",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                      )
                    }
                  }
                }
                Text(
                  text = asset.name,
                  color = ToonText,
                  fontSize = 8.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
                )
              }
            }
            repeat(3 - rowItems.size) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RenderPreviewCard(
  uiState: StudioUiState,
  engineReady: Boolean,
  sceneStatus: String,
  previewTimeSec: Float,
  onAttachPreview: (FrameLayout, Context) -> Unit,
  onTogglePlay: () -> Unit,
  onSeekTime: (Float) -> Unit,
  onCycleCamera: () -> Unit,
  onToggleSyncAudio: () -> Unit,
  onOpenDurationEdit: () -> Unit,
  onToggleFullscreen: () -> Unit,
) {
  val context = LocalContext.current
  val durSec = uiState.durationSec.coerceAtLeast(1)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (engineReady) ToonEmerald else ToonAmber),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = when (uiState.sourceType) {
            AnimationSourceType.LOTTIE -> "Lottie Preview"
            AnimationSourceType.THREEJS_SCRIPT -> "GhibliEngine 3D"
            AnimationSourceType.THREEJS_2D -> "Three.js Preview"
          },
          color = ToonText,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = Icons.Filled.ViewInAr,
          contentDescription = null,
          tint = ToonTextMuted,
          modifier = Modifier.size(12.dp),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
          text = if (uiState.sourceType == AnimationSourceType.LOTTIE) "Vector" else "WebGL",
          color = ToonTextMuted,
          fontSize = 9.5.sp,
          maxLines = 1,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
          imageVector = Icons.Filled.Fullscreen,
          contentDescription = "Fullscreen Preview",
          tint = ToonTextMuted,
          modifier = Modifier
            .size(18.dp)
            .clickable(onClick = onToggleFullscreen),
        )
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp)
          .heightIn(min = 240.dp, max = 330.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF07060D)),
      ) {
        AndroidView(
          factory = { ctx ->
            FrameLayout(ctx).also { frame ->
              onAttachPreview(frame, context)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .padding(5.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            onClick = onOpenDurationEdit,
            shape = RoundedCornerShape(7.dp),
            color = Color(0xAA0B0A14),
            modifier = Modifier.weight(1f, fill = false),
          ) {
            Text(
              text = "${formatMmSs(previewTimeSec)}/${formatMmSs(durSec.toFloat())}",
              color = ToonText,
              fontFamily = JetBrainsMonoFamily,
              fontSize = 8.5.sp,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
            )
          }

          Spacer(modifier = Modifier.width(4.dp))

          Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(7.dp),
              color = Color(0xAA0B0A14),
            ) {
              Text(
                text = "${uiState.resolution.shortLabel}•${uiState.resolution.aspectLabel}",
                color = ToonText,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.5.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
              )
            }
            Surface(
              onClick = onCycleCamera,
              shape = RoundedCornerShape(7.dp),
              color = Color(0xAA0B0A14),
            ) {
              Icon(
                imageVector = Icons.Filled.PersonPin,
                contentDescription = "Cycle Camera Angle",
                tint = ToonText,
                modifier = Modifier
                  .padding(4.dp)
                  .size(14.dp),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(onClick = onTogglePlay)
            .testTag("btn_preview_play"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (uiState.isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (uiState.isPreviewPlaying) "Pause" else "Play",
            tint = ToonBg,
            modifier = Modifier.size(20.dp),
          )
        }

        IconButton(
          onClick = { onSeekTime(0f) },
          modifier = Modifier.size(28.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.SkipPrevious,
            contentDescription = "Jump to Start",
            tint = ToonText,
            modifier = Modifier.size(17.dp),
          )
        }

        Text(
          text = formatTimecode(previewTimeSec, uiState.fpsOption.fps),
          color = ToonTextMuted,
          fontFamily = JetBrainsMonoFamily,
          fontSize = 9.5.sp,
          maxLines = 1,
        )

        Slider(
          value = previewTimeSec.coerceIn(0f, durSec.toFloat()),
          onValueChange = onSeekTime,
          valueRange = 0f..durSec.toFloat(),
          colors = SliderDefaults.colors(
            thumbColor = ToonPrimaryLight,
            activeTrackColor = ToonPrimary,
            inactiveTrackColor = ToonOutline,
          ),
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp)
            .height(24.dp),
        )

        IconButton(
          onClick = onToggleSyncAudio,
          modifier = Modifier.size(26.dp),
        ) {
          Icon(
            imageVector = if (uiState.audioConfig.syncPreviewAudio) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
            contentDescription = "Toggle Preview Audio",
            tint = if (uiState.audioConfig.uri != null) ToonText else ToonTextMuted,
            modifier = Modifier.size(15.dp),
          )
        }

        IconButton(
          onClick = onCycleCamera,
          modifier = Modifier.size(26.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.CameraAlt,
            contentDescription = "Switch Camera Angle",
            tint = ToonTextMuted,
            modifier = Modifier.size(15.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TelemetryGridRow(
  telemetry: PreviewTelemetry,
  totalFrames: Int,
  resolutionLabel: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    TelemetryTile(
      icon = Icons.Filled.Speed,
      iconTint = ToonPrimaryLight,
      value = "${telemetry.liveFps}",
      label = "FPS",
      modifier = Modifier.weight(1f),
    )
    TelemetryTile(
      icon = Icons.Filled.Timer,
      iconTint = ToonCyan,
      value = String.format(Locale.US, "%.1fms", telemetry.renderTimeMs),
      label = "Frame",
      modifier = Modifier.weight(1f),
    )
    TelemetryTile(
      icon = Icons.Filled.Layers,
      iconTint = ToonEmerald,
      value = "$totalFrames",
      label = "Frames",
      modifier = Modifier.weight(1f),
    )
    TelemetryTile(
      icon = Icons.Filled.VideoSettings,
      iconTint = ToonAmber,
      value = resolutionLabel,
      label = "Quality",
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun TelemetryTile(
  icon: ImageVector,
  iconTint: Color,
  value: String,
  label: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 3.dp, vertical = 7.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = iconTint,
        modifier = Modifier.size(15.dp),
      )
      Text(
        text = value,
        color = ToonText,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        maxLines = 1,
      )
      Text(
        text = label,
        color = ToonTextMuted,
        fontSize = 8.5.sp,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun TimelineSectionCard(
  uiState: StudioUiState,
  previewTimeSec: Float,
  onSeekTime: (Float) -> Unit,
  onAddClipClick: () -> Unit,
  onZoomTimeline: (Float) -> Unit,
  onToggleSnap: () -> Unit,
  onAudioTrackClick: () -> Unit,
) {
  val dur = uiState.durationSec.coerceAtLeast(1)
  val progressFraction = (previewTimeSec / dur.toFloat()).coerceIn(0f, 1f)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      // Clean Header Bar (no cramped timestamps!)
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Timeline",
          color = ToonText,
          fontWeight = FontWeight.SemiBold,
          fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = ToonSurfaceVariant,
        ) {
          Text(
            text = "${dur}s",
            color = ToonCyan,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        IconButton(
          onClick = { onZoomTimeline(-0.2f) },
          modifier = Modifier.size(28.dp),
        ) {
          Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out", tint = ToonTextMuted, modifier = Modifier.size(16.dp))
        }
        IconButton(
          onClick = { onZoomTimeline(0.2f) },
          modifier = Modifier.size(28.dp),
        ) {
          Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In", tint = ToonTextMuted, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(4.dp))
        Surface(
          onClick = onAddClipClick,
          shape = RoundedCornerShape(10.dp),
          color = ToonPrimary,
          modifier = Modifier.testTag("btn_add_clip"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "Add Clip",
              color = Color.White,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      // Dedicated Time Ruler aligned cleanly over the track lanes
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 106.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        for (step in 0..4) {
          val t = (dur * step) / 4f
          Text(
            text = formatMmSs(t),
            color = ToonTextMuted,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            maxLines = 1,
          )
        }
      }

      // 4-Track Lanes with Playhead Overlay
      Box(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          // 1. Background Track
          TimelineTrackRow(
            icon = Icons.Filled.Landscape,
            iconBg = Color(0xFF0E382B),
            iconTint = ToonEmerald,
            label = "Background",
          ) {
            val setLabel = when {
              uiState.sourceType == AnimationSourceType.LOTTIE -> uiState.lottieMeta?.name ?: "Lottie"
              uiState.sourceType == AnimationSourceType.THREEJS_SCRIPT -> "GhibliEngine Set"
              else -> uiState.sceneSpec.backgroundAssetId.removePrefix("starter_") + " • Parallax"
            }
            Box(
              modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(
                  Brush.horizontalGradient(listOf(Color(0xFF1A4332), Color(0xFF235D43), Color(0xFF1A4332))),
                )
                .border(1.dp, ToonEmerald.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                .clickable { onSeekTime(dur * 0.25f) },
              contentAlignment = Alignment.CenterStart,
            ) {
              Text(
                text = setLabel,
                color = Color(0xFFD1FAE5),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
              )
            }
          }

          // 2. Character Track with non-overlapping ◆ Keyframes along bottom rail
          TimelineTrackRow(
            icon = Icons.Filled.Pets,
            iconBg = Color(0xFF3D2A0D),
            iconTint = ToonAmber,
            label = "Character",
            rowHeightDp = 38,
          ) {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF261D4C))
                .border(1.dp, ToonPrimary.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
            ) {
              Text(
                text = "${uiState.selectedMotion.label} (${uiState.sceneSpec.keyframes.size} ◆)",
                color = Color(0xFFEDE9FE),
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                  .align(Alignment.TopStart)
                  .padding(horizontal = 8.dp, vertical = 3.dp),
              )
              Canvas(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(14.dp)
                  .align(Alignment.BottomCenter),
              ) {
                val kfs = uiState.sceneSpec.keyframes
                kfs.forEach { kf ->
                  val fx = (kf / dur.toFloat()).coerceIn(0.05f, 0.95f) * size.width
                  val cy = size.height * 0.52f
                  val r = 4.5.dp.toPx()
                  val path = Path().apply {
                    moveTo(fx, cy - r)
                    lineTo(fx + r, cy)
                    lineTo(fx, cy + r)
                    lineTo(fx - r, cy)
                    close()
                  }
                  drawPath(path, color = Color(0xFFC4B5FD))
                }
              }
            }
          }

          // 3. Effects Track
          TimelineTrackRow(
            icon = Icons.Filled.AutoAwesome,
            iconBg = Color(0xFF0E3542),
            iconTint = ToonCyan,
            label = "Effects",
          ) {
            Row(
              modifier = Modifier.fillMaxSize(),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              val fxNames = buildList {
                addAll(uiState.sceneSpec.fxTypes)
                if (uiState.sceneSpec.movingPropId.isNotBlank()) add(uiState.sceneSpec.movingPropId)
              }.ifEmpty { listOf("None") }
              fxNames.forEach { fx ->
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF103745))
                    .border(1.dp, ToonCyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "✦ ${fx.replace('_', ' ').replaceFirstChar { it.uppercase() }}",
                    color = Color(0xFFCFFAFE),
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          // 4. Audio Track with Real Waveform
          TimelineTrackRow(
            icon = Icons.Filled.MusicNote,
            iconBg = Color(0xFF421731),
            iconTint = ToonPink,
            label = "Audio",
          ) {
            val bars = uiState.audioConfig.waveformBars
            Box(
              modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF281326))
                .border(1.dp, ToonPink.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .clickable(onClick = onAudioTrackClick),
            ) {
              Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                val count = bars.size.coerceAtLeast(1)
                val step = size.width / count
                val midY = size.height / 2f
                bars.forEachIndexed { idx, amp ->
                  val barH = (amp * size.height * 0.85f).coerceAtLeast(3f)
                  val x = idx * step + step * 0.5f
                  drawLine(
                    color = if (uiState.audioConfig.uri != null) ToonPink else ToonPink.copy(alpha = 0.45f),
                    start = Offset(x, midY - barH / 2f),
                    end = Offset(x, midY + barH / 2f),
                    strokeWidth = (step * 0.5f).coerceIn(2f, 4.5f),
                  )
                }
              }
              if (uiState.audioConfig.displayName.isNotBlank()) {
                Text(
                  text = uiState.audioConfig.displayName,
                  color = Color(0xFFFCE7F3),
                  fontSize = 9.sp,
                  maxLines = 1,
                  modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                )
              }
            }
          }
        }

        // Playhead Line Overlay aligned with track lanes
        Canvas(
          modifier = Modifier
            .matchParentSize()
            .padding(start = 106.dp),
        ) {
          val x = progressFraction * size.width
          drawLine(
            color = Color.White,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 2.dp.toPx(),
          )
          drawCircle(
            color = ToonPrimaryLight,
            radius = 5.dp.toPx(),
            center = Offset(x, 4.dp.toPx()),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Filled.Tune,
          contentDescription = null,
          tint = ToonTextMuted,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Zoom ${(uiState.timelineZoom * 100).toInt()}%",
          color = ToonTextMuted,
          fontSize = 10.sp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Surface(
          onClick = onToggleSnap,
          shape = RoundedCornerShape(8.dp),
          color = if (uiState.timelineSnap) ToonPrimary.copy(alpha = 0.25f) else ToonSurfaceVariant,
          border = BorderStroke(1.dp, if (uiState.timelineSnap) ToonPrimaryLight else ToonOutline),
        ) {
          Text(
            text = if (uiState.timelineSnap) "Snap: ON" else "Snap: OFF",
            color = if (uiState.timelineSnap) Color.White else ToonTextMuted,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun TimelineTrackRow(
  icon: ImageVector,
  iconBg: Color,
  iconTint: Color,
  label: String,
  rowHeightDp: Int = 34,
  content: @Composable () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(rowHeightDp.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.width(102.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(24.dp)
          .clip(RoundedCornerShape(7.dp))
          .background(iconBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(imageVector = icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(14.dp))
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        color = ToonText,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(modifier = Modifier.width(4.dp))
    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
      content()
    }
  }
}

private fun formatMmSs(sec: Float): String {
  val total = sec.toInt().coerceAtLeast(0)
  val m = total / 60
  val s = total % 60
  return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun formatTimecode(sec: Float, fps: Int): String {
  val whole = sec.toInt().coerceAtLeast(0)
  val m = whole / 60
  val s = whole % 60
  val f = ((sec - whole) * fps).toInt().coerceIn(0, fps - 1)
  return String.format(Locale.US, "%02d:%02d:%02d", m, s, f)
}
