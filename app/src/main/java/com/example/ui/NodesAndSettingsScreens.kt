package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.render.AnimationSourceType
import com.example.render.BatchSizeOption
import com.example.render.FpsOption
import com.example.render.GeminiAnimationService
import com.example.render.LottieBgOption
import com.example.render.RenderMode
import com.example.render.SsaaOption
import com.example.render.ToonNodeGraph
import com.example.render.VideoResolution
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ToonAmber
import com.example.ui.theme.ToonBg
import com.example.ui.theme.ToonCyan
import com.example.ui.theme.ToonEmerald
import com.example.ui.theme.ToonOutline
import com.example.ui.theme.ToonPink
import com.example.ui.theme.ToonPrimary
import com.example.ui.theme.ToonPrimaryLight
import com.example.ui.theme.ToonSurface
import com.example.ui.theme.ToonSurfaceVariant
import com.example.ui.theme.ToonText
import com.example.ui.theme.ToonTextMuted
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NodesScreen(
  uiState: StudioUiState,
  onImportAnyFile: () -> Unit,
  onImportCharacterPng: () -> Unit,
  onImportBackgroundPng: () -> Unit,
  onImportLottie: () -> Unit,
  onImportAudio: () -> Unit,
  onExportToonProj: () -> Unit,
  onSelectSourceType: (AnimationSourceType) -> Unit,
  onScriptChange: (String) -> Unit,
  onRunScript: (String) -> Unit,
  onLoadGhibliPreset: () -> Unit,
  onInsertSnippet: (String) -> Unit,
  onUpdateNodeGraph: ((ToonNodeGraph) -> ToonNodeGraph) -> Unit,
  onPreviewInCreate: () -> Unit,
) {
  val ng = uiState.sceneSpec.nodeGraph
  val scrollState = rememberScrollState()
  var scriptExpanded by remember { mutableStateOf(uiState.sourceType == AnimationSourceType.THREEJS_SCRIPT) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. TAB 2 UNIFIED FILE IMPORTER HUB
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonCyan.copy(alpha = 0.45f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.FileOpen, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(19.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Import File & Asset Studio",
              color = ToonText,
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Buka proyek .toonproj, skrip Three.js (.js), Lottie (.json), SVG/PNG, atau Audio.",
              color = ToonTextMuted,
              fontSize = 11.5.sp,
            )
          }
        }

        Button(
          onClick = onImportAnyFile,
          colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("btn_tab2_import_any"),
        ) {
          Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Import File (.toonproj / .js / .json / SVG)", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onImportCharacterPng,
            modifier = Modifier.height(44.dp).testTag("btn_tab2_import_char_png"),
          ) {
            Icon(Icons.Filled.Image, contentDescription = null, tint = ToonPrimaryLight, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text("Character SVG/PNG", fontSize = 12.sp, color = ToonText)
          }
          OutlinedButton(
            onClick = onImportBackgroundPng,
            modifier = Modifier.height(44.dp),
          ) {
            Text("Background SVG/PNG", fontSize = 12.sp, color = ToonEmerald)
          }
          OutlinedButton(
            onClick = onImportLottie,
            modifier = Modifier.height(44.dp),
          ) {
            Text("Lottie (.json)", fontSize = 12.sp, color = ToonCyan)
          }
          OutlinedButton(
            onClick = onImportAudio,
            modifier = Modifier.height(44.dp),
          ) {
            Icon(Icons.Filled.AudioFile, contentDescription = null, tint = ToonPink, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Audio", fontSize = 12.sp, color = ToonPink)
          }
          OutlinedButton(
            onClick = onExportToonProj,
            modifier = Modifier.height(44.dp).testTag("btn_tab2_export_toonproj"),
          ) {
            Icon(Icons.Filled.IosShare, contentDescription = null, tint = ToonAmber, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Export .toonproj", fontSize = 12.sp, color = ToonAmber)
          }
        }
      }
    }

    // 2. GHIBLIENGINE THREE.JS & TOONASSETS CODE STUDIO
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Code, contentDescription = null, tint = ToonEmerald, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("GhibliEngine & ToonAssets", color = ToonText, style = MaterialTheme.typography.titleMedium)
          }
          OutlinedButton(onClick = { scriptExpanded = !scriptExpanded }) {
            Text(if (scriptExpanded) "Hide Code" else "Edit Code", fontSize = 11.5.sp)
          }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AnimationSourceType.entries.forEach { src ->
            FilterChip(
              selected = uiState.sourceType == src,
              onClick = { onSelectSourceType(src) },
              label = { Text(src.label, fontSize = 11.5.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onLoadGhibliPreset,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF134E4A)),
            modifier = Modifier.weight(1f).height(44.dp).testTag("btn_load_ghibli_preset"),
          ) {
            Text("Ghibli Hill Preset", fontSize = 12.sp, color = Color.White)
          }
          Button(
            onClick = {
              onRunScript(uiState.threeJsScript)
              onPreviewInCreate()
            },
            colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
            modifier = Modifier.weight(1f).height(44.dp).testTag("btn_run_threejs_script"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Run Script", fontSize = 12.sp)
          }
        }

        if (scriptExpanded) {
          Text("Quick Call Snippets (ToonAssets)", color = ToonTextMuted, fontSize = 11.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
              "Char: Hero_Boy" to """const hero = ToonAssets.createCharacter("hero_boy");""",
              "Char: Spirit_Girl" to """const girl = ToonAssets.createCharacter("spirit_girl");""",
              "Char: Wolf_Cub" to """const wolf = ToonAssets.createCharacter("wolf_cub");""",
              "Set: CityStreet" to """const set = ToonAssets.createSet("city_street");""",
              "Set: HillSea" to """const set = ToonAssets.createSet("hill_sea");""",
              "Move: Motor" to """const motor = ToonAssets.createMovingProp("scooter");""",
              "Move: Mobil" to """const car = ToonAssets.createMovingProp("compact_car");""",
              "Move: Bola" to """const boulder = ToonAssets.createMovingProp("rolling_boulder");""",
              "Static: Oak" to """const tree = ToonAssets.createStaticProp("oak_tree");""",
              "Static: Lamp" to """const lamp = ToonAssets.createStaticProp("street_lamp");""",
            ).forEach { (label, code) ->
              AssistChip(
                onClick = { onInsertSnippet(code) },
                label = { Text(label, fontSize = 10.5.sp, color = ToonCyan) },
              )
            }
          }

          OutlinedTextField(
            value = uiState.threeJsScript,
            onValueChange = onScriptChange,
            label = { Text("Three.js GhibliEngine Script") },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = ToonText),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 180.dp, max = 320.dp)
              .testTag("threejs_script_editor"),
          )
        }
      }
    }

    // 3. Visual Node Pipeline Graph Preview Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.AccountTree, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Animation Node Pipeline",
            color = ToonText,
            style = MaterialTheme.typography.titleMedium,
          )
          Spacer(modifier = Modifier.weight(1f))
          OutlinedButton(onClick = onPreviewInCreate) {
            Text("Live Preview", fontSize = 12.sp)
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A0912))
            .padding(8.dp),
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val n1 = Offset(w * 0.16f, h * 0.30f)
            val n2 = Offset(w * 0.50f, h * 0.25f)
            val n3 = Offset(w * 0.50f, h * 0.75f)
            val n4 = Offset(w * 0.84f, h * 0.50f)

            fun drawWire(a: Offset, b: Offset, c: Color) {
              val p = Path().apply {
                moveTo(a.x, a.y)
                cubicTo((a.x + b.x) / 2f, a.y, (a.x + b.x) / 2f, b.y, b.x, b.y)
              }
              drawPath(p, color = c, style = Stroke(width = 3.dp.toPx()))
            }

            drawWire(n1, n2, ToonPrimaryLight.copy(alpha = 0.7f))
            drawWire(n1, n3, ToonCyan.copy(alpha = 0.7f))
            drawWire(n2, n4, ToonEmerald.copy(alpha = 0.7f))
            drawWire(n3, n4, ToonPink.copy(alpha = 0.7f))
          }

          NodePill(
            title = "Prompt & AI",
            subtitle = uiState.selectedStyle.label,
            dotColor = ToonPrimaryLight,
            modifier = Modifier.align(Alignment.TopStart),
          )
          NodePill(
            title = "Rig & Motion",
            subtitle = uiState.selectedMotion.label,
            dotColor = ToonEmerald,
            modifier = Modifier.align(Alignment.TopCenter),
          )
          NodePill(
            title = "Sets & FX",
            subtitle = "${(ng.parallaxDepth * 100).toInt()}% • ${uiState.sceneSpec.fxTypes.size} FX",
            dotColor = ToonCyan,
            modifier = Modifier.align(Alignment.BottomCenter),
          )
          NodePill(
            title = "WebGL / MP4",
            subtitle = "${uiState.resolution.shortLabel} @ ${uiState.fpsOption.fps}",
            dotColor = ToonAmber,
            modifier = Modifier.align(Alignment.CenterEnd),
          )
        }
      }
    }

    // 4. Sliders & Switches for Node Parameters
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Motion & Camera Node Parameters", color = ToonText, style = MaterialTheme.typography.titleSmall)

        NodeSlider(
          label = "Background Parallax Depth",
          value = ng.parallaxDepth,
          range = 0f..1f,
          valueLabel = "${(ng.parallaxDepth * 100).toInt()}%",
          onChange = { v -> onUpdateNodeGraph { it.copy(parallaxDepth = v) } },
        )
        NodeSlider(
          label = "Camera Pan / Zoom Drift",
          value = ng.cameraPanZoom,
          range = 0f..1f,
          valueLabel = "${(ng.cameraPanZoom * 100).toInt()}%",
          onChange = { v -> onUpdateNodeGraph { it.copy(cameraPanZoom = v) } },
        )
        NodeSlider(
          label = "Character Bounce Amplitude",
          value = ng.bounceAmplitude,
          range = 0f..1.5f,
          valueLabel = String.format(Locale.US, "%.2fx", ng.bounceAmplitude),
          onChange = { v -> onUpdateNodeGraph { it.copy(bounceAmplitude = v) } },
        )
        NodeSlider(
          label = "Particle Density (Fireflies)",
          value = ng.particleDensity,
          range = 0.1f..1f,
          valueLabel = "${(ng.particleDensity * 100).toInt()}%",
          onChange = { v -> onUpdateNodeGraph { it.copy(particleDensity = v) } },
        )
        NodeSlider(
          label = "Camera FOV",
          value = ng.cameraFovDeg,
          range = 26f..60f,
          valueLabel = "${ng.cameraFovDeg.toInt()}°",
          onChange = { v -> onUpdateNodeGraph { it.copy(cameraFovDeg = v) } },
        )

        HorizontalDivider(color = ToonOutline)

        NodeToggleRow(
          label = "Sparkle / Firefly Particles",
          checked = ng.enableSparkles,
          onChecked = { c -> onUpdateNodeGraph { it.copy(enableSparkles = c) } },
        )
        NodeToggleRow(
          label = "Wind Streak Ribbons",
          checked = ng.enableWindFx,
          onChecked = { c -> onUpdateNodeGraph { it.copy(enableWindFx = c) } },
        )
        NodeToggleRow(
          label = "360° Cinematic Orbit Swing",
          checked = ng.cameraOrbit360,
          onChecked = { c -> onUpdateNodeGraph { it.copy(cameraOrbit360 = c) } },
        )
      }
    }
  }
}

@Composable
private fun NodePill(
  title: String,
  subtitle: String,
  dotColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = ToonSurfaceVariant,
    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.65f)),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
      Spacer(modifier = Modifier.width(5.dp))
      Column {
        Text(title, color = ToonText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = ToonTextMuted, fontSize = 9.sp)
      }
    }
  }
}

@Composable
private fun NodeSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  valueLabel: String,
  onChange: (Float) -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, color = ToonText, fontSize = 12.5.sp)
      Text(valueLabel, color = ToonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = ToonPrimaryLight,
        activeTrackColor = ToonPrimary,
        inactiveTrackColor = ToonOutline,
      ),
    )
  }
}

@Composable
private fun NodeToggleRow(
  label: String,
  checked: Boolean,
  onChecked: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, color = ToonText, fontSize = 13.sp)
    Switch(checked = checked, onCheckedChange = onChecked)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  uiState: StudioUiState,
  onSaveGeminiSettings: (String, String) -> Unit,
  onSelectSourceType: (AnimationSourceType) -> Unit,
  onSelectResolution: (VideoResolution) -> Unit,
  onSelectFps: (FpsOption) -> Unit,
  onSelectSsaa: (SsaaOption) -> Unit,
  onDurationChanged: (String) -> Unit,
  onDurationCommit: () -> Unit,
  onSelectRenderMode: (RenderMode) -> Unit,
  onSelectBatchSize: (BatchSizeOption) -> Unit,
  onSelectLottieBg: (LottieBgOption) -> Unit,
  onRefreshVoices: () -> Unit,
  onSelectSystemVoice: (String) -> Unit,
  onUpdateTtsParams: (String?, Float?, Float?) -> Unit,
  onSynthesizeTts: () -> Unit,
) {
  var apiKeyDraft by remember(uiState.geminiApiKey) { mutableStateOf(uiState.geminiApiKey) }
  var modelDraft by remember(uiState.geminiModelName) { mutableStateOf(uiState.geminiModelName) }
  var showKey by remember { mutableStateOf(false) }

  val scrollState = rememberScrollState()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ToonBg)
      .verticalScroll(scrollState)
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Key, contentDescription = null, tint = ToonPrimaryLight, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Gemini AI Configuration", color = ToonText, style = MaterialTheme.typography.titleMedium)
        }

        OutlinedTextField(
          value = apiKeyDraft,
          onValueChange = { apiKeyDraft = it },
          label = { Text("Gemini API Key (AIza...)") },
          visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showKey = !showKey }) {
              Icon(
                imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = "Toggle API Key visibility",
              )
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input"),
        )

        OutlinedTextField(
          value = modelDraft,
          onValueChange = { modelDraft = it },
          label = { Text("Gemini Model ID") },
          supportingText = { Text("Default: ${GeminiAnimationService.DEFAULT_MODEL} (auto-fallback if busy)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("settings_model_input"),
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(
            "gemini-3.5-flash-lite",
            "gemini-2.5-flash-lite",
            "gemini-3-flash-preview",
            "gemini-2.0-flash",
          ).forEach { suggestion ->
            FilterChip(
              selected = modelDraft.equals(suggestion, ignoreCase = true),
              onClick = { modelDraft = suggestion },
              label = { Text(suggestion, fontSize = 11.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
        }

        Button(
          onClick = { onSaveGeminiSettings(apiKeyDraft, modelDraft) },
          colors = ButtonDefaults.buttonColors(containerColor = ToonPrimary),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_save_gemini"),
        ) {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Save Gemini Settings")
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Filled.Tune, contentDescription = null, tint = ToonCyan, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Engine & Render Quality", color = ToonText, style = MaterialTheme.typography.titleMedium)
        }

        Text("Active Engine", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AnimationSourceType.entries.forEach { src ->
            FilterChip(
              selected = uiState.sourceType == src,
              onClick = { onSelectSourceType(src) },
              label = { Text(src.label) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ToonPrimary,
                selectedLabelColor = Color.White,
              ),
            )
          }
        }

        if (uiState.sourceType == AnimationSourceType.LOTTIE) {
          Text("Lottie Background", color = ToonTextMuted, fontSize = 12.sp)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LottieBgOption.entries.forEach { bg ->
              FilterChip(
                selected = uiState.lottieBg == bg,
                onClick = { onSelectLottieBg(bg) },
                label = { Text(bg.label) },
              )
            }
          }
        }

        Text("Resolution", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          VideoResolution.entries.forEach { res ->
            FilterChip(
              selected = uiState.resolution == res,
              onClick = { onSelectResolution(res) },
              label = { Text(res.label, fontSize = 11.5.sp) },
            )
          }
        }

        Text("Frame Rate (FPS)", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FpsOption.entries.forEach { fps ->
            FilterChip(
              selected = uiState.fpsOption == fps,
              onClick = { onSelectFps(fps) },
              label = { Text(fps.label, fontSize = 11.5.sp) },
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = uiState.durationText,
            onValueChange = onDurationChanged,
            label = { Text("Duration (sec)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = onDurationCommit,
            modifier = Modifier.height(52.dp),
          ) { Text("Apply") }
        }

        Text("Anti-Aliasing (SSAA)", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          SsaaOption.entries.forEach { ss ->
            FilterChip(
              selected = uiState.ssaaOption == ss,
              onClick = { onSelectSsaa(ss) },
              label = { Text(ss.label, fontSize = 11.5.sp) },
            )
          }
        }

        Text("Export Encoder Mode", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          RenderMode.entries.forEach { rm ->
            FilterChip(
              selected = uiState.renderMode == rm,
              onClick = { onSelectRenderMode(rm) },
              label = { Text(rm.label, fontSize = 11.5.sp) },
            )
          }
        }

        Text("Batch Memory Mode", color = ToonTextMuted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          BatchSizeOption.entries.forEach { b ->
            FilterChip(
              selected = uiState.batchSizeOption == b,
              onClick = { onSelectBatchSize(b) },
              label = { Text(b.label, fontSize = 11.5.sp) },
            )
          }
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(16.dp),
      color = ToonSurface,
      border = BorderStroke(1.dp, ToonOutline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = ToonPink, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("System TTS Voiceover", color = ToonText, style = MaterialTheme.typography.titleMedium)
          }
          IconButton(onClick = onRefreshVoices) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh Voices", tint = ToonTextMuted)
          }
        }

        OutlinedTextField(
          value = uiState.ttsSpeechText,
          onValueChange = { onUpdateTtsParams(it, null, null) },
          label = { Text("Voiceover Dialogue") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )

        if (uiState.systemVoices.isNotEmpty()) {
          Text("Available Device Voices", color = ToonTextMuted, fontSize = 12.sp)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            uiState.systemVoices.take(8).forEach { v ->
              FilterChip(
                selected = uiState.selectedSystemVoiceName == v.name,
                onClick = { onSelectSystemVoice(v.name) },
                label = { Text(v.label, fontSize = 11.sp) },
              )
            }
          }
        }

        NodeSlider(
          label = "Pitch",
          value = uiState.ttsPitch,
          range = 0.7f..1.4f,
          valueLabel = String.format(Locale.US, "%.2fx", uiState.ttsPitch),
          onChange = { onUpdateTtsParams(null, it, null) },
        )
        NodeSlider(
          label = "Speech Rate",
          value = uiState.ttsRate,
          range = 0.7f..1.4f,
          valueLabel = String.format(Locale.US, "%.2fx", uiState.ttsRate),
          onChange = { onUpdateTtsParams(null, null, it) },
        )

        Button(
          onClick = onSynthesizeTts,
          enabled = !uiState.isTtsBusy,
          colors = ButtonDefaults.buttonColors(containerColor = ToonPink),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_tts_synth"),
        ) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (uiState.isTtsBusy) "Synthesizing…" else "Synthesize Voiceover to Audio Track")
        }
      }
    }
  }
}
