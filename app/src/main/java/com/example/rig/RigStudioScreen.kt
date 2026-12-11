package com.example.rig

import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.render.PreviewTelemetry
import com.example.ui.theme.ToonAmber
import com.example.ui.theme.ToonBg
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonError
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPrimary
import com.example.ui.theme.ToonPrimaryContainer
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurface
import com.example.ui.theme.ToonSurfaceElevated
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted
import java.util.Locale

@Composable
fun RigTopBar(
  onImportCharacter: () -> Unit,
  onToggleBones: () -> Unit,
  showBones: Boolean,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = ToonBg,
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(ToonPrimary, ToonCyan))),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AccessibilityNew,
            contentDescription = "2D Rig Studio",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Rig Studio 2D",
            color = ToonText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Mesh Skinning • Auto Cutout",
            color = ToonCyan,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (showBones) ToonPrimaryContainer else ToonSurfaceVariant,
        border = BorderStroke(1.dp, if (showBones) ToonPrimaryLight else ToonOutline),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(12.dp))
          .clickable(onClick = onToggleBones)
          .testTag("btn_toggle_bones_top"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = if (showBones) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
            contentDescription = "Tampilkan Tulang",
            tint = if (showBones) ToonCyan else ToonTextMuted,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Tulang",
            color = if (showBones) ToonText else ToonTextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Button(
        onClick = onImportCharacter,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ToonPrimary,
          contentColor = Color.White,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
          .heightIn(min = 48.dp)
          .testTag("btn_import_character_top"),
      ) {
        Icon(
          imageVector = Icons.Filled.Image,
          contentDescription = "Impor Gambar",
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = "Impor",
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

@Composable
fun RigStudioScreen(
  uiState: RigUiState,
  engineReady: Boolean,
  telemetry: PreviewTelemetry,
  onAttachPreview: (FrameLayout, android.content.Context) -> Unit,
  onTogglePlay: () -> Unit,
  onToggleShowBones: () -> Unit,
  onToggleEditPinsMode: () -> Unit,
  onSelectSection: (RigControlSection) -> Unit,
  onSelectMotion: (RigMotionPreset) -> Unit,
  onSelectExpression: (RigExpressionOverlay) -> Unit,
  onUpdateTuning: ((RigTuningParams) -> RigTuningParams) -> Unit,
  onSelectBone: (RigBoneId) -> Unit,
  onUpdateBonePos: (Float, Float) -> Unit,
  onAutoDetectBones: () -> Unit,
  onResetBones: () -> Unit,
  onImportCharacter: () -> Unit,
  onImportBackdrop: () -> Unit,
  onLoadStarterHero: () -> Unit,
  onLoadStarterMascot: () -> Unit,
  onReprocessCutout: (CutoutMode, Int) -> Unit,
  onSelectBackdrop: (RigBackdropMode) -> Unit,
  onExportCutoutPng: () -> Unit,
  onSetRenderDuration: (Int) -> Unit,
  onSetRenderFps: (Int) -> Unit,
  onToggleIncludeBonesRender: () -> Unit,
  onStartRenderVideo: () -> Unit,
  onCancelRenderVideo: () -> Unit,
  onDismissRenderResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .background(ToonBg),
  ) {
    val isWide = maxWidth >= 720.dp

    if (isWide) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        RigViewportCard(
          uiState = uiState,
          engineReady = engineReady,
          telemetry = telemetry,
          onAttachPreview = onAttachPreview,
          onTogglePlay = onTogglePlay,
          onToggleShowBones = onToggleShowBones,
          onToggleEditPinsMode = onToggleEditPinsMode,
          modifier = Modifier
            .weight(1.1f)
            .fillMaxHeight(),
        )
        RigControlsPane(
          uiState = uiState,
          onSelectSection = onSelectSection,
          onSelectMotion = onSelectMotion,
          onSelectExpression = onSelectExpression,
          onUpdateTuning = onUpdateTuning,
          onSelectBone = onSelectBone,
          onUpdateBonePos = onUpdateBonePos,
          onAutoDetectBones = onAutoDetectBones,
          onResetBones = onResetBones,
          onImportCharacter = onImportCharacter,
          onImportBackdrop = onImportBackdrop,
          onLoadStarterHero = onLoadStarterHero,
          onLoadStarterMascot = onLoadStarterMascot,
          onReprocessCutout = onReprocessCutout,
          onSelectBackdrop = onSelectBackdrop,
          onExportCutoutPng = onExportCutoutPng,
          onSetRenderDuration = onSetRenderDuration,
          onSetRenderFps = onSetRenderFps,
          onToggleIncludeBonesRender = onToggleIncludeBonesRender,
          onStartRenderVideo = onStartRenderVideo,
          onCancelRenderVideo = onCancelRenderVideo,
          onDismissRenderResult = onDismissRenderResult,
          onPlayVideo = onPlayVideo,
          onSaveVideoAs = onSaveVideoAs,
          onShareVideo = onShareVideo,
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
        )
      }
    } else {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        RigViewportCard(
          uiState = uiState,
          engineReady = engineReady,
          telemetry = telemetry,
          onAttachPreview = onAttachPreview,
          onTogglePlay = onTogglePlay,
          onToggleShowBones = onToggleShowBones,
          onToggleEditPinsMode = onToggleEditPinsMode,
          modifier = Modifier
            .fillMaxWidth()
            .weight(0.47f),
        )
        RigControlsPane(
          uiState = uiState,
          onSelectSection = onSelectSection,
          onSelectMotion = onSelectMotion,
          onSelectExpression = onSelectExpression,
          onUpdateTuning = onUpdateTuning,
          onSelectBone = onSelectBone,
          onUpdateBonePos = onUpdateBonePos,
          onAutoDetectBones = onAutoDetectBones,
          onResetBones = onResetBones,
          onImportCharacter = onImportCharacter,
          onImportBackdrop = onImportBackdrop,
          onLoadStarterHero = onLoadStarterHero,
          onLoadStarterMascot = onLoadStarterMascot,
          onReprocessCutout = onReprocessCutout,
          onSelectBackdrop = onSelectBackdrop,
          onExportCutoutPng = onExportCutoutPng,
          onSetRenderDuration = onSetRenderDuration,
          onSetRenderFps = onSetRenderFps,
          onToggleIncludeBonesRender = onToggleIncludeBonesRender,
          onStartRenderVideo = onStartRenderVideo,
          onCancelRenderVideo = onCancelRenderVideo,
          onDismissRenderResult = onDismissRenderResult,
          onPlayVideo = onPlayVideo,
          onSaveVideoAs = onSaveVideoAs,
          onShareVideo = onShareVideo,
          modifier = Modifier
            .fillMaxWidth()
            .weight(0.53f),
        )
      }
    }
  }
}

@Composable
private fun RigViewportCard(
  uiState: RigUiState,
  engineReady: Boolean,
  telemetry: PreviewTelemetry,
  onAttachPreview: (FrameLayout, android.content.Context) -> Unit,
  onTogglePlay: () -> Unit,
  onToggleShowBones: () -> Unit,
  onToggleEditPinsMode: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val cfg = uiState.config

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, if (cfg.editPinsMode) ToonCyan else ToonOutline),
    modifier = modifier,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      AndroidView(
        factory = { ctx ->
          FrameLayout(ctx).also { frame -> onAttachPreview(frame, context) }
        },
        update = { frame -> onAttachPreview(frame, context) },
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(20.dp)),
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xCC0B0A14),
          border = BorderStroke(1.dp, ToonOutline),
          modifier = Modifier.weight(1f, fill = false),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (engineReady) ToonEmerald else ToonAmber),
            )
            Text(
              text = "${telemetry.liveFps} FPS • ${uiState.statusMessage}",
              color = ToonText,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(Modifier.width(8.dp))

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (cfg.editPinsMode) ToonCyan.copy(alpha = 0.22f) else Color(0xCC0B0A14),
          border = BorderStroke(1.dp, if (cfg.editPinsMode) ToonCyan else ToonOutline),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggleEditPinsMode)
            .testTag("btn_viewport_edit_pins"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.TouchApp,
              contentDescription = "Edit Pin Tulang",
              tint = if (cfg.editPinsMode) ToonCyan else ToonTextMuted,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (cfg.editPinsMode) "Bind Pose" else "Edit Pin",
              color = if (cfg.editPinsMode) ToonCyan else ToonText,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
          .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xCC0B0A14),
          border = BorderStroke(1.dp, ToonOutline),
        ) {
          Text(
            text = if (cfg.editPinsMode) "Seret pin di karakter" else "Gerak: ${cfg.motion.label}",
            color = if (cfg.editPinsMode) ToonCyan else ToonText,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(
            shape = CircleShape,
            color = Color(0xDD1C1A2E),
            border = BorderStroke(1.dp, ToonOutline),
          ) {
            IconButton(
              onClick = onToggleShowBones,
              modifier = Modifier
                .size(48.dp)
                .testTag("btn_viewport_bones"),
            ) {
              Icon(
                imageVector = if (cfg.showBones) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                contentDescription = "Tampilkan Skeleton",
                tint = if (cfg.showBones) ToonCyan else ToonTextMuted,
              )
            }
          }

          Surface(
            shape = CircleShape,
            color = ToonPrimary,
          ) {
            IconButton(
              onClick = onTogglePlay,
              modifier = Modifier
                .size(48.dp)
                .testTag("btn_viewport_play"),
            ) {
              Icon(
                imageVector = if (uiState.isPlaying && !cfg.editPinsMode) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (uiState.isPlaying) "Pause" else "Play",
                tint = Color.White,
              )
            }
          }
        }
      }

      if (uiState.isProcessingImage || !engineReady) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color(0x990B0A14)),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(color = ToonCyan, modifier = Modifier.size(32.dp))
            Text(
              text = if (!engineReady) "Memuat Engine WebGL Rig…" else uiState.statusMessage,
              color = ToonText,
              fontSize = 12.sp,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RigControlsPane(
  uiState: RigUiState,
  onSelectSection: (RigControlSection) -> Unit,
  onSelectMotion: (RigMotionPreset) -> Unit,
  onSelectExpression: (RigExpressionOverlay) -> Unit,
  onUpdateTuning: ((RigTuningParams) -> RigTuningParams) -> Unit,
  onSelectBone: (RigBoneId) -> Unit,
  onUpdateBonePos: (Float, Float) -> Unit,
  onAutoDetectBones: () -> Unit,
  onResetBones: () -> Unit,
  onImportCharacter: () -> Unit,
  onImportBackdrop: () -> Unit,
  onLoadStarterHero: () -> Unit,
  onLoadStarterMascot: () -> Unit,
  onReprocessCutout: (CutoutMode, Int) -> Unit,
  onSelectBackdrop: (RigBackdropMode) -> Unit,
  onExportCutoutPng: () -> Unit,
  onSetRenderDuration: (Int) -> Unit,
  onSetRenderFps: (Int) -> Unit,
  onToggleIncludeBonesRender: () -> Unit,
  onStartRenderVideo: () -> Unit,
  onCancelRenderVideo: () -> Unit,
  onDismissRenderResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        RigControlSection.entries.forEach { sec ->
          val active = uiState.activeSection == sec
          val isRenderTab = sec == RigControlSection.RENDER
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = when {
              active && isRenderTab -> Color(0xFF0E382B)
              active -> ToonPrimaryContainer
              else -> ToonSurfaceVariant
            },
            border = BorderStroke(
              1.dp,
              when {
                active && isRenderTab -> ToonEmerald
                active -> ToonPrimaryLight
                else -> ToonOutline
              },
            ),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectSection(sec) }
              .testTag("tab_rig_${sec.name.lowercase(Locale.ROOT)}"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
              Text(
                text = sec.label,
                color = if (active) Color.White else ToonTextMuted,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 6.dp)
          .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        when (uiState.activeSection) {
          RigControlSection.MOTION -> MotionAndExpressionSection(
            config = uiState.config,
            onSelectMotion = onSelectMotion,
            onSelectExpression = onSelectExpression,
            onUpdateTuning = onUpdateTuning,
            onQuickRenderClick = onStartRenderVideo,
          )
          RigControlSection.BONES -> BonePinEditorSection(
            config = uiState.config,
            onSelectBone = onSelectBone,
            onUpdateBonePos = onUpdateBonePos,
            onAutoDetectBones = onAutoDetectBones,
            onResetBones = onResetBones,
          )
          RigControlSection.CUTOUT -> CutoutAndBackdropSection(
            config = uiState.config,
            onImportCharacter = onImportCharacter,
            onImportBackdrop = onImportBackdrop,
            onLoadStarterHero = onLoadStarterHero,
            onLoadStarterMascot = onLoadStarterMascot,
            onReprocessCutout = onReprocessCutout,
            onSelectBackdrop = onSelectBackdrop,
            onExportCutoutPng = onExportCutoutPng,
          )
          RigControlSection.RENDER -> RenderOutputSection(
            uiState = uiState,
            onSetRenderDuration = onSetRenderDuration,
            onSetRenderFps = onSetRenderFps,
            onToggleIncludeBonesRender = onToggleIncludeBonesRender,
            onStartRenderVideo = onStartRenderVideo,
            onCancelRenderVideo = onCancelRenderVideo,
            onDismissRenderResult = onDismissRenderResult,
            onPlayVideo = onPlayVideo,
            onSaveVideoAs = onSaveVideoAs,
            onShareVideo = onShareVideo,
            onExportCutoutPng = onExportCutoutPng,
          )
        }
      }
    }
  }
}

@Composable
private fun MotionAndExpressionSection(
  config: RigCharacterConfig,
  onSelectMotion: (RigMotionPreset) -> Unit,
  onSelectExpression: (RigExpressionOverlay) -> Unit,
  onUpdateTuning: ((RigTuningParams) -> RigTuningParams) -> Unit,
  onQuickRenderClick: () -> Unit,
) {
  Text(
    text = "Pilih Gerakan Karakter",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )

  val presets = RigMotionPreset.entries
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (rowIdx in presets.indices step 3) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        for (col in 0 until 3) {
          val idx = rowIdx + col
          if (idx < presets.size) {
            val preset = presets[idx]
            RigChip(
              label = preset.label,
              selected = config.motion == preset,
              accent = ToonPrimaryLight,
              testTag = "chip_motion_${preset.id}",
              onClick = { onSelectMotion(preset) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }

  Text(
    text = "Overlay Ekspresi (Mengikuti Kepala)",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RigExpressionOverlay.entries.forEach { exp ->
      RigChip(
        label = exp.label,
        selected = config.expression == exp,
        accent = ToonCyan,
        testTag = "chip_expression_${exp.id}",
        onClick = { onSelectExpression(exp) },
      )
    }
  }

  Button(
    onClick = onQuickRenderClick,
    shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = ToonEmerald,
      contentColor = Color(0xFF062318),
    ),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .testTag("btn_quick_render_mp4"),
  ) {
    Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text("Render Video MP4 Sekarang", fontWeight = FontWeight.Bold, fontSize = 13.sp)
  }

  val t = config.tuning
  RigSliderRow(
    label = "Kecepatan Gerak",
    valueText = String.format(Locale.US, "%.2fx", t.speed),
    value = t.speed,
    range = 0.25f..2.2f,
    onValueChange = { v -> onUpdateTuning { it.copy(speed = v) } },
  )
  RigSliderRow(
    label = "Kelenturan Mesh (Skinning)",
    valueText = "${(t.meshFlexibility * 100).toInt()}%",
    value = t.meshFlexibility,
    range = 0.2f..1.4f,
    onValueChange = { v -> onUpdateTuning { it.copy(meshFlexibility = v) } },
  )
  RigSliderRow(
    label = "Napas & Goyangan Badan",
    valueText = "${(t.breathAmp * 100).toInt()}%",
    value = t.breathAmp,
    range = 0f..1.6f,
    onValueChange = { v -> onUpdateTuning { it.copy(breathAmp = v) } },
  )
  RigSliderRow(
    label = "Ayunan Tangan",
    valueText = "${(t.armAmp * 100).toInt()}%",
    value = t.armAmp,
    range = 0f..1.6f,
    onValueChange = { v -> onUpdateTuning { it.copy(armAmp = v) } },
  )
  RigSliderRow(
    label = "Langkah Kaki",
    valueText = "${(t.legAmp * 100).toInt()}%",
    value = t.legAmp,
    range = 0f..1.6f,
    onValueChange = { v -> onUpdateTuning { it.copy(legAmp = v) } },
  )
  RigSliderRow(
    label = "Anggukan Kepala",
    valueText = "${(t.headAmp * 100).toInt()}%",
    value = t.headAmp,
    range = 0f..1.6f,
    onValueChange = { v -> onUpdateTuning { it.copy(headAmp = v) } },
  )
}

@Composable
private fun BonePinEditorSection(
  config: RigCharacterConfig,
  onSelectBone: (RigBoneId) -> Unit,
  onUpdateBonePos: (Float, Float) -> Unit,
  onAutoDetectBones: () -> Unit,
  onResetBones: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color(0xFF0E3542),
    border = BorderStroke(1.dp, ToonCyan.copy(alpha = 0.45f)),
  ) {
    Text(
      text = "Sentuh & seret titik pin langsung pada karakter di atas, atau pilih sendi di bawah untuk atur X/Y presisi.",
      color = ToonText,
      fontSize = 12.sp,
      modifier = Modifier.padding(10.dp),
    )
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    FilledTonalButton(
      onClick = onAutoDetectBones,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.filledTonalButtonColors(
        containerColor = ToonPrimaryContainer,
        contentColor = ToonText,
      ),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .testTag("btn_auto_detect_bones"),
    ) {
      Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Auto Siluet", fontSize = 12.sp)
    }

    OutlinedButton(
      onClick = onResetBones,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .testTag("btn_reset_bones"),
    ) {
      Icon(Icons.Filled.Refresh, contentDescription = null, tint = ToonTextMuted, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Reset Default", color = ToonText, fontSize = 12.sp)
    }
  }

  Text(
    text = "Pilih Sendi Tulang",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RigBoneId.entries.forEach { bone ->
      RigChip(
        label = bone.label,
        selected = config.selectedBone == bone,
        accent = ToonCyan,
        testTag = "chip_bone_${bone.id}",
        onClick = { onSelectBone(bone) },
      )
    }
  }

  val activeBone = config.selectedBone
  val pt = config.bones[activeBone] ?: RigBonePoint(activeBone, activeBone.defaultU, activeBone.defaultV)

  RigSliderRow(
    label = "${activeBone.label} — Posisi X (Kiri/Kanan)",
    valueText = "${(pt.u * 100).toInt()}%",
    value = pt.u,
    range = 0.04f..0.96f,
    onValueChange = { nextU -> onUpdateBonePos(nextU, pt.v) },
  )
  RigSliderRow(
    label = "${activeBone.label} — Posisi Y (Bawah/Atas)",
    valueText = "${(pt.v * 100).toInt()}%",
    value = pt.v,
    range = 0.04f..0.96f,
    onValueChange = { nextV -> onUpdateBonePos(pt.u, nextV) },
  )
}

@Composable
private fun CutoutAndBackdropSection(
  config: RigCharacterConfig,
  onImportCharacter: () -> Unit,
  onImportBackdrop: () -> Unit,
  onLoadStarterHero: () -> Unit,
  onLoadStarterMascot: () -> Unit,
  onReprocessCutout: (CutoutMode, Int) -> Unit,
  onSelectBackdrop: (RigBackdropMode) -> Unit,
  onExportCutoutPng: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = onImportCharacter,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .testTag("btn_cutout_import_char"),
    ) {
      Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Impor Karakter", fontSize = 12.sp)
    }
    OutlinedButton(
      onClick = onImportBackdrop,
      shape = RoundedCornerShape(12.dp),
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 48.dp)
        .testTag("btn_cutout_import_bg"),
    ) {
      Icon(Icons.Filled.Image, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(6.dp))
      Text("Impor Latar", color = ToonText, fontSize = 12.sp)
    }
  }

  Text(
    text = "Mode Hapus Latar (Agar Tokoh Saja yang Gerak)",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    CutoutMode.entries.forEach { mode ->
      val selected = config.cutoutMode == mode
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ToonPrimaryContainer else ToonSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) ToonPrimaryLight else ToonOutline),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .clip(RoundedCornerShape(12.dp))
          .clickable { onReprocessCutout(mode, config.cutoutThreshold) }
          .testTag("btn_cutout_mode_${mode.id}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCut,
            contentDescription = mode.label,
            tint = if (selected) ToonCyan else ToonTextMuted,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text(mode.label, color = ToonText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(mode.subtitle, color = ToonTextMuted, fontSize = 11.sp)
          }
        }
      }
    }
  }

  if (config.cutoutMode == CutoutMode.AUTO_BORDER || config.cutoutMode == CutoutMode.CHROMA_GLOBAL) {
    RigSliderRow(
      label = "Toleransi Hapus Latar",
      valueText = "${config.cutoutThreshold}",
      value = config.cutoutThreshold.toFloat(),
      range = 12f..95f,
      onValueChange = { v -> onReprocessCutout(config.cutoutMode, v.toInt()) },
    )
  }

  OutlinedButton(
    onClick = onExportCutoutPng,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, ToonCyan.copy(alpha = 0.6f)),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .testTag("btn_export_cutout_png"),
  ) {
    Icon(Icons.Filled.Download, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text("Ekspor Gambar PNG Tanpa Latar", color = ToonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
  }

  Text(
    text = "Contoh Karakter Bawaan",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RigChip(
      label = "Hero Anime (SVG)",
      selected = config.characterName.contains("Hero", ignoreCase = true),
      accent = ToonEmerald,
      testTag = "chip_starter_hero",
      onClick = onLoadStarterHero,
      modifier = Modifier.weight(1f),
    )
    RigChip(
      label = "Maskot Serigala",
      selected = config.characterName.contains("Maskot", ignoreCase = true),
      accent = ToonEmerald,
      testTag = "chip_starter_mascot",
      onClick = onLoadStarterMascot,
      modifier = Modifier.weight(1f),
    )
  }

  Text(
    text = "Latar Panggung Rig",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RigBackdropMode.entries.forEach { bg ->
      RigChip(
        label = bg.label,
        selected = config.backdropMode == bg,
        accent = ToonAmber,
        testTag = "chip_bg_${bg.id}",
        onClick = { onSelectBackdrop(bg) },
      )
    }
  }
}

@Composable
private fun RenderOutputSection(
  uiState: RigUiState,
  onSetRenderDuration: (Int) -> Unit,
  onSetRenderFps: (Int) -> Unit,
  onToggleIncludeBonesRender: () -> Unit,
  onStartRenderVideo: () -> Unit,
  onCancelRenderVideo: () -> Unit,
  onDismissRenderResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  onExportCutoutPng: () -> Unit,
) {
  Text(
    text = "Render Animasi Rig ke Video MP4",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )

  Text(
    text = "Durasi Video",
    color = ToonTextMuted,
    fontSize = 12.sp,
  )
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    listOf(3, 5, 8, 12).forEach { sec ->
      RigChip(
        label = "${sec} dtk",
        selected = uiState.renderDurationSec == sec,
        accent = ToonCyan,
        testTag = "chip_dur_${sec}",
        onClick = { onSetRenderDuration(sec) },
        modifier = Modifier.weight(1f),
      )
    }
  }

  Text(
    text = "Frame Rate (FPS)",
    color = ToonTextMuted,
    fontSize = 12.sp,
  )
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    listOf(24, 30, 60).forEach { fps ->
      RigChip(
        label = "$fps FPS",
        selected = uiState.renderFps == fps,
        accent = ToonPrimaryLight,
        testTag = "chip_fps_${fps}",
        onClick = { onSetRenderFps(fps) },
        modifier = Modifier.weight(1f),
      )
    }
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text("Tampilkan Garis Tulang di Video", color = ToonText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
      Text("Aktifkan jika ingin merekam pin skeleton untuk evaluasi rig", color = ToonTextMuted, fontSize = 11.sp)
    }
    Switch(
      checked = uiState.includeBonesInRender,
      onCheckedChange = { onToggleIncludeBonesRender() },
      colors = SwitchDefaults.colors(checkedThumbColor = ToonCyan, checkedTrackColor = ToonPrimaryContainer),
      modifier = Modifier.testTag("switch_include_bones_render"),
    )
  }

  when (val rs = uiState.renderState) {
    is RigRenderState.Idle -> {
      Button(
        onClick = onStartRenderVideo,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = ToonEmerald,
          contentColor = Color(0xFF062318),
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 50.dp)
          .testTag("btn_start_rig_render"),
      ) {
        Icon(Icons.Filled.Movie, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
          text = "Render MP4 (${uiState.config.motion.label} • ${uiState.renderDurationSec} dtk)",
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
        )
      }
    }

    is RigRenderState.Rendering -> {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ToonSurfaceElevated,
        border = BorderStroke(1.dp, ToonCyan),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(rs.status, color = ToonText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
          LinearProgressIndicator(
            progress = { rs.progress },
            color = ToonCyan,
            trackColor = ToonSurface,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedButton(
            onClick = onCancelRenderVideo,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("btn_cancel_rig_render"),
          ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = ToonError)
            Spacer(Modifier.width(6.dp))
            Text("Batalkan Render", color = ToonError)
          }
        }
      }
    }

    is RigRenderState.Finalizing -> {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = ToonSurfaceElevated,
        border = BorderStroke(1.dp, ToonPrimaryLight),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(color = ToonCyan, modifier = Modifier.size(24.dp))
          Text(rs.status, color = ToonText, fontSize = 13.sp)
        }
      }
    }

    is RigRenderState.Completed -> {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0E382B),
        border = BorderStroke(1.dp, ToonEmerald),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ToonEmerald)
            Column(modifier = Modifier.weight(1f)) {
              Text("Render Video Selesai!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(
                text = "${rs.fileName} (${rs.sizeBytes / 1024} KB) • ${rs.locationLabel}",
                color = ToonTextMuted,
                fontSize = 11.sp,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onPlayVideo(rs.uri) },
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = ToonEmerald, contentColor = Color(0xFF062318)),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_play_rendered_video"),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Putar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = { onSaveVideoAs(rs.uri, rs.fileName) },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, ToonEmerald),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_save_rendered_video"),
            ) {
              Icon(Icons.Filled.Save, contentDescription = null, tint = ToonEmerald, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Simpan", color = ToonText, fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = { onShareVideo(rs.uri, rs.fileName) },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, ToonCyan),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_share_rendered_video"),
            ) {
              Icon(Icons.Filled.Share, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Bagikan", color = ToonText, fontSize = 12.sp)
            }
          }

          OutlinedButton(
            onClick = onDismissRenderResult,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("btn_render_again"),
          ) {
            Text("Render Ulang dengan Gerakan Lain", color = ToonText, fontSize = 12.sp)
          }
        }
      }
    }

    is RigRenderState.Error -> {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF47181E),
        border = BorderStroke(1.dp, ToonError),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text("Gagal Render: ${rs.message}", color = Color.White, fontSize = 12.sp)
          Button(
            onClick = onStartRenderVideo,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Text("Coba Render Lagi")
          }
        }
      }
    }
  }

  OutlinedButton(
    onClick = onExportCutoutPng,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .testTag("btn_render_export_png"),
  ) {
    Icon(Icons.Filled.Download, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text("Ekspor Gambar Karakter (PNG Tanpa Latar)", color = ToonText, fontSize = 12.sp)
  }
}

@Composable
private fun RigChip(
  label: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) accent.copy(alpha = 0.24f) else ToonSurfaceElevated,
    border = BorderStroke(1.dp, if (selected) accent else ToonOutline),
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        color = if (selected) Color.White else ToonTextMuted,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RigSliderRow(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onValueChange: (Float) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, color = ToonTextMuted, fontSize = 12.sp)
      Text(valueText, color = ToonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = ToonCyan,
        activeTrackColor = ToonPrimaryLight,
        inactiveTrackColor = ToonSurfaceElevated,
      ),
    )
  }
}
