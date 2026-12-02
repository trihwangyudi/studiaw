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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.render.FpsOption
import com.example.render.RenderMode
import com.example.render.RenderPhase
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
  onAttachPreview: (FrameLayout, Context) -> Unit,
  onRunScene: () -> Unit,
  onTogglePreview: () -> Unit,
  onSelectResolution: (VideoResolution) -> Unit,
  onSelectFps: (FpsOption) -> Unit,
  onSelectSsaa: (SsaaOption) -> Unit,
  onDurationChanged: (String) -> Unit,
  onDurationCommit: () -> Unit,
  onSelectMode: (RenderMode) -> Unit,
  onPickAudio: () -> Unit,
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
            .weight(1.1f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ViewportCard(
            uiState = uiState,
            engineReady = engineReady,
            sceneStatus = sceneStatus,
            sceneHasError = sceneHasError,
            isRendering = isRendering,
            onAttachPreview = onAttachPreview,
            onRunScene = onRunScene,
            onTogglePreview = onTogglePreview,
          )
          RenderStatusSection(
            renderPhase = renderPhase,
            isRendering = isRendering,
            hasAudio = uiState.audioConfig.uri != null,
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
            .weight(0.9f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          AudioBundleCard(
            uiState = uiState,
            isRendering = isRendering,
            onPickAudio = onPickAudio,
            onClearAudio = onClearAudio,
            onMatchDuration = onMatchDurationToAudio,
            onLoopChanged = onAudioLoopChanged,
            onFadeChanged = onAudioFadeChanged,
            onSyncPreviewChanged = onSyncPreviewAudioChanged,
          )
          RenderSettingsCard(
            uiState = uiState,
            isRendering = isRendering,
            onSelectResolution = onSelectResolution,
            onSelectFps = onSelectFps,
            onSelectSsaa = onSelectSsaa,
            onDurationChanged = onDurationChanged,
            onDurationCommit = onDurationCommit,
            onSelectMode = onSelectMode,
          )
        }
      }
    } else {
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
          onAttachPreview = onAttachPreview,
          onRunScene = onRunScene,
          onTogglePreview = onTogglePreview,
        )
        RenderStatusSection(
          renderPhase = renderPhase,
          isRendering = isRendering,
          hasAudio = uiState.audioConfig.uri != null,
          onStartRender = onStartRender,
          onCancelRender = onCancelRender,
          onDismissResult = onDismissResult,
          onPlayVideo = onPlayVideo,
          onShareVideo = onShareVideo,
          onSaveVideoAs = onSaveVideoAs,
        )
        AudioBundleCard(
          uiState = uiState,
          isRendering = isRendering,
          onPickAudio = onPickAudio,
          onClearAudio = onClearAudio,
          onMatchDuration = onMatchDurationToAudio,
          onLoopChanged = onAudioLoopChanged,
          onFadeChanged = onAudioFadeChanged,
          onSyncPreviewChanged = onSyncPreviewAudioChanged,
        )
        RenderSettingsCard(
          uiState = uiState,
          isRendering = isRendering,
          onSelectResolution = onSelectResolution,
          onSelectFps = onSelectFps,
          onSelectSsaa = onSelectSsaa,
          onDurationChanged = onDurationChanged,
          onDurationCommit = onDurationCommit,
          onSelectMode = onSelectMode,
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
  onAttachPreview: (FrameLayout, Context) -> Unit,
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
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "${uiState.resolution.shortLabel} • ${uiState.fpsOption.fps} FPS",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          if (uiState.audioConfig.uri != null) {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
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
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF0D0F0E)),
        contentAlignment = Alignment.Center,
      ) {
        AndroidView(
          factory = { ctx ->
            FrameLayout(ctx).also { frame ->
              onAttachPreview(frame, ctx)
            }
          },
          modifier = Modifier
            .then(
              if (uiState.resolution.isLandscape) {
                Modifier.fillMaxWidth().aspectRatio(aspect)
              } else {
                Modifier.height(310.dp).aspectRatio(aspect)
              }
            ),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onRunScene,
          enabled = engineReady && !isRendering,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("run_scene_button"),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Jalankan")
        }

        FilledTonalButton(
          onClick = onTogglePreview,
          enabled = engineReady && !isRendering && !sceneHasError,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("toggle_preview_button"),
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

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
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
private fun RenderStatusSection(
  renderPhase: RenderPhase,
  isRendering: Boolean,
  hasAudio: Boolean,
  onStartRender: () -> Unit,
  onCancelRender: () -> Unit,
  onDismissResult: () -> Unit,
  onPlayVideo: (Uri) -> Unit,
  onShareVideo: (Uri, String) -> Unit,
  onSaveVideoAs: (Uri, String) -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isRendering) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
      else MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (!isRendering) {
        Button(
          onClick = onStartRender,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("start_render_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(Icons.Default.Movie, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (hasAudio) "Render & Gabungkan Audio (MP4)" else "Render Video MP4",
            style = MaterialTheme.typography.labelLarge,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Nightlight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.tertiary,
          )
          Text(
            text = "Didukung Foreground Service & Virtual Display: render tetap berjalan meski layar padam.",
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
          ) {
            Text("Batalkan Render")
          }
        }
        is RenderPhase.RenderingFrames -> {
          val pct = (renderPhase.progress * 100).toInt()
          val etaText = if (renderPhase.etaSeconds >= 0) "Sisa ~${renderPhase.etaSeconds} dtk" else "Menghitung ETA…"
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Merender Frame ($pct%)", style = MaterialTheme.typography.titleSmall)
            Text(
              "${renderPhase.currentFrame}/${renderPhase.totalFrames}",
              style = MaterialTheme.typography.labelSmall,
            )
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
          ) {
            Text("Batalkan Render")
          }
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
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
          ) {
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
              TextButton(onClick = onDismissResult) {
                Text("Tutup")
              }
            }
          }
        }
        is RenderPhase.Cancelled -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              "Render dibatalkan.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onDismissResult) { Text("OK") }
          }
        }
        RenderPhase.Idle -> Unit
      }
    }
  }
}

@Composable
private fun AudioBundleCard(
  uiState: StudioUiState,
  isRendering: Boolean,
  onPickAudio: () -> Unit,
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
      val m = totalSec / 60
      val s = totalSec % 60
      String.format(Locale.US, "%02d:%02d (%d dtk)", m, s, totalSec)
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Column {
            Text("Audio Bundling (1x Render)", style = MaterialTheme.typography.titleMedium)
            Text(
              "Gabungkan MP3, M4A, WAV, OGG langsung ke MP4",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (audio.uri == null) {
        OutlinedButton(
          onClick = onPickAudio,
          enabled = !isRendering,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_audio_button"),
        ) {
          Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Impor File Audio")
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
              Text(
                text = audio.displayName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = durationFormatted,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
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
          ) {
            Text("Ganti Audio")
          }
          if (audio.durationMs > 0L) {
            FilledTonalButton(
              onClick = onMatchDuration,
              enabled = !isRendering,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("match_audio_duration_button"),
            ) {
              Text("Samakan Durasi")
            }
          }
        }

        AnimatedVisibility(visible = true) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ToggleRow("Ulangi audio jika lebih pendek dari video", audio.loopIfShorter, !isRendering, onLoopChanged)
            ToggleRow("Fade-out lembut di akhir video (1.5 dtk)", audio.fadeOutEnd, !isRendering, onFadeChanged)
            ToggleRow("Putar audio saat Pratinjau adegan", audio.syncPreviewAudio, !isRendering, onSyncPreviewChanged)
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
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenderSettingsCard(
  uiState: StudioUiState,
  isRendering: Boolean,
  onSelectResolution: (VideoResolution) -> Unit,
  onSelectFps: (FpsOption) -> Unit,
  onSelectSsaa: (SsaaOption) -> Unit,
  onDurationChanged: (String) -> Unit,
  onDurationCommit: () -> Unit,
  onSelectMode: (RenderMode) -> Unit,
) {
  val focusManager = LocalFocusManager.current
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text("Pengaturan Render", style = MaterialTheme.typography.titleMedium)
      }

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
    }
  }
}
