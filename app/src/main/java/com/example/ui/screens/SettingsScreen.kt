package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AccentSwatches
import com.example.model.AnimationIntensity
import com.example.model.AnimationProfile
import com.example.model.CaptureMode
import com.example.model.GridType
import com.example.model.LiquidGlassTheme
import com.example.model.MascotMood
import com.example.model.PhotoQuality
import com.example.model.SeasonalTheme
import com.example.model.VideoFpsOption
import com.example.ui.components.AnimeMascotCompanion
import com.example.ui.components.AnimeParticleLayer
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LiquidGlassSwitch
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionStatus
import com.example.ui.theme.LocalLiquidGlassPalette
import com.example.viewmodel.LumiCamViewModel

@Composable
fun SettingsScreen(
    viewModel: LumiCamViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalLiquidGlassPalette.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val capabilities by viewModel.cameraEngine.capabilities.collectAsStateWithLifecycle()

    var locationPermStatus by remember {
        mutableStateOf(PermissionHelper.getStatus(context, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    var showLocationDialog by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val next = PermissionHelper.onPermissionResult(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            granted
        )
        locationPermStatus = next
        viewModel.updateSettings { it.copy(saveLocationEnabled = granted) }
        if (!granted) {
            showLocationDialog = true
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = PermissionHelper.getStatus(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
                locationPermStatus = updated
                if (updated != PermissionStatus.GRANTED && settings.saveLocationEnabled) {
                    viewModel.updateSettings { it.copy(saveLocationEnabled = false) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LiquidGlassBackground(
        modifier = modifier,
        seasonalTheme = settings.seasonalTheme,
        profile = settings.animationProfile,
        intensity = settings.animationIntensity,
        reduceMotion = settings.reduceMotion
    ) {
        AnimeParticleLayer(
            enabled = settings.animeAnimationsEnabled,
            intensity = settings.animationIntensity,
            profile = settings.animationProfile,
            seasonalTheme = settings.seasonalTheme,
            reduceMotion = settings.reduceMotion,
            burstTrigger = 0
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Studio Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Liquid Glass aesthetics & anime motion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                if (settings.animeAnimationsEnabled) {
                    AnimeMascotCompanion(
                        mood = MascotMood.WAVING,
                        countdownNumber = null,
                        animeAnimationsEnabled = true,
                        intensity = settings.animationIntensity,
                        profile = settings.animationProfile,
                        reduceMotion = settings.reduceMotion,
                        onTapMascot = { viewModel.pokeMascot() },
                        size = 68.dp,
                        showSpeechBubble = false
                    )
                }
            }

            // 1. Animation Modes & Seasonal Backgrounds
            SettingsSectionCard(
                title = "Animation Profile & Season",
                icon = Icons.Filled.AutoAwesome,
                reduceMotion = settings.reduceMotion
            ) {
                Text(
                    text = "Animation Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimationProfile.entries.forEach { prof ->
                        LiquidGlassChip(
                            label = prof.label,
                            selected = settings.animationProfile == prof,
                            onClick = { viewModel.updateSettings { it.copy(animationProfile = prof) } },
                            testTag = "setting_profile_${prof.name.lowercase()}"
                        )
                    }
                }
                Text(
                    text = settings.animationProfile.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )

                Text(
                    text = "Seasonal Background",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeasonalTheme.entries.forEach { season ->
                        LiquidGlassChip(
                            label = season.label,
                            selected = settings.seasonalTheme == season,
                            onClick = { viewModel.updateSettings { it.copy(seasonalTheme = season) } },
                            testTag = "setting_season_${season.name.lowercase()}"
                        )
                    }
                }

                SettingsToggleRow(
                    title = "Reduce Motion",
                    subtitle = "Disable 3D tilt, floating particles & elastic motion",
                    icon = Icons.Filled.AccessibilityNew,
                    checked = settings.reduceMotion,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(reduceMotion = v) } },
                    testTag = "setting_reduce_motion"
                )
            }

            // 2. Appearance & Liquid Glass Themes
            SettingsSectionCard(
                title = "Liquid Glass Theme",
                icon = Icons.Filled.Palette,
                reduceMotion = settings.reduceMotion
            ) {
                SettingsToggleRow(
                    title = "Dark Mode",
                    subtitle = "Cinematic obsidian glass vs pastel daylight glass",
                    icon = Icons.Filled.DarkMode,
                    checked = settings.darkTheme,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(darkTheme = v) } },
                    testTag = "setting_dark_theme"
                )

                Text(
                    text = "Glass Palette",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassTheme.entries.forEach { theme ->
                        LiquidGlassChip(
                            label = theme.label,
                            selected = settings.glassTheme == theme,
                            onClick = { viewModel.updateSettings { it.copy(glassTheme = theme) } },
                            testTag = "setting_theme_${theme.name.lowercase()}"
                        )
                    }
                }

                Text(
                    text = "Accent Glow Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccentSwatches.forEachIndexed { idx, swatch ->
                        val argb = (swatch.toArgb().toLong() and 0xFFFFFFFFL)
                        val selected = settings.customAccentArgb == argb || Color(settings.customAccentArgb) == swatch
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    viewModel.updateSettings { it.copy(customAccentArgb = argb) }
                                }
                                .testTag("setting_accent_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected accent",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Cute Anime Animations
            SettingsSectionCard(
                title = "Anime Mascot & Effects",
                icon = Icons.Filled.Animation,
                reduceMotion = settings.reduceMotion
            ) {
                SettingsToggleRow(
                    title = "Anime Animations",
                    subtitle = "Lumi-chan mascot reactions, sparkles, hearts & petals",
                    icon = Icons.Filled.Animation,
                    checked = settings.animeAnimationsEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(animeAnimationsEnabled = v) } },
                    testTag = "setting_anime_animations"
                )

                SettingsToggleRow(
                    title = "Animated Shutter Character",
                    subtitle = "Cute kawaii face integrated inside the shutter orb",
                    icon = Icons.Filled.PhotoCamera,
                    checked = settings.shutterBuddyEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(shutterBuddyEnabled = v) } },
                    testTag = "setting_shutter_buddy"
                )

                Text(
                    text = "Animation Intensity",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimationIntensity.entries.forEach { lvl ->
                        LiquidGlassChip(
                            label = lvl.label,
                            selected = settings.animationIntensity == lvl,
                            onClick = { viewModel.updateSettings { it.copy(animationIntensity = lvl) } }
                        )
                    }
                }
            }

            // 4. Feedback & Privacy
            SettingsSectionCard(
                title = "Feedback & Metadata",
                icon = Icons.Filled.Vibration,
                reduceMotion = settings.reduceMotion
            ) {
                SettingsToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Tactile pulse on shutter, focus & dials",
                    icon = Icons.Filled.Vibration,
                    checked = settings.hapticFeedbackEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hapticFeedbackEnabled = v) } },
                    testTag = "setting_haptics"
                )
                SettingsToggleRow(
                    title = "Sound Effects",
                    subtitle = "Crystal shutter click & countdown chimes",
                    icon = Icons.Filled.VolumeUp,
                    checked = settings.soundEffectsEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(soundEffectsEnabled = v) } },
                    testTag = "setting_sounds"
                )
                SettingsToggleRow(
                    title = "Save Coarse Location",
                    subtitle = "Embed approximate GPS coordinates in photo EXIF",
                    icon = Icons.Filled.LocationOn,
                    checked = settings.saveLocationEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            val status = PermissionHelper.getStatus(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                            locationPermStatus = status
                            when (status) {
                                PermissionStatus.GRANTED -> {
                                    viewModel.updateSettings { it.copy(saveLocationEnabled = true) }
                                }
                                PermissionStatus.NEEDS_REQUEST -> {
                                    PermissionHelper.markLaunched(
                                        context,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                                PermissionStatus.SHOULD_SHOW_RATIONALE,
                                PermissionStatus.PERMANENTLY_DENIED -> {
                                    showLocationDialog = true
                                }
                            }
                        } else {
                            viewModel.updateSettings { it.copy(saveLocationEnabled = false) }
                        }
                    },
                    testTag = "setting_location"
                )
            }

            // 5. Photo & Video Quality
            SettingsSectionCard(
                title = "Photo & Video Quality",
                icon = Icons.Filled.Videocam,
                reduceMotion = settings.reduceMotion
            ) {
                Text(
                    text = "Photo Quality",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PhotoQuality.entries.forEach { q ->
                        LiquidGlassChip(
                            label = q.label,
                            selected = settings.photoQuality == q,
                            onClick = {
                                viewModel.updateSettings { it.copy(photoQuality = q) }
                                viewModel.rebindCamera()
                            }
                        )
                    }
                }

                Text(
                    text = "Video Resolution",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    capabilities.supportedVideoResolutions.forEach { res ->
                        LiquidGlassChip(
                            label = res.label,
                            selected = settings.videoResolution == res,
                            onClick = {
                                viewModel.updateSettings { it.copy(videoResolution = res) }
                                viewModel.rebindCamera()
                            }
                        )
                    }
                }

                Text(
                    text = "Video Frame Rate",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoFpsOption.entries.forEach { fps ->
                        LiquidGlassChip(
                            label = fps.label,
                            selected = settings.videoFps == fps,
                            onClick = {
                                viewModel.updateSettings { it.copy(videoFps = fps) }
                                viewModel.rebindCamera()
                            }
                        )
                    }
                }

                SettingsToggleRow(
                    title = "Video Stabilization",
                    subtitle = if (capabilities.isStabilizationSupported) {
                        "Electronic & optical video smoothing when supported"
                    } else {
                        "Hardware stabilization unavailable on active camera lens"
                    },
                    icon = Icons.Filled.Videocam,
                    checked = settings.videoStabilizationEnabled,
                    onCheckedChange = { v ->
                        viewModel.updateSettings { it.copy(videoStabilizationEnabled = v) }
                        viewModel.rebindCamera()
                    }
                )
            }

            // 6. Defaults & Framing Grid
            SettingsSectionCard(
                title = "Defaults & Framing",
                icon = Icons.Filled.GridOn,
                reduceMotion = settings.reduceMotion
            ) {
                Text(
                    text = "Default Camera Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(CaptureMode.PHOTO, CaptureMode.PORTRAIT, CaptureMode.NIGHT, CaptureMode.VIDEO).forEach { m ->
                        LiquidGlassChip(
                            label = m.label,
                            selected = settings.defaultCaptureMode == m,
                            onClick = { viewModel.updateSettings { it.copy(defaultCaptureMode = m) } }
                        )
                    }
                }

                Text(
                    text = "Grid Overlay Style",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GridType.entries.forEach { grid ->
                        LiquidGlassChip(
                            label = grid.label,
                            selected = settings.gridType == grid,
                            onClick = { viewModel.updateSettings { it.copy(gridType = grid) } }
                        )
                    }
                }
            }
        }
    }

    if (showLocationDialog) {
        val isPermDenied = locationPermStatus == PermissionStatus.PERMANENTLY_DENIED
        AlertDialog(
            onDismissRequest = { showLocationDialog = false },
            title = {
                Text(
                    text = if (isPermDenied) "Location Permission Disabled" else "Save Approximate Location"
                )
            },
            text = {
                Text(
                    text = if (isPermDenied) {
                        "Location access was permanently denied. Open App Settings to allow coarse location if you want photo EXIF geotags."
                    } else {
                        "LumiCam uses approximate location only to embed city-level EXIF tags into photos when this toggle is enabled."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLocationDialog = false
                        if (isPermDenied) {
                            PermissionHelper.openAppSettings(context)
                        } else {
                            PermissionHelper.markLaunched(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                            locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    }
                ) {
                    Text(if (isPermDenied) "Open Settings" else "Allow Location")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocationDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    reduceMotion: Boolean,
    content: @Composable () -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevated = true,
        reduceMotion = reduceMotion,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val palette = LocalLiquidGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.secondaryAccent,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            }
        }
        LiquidGlassSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
