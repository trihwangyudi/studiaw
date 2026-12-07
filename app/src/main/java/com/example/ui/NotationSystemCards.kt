package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.ErrorOutline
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tts.CharacterVoiceProfile
import com.example.tts.DialogueLine
import com.example.tts.EmotionPattern
import com.example.tts.EqPreset
import com.example.tts.ExternalEngineSettings
import com.example.tts.InstalledVoiceState
import com.example.tts.NotasiKalimat
import com.example.tts.NotasiKata
import com.example.tts.NotasiSukuKata
import com.example.tts.NotationAcceptanceRunner
import com.example.tts.NotationDefaults
import com.example.tts.PenyusunNotasi
import com.example.tts.SherpaTtsEngine
import com.example.tts.TtsScriptParser
import com.example.tts.VoiceWeight
import java.util.Locale
import java.util.UUID

/**
 * Kartu saklar Jalur Notasi (Beta, default OFF sesuai L1 Cetak Biru),
 * ruang bersama, cache, server eksternal HTTP (L7), dan uji U1-U6.
 */
@Composable
fun NotationControlAndExternalCard(
  ttsState: TtsUiState,
  isBusy: Boolean,
  onToggleBeta: (Boolean) -> Unit,
  onChangeRoomWet: (Float) -> Unit,
  onClearCache: () -> Unit,
  onSaveExternal: (ExternalEngineSettings) -> Unit,
  onRunAcceptance: () -> Unit,
) {
  val cfg = ttsState.notationConfig
  var expandedDetails by rememberSaveable { mutableStateOf(false) }
  var extUrl by remember(cfg.externalEngine.endpointUrl) { mutableStateOf(cfg.externalEngine.endpointUrl) }
  var extKey by remember(cfg.externalEngine.apiKey) { mutableStateOf(cfg.externalEngine.apiKey) }
  var extEnabled by remember(cfg.externalEngine.enabled) { mutableStateOf(cfg.externalEngine.enabled) }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(
      1.dp,
      if (cfg.jalurNotasiBeta) MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
      else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
    ),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Column {
            Text("Jalur Notasi Intonasi (Beta)", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (cfg.jalurNotasiBeta) {
                "Aktif: notasi suku kata, bobot suara & penyatu -16 LUFS"
              } else {
                "OFF (Default): memakai jalur lama 100% tanpa perubahan"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = cfg.jalurNotasiBeta,
          onCheckedChange = onToggleBeta,
          enabled = !isBusy,
          modifier = Modifier.testTag("toggle_jalur_notasi_beta"),
        )
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(MaterialTheme.shapes.medium)
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
          .clickable { expandedDetails = !expandedDetails }
          .padding(horizontal = 12.dp, vertical = 8.dp)
          .testTag("toggle_notation_advanced_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Ruang Bersama (${(cfg.ruangBersamaWet * 100).toInt()}%), Cache (${ttsState.notationCacheStats.first}) & Server L7",
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = if (expandedDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = if (expandedDetails) "Tutup setelan lanjutan notasi" else "Buka setelan lanjutan notasi",
        )
      }

      AnimatedVisibility(visible = expandedDetails) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Reverb Ruang Bersama (Satu Dunia)", style = MaterialTheme.typography.labelMedium)
            Text(
              text = String.format(Locale.US, "%.2f (10–20%%)", cfg.ruangBersamaWet),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Slider(
            value = cfg.ruangBersamaWet,
            onValueChange = onChangeRoomWet,
            valueRange = 0.10f..0.20f,
            enabled = !isBusy,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Cache Audio: ${ttsState.notationCacheStats.first} klip (${ttsState.notationCacheStats.second / 1024} KB)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = onClearCache,
              enabled = !isBusy && ttsState.notationCacheStats.first > 0,
              modifier = Modifier.heightIn(min = 48.dp).testTag("clear_notation_cache_button"),
            ) {
              Text("Hapus Cache")
            }
          }

          HorizontalDivider()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
              Text("Mesin Suara Eksternal HTTP (L7)", style = MaterialTheme.typography.labelLarge)
            }
            Switch(
              checked = extEnabled,
              onCheckedChange = { extEnabled = it },
              enabled = !isBusy,
              modifier = Modifier.testTag("toggle_external_engine"),
            )
          }
          OutlinedTextField(
            value = extUrl,
            onValueChange = { extUrl = it },
            enabled = !isBusy,
            singleLine = true,
            label = { Text("URL Endpoint Server (mis. http://ip:8000/render)") },
            modifier = Modifier.fillMaxWidth().testTag("external_engine_url_input"),
          )
          OutlinedTextField(
            value = extKey,
            onValueChange = { extKey = it },
            enabled = !isBusy,
            singleLine = true,
            label = { Text("API Key Opsional (Bearer / xi-api-key)") },
            modifier = Modifier.fillMaxWidth().testTag("external_engine_key_input"),
          )
          FilledTonalButton(
            onClick = {
              onSaveExternal(
                ExternalEngineSettings(
                  enabled = extEnabled,
                  endpointUrl = extUrl.trim(),
                  apiKey = extKey.trim(),
                ),
              )
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_external_engine_button"),
          ) {
            Text("Simpan Setelan Server Eksternal")
          }

          HorizontalDivider()
          OutlinedButton(
            onClick = onRunAcceptance,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_u1_u6_acceptance_button"),
          ) {
            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Jalankan Uji Otomatis U1–U6")
          }
          if (ttsState.acceptanceResults.isNotEmpty()) {
            AcceptanceResultsSummary(ttsState.acceptanceResults)
          }
        }
      }
    }
  }
}

@Composable
private fun AcceptanceResultsSummary(items: List<NotationAcceptanceRunner.AcceptanceItem>) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    items.forEach { item ->
      Surface(
        color = if (item.passed) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = if (item.passed) Icons.Default.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (item.passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text("${item.code}: ${item.label}", style = MaterialTheme.typography.labelMedium)
            Text(item.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

/**
 * Kartu L2: Daftar Profil Tokoh (pitch dasar, formant, EQ, napas) + editor pola 6 emosi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterProfilesAndEmotionsCard(
  profiles: List<CharacterVoiceProfile>,
  emotionPatterns: Map<String, EmotionPattern>,
  installedVoices: List<InstalledVoiceState>,
  isBusy: Boolean,
  onUpsertProfile: (CharacterVoiceProfile) -> Unit,
  onDeleteProfile: (String) -> Unit,
  onUpdateEmotionPattern: (EmotionPattern) -> Unit,
  onResetEmotionPatterns: () -> Unit,
) {
  var cardOpen by rememberSaveable { mutableStateOf(false) }
  var editingProfile by remember { mutableStateOf<CharacterVoiceProfile?>(null) }
  var selectedEmotionKey by rememberSaveable { mutableStateOf("kaget") }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { cardOpen = !cardOpen }
          .testTag("toggle_character_profiles_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.PersonOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Column {
            Text("Profil Tokoh (${profiles.size}) & 6 Emosi", style = MaterialTheme.typography.titleMedium)
            Text(
              "Atur warna suara konsisten antar kalimat & kurva emosi bawaan",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Icon(
          imageVector = if (cardOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = if (cardOpen) "Tutup profil tokoh" else "Buka profil tokoh",
        )
      }

      AnimatedVisibility(visible = cardOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            profiles.forEach { p ->
              FilterChip(
                selected = editingProfile?.id == p.id,
                onClick = {
                  editingProfile = if (editingProfile?.id == p.id) null else p
                },
                enabled = !isBusy,
                label = {
                  Text(
                    String.format(
                      Locale.US,
                      "%s (%+.1fst)",
                      p.nama,
                      p.pitchDasarSt,
                    ),
                  )
                },
              )
            }
            FilledTonalButton(
              onClick = {
                val created = CharacterVoiceProfile(
                  id = "tokoh_${UUID.randomUUID().toString().take(6)}",
                  nama = "Tokoh ${profiles.size + 1}",
                )
                onUpsertProfile(created)
                editingProfile = created
              },
              enabled = !isBusy,
              modifier = Modifier.heightIn(min = 48.dp).testTag("add_character_profile_button"),
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Tokoh")
            }
          }

          editingProfile?.let { current ->
            CharacterProfileInlineEditor(
              profile = current,
              installedVoices = installedVoices,
              canDelete = profiles.size > 1,
              isBusy = isBusy,
              onSave = { updated ->
                onUpsertProfile(updated)
                editingProfile = updated
              },
              onDelete = {
                onDeleteProfile(current.id)
                editingProfile = null
              },
            )
          }

          HorizontalDivider()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("Setelan Pola 6 Emosi (Bagian 4)", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
              onClick = onResetEmotionPatterns,
              enabled = !isBusy,
              modifier = Modifier.heightIn(min = 48.dp),
              contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
              Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Reset Bawaan")
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf("datar", "marah", "sedih", "ceria", "kaget", "ragu").forEach { key ->
              FilterChip(
                selected = selectedEmotionKey == key,
                onClick = { selectedEmotionKey = key },
                enabled = !isBusy,
                label = { Text(key.replaceFirstChar { it.uppercase() }) },
              )
            }
          }

          val activePat = emotionPatterns[selectedEmotionKey]
            ?: NotationDefaults.DEFAULT_EMOTION_PATTERNS.getValue("datar")
          Text(
            text = "Aksen: ${activePat.aksen}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          SmallNotationSlider(
            label = "Geser Rata-rata Pitch",
            valueLabel = String.format(Locale.US, "%+.1f st", activePat.geserRata2St),
            value = activePat.geserRata2St,
            range = -6f..6f,
            enabled = !isBusy,
            onChange = { onUpdateEmotionPattern(activePat.copy(geserRata2St = it)) },
          )
          SmallNotationSlider(
            label = "Rentang Ekspresi Nada",
            valueLabel = String.format(Locale.US, "%.2fx", activePat.rentang),
            value = activePat.rentang,
            range = 0.25f..2.1f,
            enabled = !isBusy,
            onChange = { onUpdateEmotionPattern(activePat.copy(rentang = it)) },
          )
          SmallNotationSlider(
            label = "Tempo Emosi",
            valueLabel = String.format(Locale.US, "%.2fx", activePat.tempo),
            value = activePat.tempo,
            range = 0.70f..1.45f,
            enabled = !isBusy,
            onChange = { onUpdateEmotionPattern(activePat.copy(tempo = it)) },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterProfileInlineEditor(
  profile: CharacterVoiceProfile,
  installedVoices: List<InstalledVoiceState>,
  canDelete: Boolean,
  isBusy: Boolean,
  onSave: (CharacterVoiceProfile) -> Unit,
  onDelete: () -> Unit,
) {
  var nama by remember(profile.id) { mutableStateOf(profile.nama) }
  var pitchSt by remember(profile.id) { mutableFloatStateOf(profile.pitchDasarSt) }
  var formant by remember(profile.id) { mutableFloatStateOf(profile.formantRasio) }
  var tiltDb by remember(profile.id) { mutableFloatStateOf(profile.tiltDb) }
  var napas by remember(profile.id) { mutableFloatStateOf(profile.napas) }
  var eq by remember(profile.id) { mutableStateOf(profile.eqPreset) }
  var mesin by remember(profile.id) { mutableStateOf(profile.mesin) }

  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = nama,
          onValueChange = { nama = it.take(28) },
          enabled = !isBusy,
          singleLine = true,
          label = { Text("Nama Tokoh") },
          modifier = Modifier.weight(1f),
        )
        if (canDelete) {
          IconButton(onClick = onDelete, enabled = !isBusy) {
            Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus tokoh", tint = MaterialTheme.colorScheme.error)
          }
        }
      }
      SmallNotationSlider(
        label = "Pitch Dasar Tokoh",
        valueLabel = String.format(Locale.US, "%+.1f st", pitchSt),
        value = pitchSt,
        range = -6f..6f,
        enabled = !isBusy,
        onChange = { pitchSt = it },
      )
      SmallNotationSlider(
        label = "Formant Tenggorokan",
        valueLabel = String.format(Locale.US, "%.2fx", formant),
        value = formant,
        range = 0.85f..1.15f,
        enabled = !isBusy,
        onChange = { formant = it },
      )
      SmallNotationSlider(
        label = "Kecerahan / Tilt",
        valueLabel = String.format(Locale.US, "%+.1f dB", tiltDb),
        value = tiltDb,
        range = -4f..4f,
        enabled = !isBusy,
        onChange = { tiltDb = it },
      )
      SmallNotationSlider(
        label = "Tingkat Napas",
        valueLabel = String.format(Locale.US, "%.2fx", napas),
        value = napas,
        range = 0.6f..1.6f,
        enabled = !isBusy,
        onChange = { napas = it },
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EqPreset.entries.forEach { preset ->
          FilterChip(
            selected = eq == preset,
            onClick = { eq = preset },
            enabled = !isBusy,
            label = { Text(preset.label) },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("sherpa" to "Sherpa Lokal", "eksternal" to "Server L7").forEach { (idM, lbl) ->
          FilterChip(
            selected = mesin == idM,
            onClick = { mesin = idM },
            enabled = !isBusy,
            label = { Text(lbl) },
          )
        }
      }
      if (installedVoices.any { it.isInstalled }) {
        Text(
          text = "Model dasar Sherpa: ${installedVoices.firstOrNull { it.spec.id == profile.idSuara }?.spec?.name ?: "Default"}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Button(
        onClick = {
          onSave(
            profile.copy(
              nama = nama.ifBlank { profile.nama },
              pitchDasarSt = pitchSt,
              formantRasio = formant,
              tiltDb = tiltDb,
              napas = napas,
              eqPreset = eq,
              mesin = mesin,
            ),
          )
        },
        enabled = !isBusy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text("Simpan Profil '${nama.ifBlank { profile.nama }}'")
      }
    }
  }
}

/**
 * L3 + L6: Penampil & Editor Visual "Notasi Balok" per Suku Kata + JSON Editor.
 */
@Composable
fun NotationPianoRollCard(
  ttsState: TtsUiState,
  isBusy: Boolean,
  onSelectLine: (String?) -> Unit,
  onSaveManualNotation: (String, NotasiKalimat) -> Unit,
  onResetLineNotation: (String) -> Unit,
) {
  val speechLines = remember(ttsState.dialogueLines) {
    ttsState.dialogueLines.filter { !SherpaTtsEngine.isSfxLine(it) && it.text.isNotBlank() }
  }
  val activeLine: DialogueLine? = remember(speechLines, ttsState.activeNotationLineId) {
    speechLines.firstOrNull { it.id == ttsState.activeNotationLineId } ?: speechLines.firstOrNull()
  }

  val baseNotasi: NotasiKalimat = remember(activeLine, ttsState.emotionPatterns) {
    if (activeLine == null) {
      PenyusunNotasi.buat("Eh, apa itu?", "kaget", VoiceWeight.RINGAN, seed = 7, polaMap = ttsState.emotionPatterns)
    } else {
      activeLine.customNotationJson?.let { NotasiKalimat.fromJsonString(it) }
        ?: PenyusunNotasi.buat(
          teks = TtsScriptParser.cleanSpokenText(activeLine.text).ifBlank { activeLine.text },
          emosi = NotationDefaults.mapVoiceEmotionToNotationKey(activeLine.emotion),
          bobot = activeLine.weight,
          seed = activeLine.seed,
          polaMap = ttsState.emotionPatterns,
        )
    }
  }

  var editableNotasi by remember(baseNotasi) { mutableStateOf(baseNotasi) }
  var selectedWordIdx by remember(baseNotasi) { mutableIntStateOf(0) }
  var selectedSylIdx by remember(baseNotasi) { mutableIntStateOf(0) }
  var showJson by rememberSaveable { mutableStateOf(false) }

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
          Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Column {
            Text("Notasi Balok Intonasi (Suku Kata)", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (activeLine?.customNotationJson != null) {
                "Mode Manual Aktif • ketuk suku kata untuk ubah nada & jeda"
              } else {
                "Otomatis dari teks & emosi • ketuk suku kata untuk sunting halus"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (speechLines.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          speechLines.forEachIndexed { idx, line ->
            val label = "#${idx + 1} ${line.speakerName.take(12)}"
            FilterChip(
              selected = activeLine?.id == line.id,
              onClick = { onSelectLine(line.id) },
              enabled = !isBusy,
              label = { Text(if (line.customNotationJson != null) "$label ★" else label) },
            )
          }
        }
      }

      // Kanvas Notasi Balok (-8 st .. +8 st)
      val barPrimary = MaterialTheme.colorScheme.primary
      val barAccent = MaterialTheme.colorScheme.secondary
      val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
      val zeroColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
      val flatSyllables = remember(editableNotasi) {
        editableNotasi.kata.flatMapIndexed { wI, w ->
          w.suku.mapIndexed { sI, sy -> Triple(wI, sI, sy) }
        }
      }

      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = MaterialTheme.shapes.medium,
      ) {
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .padding(8.dp)
            .testTag("notation_piano_roll_canvas"),
        ) {
          val w = size.width
          val h = size.height
          val midY = h * 0.5f
          // Garis bantu 0 st, +4 st, -4 st
          drawLine(
            color = zeroColor,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 2f,
          )
          listOf(0.25f, 0.75f).forEach { frac ->
            drawLine(
              color = gridColor,
              start = Offset(0f, h * frac),
              end = Offset(w, h * frac),
              strokeWidth = 1f,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
            )
          }
          if (flatSyllables.isNotEmpty()) {
            val totalDur = flatSyllables.sumOf { it.third.dur.toDouble() }.toFloat().coerceAtLeast(1f)
            var cursorX = 0f
            val gap = 4f
            flatSyllables.forEach { (wI, sI, sy) ->
              val frac = sy.dur / totalDur
              val bw = (w * frac - gap).coerceAtLeast(8f)
              val stStart = (sy.st.firstOrNull() ?: 0f).coerceIn(-8f, 8f)
              val stEnd = (sy.st.lastOrNull() ?: stStart).coerceIn(-8f, 8f)
              val yStart = midY - (stStart / 8f) * (h * 0.42f)
              val yEnd = midY - (stEnd / 8f) * (h * 0.42f)
              val topY = minOf(yStart, yEnd) - 8f
              val boxH = (kotlin.math.abs(yEnd - yStart) + 16f).coerceAtLeast(14f)
              val isSelected = wI == selectedWordIdx && sI == selectedSylIdx
              drawRoundRect(
                color = if (isSelected) barAccent else barPrimary.copy(alpha = 0.85f),
                topLeft = Offset(cursorX, topY.coerceIn(2f, h - 18f)),
                size = Size(bw, boxH.coerceAtMost(h - 4f)),
                cornerRadius = CornerRadius(6f, 6f),
              )
              cursorX += w * frac
            }
          }
        }
      }

      // Pemilih suku kata (tap-to-select)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        editableNotasi.kata.forEachIndexed { wI, word ->
          word.suku.forEachIndexed { sI, sy ->
            val selected = wI == selectedWordIdx && sI == selectedSylIdx
            val st0 = sy.st.firstOrNull() ?: 0f
            FilterChip(
              selected = selected,
              onClick = {
                selectedWordIdx = wI
                selectedSylIdx = sI
              },
              label = {
                Text(String.format(Locale.US, "%s (%+.1fst)", sy.s, st0))
              },
            )
          }
        }
      }

      // Kontrol L6 untuk suku kata terpilih
      val selWord: NotasiKata? = editableNotasi.kata.getOrNull(selectedWordIdx)
      val selSyl: NotasiSukuKata? = selWord?.suku?.getOrNull(selectedSylIdx)
      if (selWord != null && selSyl != null) {
        val stAwal = selSyl.st.firstOrNull() ?: 0f
        val stAkhir = selSyl.st.lastOrNull() ?: stAwal
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = String.format(
                Locale.US,
                "Suku \"%s\" (kata \"%s\"): nada [%+.1f -> %+.1f st] • dur %.2fx • jeda %d ms",
                selSyl.s,
                selWord.k,
                stAwal,
                stAkhir,
                selSyl.dur,
                selWord.jeda,
              ),
              style = MaterialTheme.typography.labelMedium,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedButton(
                onClick = {
                  editableNotasi = mutateSyllable(editableNotasi, selectedWordIdx, selectedSylIdx) { sy ->
                    val nextSt = listOf((stAwal - 0.5f).coerceIn(-8f, 8f), (stAkhir - 0.5f).coerceIn(-8f, 8f))
                    sy.copy(st = nextSt)
                  }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) { Text("Nada -0.5") }
              OutlinedButton(
                onClick = {
                  editableNotasi = mutateSyllable(editableNotasi, selectedWordIdx, selectedSylIdx) { sy ->
                    val nextSt = listOf((stAwal + 0.5f).coerceIn(-8f, 8f), (stAkhir + 0.5f).coerceIn(-8f, 8f))
                    sy.copy(st = nextSt)
                  }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) { Text("Nada +0.5") }
              OutlinedButton(
                onClick = {
                  editableNotasi = mutateSyllable(editableNotasi, selectedWordIdx, selectedSylIdx) { sy ->
                    sy.copy(dur = (sy.dur + 0.10f).coerceIn(0.6f, 1.8f))
                  }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) { Text("Dur +0.1") }
            }
            if (activeLine != null) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                  onClick = { onSaveManualNotation(activeLine.id, editableNotasi) },
                  enabled = !isBusy,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_manual_notation_button"),
                ) {
                  Text("Simpan Notasi Manual")
                }
                OutlinedButton(
                  onClick = { onResetLineNotation(activeLine.id) },
                  enabled = !isBusy && activeLine.customNotationJson != null,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Otomatis")
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { showJson = !showJson },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Lihat JSON Notasi (Bagian 3.2)", style = MaterialTheme.typography.labelLarge)
        Icon(
          imageVector = if (showJson) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = null,
        )
      }
      AnimatedVisibility(visible = showJson) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            text = editableNotasi.toJsonString(pretty = true),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().padding(10.dp),
          )
        }
      }
    }
  }
}

private fun mutateSyllable(
  notasi: NotasiKalimat,
  wIdx: Int,
  sIdx: Int,
  transform: (NotasiSukuKata) -> NotasiSukuKata,
): NotasiKalimat {
  val nextKata = notasi.kata.mapIndexed { wi, w ->
    if (wi != wIdx) w
    else w.copy(
      suku = w.suku.mapIndexed { si, sy -> if (si == sIdx) transform(sy).normalized() else sy },
    )
  }
  return notasi.copy(kata = nextKata, isManualEdited = true)
}

@Composable
private fun SmallNotationSlider(
  label: String,
  valueLabel: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  enabled: Boolean,
  onChange: (Float) -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall)
      Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onChange,
      valueRange = range,
      enabled = enabled,
    )
  }
}
