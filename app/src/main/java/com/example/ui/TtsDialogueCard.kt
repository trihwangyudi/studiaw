package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.tts.DialogueLine
import com.example.tts.EqPreset
import com.example.tts.VoiceCharacterPreset
import java.util.Locale

private val PAUSE_OPTIONS_MS = listOf(0, 250, 450, 800)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsDialogueCard(
  index: Int,
  totalCount: Int,
  line: DialogueLine,
  isBusy: Boolean,
  onSelectPreset: (VoiceCharacterPreset) -> Unit,
  onUpdateLine: ((DialogueLine) -> DialogueLine) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  var showEffects by rememberSaveable(line.id) { mutableStateOf(false) }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth().testTag("tts_line_card_$index"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Top bar: index badge + editable speaker name + reorder / delete controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(10.dp),
        ) {
          Text(
            text = "#${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
        OutlinedTextField(
          value = line.speakerName,
          onValueChange = { v -> onUpdateLine { it.copy(speakerName = v.take(28)) } },
          enabled = !isBusy,
          singleLine = true,
          label = { Text("Nama Tokoh") },
          modifier = Modifier.weight(1f).testTag("tts_speaker_input_$index"),
        )
        IconButton(
          onClick = onMoveUp,
          enabled = !isBusy && index > 0,
          modifier = Modifier.testTag("tts_move_up_$index"),
        ) {
          Icon(Icons.Default.ArrowUpward, contentDescription = "Naikkan baris ${index + 1}")
        }
        IconButton(
          onClick = onMoveDown,
          enabled = !isBusy && index < totalCount - 1,
          modifier = Modifier.testTag("tts_move_down_$index"),
        ) {
          Icon(Icons.Default.ArrowDownward, contentDescription = "Turunkan baris ${index + 1}")
        }
        IconButton(
          onClick = onDelete,
          enabled = !isBusy && totalCount > 1,
          modifier = Modifier.testTag("tts_delete_line_$index"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "Hapus baris ${index + 1}",
            tint = if (totalCount > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
          )
        }
      }

      // Character preset chips
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Karakter & Gaya Suara",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          VoiceCharacterPreset.entries.forEach { preset ->
            FilterChip(
              selected = line.preset == preset,
              onClick = { onSelectPreset(preset) },
              enabled = !isBusy,
              label = { Text(preset.label) },
              modifier = Modifier.testTag("tts_preset_${index}_${preset.name}"),
            )
          }
        }
      }

      // Dialogue spoken text input
      OutlinedTextField(
        value = line.text,
        onValueChange = { v -> onUpdateLine { it.copy(text = v) } },
        enabled = !isBusy,
        minLines = 2,
        maxLines = 5,
        label = { Text("Teks Ucapan") },
        placeholder = { Text("Ketik kalimat yang diucapkan tokoh ini…") },
        modifier = Modifier.fillMaxWidth().testTag("tts_text_input_$index"),
      )

      // Pause & breath quick controls
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PAUSE_OPTIONS_MS.forEach { ms ->
          val label = if (ms == 0) "Tanpa Jeda" else String.format(Locale.US, "Jeda %.2fd", ms / 1000f)
          FilterChip(
            selected = line.pauseAfterMs == ms,
            onClick = { onUpdateLine { it.copy(pauseAfterMs = ms) } },
            enabled = !isBusy,
            label = { Text(label) },
          )
        }
        FilterChip(
          selected = line.includeBreath,
          onClick = { onUpdateLine { it.copy(includeBreath = !it.includeBreath) } },
          enabled = !isBusy && line.pauseAfterMs >= 180,
          leadingIcon = {
            Icon(Icons.Outlined.Air, contentDescription = null, modifier = Modifier.size(16.dp))
          },
          label = { Text("Sisip Napas") },
          modifier = Modifier.testTag("tts_breath_chip_$index"),
        )
      }

      // Expandable Fine-Tune DSP & Prosody section
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
          .fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .clickable { showEffects = !showEffects }
          .testTag("tts_toggle_effects_$index"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
            Column {
              Text("Ekspresi & Efek Audio", style = MaterialTheme.typography.labelLarge)
              Text(
                String.format(
                  Locale.US,
                  "Cepat %.2fx • Pitch %.2fx • Reverb %d%% • %s",
                  line.speed,
                  line.pitchFactor,
                  (line.reverbAmount * 100).toInt(),
                  line.eqPreset.label,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Icon(
            imageVector = if (showEffects) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (showEffects) "Tutup efek audio" else "Buka efek audio",
          )
        }
      }

      AnimatedVisibility(visible = showEffects) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          HorizontalDivider()
          LabeledSlider(
            title = "Kecepatan Bicara",
            valueLabel = String.format(Locale.US, "%.2fx", line.speed),
            value = line.speed,
            range = 0.65f..1.55f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(speed = v) } },
          )
          LabeledSlider(
            title = "Pitch Karakter (WSOLA)",
            valueLabel = String.format(Locale.US, "%.2fx", line.pitchFactor),
            value = line.pitchFactor,
            range = 0.72f..1.40f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(pitchFactor = v) } },
          )
          LabeledSlider(
            title = "Variasi Nada (noise_scale)",
            valueLabel = String.format(Locale.US, "%.2f", line.noiseScale),
            value = line.noiseScale,
            range = 0.25f..1.00f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(noiseScale = v) } },
          )
          LabeledSlider(
            title = "Dinamika Ritme (noise_w)",
            valueLabel = String.format(Locale.US, "%.2f", line.noiseScaleW),
            value = line.noiseScaleW,
            range = 0.25f..1.20f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(noiseScaleW = v) } },
          )
          LabeledSlider(
            title = "Reverb Ruangan / Gema",
            valueLabel = "${(line.reverbAmount * 100).toInt()}%",
            value = line.reverbAmount,
            range = 0.0f..0.65f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(reverbAmount = v) } },
          )

          Text("Filter EQ Karakter", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EqPreset.entries.forEach { eq ->
              FilterChip(
                selected = line.eqPreset == eq,
                onClick = { onUpdateLine { it.copy(eqPreset = eq) } },
                enabled = !isBusy,
                label = { Text(eq.label) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LabeledSlider(
  title: String,
  valueLabel: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  enabled: Boolean,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(title, style = MaterialTheme.typography.labelMedium)
      Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      enabled = enabled,
    )
  }
}
