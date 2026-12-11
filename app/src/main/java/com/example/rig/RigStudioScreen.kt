package com.example.rig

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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
        .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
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
            .background(
              Brush.linearGradient(listOf(ToonPrimary, ToonCyan)),
            ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AccessibilityNew,
            contentDescription = "2D Rig Studio",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
        Column {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "Rig Studio 2D",
              color = ToonText,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color(0xFF0E382B),
              border = BorderStroke(1.dp, ToonEmerald.copy(alpha = 0.5f)),
            ) {
              Text(
                text = "MESH LBS",
                color = ToonEmerald,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = "Fokus Animasi Tulang & Cutout",
            color = ToonTextMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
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
              text = if (showBones) "Tulang" else "Sembunyi",
              color = if (showBones) ToonText else ToonTextMuted,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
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
          Spacer(Modifier.width(6.dp))
          Text(
            text = "Impor",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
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
            .weight(1.15f)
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
            .weight(0.50f),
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
          modifier = Modifier
            .fillMaxWidth()
            .weight(0.50f),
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
          FrameLayout(ctx).also { frame ->
            onAttachPreview(frame, context)
          }
        },
        update = { frame ->
          onAttachPreview(frame, context)
        },
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(20.dp)),
      )

      // Top overlay HUD (Status + FPS)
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
              modifier = Modifier.width(195.dp),
            )
          }
        }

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
            )
          }
        }
      }

      // Bottom transport bar inside viewport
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
            text = if (cfg.editPinsMode) {
              "Seret pin langsung di karakter"
            } else {
              "Gerak: ${cfg.motion.label}"
            },
            color = if (cfg.editPinsMode) ToonCyan else ToonTextMuted,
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
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Section tabs
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        RigControlSection.entries.forEach { sec ->
          val active = uiState.activeSection == sec
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (active) ToonPrimaryContainer else ToonSurfaceVariant,
            border = BorderStroke(1.dp, if (active) ToonPrimaryLight else ToonOutline),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectSection(sec) }
              .testTag("tab_rig_${sec.name.lowercase(Locale.ROOT)}"),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
              Text(
                text = sec.label,
                color = if (active) Color.White else ToonTextMuted,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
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
) {
  Text(
    text = "Preset Gerak Tulang",
    color = ToonText,
    style = MaterialTheme.typography.titleSmall,
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RigMotionPreset.entries.forEach { preset ->
      RigChip(
        label = preset.label,
        selected = config.motion == preset,
        accent = ToonPrimaryLight,
        testTag = "chip_motion_${preset.id}",
        onClick = { onSelectMotion(preset) },
      )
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
    label = "Amplitudo Napas & Badan",
    valueText = "${(t.breathAmp * 100).toInt()}%",
    value = t.breathAmp,
    range = 0f..1.5f,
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
      text = "Sentuh dan seret titik pin langsung pada gambar di viewport, atau pilih sendi di bawah untuk atur posisi X/Y presisi.",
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
    )
    RigChip(
      label = "Maskot Serigala (Cutout)",
      selected = config.characterName.contains("Maskot", ignoreCase = true),
      accent = ToonEmerald,
      testTag = "chip_starter_mascot",
      onClick = onLoadStarterMascot,
    )
  }

  Text(
    text = "Mode Potong Latar Karakter",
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

  if (config.cutoutMode == CutoutMode.AUTO_BORDER) {
    RigSliderRow(
      label = "Toleransi Hapus Latar",
      valueText = "${config.cutoutThreshold}",
      value = config.cutoutThreshold.toFloat(),
      range = 12f..95f,
      onValueChange = { v -> onReprocessCutout(CutoutMode.AUTO_BORDER, v.toInt()) },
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
private fun RigChip(
  label: String,
  selected: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = if (selected) accent.copy(alpha = 0.22f) else ToonSurfaceElevated,
    border = BorderStroke(1.dp, if (selected) accent else ToonOutline),
    modifier = Modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        color = if (selected) Color.White else ToonTextMuted,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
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
