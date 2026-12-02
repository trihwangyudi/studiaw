package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.render.SavedScript
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
  code: String,
  savedScripts: List<SavedScript>,
  onCodeChange: (String) -> Unit,
  onRunCodeAndPreview: () -> Unit,
  onImportScript: () -> Unit,
  onExportScript: () -> Unit,
  onResetDefault: () -> Unit,
  onSaveToLibrary: (String) -> Unit,
  onLoadFromLibrary: (SavedScript) -> Unit,
  onDeleteFromLibrary: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSaveDialog by remember { mutableStateOf(false) }
  var scriptTitle by remember { mutableStateOf("") }

  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text("Editor Adegan Three.js", style = MaterialTheme.typography.titleMedium)
            Text(
              "${code.lines().size} baris • ${code.length} karakter",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = onRunCodeAndPreview,
            modifier = Modifier.heightIn(min = 48.dp).testTag("editor_run_button"),
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Jalankan")
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilledTonalButton(
            onClick = onImportScript,
            modifier = Modifier.heightIn(min = 48.dp).testTag("import_script_button"),
          ) {
            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Impor .js")
          }
          OutlinedButton(
            onClick = onExportScript,
            modifier = Modifier.heightIn(min = 48.dp).testTag("export_script_button"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Ekspor .js")
          }
          OutlinedButton(
            onClick = { showSaveDialog = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("save_library_button"),
          ) {
            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Simpan ke Pustaka")
          }
          OutlinedButton(
            onClick = onResetDefault,
            modifier = Modifier.heightIn(min = 48.dp).testTag("reset_default_button"),
          ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset Ghibli")
          }
        }

        OutlinedTextField(
          value = code,
          onValueChange = onCodeChange,
          textStyle = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
          ),
          minLines = 14,
          maxLines = 24,
          label = { Text("Skrip Adegan (harus mengembalikan fungsi (t, i) => { ... })") },
          modifier = Modifier.fillMaxWidth().testTag("code_editor_input"),
        )
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pustaka Adegan Tersimpan", style = MaterialTheme.typography.titleMedium)
        if (savedScripts.isEmpty()) {
          Text(
            "Belum ada adegan tersimpan. Ketuk 'Simpan ke Pustaka' untuk menyimpan skrip Anda agar mudah dipakai ulang nanti.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          savedScripts.forEach { item ->
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
              shape = MaterialTheme.shapes.medium,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${item.code.lines().size} baris kode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  TextButton(onClick = { onLoadFromLibrary(item) }) {
                    Text("Muat")
                  }
                  IconButton(onClick = { onDeleteFromLibrary(item.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus adegan ${item.title}")
                  }
                }
              }
            }
          }
        }
      }
    }
    Spacer(Modifier.height(12.dp))
  }

  if (showSaveDialog) {
    AlertDialog(
      onDismissRequest = { showSaveDialog = false },
      title = { Text("Simpan ke Pustaka") },
      text = {
        OutlinedTextField(
          value = scriptTitle,
          onValueChange = { scriptTitle = it },
          label = { Text("Nama adegan") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onSaveToLibrary(scriptTitle)
          scriptTitle = ""
          showSaveDialog = false
        }) {
          Text("Simpan")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSaveDialog = false }) {
          Text("Batal")
        }
      },
    )
  }
}
