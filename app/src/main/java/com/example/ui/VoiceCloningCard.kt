package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tts.AudioPostProcessor
import com.example.tts.ClonedVoiceProfile
import com.example.tts.EmotionResponsiveness
import com.example.tts.ModelDownloadPhase
import com.example.tts.TtsEngineType
import com.example.tts.VoiceEmotion
import java.util.Locale

@Composable
fun VoiceCloningCard(
  ttsState: TtsUiState,
  isBusy: Boolean,
  onStartRecording: () -> Unit,
  onStopAndSaveRecording: (String) -> Unit,
  onCancelRecording: () -> Unit,
  onPickAudioFile: () -> Unit,
  onSelectClonedVoice: (String) -> Unit,
  onToggleLockClonedVoice: (String) -> Unit,
  onSetClonedVoiceEmotionMode: (String, EmotionResponsiveness) -> Unit = { _, _ -> },
  onDeleteClonedVoice: (String) -> Unit,
  onTogglePlayClonedVoice: (ClonedVoiceProfile) -> Unit,
  onDownloadCloneModel: (String) -> Unit,
  onDeleteCloneModel: (String) -> Unit,
  onSwitchToCloneEngine: () -> Unit,
) {
  var expanded by rememberSaveable { mutableStateOf(true) }
  var showRecordDialog by remember { mutableStateOf(false) }
  var recordProfileName by remember { mutableStateOf("Suara Saya") }

  val activeClone = ttsState.selectedClonedVoice
  val pocketModel = ttsState.selectedCloneModel
  val pocketReady = pocketModel?.isInstalled == true

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (activeClone != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
      else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
    ),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .clickable { expanded = !expanded }
          .padding(vertical = 2.dp)
          .testTag("toggle_voice_cloning_section"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Column {
            Text("Studio Kloning Suara", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (activeClone != null) {
                "Aktif: ${activeClone.name} (~${activeClone.estimatedF0Hz.toInt()} Hz)"
              } else {
                "Rekam mik atau impor .wav / .mp3 / .m4a"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            color = if (activeClone != null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = if (activeClone != null) "Klon Aktif" else "${ttsState.clonedVoices.size} Profil",
              style = MaterialTheme.typography.labelSmall,
              color = if (activeClone != null) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (expanded) "Tutup kloning suara" else "Buka kloning suara",
          )
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
              onClick = {
                recordProfileName = "Suara Klon ${ttsState.clonedVoices.size + 1}"
                showRecordDialog = true
              },
              enabled = !isBusy && !ttsState.cloneImporting,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("clone_record_button"),
              contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
              Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Rekam Mik", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
              onClick = onPickAudioFile,
              enabled = !isBusy && !ttsState.cloneImporting,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("clone_import_audio_button"),
              contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
              Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(
                text = if (ttsState.cloneImporting) "Memproses…" else "Impor Audio",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (ttsState.cloneImporting) {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
          }

          if (ttsState.clonedVoices.isEmpty()) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              shape = MaterialTheme.shapes.medium,
            ) {
              Text(
                text = "Belum ada profil suara kloning. Rekam 3–12 detik ucapan jelas atau impor file .wav, .mp3, .m4a, .aac, atau .ogg untuk dipakai dubbing dengan kontrol emosi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp),
              )
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ttsState.clonedVoices.forEach { profile ->
                val isSelected = profile.id == ttsState.selectedClonedVoiceId
                val isPlaying = profile.id == ttsState.playingClonedVoiceId
                ClonedVoiceProfileItem(
                  profile = profile,
                  isSelected = isSelected,
                  isPlaying = isPlaying,
                  isBusy = isBusy,
                  onTogglePlay = { onTogglePlayClonedVoice(profile) },
                  onToggleLock = { onToggleLockClonedVoice(profile.id) },
                  onSetEmotionMode = { mode -> onSetClonedVoiceEmotionMode(profile.id, mode) },
                  onSelect = { onSelectClonedVoice(profile.id) },
                  onDelete = { onDeleteClonedVoice(profile.id) },
                )
              }
              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
                shape = MaterialTheme.shapes.medium,
              ) {
                Text(
                  text = "1 Profil = 1 Suara Khas Terkunci: batas naik-turun emosi (rendah/tinggi) dikalibrasi otomatis per karakter + kompensasi formant 8-band agar emosi tetap terasa hidup tanpa mengubah identitas suara.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }

          if (activeClone != null) {
            val isPocketActive = ttsState.engineType == TtsEngineType.CLONE_ZERO_SHOT
            Surface(
              color = if (isPocketActive) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
              } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
              },
              shape = MaterialTheme.shapes.medium,
            ) {
              Text(
                text = if (isPocketActive) {
                  "Mode aktif: Pocket (EN) — khusus logat Inggris. Untuk Bahasa & Logat Indonesia dengan suara '${activeClone.name}', pilih Hibrida Indo, Google Indo, atau Sherpa Indo."
                } else {
                  "Dubbing Indonesia Aktif (${ttsState.engineType.label}): meniru pitch ~${activeClone.estimatedF0Hz.toInt()} Hz & karakter vokal 8-band '${activeClone.name}' dengan pelafalan Indonesia asli."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isPocketActive) {
                  MaterialTheme.colorScheme.onErrorContainer
                } else {
                  MaterialTheme.colorScheme.onSecondaryContainer
                },
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          // Zero-shot neural cloning model downloader (Pocket TTS — English Only)
          ttsState.cloneModels.forEach { modelState ->
            val sizeLabel = if (modelState.isInstalled && modelState.sizeBytes > 0L) {
              String.format(Locale.US, "%.0f MB terpasang • Khusus Inggris", modelState.sizeBytes / (1024f * 1024f))
            } else {
              "~${modelState.spec.approxSizeMb} MB • ${modelState.spec.architectureLabel} (Khusus Inggris)"
            }
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
              shape = MaterialTheme.shapes.medium,
              border = if (modelState.isInstalled) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
              } else null,
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(modelState.spec.name, style = MaterialTheme.typography.titleSmall)
                    Text(sizeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                  if (modelState.isInstalled) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      if (ttsState.engineType != TtsEngineType.CLONE_ZERO_SHOT) {
                        FilledTonalButton(
                          onClick = onSwitchToCloneEngine,
                          enabled = !isBusy,
                          modifier = Modifier.heightIn(min = 48.dp).testTag("activate_clone_engine_button"),
                        ) {
                          Text("Pakai (EN)")
                        }
                      } else {
                        Icon(
                          imageVector = Icons.Default.CheckCircle,
                          contentDescription = "Engine Pocket TTS aktif",
                          tint = MaterialTheme.colorScheme.secondary,
                          modifier = Modifier.padding(end = 4.dp),
                        )
                      }
                      IconButton(
                        onClick = { onDeleteCloneModel(modelState.spec.id) },
                        enabled = !isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                      ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus model kloning ${modelState.spec.name}")
                      }
                    }
                  } else {
                    Button(
                      onClick = { onDownloadCloneModel(modelState.spec.id) },
                      enabled = !isBusy && ttsState.downloadPhase !is ModelDownloadPhase.Downloading,
                      modifier = Modifier.heightIn(min = 48.dp).testTag("download_clone_model_button"),
                    ) {
                      Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Unduh")
                    }
                  }
                }
                Text(
                  text = modelState.spec.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          Text(
            text = if (pocketReady) {
              "Solusi Logat Indonesia: aktifkan profil kloning Anda lalu pilih Hibrida Indo / Google Indo / Sherpa Indo — logat tetap Indonesia asli sementara pitch (Hz) & timbre 8-band mengikuti suara Anda. Pocket TTS hanya untuk naskah Bahasa Inggris."
            } else {
              "Info: Profil kloning di atas bekerja langsung untuk Bahasa & Logat Indonesia (lewat transfer F0 & timbre 8-band di Hibrida/Google/Sherpa Indo) tanpa perlu unduh model Inggris. Pocket TTS (~189 MB) opsional khusus dubbing Inggris."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (showRecordDialog) {
    val rec = ttsState.recordingStatus
    val secText = String.format(Locale.US, "%.1f / 14.0 dtk", rec.elapsedMs / 1000f)
    AlertDialog(
      onDismissRequest = {
        onCancelRecording()
        showRecordDialog = false
      },
      title = { Text("Rekam Sampel Suara Kloning") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Bacalah 1–2 kalimat dengan jelas di tempat tenang (3–12 detik) agar karakter suara dan pitch dasar (Hz) terekam akurat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = recordProfileName,
            onValueChange = { recordProfileName = it },
            label = { Text("Nama Profil Suara") },
            singleLine = true,
            enabled = !rec.isRecording,
            modifier = Modifier.fillMaxWidth().testTag("clone_record_name_input"),
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = MaterialTheme.shapes.medium,
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                  text = if (rec.isRecording) "Sedang Merekam…" else "Siap Merekam",
                  style = MaterialTheme.typography.labelLarge,
                  color = if (rec.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(secText, style = MaterialTheme.typography.labelMedium)
              }
              LinearProgressIndicator(
                progress = { if (rec.isRecording) rec.level.coerceIn(0.05f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              )
            }
          }
          if (!rec.isRecording) {
            Button(
              onClick = onStartRecording,
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start_mic_record_button"),
            ) {
              Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Mulai Rekam Sekarang")
            }
          } else {
            Button(
              onClick = {
                onStopAndSaveRecording(recordProfileName)
                showRecordDialog = false
              },
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stop_save_mic_record_button"),
            ) {
              Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Selesai & Simpan Profil")
            }
          }
        }
      },
      confirmButton = {
        if (!rec.isRecording && rec.elapsedMs > 800L) {
          Button(
            onClick = {
              onStopAndSaveRecording(recordProfileName)
              showRecordDialog = false
            },
          ) {
            Text("Simpan")
          }
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            onCancelRecording()
            showRecordDialog = false
          },
        ) {
          Text("Tutup")
        }
      },
    )
  }
}

@Composable
private fun ClonedVoiceProfileItem(
  profile: ClonedVoiceProfile,
  isSelected: Boolean,
  isPlaying: Boolean,
  isBusy: Boolean,
  onTogglePlay: () -> Unit,
  onToggleLock: () -> Unit,
  onSetEmotionMode: (EmotionResponsiveness) -> Unit,
  onSelect: () -> Unit,
  onDelete: () -> Unit,
) {
  val durSec = profile.durationMs / 1000f
  val cal = remember(profile.id, profile.estimatedF0Hz, profile.warmthScore, profile.brightnessScore, profile.emotionResponsiveness) {
    AudioPostProcessor.calibrateCharacterEmotion(
      profile = profile.toAcousticProfile(),
      emotion = VoiceEmotion.KAGET,
      responsiveness = profile.emotionResponsiveness,
    )
  }
  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ),
    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        IconButton(
          onClick = onTogglePlay,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("play_cloned_voice_${profile.id}"),
        ) {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Hentikan sampel ${profile.name}" else "Putar sampel ${profile.name}",
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(profile.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(
            text = String.format(
              Locale.US,
              "%.1fd • ~%.0f Hz • Emosi %+.1f..%+.1f st",
              durSec,
              profile.estimatedF0Hz,
              cal.maxDownSemitones,
              cal.maxUpSemitones,
            ),
            style = MaterialTheme.typography.labelSmall,
            color = if (profile.isLocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = onToggleLock,
          enabled = !isBusy,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lock_cloned_voice_${profile.id}"),
        ) {
          Icon(
            imageVector = if (profile.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
            contentDescription = if (profile.isLocked) {
              "Kunci kestabilan suara ${profile.name} aktif (ketuk untuk buka)"
            } else {
              "Kunci kestabilan suara ${profile.name} nonaktif (ketuk untuk kunci)"
            },
            tint = if (profile.isLocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        FilledTonalButton(
          onClick = onSelect,
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("select_cloned_voice_${profile.id}"),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Text(if (isSelected) "Global" else "Pakai")
        }
        IconButton(
          onClick = onDelete,
          enabled = !isBusy,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_cloned_voice_${profile.id}"),
        ) {
          Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus profil kloning ${profile.name}")
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Emosi:",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EmotionResponsiveness.entries.forEach { mode ->
          FilterChip(
            selected = profile.emotionResponsiveness == mode,
            onClick = { onSetEmotionMode(mode) },
            enabled = !isBusy,
            label = { Text(mode.shortLabel, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.testTag("emotion_resp_${profile.id}_${mode.name}"),
          )
        }
      }
    }
  }
}
