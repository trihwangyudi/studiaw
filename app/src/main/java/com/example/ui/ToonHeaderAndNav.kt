package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.render.AnimationSourceType
import com.example.render.ToonAssetCategory
import com.example.render.ToonAssetItem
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
import java.io.File

@Composable
fun ToonStudioHeader(
  isCloudSaved: Boolean,
  sourceType: AnimationSourceType,
  sceneStatus: String,
  onSaveCloudClick: () -> Unit,
  onShowStatusInfo: () -> Unit,
  onOpenImportTab: () -> Unit,
  onExportToonProj: () -> Unit,
  onExportJson: () -> Unit,
  onToggleSourceType: () -> Unit,
  onResetScene: () -> Unit,
) {
  var menuOpen by remember { mutableStateOf(false) }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(ToonBg)
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(38.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(
          Brush.linearGradient(listOf(ToonPrimaryLight, ToonPrimary, Color(0xFF4F46E5))),
        )
        .border(1.dp, ToonCyan.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "T",
        color = Color.White,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
      )
    }

    Spacer(modifier = Modifier.width(10.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = ToonText, fontWeight = FontWeight.Bold)) {
            append("ToonForge ")
          }
          withStyle(SpanStyle(color = ToonCyan, fontWeight = FontWeight.Bold)) {
            append("2D")
          }
        },
        fontSize = 18.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = when (sourceType) {
          AnimationSourceType.LOTTIE -> "LOTTIE VECTOR STUDIO"
          AnimationSourceType.THREEJS_SCRIPT -> "GHIBLI THREE.JS ENGINE"
          AnimationSourceType.THREEJS_2D -> "2D ANIMATION STUDIO"
        },
        color = ToonTextMuted,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
        maxLines = 1,
      )
    }

    Surface(
      onClick = onSaveCloudClick,
      shape = RoundedCornerShape(12.dp),
      color = ToonSurfaceVariant,
      border = BorderStroke(1.dp, if (isCloudSaved) ToonOutline else ToonPrimary.copy(alpha = 0.6f)),
      modifier = Modifier
        .size(44.dp)
        .testTag("header_save_button"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = if (isCloudSaved) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
          contentDescription = "Save Project",
          tint = if (isCloudSaved) ToonCyan else ToonPrimaryLight,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    Spacer(modifier = Modifier.width(4.dp))

    IconButton(
      onClick = onShowStatusInfo,
      modifier = Modifier
        .size(44.dp)
        .testTag("header_status_button"),
    ) {
      Icon(
        imageVector = Icons.Filled.Notifications,
        contentDescription = sceneStatus,
        tint = ToonText,
        modifier = Modifier.size(21.dp),
      )
    }

    Spacer(modifier = Modifier.width(2.dp))

    Image(
      painter = painterResource(id = R.drawable.img_mascot_creature_1796972703706),
      contentDescription = "Switch Engine Mode",
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .border(1.5.dp, ToonPrimaryLight, CircleShape)
        .clickable(onClick = onToggleSourceType),
    )

    Box {
      IconButton(
        onClick = { menuOpen = true },
        modifier = Modifier
          .size(40.dp)
          .testTag("header_menu_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.MoreVert,
          contentDescription = "Studio Menu",
          tint = ToonTextMuted,
        )
      }
      DropdownMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        containerColor = ToonSurfaceVariant,
      ) {
        DropdownMenuItem(
          text = { Text("Cycle Engine (2D / Script / Lottie)", color = ToonText) },
          onClick = {
            menuOpen = false
            onToggleSourceType()
          },
        )
        DropdownMenuItem(
          text = { Text("Import File (Tab 2 • Nodes)", color = ToonCyan) },
          onClick = {
            menuOpen = false
            onOpenImportTab()
          },
        )
        DropdownMenuItem(
          text = { Text("Export Project (.toonproj)", color = ToonEmerald) },
          onClick = {
            menuOpen = false
            onExportToonProj()
          },
        )
        DropdownMenuItem(
          text = { Text("Export Scene/Script/Lottie JSON", color = ToonText) },
          onClick = {
            menuOpen = false
            onExportJson()
          },
        )
        HorizontalDivider(color = ToonOutline)
        DropdownMenuItem(
          text = { Text("Reset Starter Scene", color = ToonAmber) },
          onClick = {
            menuOpen = false
            onResetScene()
          },
        )
      }
    }
  }
}

@Composable
fun ToonTopModeTabs(
  selectedTab: TopStudioTab,
  onSelectTab: (TopStudioTab) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = ToonSurface,
    border = BorderStroke(1.dp, ToonOutline),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 4.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      TopStudioTab.entries.forEach { tab ->
        val selected = tab == selectedTab
        val icon = when (tab) {
          TopStudioTab.CREATE -> Icons.Filled.AutoAwesome
          TopStudioTab.NODES -> Icons.Filled.AccountTree
          TopStudioTab.SETTINGS -> Icons.Filled.Settings
        }
        val bgModifier = if (selected) {
          Modifier.background(
            Brush.horizontalGradient(listOf(ToonPrimary, Color(0xFF5335D1))),
            RoundedCornerShape(10.dp),
          )
        } else {
          Modifier
        }
        Row(
          modifier = Modifier
            .weight(1f)
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(bgModifier)
            .clickable { onSelectTab(tab) }
            .testTag("top_tab_${tab.name.lowercase()}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = if (selected) Color.White else ToonTextMuted,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (tab == TopStudioTab.NODES) "Nodes & Import" else tab.label,
            color = if (selected) Color.White else ToonTextMuted,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun ToonBottomBar(
  selectedTab: BottomNavTab,
  onSelectTab: (BottomNavTab) -> Unit,
) {
  Surface(
    color = Color(0xFF0E0D1B),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(color = ToonOutline, thickness = 1.dp)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BottomNavTab.entries.forEach { tab ->
          val active = tab == selectedTab
          if (tab == BottomNavTab.CREATE) {
            Column(
              modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { onSelectTab(tab) }
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .testTag("bottom_tab_create"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier = Modifier
                  .size(34.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.linearGradient(
                      if (active) listOf(ToonPrimaryLight, ToonPrimary)
                      else listOf(ToonSurfaceVariant, ToonSurfaceVariant),
                    ),
                  ),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = tab.label,
                  tint = if (active) Color.White else ToonTextMuted,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = tab.label,
                fontSize = 11.sp,
                color = if (active) ToonPrimaryLight else ToonTextMuted,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
              )
            }
          } else {
            val icon = when (tab) {
              BottomNavTab.PROJECTS -> if (active) Icons.Filled.Folder else Icons.Outlined.Folder
              BottomNavTab.ASSETS -> if (active) Icons.Filled.GridView else Icons.Outlined.GridView
              BottomNavTab.EXPORT -> if (active) Icons.Filled.IosShare else Icons.Outlined.IosShare
              BottomNavTab.CREATE -> Icons.Filled.Add
            }
            Column(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectTab(tab) }
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("bottom_tab_${tab.name.lowercase()}"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = if (active) ToonCyan else ToonTextMuted,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.height(3.dp))
              Text(
                text = tab.label,
                fontSize = 11.sp,
                color = if (active) ToonCyan else ToonTextMuted,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun AssetThumbnailArt(
  asset: ToonAssetItem,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  if (asset.isPngCutout && asset.assetUrl.contains("/user_assets/")) {
    val fileName = asset.assetUrl.substringAfterLast("/user_assets/")
    val bmp = remember(fileName) {
      runCatching {
        val file = File(File(context.filesDir, "toon_assets"), fileName)
        if (file.exists()) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
      }.getOrNull()
    }
    if (bmp != null) {
      Image(
        bitmap = bmp,
        contentDescription = asset.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize(),
      )
      return
    }
  }

  if (asset.customSpecJson.isNotBlank()) {
    val parsedColor = remember(asset.accentHex) {
      runCatching {
        Color(android.graphics.Color.parseColor(asset.accentHex.ifBlank { "#7C3AED" }))
      }.getOrDefault(ToonPrimary)
    }
    val catIcon = when (asset.category) {
      ToonAssetCategory.CHARACTER -> Icons.Filled.Face
      ToonAssetCategory.BACKGROUND -> Icons.Filled.Landscape
      ToonAssetCategory.MOVING_PROP -> Icons.Filled.DirectionsCar
      else -> Icons.Filled.Park
    }
    val badgeText = when (asset.category) {
      ToonAssetCategory.CHARACTER -> "AI RIG"
      ToonAssetCategory.BACKGROUND -> "3D SET"
      else -> "AI 3D"
    }
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(
          Brush.linearGradient(listOf(parsedColor.copy(alpha = 0.85f), Color(0xFF131126))),
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = catIcon,
        contentDescription = asset.name,
        tint = Color.White,
        modifier = Modifier.size(28.dp),
      )
      Text(
        text = badgeText,
        color = Color.White,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(4.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(Color.Black.copy(alpha = 0.55f))
          .padding(horizontal = 4.dp, vertical = 1.dp),
      )
    }
    return
  }

  when {
    asset.drawableResName == "img_mascot_creature_1796972703706" -> {
      Image(
        painter = painterResource(id = R.drawable.img_mascot_creature_1796972703706),
        contentDescription = asset.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize(),
      )
    }
    asset.drawableResName == "img_forest_bg_1796972703130" -> {
      Image(
        painter = painterResource(id = R.drawable.img_forest_bg_1796972703130),
        contentDescription = asset.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize(),
      )
    }
    asset.drawableResName == "img_forest_alt_1796972705025" -> {
      Image(
        painter = painterResource(id = R.drawable.img_forest_alt_1796972705025),
        contentDescription = asset.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize(),
      )
    }
    asset.category == ToonAssetCategory.CHARACTER -> {
      val isSpirit = asset.id.contains("spirit")
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(
            Brush.linearGradient(
              if (isSpirit) listOf(Color(0xFF581C87), Color(0xFF1E1B4B))
              else listOf(Color(0xFF92400E), Color(0xFF1F2937)),
            ),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Face,
          contentDescription = asset.name,
          tint = if (isSpirit) Color(0xFFF472B6) else ToonAmber,
          modifier = Modifier.size(26.dp),
        )
      }
    }
    asset.category == ToonAssetCategory.BACKGROUND -> {
      val isCity = asset.id.contains("city")
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(
            Brush.linearGradient(
              if (isCity) listOf(Color(0xFF1E293B), Color(0xFF0F172A))
              else listOf(Color(0xFF0369A1), Color(0xFF15803D)),
            ),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isCity) Icons.Filled.LocationCity else Icons.Filled.Landscape,
          contentDescription = asset.name,
          tint = if (isCity) ToonAmber else ToonCyan,
          modifier = Modifier.size(26.dp),
        )
      }
    }
    asset.category == ToonAssetCategory.MOVING_PROP -> {
      val propIcon = when {
        asset.fxType.contains("car") -> Icons.Filled.DirectionsCar
        asset.fxType.contains("scooter") -> Icons.Filled.TwoWheeler
        else -> Icons.Filled.AutoAwesome
      }
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(Brush.linearGradient(listOf(Color(0xFF155E75), Color(0xFF1E1B4B)))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = propIcon,
          contentDescription = asset.name,
          tint = ToonCyan,
          modifier = Modifier.size(26.dp),
        )
      }
    }
    asset.category == ToonAssetCategory.STATIC_PROP -> {
      val stIcon = when {
        asset.fxType.contains("lamp") -> Icons.Filled.Lightbulb
        asset.fxType.contains("bench") -> Icons.Filled.Weekend
        asset.fxType.contains("sign") -> Icons.Filled.Signpost
        else -> Icons.Filled.Park
      }
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(Brush.linearGradient(listOf(Color(0xFF14532D), Color(0xFF1E293B)))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = stIcon,
          contentDescription = asset.name,
          tint = ToonEmerald,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    asset.category == ToonAssetCategory.EFFECT -> {
      val isWind = asset.fxType == "wind"
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(
            Brush.radialGradient(
              if (isWind) listOf(Color(0xFF164E63), Color(0xFF0C1E2B))
              else listOf(Color(0xFF4C1D95), Color(0xFF1B1238)),
            ),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          if (isWind) {
            for (i in 1..4) {
              val y = size.height * (i * 0.2f)
              drawLine(
                color = ToonCyan.copy(alpha = 0.65f),
                start = Offset(size.width * 0.12f, y),
                end = Offset(size.width * 0.88f, y - 6f),
                strokeWidth = 3f,
              )
            }
          } else {
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(ToonPrimaryLight.copy(alpha = 0.35f), radius = size.minDimension * 0.32f, center = c)
            drawCircle(Color(0xFFE9D5FF), radius = size.minDimension * 0.14f, center = c)
          }
        }
        Icon(
          imageVector = Icons.Filled.AutoAwesome,
          contentDescription = asset.name,
          tint = if (isWind) ToonCyan else Color(0xFFF3E8FF),
          modifier = Modifier.size(22.dp),
        )
      }
    }
    asset.category == ToonAssetCategory.LOTTIE -> {
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(Brush.linearGradient(listOf(ToonPrimaryContainerOrDark, Color(0xFF1B1938)))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.Animation,
          contentDescription = asset.name,
          tint = ToonEmerald,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    else -> {
      Box(
        modifier = modifier
          .fillMaxSize()
          .background(ToonSurfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.AutoAwesome,
          contentDescription = asset.name,
          tint = ToonPink,
        )
      }
    }
  }
}

private val ToonPrimaryContainerOrDark = Color(0xFF281F54)
