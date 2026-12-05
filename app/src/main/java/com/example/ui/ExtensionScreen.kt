package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun ExtensionScreen(
  extensionCode: String,
  notificationsGranted: Boolean,
  onExtensionCodeChange: (String) -> Unit,
  onApplyExtension: () -> Unit,
  onImportExtension: () -> Unit,
  onClearExtension: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenBatterySettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text("Kesiapan Render Layar Padam", style = MaterialTheme.typography.titleMedium)
        }
        Text(
          "Aplikasi sudah memakai Foreground Service, Partial WakeLock, dan Virtual Display agar WebGL Three.js tetap berjalan saat layar mati.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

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
            Icon(
              imageVector = if (notificationsGranted) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
              contentDescription = null,
              tint = if (notificationsGranted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = if (notificationsGranted) "Izin Notifikasi Progres aktif" else "Aktifkan izin notifikasi untuk memantau render saat layar padam",
              style = MaterialTheme.typography.bodySmall,
            )
          }
          if (!notificationsGranted) {
            FilledTonalButton(
              onClick = onRequestNotificationPermission,
              modifier = Modifier.heightIn(min = 48.dp).testTag("request_notif_button"),
            ) {
              Text("Izinkan")
            }
          }
        }

        OutlinedButton(
          onClick = onOpenBatterySettings,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("battery_settings_button"),
        ) {
          Text("Buka Pengaturan Baterai (Pilih Tanpa Batasan)")
        }
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Default.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
          Column {
            Text("Ekstensi / Patch Engine Three.js (.js)", style = MaterialTheme.typography.titleMedium)
            Text(
              "Muat helper atau shader tambahan di atas GhibliEngine Three.js tanpa perlu compile ulang APK (Godot 4 memakai GDScript .gd & .gdshader).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(
            onClick = onImportExtension,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_extension_button"),
          ) {
            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Muat File .js")
          }
          OutlinedButton(
            onClick = onClearExtension,
            enabled = extensionCode.isNotBlank(),
            modifier = Modifier.heightIn(min = 48.dp).testTag("clear_extension_button"),
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Bersihkan ekstensi", modifier = Modifier.size(18.dp))
          }
        }

        OutlinedTextField(
          value = extensionCode,
          onValueChange = onExtensionCodeChange,
          textStyle = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            lineHeight = 17.sp,
          ),
          minLines = 7,
          maxLines = 14,
          placeholder = {
            Text("// Contoh: GhibliEngine.customHelper = ...;")
          },
          modifier = Modifier.fillMaxWidth().testTag("extension_editor_input"),
        )

        Button(
          onClick = onApplyExtension,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("apply_extension_button"),
        ) {
          Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Terapkan Ekstensi & Jalankan Ulang")
        }
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Panduan Update di Kemudian Hari", style = MaterialTheme.typography.titleSmall)
        Text(
          "1. Perubahan adegan, karakter, kamera, atau shader cukup lewat panel 'Kode Skrip Adegan' di tab Studio atau tab Ekstensi (.js) tanpa perlu rebuild APK.\n" +
            "2. Jika ingin mengubah UI aplikasi, kode native Android, atau versi Three.js/muxer yang dibundel, Anda bisa langsung mengubah proyek ini lagi di AI Studio atau mengekspor ZIP/GitHub dan membangun APK baru.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(Modifier.height(12.dp))
  }
}
