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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RecordVoiceOver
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tts.ClonedVoiceProfile
import com.example.tts.DialogueLine
import com.example.tts.EqPreset
import com.example.tts.SFX_CATALOG
import com.example.tts.SherpaTtsEngine
import com.example.tts.TtsScriptParser
import com.example.tts.VoiceCharacterPreset
import com.example.tts.VoiceEmotion
import com.example.tts.VoiceWeight
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

private val PAUSE_OPTIONS_MS = listOf(0, 250, 450, 800)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TtsDialogueCard(
  index: Int,
  totalCount: Int,
  line: DialogueLine,
  clonedVoices: List<ClonedVoiceProfile> = emptyList(),
  globalClonedVoice: ClonedVoiceProfile? = null,
  isBusy: Boolean,
  onSelectPreset: (VoiceCharacterPreset) -> Unit,
  onSelectLineClonedVoice: (String?) -> Unit = {},
  onOpenNotationEditor: () -> Unit = {},
  onUpdateLine: ((DialogueLine) -> DialogueLine) -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onDelete: () -> Unit,
) {
  var cardExpanded by rememberSaveable(line.id) { mutableStateOf(totalCount <= 3 || index == 0) }
  var showEffects by rememberSaveable(line.id) { mutableStateOf(false) }
  val isSfx = SherpaTtsEngine.isSfxLine(line)
  val activeSfxTag = if (isSfx) TtsScriptParser.extractSfxTag(line)?.lowercase() ?: "" else ""

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (isSfx) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
      else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    ),
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.fillMaxWidth().testTag("tts_line_card_$index"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      // Top bar: index badge + editable speaker name + collapse / reorder / delete controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          color = if (isSfx) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { cardExpanded = !cardExpanded },
        ) {
          Text(
            text = "#${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = if (isSfx) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
        OutlinedTextField(
          value = line.speakerName,
          onValueChange = { v -> onUpdateLine { it.copy(speakerName = v.take(28)) } },
          enabled = !isBusy,
          singleLine = true,
          label = { Text(if (isSfx) "Label Efek" else "Nama Tokoh") },
          modifier = Modifier.weight(1f).testTag("tts_speaker_input_$index"),
        )
        if (totalCount > 1) {
          IconButton(
            onClick = { cardExpanded = !cardExpanded },
            modifier = Modifier.testTag("tts_collapse_card_$index"),
          ) {
            Icon(
              imageVector = if (cardExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = if (cardExpanded) "Ciutkan kartu ${index + 1}" else "Buka kartu ${index + 1}",
            )
          }
        }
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

      if (!cardExpanded) {
        Text(
          text = "${line.text.ifBlank { "(kosong)" }} • Pitch ${formatPitchBadge(line.pitchFactor)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .clickable { cardExpanded = true }
            .padding(vertical = 2.dp),
        )
      }

      AnimatedVisibility(visible = cardExpanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Mode switch: Ucapan (TTS) vs Efek Suara (SFX)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = !isSfx,
              onClick = {
                if (isSfx) {
                  onUpdateLine { cur ->
                    val cleanPrev = if (cur.text.trim().startsWith("@sfx:", ignoreCase = true)) "" else cur.text
                    cur.withPreset(cur.preset).copy(text = cleanPrev, includeBreath = true)
                  }
                }
              },
              enabled = !isBusy,
              leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Ucapan (TTS)") },
              modifier = Modifier.testTag("tts_mode_speech_$index"),
            )
            FilterChip(
              selected = isSfx,
              onClick = {
                if (!isSfx) {
                  val cue = SFX_CATALOG[2] // Meong Tanya
                  onUpdateLine { cur ->
                    cur.copy(
                      speakerName = "SFX • ${cue.label}",
                      text = "@sfx:${cue.tag}",
                      pitchFactor = cue.defaultPitch,
                      speed = cue.defaultSpeed,
                      reverbAmount = cue.defaultReverb,
                      eqPreset = cue.defaultEq,
                      pauseAfterMs = cue.defaultPauseMs,
                      includeBreath = false,
                    )
                  }
                }
              },
              enabled = !isBusy,
              leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Efek Suara (SFX)") },
              modifier = Modifier.testTag("tts_mode_sfx_$index"),
            )
          }

          if (isSfx) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Pilih Efek Suara Kucing & Suasana",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                SFX_CATALOG.forEach { cue ->
                  FilterChip(
                    selected = activeSfxTag == cue.tag,
                    onClick = {
                      onUpdateLine { cur ->
                        cur.copy(
                          speakerName = "SFX • ${cue.label}",
                          text = "@sfx:${cue.tag}",
                          pitchFactor = cue.defaultPitch,
                          speed = cue.defaultSpeed,
                          reverbAmount = cue.defaultReverb,
                          eqPreset = cue.defaultEq,
                          pauseAfterMs = cue.defaultPauseMs,
                          includeBreath = false,
                        )
                      }
                    },
                    enabled = !isBusy,
                    label = { Text(cue.label) },
                    modifier = Modifier.testTag("tts_sfx_${index}_${cue.tag}"),
                  )
                }
              }
            }
          } else {
            val effectiveClone = when (line.clonedVoiceId) {
              DialogueLine.CLONE_NONE -> null
              null -> globalClonedVoice
              else -> clonedVoices.firstOrNull { it.id == line.clonedVoiceId } ?: globalClonedVoice
            }

            if (clonedVoices.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "Kunci Profil Suara Tokoh (1 Profil = 1 Suara Stabil)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilterChip(
                    selected = line.clonedVoiceId == null,
                    onClick = { onSelectLineClonedVoice(null) },
                    enabled = !isBusy,
                    label = {
                      Text(
                        if (globalClonedVoice != null) "Global (${globalClonedVoice.name})" else "Global (Off)"
                      )
                    },
                    modifier = Modifier.testTag("tts_line_clone_global_$index"),
                  )
                  clonedVoices.forEach { profile ->
                    FilterChip(
                      selected = line.clonedVoiceId == profile.id,
                      onClick = { onSelectLineClonedVoice(profile.id) },
                      enabled = !isBusy,
                      leadingIcon = if (profile.isLocked) {
                        { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp)) }
                      } else null,
                      label = {
                        Text("${profile.name} (~${profile.estimatedF0Hz.toInt()}Hz)")
                      },
                      modifier = Modifier.testTag("tts_line_clone_${index}_${profile.id}"),
                    )
                  }
                  if (globalClonedVoice != null) {
                    FilterChip(
                      selected = line.clonedVoiceId == DialogueLine.CLONE_NONE,
                      onClick = { onSelectLineClonedVoice(DialogueLine.CLONE_NONE) },
                      enabled = !isBusy,
                      label = { Text("Tanpa Klon") },
                      modifier = Modifier.testTag("tts_line_clone_none_$index"),
                    )
                  }
                }
                if (effectiveClone != null && effectiveClone.isLocked) {
                  val cal = com.example.tts.AudioPostProcessor.calibrateCharacterEmotion(
                    profile = effectiveClone.toAcousticProfile(),
                    emotion = line.emotion,
                    baseSpeed = line.speed,
                    responsiveness = effectiveClone.emotionResponsiveness,
                    fallbackPreset = line.preset,
                  )
                  val bannerText = if (line.emotion == VoiceEmotion.AUTO) {
                    String.format(
                      Locale.US,
                      "Terkunci ke '%s' (~%.0f Hz, %s) • Batas emosi otomatis %+.1f s/d %+.1f st sesuai karakter; intonasi (?/!) mengikuti tanpa ubah warna suara.",
                      effectiveClone.name,
                      effectiveClone.estimatedF0Hz,
                      effectiveClone.emotionResponsiveness.shortLabel,
                      cal.maxDownSemitones,
                      cal.maxUpSemitones,
                    )
                  } else {
                    String.format(
                      Locale.US,
                      "Terkunci ke '%s' (~%.0f Hz) • Emosi '%s' otomatis %+.1f st (batas karakter %+.1f..%+.1f st, tempo %.2fx) — timbre vokal tetap terkunci.",
                      effectiveClone.name,
                      effectiveClone.estimatedF0Hz,
                      line.emotion.label,
                      cal.effectivePitchSemitones,
                      cal.maxDownSemitones,
                      cal.maxUpSemitones,
                      cal.calibratedSpeedFactor,
                    )
                  }
                  Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small,
                  ) {
                    Text(
                      text = bannerText,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                  }
                }
              }
            }

            // Character speech preset chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = if (effectiveClone != null && effectiveClone.isLocked) {
                  "Karakter & Gaya Suara (EQ & pitch dasar dikunci oleh profil kloning)"
                } else {
                  "Karakter & Gaya Suara"
                },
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

            // Explicit emotion / prosody contour selector
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Emosi & Intonasi Kalimat",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                VoiceEmotion.entries.forEach { emo ->
                  FilterChip(
                    selected = line.emotion == emo,
                    onClick = { onUpdateLine { it.copy(emotion = emo) } },
                    enabled = !isBusy,
                    label = { Text(emo.label) },
                    modifier = Modifier.testTag("tts_emotion_${index}_${emo.name}"),
                  )
                }
              }
            }

            // Sumbu Bobot Suara (Normal / Berat -3st / Ringan +3st), Seed & Notasi Balok
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Bobot Suara & Notasi Suku Kata",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                VoiceWeight.entries.forEach { w ->
                  FilterChip(
                    selected = line.weight == w,
                    onClick = { onUpdateLine { it.copy(weight = w) } },
                    enabled = !isBusy,
                    label = { Text(w.label) },
                    modifier = Modifier.testTag("tts_weight_${index}_${w.id}"),
                  )
                }
                FilterChip(
                  selected = false,
                  onClick = { onUpdateLine { it.copy(seed = (it.seed % 99) + 1) } },
                  enabled = !isBusy,
                  label = { Text("Seed ${line.seed}") },
                  modifier = Modifier.testTag("tts_seed_cycle_$index"),
                )
                FilterChip(
                  selected = line.customNotationJson != null,
                  onClick = onOpenNotationEditor,
                  enabled = !isBusy,
                  label = {
                    Text(if (line.customNotationJson != null) "Notasi Manual ★" else "Notasi Balok")
                  },
                  modifier = Modifier.testTag("tts_open_notation_$index"),
                )
              }
            }
          }

          // Spoken text or @sfx cue input
          OutlinedTextField(
            value = line.text,
            onValueChange = { v -> onUpdateLine { it.copy(text = v) } },
            enabled = !isBusy,
            minLines = if (isSfx) 1 else 2,
            maxLines = 5,
            label = { Text(if (isSfx) "Kode Efek Suara (@sfx)" else "Teks Ucapan") },
            placeholder = {
              Text(
                if (isSfx) "Pilih tombol efek di atas atau tulis @sfx:cat_meow_curious"
                else "Contoh: [kaget] APA?! [bisik] jangan keras-keras...",
              )
            },
            modifier = Modifier.fillMaxWidth().testTag("tts_text_input_$index"),
          )

          // Always-visible Pitch Control (WSOLA)
          LabeledSlider(
            title = if (isSfx) "Pitch Efek Suara" else "Pitch Suara (Rendah ↔ Tinggi)",
            valueLabel = formatPitchBadge(line.pitchFactor),
            value = line.pitchFactor,
            range = 0.70f..1.38f,
            enabled = !isBusy,
            onValueChange = { v -> onUpdateLine { it.copy(pitchFactor = v) } },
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
            if (line.pauseAfterMs !in PAUSE_OPTIONS_MS) {
              FilterChip(
                selected = true,
                onClick = { onUpdateLine { it.copy(pauseAfterMs = 450) } },
                enabled = !isBusy,
                label = { Text(String.format(Locale.US, "Jeda %.2fd", line.pauseAfterMs / 1000f)) },
              )
            }
            if (!isSfx) {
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
                  Text("Kecepatan, Intonasi Naik-Turun & EQ", style = MaterialTheme.typography.labelLarge)
                  Text(
                    String.format(
                      Locale.US,
                      "Cepat %.2fx • Intonasi %.2f • Reverb %d%% • %s",
                      line.speed,
                      line.noiseScale,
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
                title = if (isSfx) "Tempo / Durasi Efek" else "Kecepatan Bicara",
                valueLabel = String.format(Locale.US, "%.2fx", line.speed),
                value = line.speed,
                range = 0.65f..1.55f,
                enabled = !isBusy,
                onValueChange = { v -> onUpdateLine { it.copy(speed = v) } },
              )
              if (!isSfx) {
                LabeledSlider(
                  title = "Ekspresi Naik-Turun Nada",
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
              }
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
  }
}

private fun formatPitchBadge(pitch: Float): String {
  val semitones = (12.0 * ln(pitch.toDouble().coerceAtLeast(0.5)) / ln(2.0))
  return if (abs(semitones) < 0.2) {
    String.format(Locale.US, "%.2fx (Normal)", pitch)
  } else {
    String.format(Locale.US, "%.2fx (%+.1f st)", pitch, semitones)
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
