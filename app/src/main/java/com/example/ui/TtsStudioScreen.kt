package com.example.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tts.CharacterVoiceProfile
import com.example.tts.ClonedVoiceProfile
import com.example.tts.DialogueLine
import com.example.tts.EmotionPattern
import com.example.tts.EmotionResponsiveness
import com.example.tts.ExternalEngineSettings
import com.example.tts.InstalledVoiceState
import com.example.tts.ModelDownloadPhase
import com.example.tts.NotasiKalimat
import com.example.tts.SherpaTtsEngine
import com.example.tts.SystemVoiceInfo
import com.example.tts.TtsEngineType
import com.example.tts.TtsSynthesisPhase
import com.example.tts.VoiceCharacterPreset
import java.util.Locale

@Composable
fun TtsStudioScreen(
  ttsState: TtsUiState,
  onSelectEngineType: (TtsEngineType) -> Unit,
  onSelectSystemVoice: (String) -> Unit,
  onRefreshSystemVoices: () -> Unit,
  onOpenSystemTtsSettings: () -> Unit,
  onSelectVoice: (String) -> Unit,
  onDownloadVoice: (String) -> Unit,
  onDeleteVoice: (String) -> Unit,
  onDismissDownloadError: () -> Unit,
  onPickCustomOnnx: () -> Unit,
  onPickCustomTokens: () -> Unit,
  onConfirmImportCustomModel: (String) -> Unit,
  onClearPendingCustomFiles: () -> Unit,
  onStartCloneRecording: () -> Unit,
  onStopAndSaveCloneRecording: (String) -> Unit,
  onCancelCloneRecording: () -> Unit,
  onPickCloneAudioFile: () -> Unit,
  onSelectClonedVoice: (String) -> Unit,
  onToggleLockClonedVoice: (String) -> Unit,
  onSetClonedVoiceEmotionMode: (String, EmotionResponsiveness) -> Unit = { _, _ -> },
  onSelectLineClonedVoice: (String, String?) -> Unit,
  onDeleteClonedVoice: (String) -> Unit,
  onTogglePlayClonedVoice: (ClonedVoiceProfile) -> Unit,
  onDownloadCloneModel: (String) -> Unit,
  onDeleteCloneModel: (String) -> Unit,
  onAddLine: (VoiceCharacterPreset) -> Unit,
  onAddSfxLine: () -> Unit,
  onRemoveLine: (String) -> Unit,
  onMoveLine: (String, Int) -> Unit,
  onUpdateLine: (String, (DialogueLine) -> DialogueLine) -> Unit,
  onApplyPreset: (String, VoiceCharacterPreset) -> Unit,
  onResetSample: () -> Unit,
  onImportQuickScript: (String) -> Unit,
  onGenerateAudio: () -> Unit,
  onCancelGenerateAudio: () -> Unit = {},
  onTogglePlayAudio: () -> Unit,
  onApplyToStudio: (Boolean) -> Unit,
  onShareWav: (Uri, String) -> Unit,
  onSaveWavAs: (Uri, String) -> Unit,
  onToggleNotationBeta: (Boolean) -> Unit = {},
  onChangeRoomWet: (Float) -> Unit = {},
  onClearNotationCache: () -> Unit = {},
  onSaveExternalEngine: (ExternalEngineSettings) -> Unit = {},
  onRunNotationAcceptance: () -> Unit = {},
  onUpsertCharacterProfile: (CharacterVoiceProfile) -> Unit = {},
  onDeleteCharacterProfile: (String) -> Unit = {},
  onUpdateEmotionPattern: (EmotionPattern) -> Unit = {},
  onResetEmotionPatterns: () -> Unit = {},
  onSelectNotationLine: (String?) -> Unit = {},
  onSaveManualNotation: (String, NotasiKalimat) -> Unit = { _, _ -> },
  onResetLineNotation: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val isDownloading = ttsState.downloadPhase is ModelDownloadPhase.Downloading
  val isGenerating = ttsState.synthesisPhase is TtsSynthesisPhase.Generating
  val isBusy = isDownloading || isGenerating || ttsState.recordingStatus.isRecording

  var showQuickScriptDialog by remember { mutableStateOf(false) }
  var quickScriptText by remember { mutableStateOf("") }
  var showCustomImportDialog by remember { mutableStateOf(false) }
  var customVoiceName by remember { mutableStateOf("Suara Kustom") }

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
          DialogueHeaderCard(
            lineCount = ttsState.dialogueLines.size,
            isBusy = isBusy,
            onAddLine = { onAddLine(VoiceCharacterPreset.COWOK_ASIK) },
            onAddSfxLine = onAddSfxLine,
            onOpenScriptImport = { showQuickScriptDialog = true },
            onResetSample = onResetSample,
          )
          ttsState.dialogueLines.forEachIndexed { idx, line ->
            TtsDialogueCard(
              index = idx,
              totalCount = ttsState.dialogueLines.size,
              line = line,
              clonedVoices = ttsState.clonedVoices,
              globalClonedVoice = ttsState.selectedClonedVoice,
              isBusy = isBusy,
              onSelectPreset = { onApplyPreset(line.id, it) },
              onSelectLineClonedVoice = { cloneId -> onSelectLineClonedVoice(line.id, cloneId) },
              onOpenNotationEditor = { onSelectNotationLine(line.id) },
              onUpdateLine = { transform -> onUpdateLine(line.id, transform) },
              onMoveUp = { onMoveLine(line.id, -1) },
              onMoveDown = { onMoveLine(line.id, +1) },
              onDelete = { onRemoveLine(line.id) },
            )
          }
          NotationPianoRollCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onSelectLine = onSelectNotationLine,
            onSaveManualNotation = onSaveManualNotation,
            onResetLineNotation = onResetLineNotation,
          )
          Spacer(Modifier.height(12.dp))
        }
        Column(
          modifier = Modifier
            .weight(0.9f)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          VoiceModelManagerCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onSelectEngineType = onSelectEngineType,
            onSelectSystemVoice = onSelectSystemVoice,
            onRefreshSystemVoices = onRefreshSystemVoices,
            onOpenSystemTtsSettings = onOpenSystemTtsSettings,
            onSelectVoice = onSelectVoice,
            onDownloadVoice = onDownloadVoice,
            onDeleteVoice = onDeleteVoice,
            onDismissDownloadError = onDismissDownloadError,
            onOpenCustomImport = { showCustomImportDialog = true },
          )
          NotationControlAndExternalCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onToggleBeta = onToggleNotationBeta,
            onChangeRoomWet = onChangeRoomWet,
            onClearCache = onClearNotationCache,
            onSaveExternal = onSaveExternalEngine,
            onRunAcceptance = onRunNotationAcceptance,
          )
          CharacterProfilesAndEmotionsCard(
            profiles = ttsState.characterProfiles,
            emotionPatterns = ttsState.emotionPatterns,
            installedVoices = ttsState.voices,
            isBusy = isBusy,
            onUpsertProfile = onUpsertCharacterProfile,
            onDeleteProfile = onDeleteCharacterProfile,
            onUpdateEmotionPattern = onUpdateEmotionPattern,
            onResetEmotionPatterns = onResetEmotionPatterns,
          )
          VoiceCloningCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onStartRecording = onStartCloneRecording,
            onStopAndSaveRecording = onStopAndSaveCloneRecording,
            onCancelRecording = onCancelCloneRecording,
            onPickAudioFile = onPickCloneAudioFile,
            onSelectClonedVoice = onSelectClonedVoice,
            onToggleLockClonedVoice = onToggleLockClonedVoice,
            onSetClonedVoiceEmotionMode = onSetClonedVoiceEmotionMode,
            onDeleteClonedVoice = onDeleteClonedVoice,
            onTogglePlayClonedVoice = onTogglePlayClonedVoice,
            onDownloadCloneModel = onDownloadCloneModel,
            onDeleteCloneModel = onDeleteCloneModel,
            onSwitchToCloneEngine = { onSelectEngineType(TtsEngineType.CLONE_ZERO_SHOT) },
          )
          SynthesisOutputCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onGenerateAudio = onGenerateAudio,
            onCancelGenerate = onCancelGenerateAudio,
            onTogglePlay = onTogglePlayAudio,
            onApplyToStudio = onApplyToStudio,
            onShareWav = onShareWav,
            onSaveWavAs = onSaveWavAs,
          )
        }
      }
    } else {
      Column(modifier = Modifier.fillMaxSize()) {
        Column(
          modifier = Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          VoiceModelManagerCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onSelectEngineType = onSelectEngineType,
            onSelectSystemVoice = onSelectSystemVoice,
            onRefreshSystemVoices = onRefreshSystemVoices,
            onOpenSystemTtsSettings = onOpenSystemTtsSettings,
            onSelectVoice = onSelectVoice,
            onDownloadVoice = onDownloadVoice,
            onDeleteVoice = onDeleteVoice,
            onDismissDownloadError = onDismissDownloadError,
            onOpenCustomImport = { showCustomImportDialog = true },
          )
          NotationControlAndExternalCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onToggleBeta = onToggleNotationBeta,
            onChangeRoomWet = onChangeRoomWet,
            onClearCache = onClearNotationCache,
            onSaveExternal = onSaveExternalEngine,
            onRunAcceptance = onRunNotationAcceptance,
          )
          CharacterProfilesAndEmotionsCard(
            profiles = ttsState.characterProfiles,
            emotionPatterns = ttsState.emotionPatterns,
            installedVoices = ttsState.voices,
            isBusy = isBusy,
            onUpsertProfile = onUpsertCharacterProfile,
            onDeleteProfile = onDeleteCharacterProfile,
            onUpdateEmotionPattern = onUpdateEmotionPattern,
            onResetEmotionPatterns = onResetEmotionPatterns,
          )
          VoiceCloningCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onStartRecording = onStartCloneRecording,
            onStopAndSaveRecording = onStopAndSaveCloneRecording,
            onCancelRecording = onCancelCloneRecording,
            onPickAudioFile = onPickCloneAudioFile,
            onSelectClonedVoice = onSelectClonedVoice,
            onToggleLockClonedVoice = onToggleLockClonedVoice,
            onSetClonedVoiceEmotionMode = onSetClonedVoiceEmotionMode,
            onDeleteClonedVoice = onDeleteClonedVoice,
            onTogglePlayClonedVoice = onTogglePlayClonedVoice,
            onDownloadCloneModel = onDownloadCloneModel,
            onDeleteCloneModel = onDeleteCloneModel,
            onSwitchToCloneEngine = { onSelectEngineType(TtsEngineType.CLONE_ZERO_SHOT) },
          )
          DialogueHeaderCard(
            lineCount = ttsState.dialogueLines.size,
            isBusy = isBusy,
            onAddLine = { onAddLine(VoiceCharacterPreset.COWOK_ASIK) },
            onAddSfxLine = onAddSfxLine,
            onOpenScriptImport = { showQuickScriptDialog = true },
            onResetSample = onResetSample,
          )
          ttsState.dialogueLines.forEachIndexed { idx, line ->
            TtsDialogueCard(
              index = idx,
              totalCount = ttsState.dialogueLines.size,
              line = line,
              clonedVoices = ttsState.clonedVoices,
              globalClonedVoice = ttsState.selectedClonedVoice,
              isBusy = isBusy,
              onSelectPreset = { onApplyPreset(line.id, it) },
              onSelectLineClonedVoice = { cloneId -> onSelectLineClonedVoice(line.id, cloneId) },
              onOpenNotationEditor = { onSelectNotationLine(line.id) },
              onUpdateLine = { transform -> onUpdateLine(line.id, transform) },
              onMoveUp = { onMoveLine(line.id, -1) },
              onMoveDown = { onMoveLine(line.id, +1) },
              onDelete = { onRemoveLine(line.id) },
            )
          }
          NotationPianoRollCard(
            ttsState = ttsState,
            isBusy = isBusy,
            onSelectLine = onSelectNotationLine,
            onSaveManualNotation = onSaveManualNotation,
            onResetLineNotation = onResetLineNotation,
          )
          Spacer(Modifier.height(6.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        Surface(
          tonalElevation = 4.dp,
          shadowElevation = 6.dp,
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 260.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            SynthesisOutputCard(
              ttsState = ttsState,
              isBusy = isBusy,
              isCompactDock = true,
              onGenerateAudio = onGenerateAudio,
              onCancelGenerate = onCancelGenerateAudio,
              onTogglePlay = onTogglePlayAudio,
              onApplyToStudio = onApplyToStudio,
              onShareWav = onShareWav,
              onSaveWavAs = onSaveWavAs,
            )
          }
        }
      }
    }
  }

  if (showQuickScriptDialog) {
    AlertDialog(
      onDismissRequest = { showQuickScriptDialog = false },
      title = { Text("Tempel Skrip Dialog") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Dukung tag emosi langsung [kaget] Apa?! [bisik] pelan-pelan... atau [Tokoh | emosi=ceria]. Kata HURUF BESAR atau *bintang* otomatis ditekan (+3 st) dan teks dipecah jadi frasa 3–8 kata dengan kurva intonasi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = quickScriptText,
            onValueChange = { quickScriptText = it },
            minLines = 6,
            maxLines = 12,
            placeholder = {
              Text("[Cowok Asik]: [kaget] APA?! [bisik] Jangan berisik...\n[SFX | pitch=1.25]: @sfx:cat_shock_leap")
            },
            modifier = Modifier.fillMaxWidth().testTag("quick_script_input"),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onImportQuickScript(quickScriptText)
            quickScriptText = ""
            showQuickScriptDialog = false
          },
          modifier = Modifier.testTag("confirm_quick_script_button"),
        ) {
          Text("Terapkan Skrip")
        }
      },
      dismissButton = {
        TextButton(onClick = { showQuickScriptDialog = false }) { Text("Batal") }
      },
    )
  }

  if (showCustomImportDialog) {
    AlertDialog(
      onDismissRequest = {
        onClearPendingCustomFiles()
        showCustomImportDialog = false
      },
      title = { Text("Impor Model Piper / VITS (.onnx)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Pilih file .onnx dan tokens.txt dari penyimpanan HP Anda untuk dipakai 100% offline oleh Sherpa-ONNX.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = customVoiceName,
            onValueChange = { customVoiceName = it },
            label = { Text("Nama Model Suara") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("custom_voice_name_input"),
          )
          OutlinedButton(
            onClick = onPickCustomOnnx,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_custom_onnx_button"),
          ) {
            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              text = ttsState.pendingCustomOnnxName.ifBlank { "1. Pilih File .onnx" },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = onPickCustomTokens,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_custom_tokens_button"),
          ) {
            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              text = ttsState.pendingCustomTokensName.ifBlank { "2. Pilih File tokens.txt" },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      },
      confirmButton = {
        val ready = ttsState.pendingCustomOnnxUri != null && ttsState.pendingCustomTokensUri != null
        Button(
          onClick = {
            onConfirmImportCustomModel(customVoiceName)
            showCustomImportDialog = false
          },
          enabled = ready,
          modifier = Modifier.testTag("confirm_import_custom_voice_button"),
        ) {
          Text("Impor Sekarang")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            onClearPendingCustomFiles()
            showCustomImportDialog = false
          },
        ) {
          Text("Batal")
        }
      },
    )
  }
}

@Composable
private fun VoiceModelManagerCard(
  ttsState: TtsUiState,
  isBusy: Boolean,
  onSelectEngineType: (TtsEngineType) -> Unit,
  onSelectSystemVoice: (String) -> Unit,
  onRefreshSystemVoices: () -> Unit,
  onOpenSystemTtsSettings: () -> Unit,
  onSelectVoice: (String) -> Unit,
  onDownloadVoice: (String) -> Unit,
  onDeleteVoice: (String) -> Unit,
  onDismissDownloadError: () -> Unit,
  onOpenCustomImport: () -> Unit,
) {
  var catalogExpanded by rememberSaveable { mutableStateOf(false) }
  var systemVoicesExpanded by rememberSaveable { mutableStateOf(false) }
  val engineType = ttsState.engineType
  val isSystemSectionVisible = engineType == TtsEngineType.SYSTEM_NEURAL || engineType == TtsEngineType.HYBRID_AUTO
  val isSherpaSectionVisible = engineType == TtsEngineType.SHERPA_OFFLINE || engineType == TtsEngineType.HYBRID_AUTO
  val selectedSherpa = ttsState.selectedVoice
  val sherpaReady = selectedSherpa?.isInstalled == true
  val cloneModelReady = ttsState.selectedCloneModel?.isInstalled == true
  val cloneProfileReady = ttsState.selectedClonedVoice != null
  val systemReady = !ttsState.systemTtsLoading

  val isSelectedReady = when (engineType) {
    TtsEngineType.HYBRID_AUTO -> sherpaReady || systemReady
    TtsEngineType.SYSTEM_NEURAL -> systemReady
    TtsEngineType.SHERPA_OFFLINE -> sherpaReady
    TtsEngineType.CLONE_ZERO_SHOT -> cloneModelReady && cloneProfileReady
  }

  val statusLabel = when {
    engineType == TtsEngineType.CLONE_ZERO_SHOT && cloneModelReady && cloneProfileReady -> "Khusus Inggris"
    engineType == TtsEngineType.CLONE_ZERO_SHOT && !cloneModelReady -> "Unduh Model"
    engineType == TtsEngineType.CLONE_ZERO_SHOT -> "Pilih Sampel"
    engineType == TtsEngineType.HYBRID_AUTO && sherpaReady -> "Hibrida Siap"
    engineType == TtsEngineType.HYBRID_AUTO && ttsState.hasIndonesianSystemVoice -> "Indo HP Siap"
    engineType == TtsEngineType.HYBRID_AUTO && systemReady -> "Online Siap"
    engineType == TtsEngineType.SYSTEM_NEURAL && ttsState.systemTtsLoading -> "Memuat…"
    engineType == TtsEngineType.SYSTEM_NEURAL && ttsState.hasIndonesianSystemVoice -> "Indo HP Siap"
    engineType == TtsEngineType.SYSTEM_NEURAL -> "Perlu id-ID"
    sherpaReady -> "Indo Lokal Siap"
    else -> "Belum Terpasang"
  }

  val activeSubtitle = when (engineType) {
    TtsEngineType.HYBRID_AUTO -> {
      val sys = ttsState.selectedSystemVoice?.label?.substringBefore(" [") ?: "Google id-ID (Default)"
      val loc = if (sherpaReady) selectedSherpa.spec.name else "Sherpa Indo belum diunduh"
      "Online: $sys • Lokal: $loc"
    }
    TtsEngineType.SYSTEM_NEURAL -> ttsState.selectedSystemVoice?.label ?: if (ttsState.systemTtsLoading) {
      "Mendeteksi suara Google Bahasa Indonesia…"
    } else if (!ttsState.hasIndonesianSystemVoice) {
      "Paket suara id-ID belum terdeteksi di HP"
    } else {
      "Suara Indonesia Default HP"
    }
    TtsEngineType.SHERPA_OFFLINE -> selectedSherpa?.spec?.name ?: "Belum ada suara dipilih"
    TtsEngineType.CLONE_ZERO_SHOT -> {
      val cName = ttsState.selectedClonedVoice?.name ?: "Belum ada profil suara kloning"
      "Pocket TTS (Bahasa Inggris) • $cName"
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
          Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Column {
            Text(
              text = when (engineType) {
                TtsEngineType.HYBRID_AUTO -> "Mesin Hibrida Indonesia"
                TtsEngineType.SYSTEM_NEURAL -> "Mesin Google Bahasa Indonesia (HP)"
                TtsEngineType.SHERPA_OFFLINE -> "Mesin Lokal Indonesia (Sherpa-ONNX)"
                TtsEngineType.CLONE_ZERO_SHOT -> "Pocket TTS Zero-Shot (Bahasa Inggris)"
              },
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = activeSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Surface(
          color = if (isSelectedReady) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelectedReady) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      val modeRows = listOf(
        listOf(
          Triple(TtsEngineType.HYBRID_AUTO, "Hibrida Indo", "engine_hybrid_auto_button"),
          Triple(TtsEngineType.SYSTEM_NEURAL, "Google Indo", "engine_system_neural_button"),
        ),
        listOf(
          Triple(TtsEngineType.SHERPA_OFFLINE, "Sherpa Indo", "engine_sherpa_offline_button"),
          Triple(TtsEngineType.CLONE_ZERO_SHOT, "Pocket (EN)", "engine_clone_zero_shot_button"),
        ),
      )
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        modeRows.forEach { rowModes ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            rowModes.forEach { (modeType, shortTitle, tag) ->
              if (engineType == modeType) {
                FilledTonalButton(
                  onClick = { onSelectEngineType(modeType) },
                  enabled = !isBusy,
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag),
                ) {
                  Text(shortTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              } else {
                OutlinedButton(
                  onClick = { onSelectEngineType(modeType) },
                  enabled = !isBusy,
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(tag),
                ) {
                  Text(shortTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }
      }

      Text(
        text = when (engineType) {
          TtsEngineType.HYBRID_AUTO -> "Bahasa & logat Indonesia alami (Google id-ID saat online, fallback mulus ke Sherpa Piper id_ID saat offline). Jika profil kloning aktif, pitch F0 & resonansi 8-band Anda otomatis ditransfer."
          TtsEngineType.SYSTEM_NEURAL -> "Memakai suara Google Speech Services Bahasa Indonesia di HP Anda per frasa (3–8 kata). Mendukung transfer pitch & timbre 8-band dari profil kloning."
          TtsEngineType.SHERPA_OFFLINE -> "100% offline dengan model Piper Bahasa Indonesia (id_ID), kurva semitone otomatis, kontrol emosi, serta transfer timbre kloning."
          TtsEngineType.CLONE_ZERO_SHOT -> "Kloning zero-shot neural Pocket TTS (~189 MB). Catatan: kosakata model Pocket saat ini hanya mendukung Bahasa Inggris."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (engineType == TtsEngineType.CLONE_ZERO_SHOT) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Model Pocket TTS hanya berbahasa Inggris (teks Indonesia akan terbaca berlogat Inggris/bule). Untuk Bahasa & Logat Indonesia dengan timbre suara kloning Anda, gunakan Hibrida Indo, Google Indo, atau Sherpa Indo!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
            FilledTonalButton(
              onClick = { onSelectEngineType(TtsEngineType.HYBRID_AUTO) },
              enabled = !isBusy,
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("switch_pocket_to_hybrid_button"),
            ) {
              Text("Pindah ke Hibrida Indo (Logat Indonesia)")
            }
          }
        }
      }

      when (val dl = ttsState.downloadPhase) {
        is ModelDownloadPhase.Downloading -> {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(dl.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
              Text("${(dl.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            }
            LinearProgressIndicator(
              progress = { dl.progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
          }
        }
        is ModelDownloadPhase.Error -> {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = dl.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = onDismissDownloadError) { Text("Tutup") }
            }
          }
        }
        ModelDownloadPhase.Idle -> Unit
      }

      if (isSystemSectionVisible) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
              .weight(1f)
              .clip(MaterialTheme.shapes.medium)
              .clickable { systemVoicesExpanded = !systemVoicesExpanded }
              .testTag("toggle_system_voices_button"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Pilih Suara HP (${ttsState.systemVoices.size} ditemukan)",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Icon(
                imageVector = if (systemVoicesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (systemVoicesExpanded) "Tutup daftar suara HP" else "Buka daftar suara HP",
              )
            }
          }
          OutlinedButton(
            onClick = onRefreshSystemVoices,
            enabled = !isBusy && !ttsState.systemTtsLoading,
            modifier = Modifier.heightIn(min = 48.dp).testTag("refresh_system_voices_button"),
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Muat ulang suara HP", modifier = Modifier.size(18.dp))
          }
        }

        if (!ttsState.systemTtsLoading && !ttsState.hasIndonesianSystemVoice) {
          Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f), shape = MaterialTheme.shapes.medium) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Paket suara Bahasa Indonesia (id-ID) Google TTS di HP belum terpasang/terbaca. Jika dibiarkan, suara HP bisa memakai logat Inggris. Pasang data suara Indonesia di setelan HP atau pakai Sherpa Indo offline:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = onOpenSystemTtsSettings,
                  enabled = !isBusy,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_system_tts_settings_button"),
                  contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                  Text("Pasang Suara Indo HP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!sherpaReady && selectedSherpa != null && !selectedSherpa.spec.isCustom &&
                  ttsState.downloadPhase !is ModelDownloadPhase.Downloading
                ) {
                  FilledTonalButton(
                    onClick = { onDownloadVoice(selectedSherpa.spec.id) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick_download_sherpa_indo_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                  ) {
                    Text("Unduh Sherpa Indo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                } else if (sherpaReady && engineType != TtsEngineType.SHERPA_OFFLINE) {
                  FilledTonalButton(
                    onClick = { onSelectEngineType(TtsEngineType.SHERPA_OFFLINE) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("switch_to_sherpa_indo_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                  ) {
                    Text("Pakai Sherpa Indo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
              }
            }
          }
        }

        AnimatedVisibility(visible = systemVoicesExpanded && ttsState.systemVoices.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ttsState.systemVoices.forEach { sysVoice ->
              SystemVoiceItem(
                voice = sysVoice,
                isSelected = sysVoice.name == ttsState.selectedSystemVoice?.name,
                isBusy = isBusy,
                onSelect = { onSelectSystemVoice(sysVoice.name) },
              )
            }
          }
        }
      }

      if (isSherpaSectionVisible) {
        if (selectedSherpa != null && !selectedSherpa.isInstalled && !selectedSherpa.spec.isCustom &&
          ttsState.downloadPhase !is ModelDownloadPhase.Downloading
        ) {
          Button(
            onClick = { onDownloadVoice(selectedSherpa.spec.id) },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("download_selected_voice_button"),
          ) {
            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Unduh ${selectedSherpa.spec.name} (~${selectedSherpa.spec.approxSizeMb} MB)")
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { catalogExpanded = !catalogExpanded }
            .testTag("toggle_voice_catalog_button"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Katalog Model Lokal (${ttsState.voices.count { it.isInstalled }}/${ttsState.voices.size} terpasang) & Impor .onnx",
              style = MaterialTheme.typography.labelLarge,
            )
            Icon(
              imageVector = if (catalogExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = if (catalogExpanded) "Tutup katalog model" else "Buka katalog model",
            )
          }
        }

        AnimatedVisibility(visible = catalogExpanded) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ttsState.voices.forEach { voice ->
              VoiceCatalogItem(
                voice = voice,
                isSelected = voice.spec.id == ttsState.selectedVoiceId,
                isBusy = isBusy,
                onSelect = { onSelectVoice(voice.spec.id) },
                onDownload = { onDownloadVoice(voice.spec.id) },
                onDelete = { onDeleteVoice(voice.spec.id) },
              )
            }
            OutlinedButton(
              onClick = onOpenCustomImport,
              enabled = !isBusy,
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_custom_onnx_dialog_button"),
            ) {
              Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Impor Model Piper .onnx + tokens.txt Lokal")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SystemVoiceItem(
  voice: SystemVoiceInfo,
  isSelected: Boolean,
  isBusy: Boolean,
  onSelect: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ),
    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(voice.label, style = MaterialTheme.typography.titleSmall)
        Text(
          text = "${voice.localeTag} • ${if (voice.isLocal) "Offline di HP" else "Perlu Internet"}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FilledTonalButton(
        onClick = onSelect,
        enabled = !isBusy,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(if (isSelected) "Aktif" else "Pakai")
      }
    }
  }
}

@Composable
private fun VoiceCatalogItem(
  voice: InstalledVoiceState,
  isSelected: Boolean,
  isBusy: Boolean,
  onSelect: () -> Unit,
  onDownload: () -> Unit,
  onDelete: () -> Unit,
) {
  val sizeText = if (voice.isInstalled && voice.sizeBytes > 0L) {
    String.format(Locale.US, "%.1f MB terpasang", voice.sizeBytes / (1024f * 1024f))
  } else {
    "~${voice.spec.approxSizeMb} MB • ${voice.spec.languageLabel}"
  }

  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ),
    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(voice.spec.name, style = MaterialTheme.typography.titleSmall)
          Text(sizeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (voice.isInstalled) {
            FilledTonalButton(
              onClick = onSelect,
              enabled = !isBusy,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text(if (isSelected) "Aktif" else "Pakai")
            }
            IconButton(onClick = onDelete, enabled = !isBusy) {
              Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus model ${voice.spec.name}")
            }
          } else if (!voice.spec.isCustom) {
            FilledTonalButton(
              onClick = onDownload,
              enabled = !isBusy,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Unduh")
            }
          }
        }
      }
      Text(
        text = voice.spec.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogueHeaderCard(
  lineCount: Int,
  isBusy: Boolean,
  onAddLine: () -> Unit,
  onAddSfxLine: () -> Unit,
  onOpenScriptImport: () -> Unit,
  onResetSample: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    shape = MaterialTheme.shapes.large,
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("Naskah Dialog & SFX ($lineCount baris)", style = MaterialTheme.typography.titleMedium)
          Text(
            "Atur pitch, intonasi naik-turun, reverb, dan efek suara sintesis (@sfx) per baris.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
          onClick = onAddLine,
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("add_dialogue_line_button"),
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Tambah Ucapan")
        }
        FilledTonalButton(
          onClick = onAddSfxLine,
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("add_sfx_line_button"),
        ) {
          Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Tambah SFX")
        }
        OutlinedButton(
          onClick = onOpenScriptImport,
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("open_quick_script_button"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.Article, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Tempel Skrip")
        }
        OutlinedButton(
          onClick = onResetSample,
          enabled = !isBusy,
          modifier = Modifier.heightIn(min = 48.dp).testTag("reset_sample_dialogue_button"),
        ) {
          Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Contoh Kucing 40d")
        }
      }
    }
  }
}

@Composable
private fun SynthesisOutputCard(
  ttsState: TtsUiState,
  isBusy: Boolean,
  isCompactDock: Boolean = false,
  onGenerateAudio: () -> Unit,
  onCancelGenerate: () -> Unit = {},
  onTogglePlay: () -> Unit,
  onApplyToStudio: (Boolean) -> Unit,
  onShareWav: (Uri, String) -> Unit,
  onSaveWavAs: (Uri, String) -> Unit,
) {
  val sherpaReady = ttsState.selectedVoice?.isInstalled == true
  val systemReady = !ttsState.systemTtsLoading
  val hasAnyAssignedClone = ttsState.selectedClonedVoice != null || ttsState.dialogueLines.any { line ->
    !SherpaTtsEngine.isSfxLine(line) &&
      line.clonedVoiceId != null &&
      line.clonedVoiceId != DialogueLine.CLONE_NONE &&
      ttsState.clonedVoices.any { it.id == line.clonedVoiceId }
  }
  val cloneReady = ttsState.selectedCloneModel?.isInstalled == true && hasAnyAssignedClone
  val hasReadyModel = when (ttsState.engineType) {
    TtsEngineType.SYSTEM_NEURAL -> systemReady
    TtsEngineType.SHERPA_OFFLINE -> sherpaReady
    TtsEngineType.HYBRID_AUTO -> sherpaReady || systemReady
    TtsEngineType.CLONE_ZERO_SHOT -> cloneReady
  }
  val nonBlankLines = ttsState.dialogueLines.filter { it.text.isNotBlank() }
  val isSfxOnly = nonBlankLines.isNotEmpty() && nonBlankLines.all { SherpaTtsEngine.isSfxLine(it) }
  val canSynthesize = nonBlankLines.isNotEmpty() && (hasReadyModel || isSfxOnly)

  val innerContent: @Composable () -> Unit = {
    Column(
      modifier = if (isCompactDock) Modifier.fillMaxWidth() else Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (!isCompactDock) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
          Text("Hasil & Integrasi ke Render", style = MaterialTheme.typography.titleMedium)
        }
      }

      Button(
        onClick = onGenerateAudio,
        enabled = !isBusy && canSynthesize,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("generate_tts_button"),
        shape = MaterialTheme.shapes.medium,
      ) {
        Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
          when {
            isSfxOnly -> "Buat Suara Sintesis / SFX (.wav)"
            ttsState.engineType == TtsEngineType.CLONE_ZERO_SHOT -> "Render Pocket AI (Inggris) (.wav)"
            ttsState.selectedClonedVoice != null -> "Render Dubbing Indo (+ ${ttsState.selectedClonedVoice?.name})"
            else -> "Buat Suara Dialog Indo (.wav)"
          }
        )
      }

      if (!hasReadyModel && !isSfxOnly) {
        val isWaitingSystem = ttsState.engineType != TtsEngineType.SHERPA_OFFLINE &&
          ttsState.engineType != TtsEngineType.CLONE_ZERO_SHOT &&
          ttsState.systemTtsLoading
        val helpMsg = when {
          isWaitingSystem -> "Sedang memuat mesin suara Google / Sistem HP…"
          ttsState.engineType == TtsEngineType.CLONE_ZERO_SHOT && ttsState.selectedCloneModel?.isInstalled != true ->
            "Unduh Model Pocket TTS (~189 MB) di kartu Studio Kloning Suara untuk menjalankan kloning AI."
          ttsState.engineType == TtsEngineType.CLONE_ZERO_SHOT ->
            "Rekam atau impor file audio (.wav/.mp3/.m4a) lalu pilih profil suara kloning."
          else ->
            "Unduh atau impor model suara lokal di bagian atas untuk baris ucapan, atau pakai Hibrida / Google HP."
        }
        Text(
          text = helpMsg,
          style = MaterialTheme.typography.bodySmall,
          color = if (isWaitingSystem) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
      }

      when (val phase = ttsState.synthesisPhase) {
        is TtsSynthesisPhase.Generating -> {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = phase.detail,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              Spacer(Modifier.width(8.dp))
              OutlinedButton(
                onClick = onCancelGenerate,
                modifier = Modifier.heightIn(min = 48.dp).testTag("cancel_tts_synthesis_button"),
                contentPadding = PaddingValues(horizontal = 12.dp),
              ) {
                Text("Batal")
              }
            }
            LinearProgressIndicator(
              progress = { phase.progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            )
          }
        }
        is TtsSynthesisPhase.Ready -> {
          val durSec = phase.durationMs / 1000f
          val sizeKb = phase.sizeBytes / 1024f
          HorizontalDivider()
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
            shape = MaterialTheme.shapes.medium,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
              Column(modifier = Modifier.weight(1f)) {
                Text(phase.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = String.format(
                    Locale.US,
                    "%.1f detik • %.0f KB • %d baris (%s)",
                    durSec,
                    sizeKb,
                    phase.lineCount,
                    phase.voiceName,
                  ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
              onClick = onTogglePlay,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("play_tts_wav_button"),
            ) {
              Icon(
                imageVector = if (ttsState.isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(if (ttsState.isPreviewPlaying) "Henti" else "Putar")
            }
            OutlinedButton(
              onClick = { onShareWav(phase.wavUri, phase.fileName) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("share_tts_wav_button"),
              contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
              Icon(Icons.Default.Share, contentDescription = "Bagikan WAV", modifier = Modifier.size(18.dp))
            }
            OutlinedButton(
              onClick = { onSaveWavAs(phase.wavUri, phase.fileName) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("save_tts_wav_button"),
              contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
              Icon(Icons.Outlined.Download, contentDescription = "Simpan WAV", modifier = Modifier.size(18.dp))
            }
          }

          Button(
            onClick = { onApplyToStudio(true) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("apply_tts_match_duration_button"),
          ) {
            Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pakai ke Studio & Samakan Durasi (${String.format(Locale.US, "%.0f", kotlin.math.ceil(durSec))}d)")
          }
          OutlinedButton(
            onClick = { onApplyToStudio(false) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("apply_tts_keep_duration_button"),
          ) {
            Text("Pakai ke Studio (Durasi Video Tetap)")
          }
        }
        is TtsSynthesisPhase.Error -> {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
              )
              Text(
                text = phase.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
        TtsSynthesisPhase.Idle -> Unit
      }
    }
  }

  if (isCompactDock) {
    innerContent()
  } else {
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
      shape = MaterialTheme.shapes.large,
    ) {
      innerContent()
    }
  }
}
