package com.example.ui

import android.content.Context
import android.net.Uri
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.render.AnimationSourceType
import com.example.render.BatchSizeOption
import com.example.render.FpsOption
import com.example.render.LottieBgOption
import com.example.render.RenderMode
import com.example.render.RenderPhase
import com.example.render.SavedScript
import com.example.render.SsaaOption
import com.example.render.VideoResolution
import java.util.Locale

@Composable
fun StudioScreen(
  uiState: StudioUiState,
  engineReady: Boolean,
  sceneStatus: String,
  sceneHasError: Boolean,
  renderPhase: RenderPhase,
  previewTimeSec: Float,
  onAttachPreview: (FrameLayout, Context) -> Unit,
  onSeekPreview: (Float) -> Unit,
  onCodeChange: (String) -> Unit,
  onRunScene: () -> Unit,
  onTogglePreview: () -> Unit,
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
  onPickAudio: () -> Unit,
  onOpenTtsTab: () -> Unit,
  onClearAudio: () -> Unit,
  onMatchDurationToAudio: () -> Unit,
  onAudioLoopChanged: (Boolean) -> Unit,
  onAudioFadeChanged: (Boolean) -> Unit,
  onSyncPreviewAudioChanged: (Boolean) -> Unit,
  onStartRender: () -> Unit,
  onCancelRender: () -> Unit,
  onDismissResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isRendering = renderPhase is RenderPhase.Preparing ||
    renderPhase is RenderPhase.RenderingFrames ||
    renderPhase is RenderPhase.MuxingAudio ||
    renderPhase is RenderPhase.SavingOutput

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isWide = maxWidth >= 840.dp
    if (isWide) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Column(
          modifier = Modifier
            .weight(1.05f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ViewportCard(
            uiState = uiState,
            engineReady = engineReady,
            sceneStatus = sceneStatus,
            sceneHasError = sceneHasError,
            isRendering = isRendering,
            previewTimeSec = previewTimeSec,
            onAttachPreview = onAttachPreview,
            onSeekPreview = onSeekPreview,
            onRunScene = onRunScene,
            onTogglePreview = onTogglePreview,
          )
          UnifiedRenderSection(
            uiState = uiState,
            renderPhase = renderPhase,
            isRendering = isRendering,
            onStartRender = onStartRender,
            onCancelRender = onCancelRender,
            onDismissResult = onDismissResult,
            onPlayVideo = onPlayVideo,
            onShareVideo = onShareVideo,
            onSaveVideoAs = onSaveVideoAs,
          )
        }
        Column(
          modifier = Modifier
            .weight(0.95f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AnimationSectionCard(
            uiState = uiState,
            isRendering = isRendering,
            onCodeChange = onCodeChange,
            onRunScene = onRunScene,
            onImportGodot = onImportGodot,
            onImportScript = onImportScript,
            onImportLottie = onImportLottie,
            onSelectSourceType = onSelectSourceType,
            onSelectLottieBg = onSelectLottieBg,
            onMatchDurationToLottie = onMatchDurationToLottie,
            onExportScript = onExportScript,
            onResetDefault = onResetDefault,
            onSaveToLibrary = onSaveToLibrary,
            onLoadFromLibrary = onLoadFromLibrary,
            onDeleteFromLibrary = onDeleteFromLibrary,
            onSelectResolution = onSelectResolution,
            onSelectFps = onSelectFps,
            onSelectSsaa = onSelectSsaa,
            onDurationChanged = onDurationChanged,
            onDurationCommit = onDurationCommit,
            onSelectMode = onSelectMode,
            onSelectBatchSize = onSelectBatchSize,
          )
          AudioBundleCard(
            uiState = uiState,
            isRendering = isRendering,
            onPickAudio = onPickAudio,
            onOpenTtsTab = onOpenTtsTab,
            onClearAudio = onClearAudio,
            onMatchDuration = onMatchDurationToAudio,
            onLoopChanged = onAudioLoopChanged,
            onFadeChanged = onAudioFadeChanged,
            onSyncPreviewChanged = onSyncPreviewAudioChanged,
          )
        }
      }
    } else {
      // Mobile flow: Viewport -> Bagian Animasi -> Bagian Import Audio -> Tombol Render Gabungan di bawah
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ViewportCard(
          uiState = uiState,
          engineReady = engineReady,
          sceneStatus = sceneStatus,
          sceneHasError = sceneHasError,
          isRendering = isRendering,
          previewTimeSec = previewTimeSec,
          onAttachPreview = onAttachPreview,
          onSeekPreview = onSeekPreview,
          onRunScene = onRunScene,
          onTogglePreview = onTogglePreview,
        )
        AnimationSectionCard(
          uiState = uiState,
          isRendering = isRendering,
          onCodeChange = onCodeChange,
          onRunScene = onRunScene,
          onImportGodot = onImportGodot,
          onImportScript = onImportScript,
          onImportLottie = onImportLottie,
          onSelectSourceType = onSelectSourceType,
          onSelectLottieBg = onSelectLottieBg,
          onMatchDurationToLottie = onMatchDurationToLottie,
          onExportScript = onExportScript,
          onResetDefault = onResetDefault,
          onSaveToLibrary = onSaveToLibrary,
          onLoadFromLibrary = onLoadFromLibrary,
          onDeleteFromLibrary = onDeleteFromLibrary,
          onSelectResolution = onSelectResolution,
          onSelectFps = onSelectFps,
          onSelectSsaa = onSelectSsaa,
          onDurationChanged = onDurationChanged,
          onDurationCommit = onDurationCommit,
          onSelectMode = onSelectMode,
          onSelectBatchSize = onSelectBatchSize,
        )
        AudioBundleCard(
          uiState = uiState,
          isRendering = isRendering,
          onPickAudio = onPickAudio,
          onOpenTtsTab = onOpenTtsTab,
          onClearAudio = onClearAudio,
          onMatchDuration = onMatchDurationToAudio,
          onLoopChanged = onAudioLoopChanged,
          onFadeChanged = onAudioFadeChanged,
          onSyncPreviewChanged = onSyncPreviewAudioChanged,
        )
        UnifiedRenderSection(
          uiState = uiState,
          renderPhase = renderPhase,
          isRendering = isRendering,
          onStartRender = onStartRender,
          onCancelRender = onCancelRender,
          onDismissResult = onDismissResult,
          onPlayVideo = onPlayVideo,
          onShareVideo = onShareVideo,
          onSaveVideoAs = onSaveVideoAs,
        )
        Spacer(Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun ViewportCard(
  uiState: StudioUiState,
  engineReady: Boolean,
  sceneStatus: String,
  sceneHasError: Boolean,
  isRendering: Boolean,
  previewTimeSec: Float,
  onAttachPreview: (FrameLayout, Context) -> Unit,
  onSeekPreview: (Float) -> Unit,
  onRunScene: () -> Unit,
  onTogglePreview: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
            Text(
              text = "${uiState.resolution.shortLabel} • ${uiState.fpsOption.fps} FPS",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          if (uiState.audioConfig.uri != null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(8.dp)) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.GraphicEq,
                  contentDescription = null,
                  modifier = Modifier.size(13.dp),
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "+ Audio",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
        }
        Text(
          text = if (engineReady) "Offline Siap" else "Memuat…",
          style = MaterialTheme.typography.labelSmall,
          color = if (engineReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      val aspect = if (uiState.resolution.isLandscape) 16f / 9f else 9f / 16f
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 190.dp, max = if (uiState.resolution.isLandscape) 260.dp else 320.dp)
          .clip(RoundedCornerShape(12.dp))
          .clipToBounds()
          .background(Color(0xFF0D0F0E)),
        contentAlignment = Alignment.Center,
      ) {
        AndroidView(
          factory = { ctx ->
            FrameLayout(ctx).also { frame -> onAttachPreview(frame, ctx) }
          },
          modifier = Modifier.then(
            if (uiState.resolution.isLandscape) {
              Modifier.fillMaxWidth().aspectRatio(aspect)
            } else {
              Modifier.height(300.dp).aspectRatio(aspect)
            }
          ),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Slider(
          value = previewTimeSec.coerceIn(0f, uiState.durationSec.toFloat()),
          onValueChange = { onSeekPreview(it) },
          valueRange = 0f..uiState.durationSec.toFloat().coerceAtLeast(1f),
          enabled = engineReady && !isRendering && !sceneHasError,
          modifier = Modifier.weight(1f).testTag("preview_seek_slider"),
        )
        Text(
          text = String.format(Locale.US, "%.1fs / %ds", previewTimeSec, uiState.durationSec),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
          onClick = onRunScene,
          enabled = engineReady && !isRendering,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("run_scene_button"),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Jalankan")
        }
        FilledTonalButton(
          onClick = onTogglePreview,
          enabled = engineReady && !isRendering && !sceneHasError,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("toggle_preview_button"),
        ) {
          Icon(
            imageVector = if (uiState.isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(if (uiState.isPreviewPlaying) "Henti" else "Pratinjau")
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
          imageVector = if (sceneHasError) Icons.Outlined.ErrorOutline else Icons.Default.CheckCircle,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = if (sceneHasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
        Text(
          text = sceneStatus,
          style = MaterialTheme.typography.bodySmall,
          color = if (sceneHasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun AudioBundleCard(
  uiState: StudioUiState,
  isRendering: Boolean,
  onPickAudio: () -> Unit,
  onOpenTtsTab: () -> Unit,
  onClearAudio: () -> Unit,
  onMatchDuration: () -> Unit,
  onLoopChanged: (Boolean) -> Unit,
  onFadeChanged: (Boolean) -> Unit,
  onSyncPreviewChanged: (Boolean) -> Unit,
) {
  val audio = uiState.audioConfig
  val durationFormatted = remember(audio.durationMs) {
    if (audio.durationMs <= 0L) "Durasi tidak diketahui"
    else {
      val totalSec = audio.durationMs / 1000
      String.format(Locale.US, "%02d:%02d (%d dtk)", totalSec / 60, totalSec % 60, totalSec)
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Column {
            Text("Bagian Audio & Sulih Suara", style = MaterialTheme.typography.titleMedium)
            Text(
              "Impor file audio atau buat dialog langsung di tab Suara TTS",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        if (audio.isTtsGenerated && audio.uri != null) {
          Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
            Text(
              text = "TTS Offline",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      if (audio.uri == null) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onPickAudio,
            enabled = !isRendering,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pick_audio_button"),
          ) {
            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Impor Audio", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          FilledTonalButton(
            onClick = onOpenTtsTab,
            enabled = !isRendering,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_tts_tab_shortcut_button"),
          ) {
            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Buat Suara TTS", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      } else {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(audio.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(durationFormatted, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClearAudio, enabled = !isRendering) {
              Icon(Icons.Default.Close, contentDescription = "Hapus audio")
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onPickAudio,
            enabled = !isRendering,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) { Text("Ganti File") }
          OutlinedButton(
            onClick = onOpenTtsTab,
            enabled = !isRendering,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_tts_shortcut_button"),
          ) { Text("Studio TTS") }
          if (audio.durationMs > 0L) {
            FilledTonalButton(
              onClick = onMatchDuration,
              enabled = !isRendering,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("match_audio_duration_button"),
            ) { Text("Pas Durasi") }
          }
        }

        AnimatedVisibility(visible = true) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ToggleRow("Ulangi audio jika lebih pendek", audio.loopIfShorter, !isRendering, onLoopChanged)
            ToggleRow("Fade-out lembut di akhir (1.5 dtk)", audio.fadeOutEnd, !isRendering, onFadeChanged)
            ToggleRow("Putar audio saat Pratinjau", audio.syncPreviewAudio, !isRendering, onSyncPreviewChanged)
          }
        }
      }
    }
  }
}

@Composable
private fun ToggleRow(
  label: String,
  checked: Boolean,
  enabled: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(end = 8.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedRenderSection(
  uiState: StudioUiState,
  renderPhase: RenderPhase,
  isRendering: Boolean,
  onStartRender: () -> Unit,
  onCancelRender: () -> Unit,
  onDismissResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
) {
  val hasAudio = uiState.audioConfig.uri != null

  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isRendering) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
      else MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Render Hasil Akhir", style = MaterialTheme.typography.titleMedium)

      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
          val srcName = when (uiState.sourceType) {
            AnimationSourceType.GODOT_2D -> "Godot 4"
            AnimationSourceType.LOTTIE -> "Lottie"
            AnimationSourceType.THREEJS -> "Three.js"
          }
          Text(
            text = "$srcName: ${uiState.resolution.shortLabel} • ${uiState.fpsOption.fps} FPS • ${uiState.durationSec} dtk",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Surface(
          color = if (hasAudio) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = if (hasAudio) "Audio: ${uiState.audioConfig.displayName}" else "Audio: Tidak ada (Video saja)",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      if (!isRendering) {
        Button(
          onClick = onStartRender,
          modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("start_render_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(Icons.Default.Movie, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (hasAudio) "Render Video (Animasi + Audio MP4)" else "Render Video (Animasi MP4)",
            style = MaterialTheme.typography.labelLarge,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Icon(
            imageVector = Icons.Outlined.Nightlight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.tertiary,
          )
          Text(
            text = "Render otomatis menggabungkan animasi & suara (jika ada) dan tetap berjalan saat layar padam.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      when (renderPhase) {
        is RenderPhase.Preparing -> {
          Text(renderPhase.message, style = MaterialTheme.typography.titleSmall)
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          OutlinedButton(
            onClick = onCancelRender,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cancel_render_button"),
          ) { Text("Batalkan Render") }
        }
        is RenderPhase.RenderingFrames -> {
          val pct = (renderPhase.progress * 100).toInt()
          val etaText = if (renderPhase.etaSeconds >= 0) "Sisa ~${renderPhase.etaSeconds} dtk" else "Menghitung ETA…"
          val batchPrefix = if (renderPhase.totalBatches > 1) {
            "Batch ${renderPhase.currentBatch}/${renderPhase.totalBatches} • "
          } else {
            ""
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${batchPrefix}Merender ($pct%)", style = MaterialTheme.typography.titleSmall)
            Text("${renderPhase.currentFrame}/${renderPhase.totalFrames}", style = MaterialTheme.typography.labelSmall)
          }
          LinearProgressIndicator(
            progress = { renderPhase.progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
          Text(
            text = "$etaText • Layar boleh dimatikan, progres tampil di notifikasi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = onCancelRender,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cancel_render_button"),
          ) { Text("Batalkan Render") }
        }
        is RenderPhase.MuxingAudio -> {
          Text(renderPhase.message, style = MaterialTheme.typography.titleSmall)
          LinearProgressIndicator(
            progress = { renderPhase.progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
          )
        }
        is RenderPhase.SavingOutput -> {
          Text(renderPhase.message, style = MaterialTheme.typography.titleSmall)
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        is RenderPhase.Completed -> {
          val sizeMb = String.format(Locale.US, "%.1f MB", renderPhase.fileSizeBytes / 1_000_000.0)
          HorizontalDivider()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
              Column {
                Text("Render Selesai ($sizeMb)", style = MaterialTheme.typography.titleSmall)
                Text(
                  text = if (renderPhase.hasAudio) "Video + Audio tergabung • ${renderPhase.locationLabel}"
                  else renderPhase.locationLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            IconButton(onClick = onDismissResult) {
              Icon(Icons.Default.Close, contentDescription = "Tutup ringkasan")
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
              onClick = { onPlayVideo(renderPhase.outputUri) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("play_output_button"),
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Putar")
            }
            FilledTonalButton(
              onClick = { onShareVideo(renderPhase.outputUri, renderPhase.fileName) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("share_output_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Bagikan")
            }
            OutlinedButton(
              onClick = { onSaveVideoAs(renderPhase.outputUri, renderPhase.fileName) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("save_output_as_button"),
              contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
              Icon(Icons.Outlined.Download, contentDescription = "Simpan salinan", modifier = Modifier.size(18.dp))
            }
          }
        }
        is RenderPhase.Error -> {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = renderPhase.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = onDismissResult) { Text("Tutup") }
            }
          }
        }
        is RenderPhase.Cancelled -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Render dibatalkan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onDismissResult) { Text("OK") }
          }
        }
        RenderPhase.Idle -> Unit
      }
    }
  }
}
