package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FilterFrames
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.RawOn
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AnimeStickerKind
import com.example.model.BuiltInPresets
import com.example.model.CameraCapabilities
import com.example.model.CreativeState
import com.example.model.FilterPreset
import com.example.model.FrameStyle
import com.example.model.ProManualState
import com.example.model.WhiteBalanceMode
import com.example.ui.components.LiquidGlassChip
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.LocalLiquidGlassPalette
import kotlin.math.roundToInt

private enum class ProControlTab(val label: String) {
    ISO("ISO"),
    SHUTTER("SHUTTER"),
    WB("WB"),
    FOCUS("FOCUS"),
    EV("EV")
}

@Composable
fun ProModeDeck(
    proState: ProManualState,
    capabilities: CameraCapabilities,
    onUpdatePro: ((ProManualState) -> ProManualState) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    var activeTab by remember { mutableStateOf(ProControlTab.EV) }

    val shutterLabel = remember(proState.shutterSpeedNs, proState.autoShutter) {
        if (proState.autoShutter) "AUTO"
        else {
            val sec = proState.shutterSpeedNs / 1_000_000_000.0
            if (sec >= 1.0) String.format("%.1fs", sec)
            else "1/${(1.0 / sec).roundToInt().coerceAtLeast(1)}s"
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick telemetry & assistant toggles row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassChip(
                label = when {
                    !capabilities.isLiveAnalysisSupported -> "Peaking (N/A)"
                    proState.focusPeakingEnabled -> "Peaking ON"
                    else -> "Peaking"
                },
                selected = proState.focusPeakingEnabled && capabilities.isLiveAnalysisSupported,
                leadingIcon = Icons.Filled.CenterFocusStrong,
                onClick = {
                    if (capabilities.isLiveAnalysisSupported) {
                        onUpdatePro { it.copy(focusPeakingEnabled = !it.focusPeakingEnabled) }
                    }
                },
                testTag = "pro_focus_peaking_chip"
            )
            LiquidGlassChip(
                label = when {
                    !capabilities.isLiveAnalysisSupported -> "Zebra (N/A)"
                    proState.zebraEnabled -> "Zebra ON"
                    else -> "Zebra"
                },
                selected = proState.zebraEnabled && capabilities.isLiveAnalysisSupported,
                leadingIcon = Icons.Filled.Gradient,
                onClick = {
                    if (capabilities.isLiveAnalysisSupported) {
                        onUpdatePro { it.copy(zebraEnabled = !it.zebraEnabled) }
                    }
                },
                testTag = "pro_zebra_chip"
            )
            LiquidGlassChip(
                label = when {
                    !capabilities.isLiveAnalysisSupported -> "Histogram (N/A)"
                    proState.showHistogram -> "Histogram ON"
                    else -> "Histogram"
                },
                selected = proState.showHistogram && capabilities.isLiveAnalysisSupported,
                onClick = {
                    if (capabilities.isLiveAnalysisSupported) {
                        onUpdatePro { it.copy(showHistogram = !it.showHistogram) }
                    }
                },
                testTag = "pro_histogram_chip"
            )
            LiquidGlassChip(
                label = if (capabilities.isRawSupported) {
                    if (proState.rawEnabled) "RAW+JPG" else "RAW Off"
                } else {
                    "JPG Only"
                },
                selected = proState.rawEnabled && capabilities.isRawSupported,
                leadingIcon = Icons.Filled.RawOn,
                onClick = {
                    if (capabilities.isRawSupported) {
                        onUpdatePro { it.copy(rawEnabled = !it.rawEnabled) }
                    }
                },
                testTag = "pro_raw_chip"
            )
        }

        // Pro control panel
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevated = true,
            contentPadding = PaddingValues(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Parameter selector row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProControlTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        val valueText = when (tab) {
                            ProControlTab.ISO -> if (proState.autoIso) "AUTO" else "${proState.iso}"
                            ProControlTab.SHUTTER -> shutterLabel
                            ProControlTab.WB -> proState.whiteBalance.label.take(5)
                            ProControlTab.FOCUS -> if (proState.autoFocus) "AF" else "${(proState.manualFocusNormalized * 100).roundToInt()}%"
                            ProControlTab.EV -> {
                                val evVal = proState.evIndex * capabilities.evStep
                                String.format("%+.1f", evVal)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) palette.primaryAccent.copy(alpha = 0.24f)
                                    else Color.Transparent
                                )
                                .clickable { activeTab = tab }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("pro_tab_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) palette.primaryAccent else palette.textSecondary
                            )
                            Text(
                                text = valueText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Active dial / slider
                when (activeTab) {
                    ProControlTab.ISO -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidGlassChip(
                                label = "Auto",
                                selected = proState.autoIso,
                                onClick = { onUpdatePro { it.copy(autoIso = !it.autoIso) } }
                            )
                            Slider(
                                value = proState.iso.toFloat(),
                                onValueChange = { v ->
                                    onUpdatePro { it.copy(autoIso = false, iso = v.roundToInt()) }
                                },
                                valueRange = capabilities.minIso.toFloat()..capabilities.maxIso.toFloat().coerceAtLeast(800f),
                                enabled = capabilities.isManualSensorSupported,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.primaryAccent,
                                    activeTrackColor = palette.primaryAccent
                                )
                            )
                        }
                        if (!capabilities.isManualSensorSupported) {
                            Text(
                                text = "Manual ISO hardware sensor unsupported on this camera; Auto AE active.",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    ProControlTab.SHUTTER -> {
                        val minNs = capabilities.minExposureNs.toFloat().coerceAtLeast(100_000f)
                        val maxNs = capabilities.maxExposureNs.toFloat().coerceAtMost(500_000_000f).coerceAtLeast(minNs + 1000f)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidGlassChip(
                                label = "Auto",
                                selected = proState.autoShutter,
                                onClick = { onUpdatePro { it.copy(autoShutter = !it.autoShutter) } }
                            )
                            Slider(
                                value = proState.shutterSpeedNs.toFloat().coerceIn(minNs, maxNs),
                                onValueChange = { v ->
                                    onUpdatePro { it.copy(autoShutter = false, shutterSpeedNs = v.toLong()) }
                                },
                                valueRange = minNs..maxNs,
                                enabled = capabilities.isManualSensorSupported,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.secondaryAccent,
                                    activeTrackColor = palette.secondaryAccent
                                )
                            )
                        }
                    }
                    ProControlTab.WB -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(WhiteBalanceMode.entries) { wb ->
                                LiquidGlassChip(
                                    label = "${wb.label} (${wb.kelvin}K)",
                                    selected = proState.whiteBalance == wb,
                                    leadingIcon = Icons.Filled.WbSunny,
                                    onClick = { onUpdatePro { it.copy(whiteBalance = wb) } }
                                )
                            }
                        }
                    }
                    ProControlTab.FOCUS -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidGlassChip(
                                label = "AF",
                                selected = proState.autoFocus,
                                onClick = { onUpdatePro { it.copy(autoFocus = !it.autoFocus) } }
                            )
                            Slider(
                                value = proState.manualFocusNormalized,
                                onValueChange = { v ->
                                    onUpdatePro { it.copy(autoFocus = false, manualFocusNormalized = v) }
                                },
                                valueRange = 0f..1f,
                                enabled = capabilities.minFocusDistance > 0f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.secondaryAccent,
                                    activeTrackColor = palette.secondaryAccent
                                )
                            )
                        }
                    }
                    ProControlTab.EV -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "EV",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary
                            )
                            Slider(
                                value = proState.evIndex.toFloat(),
                                onValueChange = { v ->
                                    onUpdatePro { it.copy(evIndex = v.roundToInt()) }
                                },
                                valueRange = capabilities.minEv.toFloat()..capabilities.maxEv.toFloat().coerceAtLeast(1f),
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.primaryAccent,
                                    activeTrackColor = palette.primaryAccent
                                )
                            )
                            LiquidGlassChip(
                                label = "Reset",
                                selected = proState.evIndex == 0,
                                onClick = { onUpdatePro { it.copy(evIndex = 0) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreativeFiltersDeck(
    creative: CreativeState,
    customPresets: List<FilterPreset>,
    onSelectPreset: (FilterPreset) -> Unit,
    onUpdateCreative: ((CreativeState) -> CreativeState) -> Unit,
    onAddSticker: (AnimeStickerKind) -> Unit,
    onSavePreset: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    val allPresets = remember(customPresets) { customPresets + BuiltInPresets.presets }
    val subTabs = listOf("Presets", "Beauty", "Color LUT", "Frames", "Stickers")

    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevated = true,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                subTabs.forEachIndexed { idx, title ->
                    LiquidGlassChip(
                        label = title,
                        selected = selectedSubTab == idx,
                        onClick = { selectedSubTab = idx },
                        testTag = "filters_subtab_$idx"
                    )
                }
            }

            when (selectedSubTab) {
                0 -> {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(allPresets, key = { it.id }) { preset ->
                            val selected = preset.id == creative.activeFilterId
                            val cardScale by animateFloatAsState(
                                targetValue = if (selected) 1.07f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "filter_card_scale"
                            )
                            Column(
                                modifier = Modifier
                                    .width(74.dp)
                                    .scale(cardScale)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) palette.primaryAccent.copy(alpha = 0.25f)
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) palette.primaryAccent else palette.glassBorderSubtle,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onSelectPreset(preset) }
                                    .padding(6.dp)
                                    .testTag("filter_preset_${preset.id}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(preset.previewTint),
                                                    palette.secondaryAccent.copy(alpha = 0.7f)
                                                )
                                            )
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (preset.isCustom) {
                                        IconButton(
                                            onClick = { onDeletePreset(preset.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete preset",
                                                tint = Color.Black.copy(alpha = 0.7f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                1 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FaceRetouchingNatural,
                                contentDescription = "Beauty",
                                tint = palette.primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Beauty Soft-Glow (${(creative.beautyIntensity * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Slider(
                            value = creative.beautyIntensity,
                            onValueChange = { v -> onUpdateCreative { it.copy(beautyIntensity = v) } },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.primaryAccent,
                                activeTrackColor = palette.primaryAccent
                            )
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoFixHigh,
                                contentDescription = "Background blur",
                                tint = palette.secondaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Portrait Bokeh (${(creative.portraitBlurStrength * 100).roundToInt()}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Slider(
                            value = creative.portraitBlurStrength,
                            onValueChange = { v -> onUpdateCreative { it.copy(portraitBlurStrength = v) } },
                            colors = SliderDefaults.colors(
                                thumbColor = palette.secondaryAccent,
                                activeTrackColor = palette.secondaryAccent
                            )
                        )
                    }
                }
                2 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GradeMiniSlider(
                            label = "Temp",
                            value = creative.customGrade.temperature,
                            range = -1f..1f,
                            onChange = { v ->
                                onUpdateCreative { it.copy(customGrade = it.customGrade.copy(temperature = v)) }
                            }
                        )
                        GradeMiniSlider(
                            label = "Sat",
                            value = creative.customGrade.saturation,
                            range = 0f..1.8f,
                            onChange = { v ->
                                onUpdateCreative { it.copy(customGrade = it.customGrade.copy(saturation = v)) }
                            }
                        )
                        GradeMiniSlider(
                            label = "Contrast",
                            value = creative.customGrade.contrast,
                            range = 0.6f..1.6f,
                            onChange = { v ->
                                onUpdateCreative { it.copy(customGrade = it.customGrade.copy(contrast = v)) }
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            LiquidGlassChip(
                                label = "Save LUT Preset",
                                selected = true,
                                leadingIcon = Icons.Filled.BookmarkAdd,
                                onClick = { showSaveDialog = true },
                                testTag = "save_custom_preset_button"
                            )
                        }
                    }
                }
                3 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(FrameStyle.entries) { frame ->
                                LiquidGlassChip(
                                    label = frame.label,
                                    selected = creative.frameStyle == frame,
                                    leadingIcon = Icons.Filled.FilterFrames,
                                    onClick = { onUpdateCreative { it.copy(frameStyle = frame) } }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Date & LumiCam Watermark",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary
                            )
                            Switch(
                                checked = creative.watermarkEnabled,
                                onCheckedChange = { checked ->
                                    onUpdateCreative { it.copy(watermarkEnabled = checked) }
                                }
                            )
                        }
                    }
                }
                else -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AnimeStickerKind.entries) { kind ->
                            LiquidGlassChip(
                                label = "${kind.emojiFallback} ${kind.label}",
                                selected = false,
                                leadingIcon = Icons.Filled.Add,
                                onClick = { onAddSticker(kind) },
                                testTag = "add_ar_sticker_${kind.name.lowercase()}"
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Custom Filter Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSavePreset(presetNameInput)
                        presetNameInput = ""
                        showSaveDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GradeMiniSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            modifier = Modifier.width(56.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
            colors = SliderDefaults.colors(
                thumbColor = palette.primaryAccent,
                activeTrackColor = palette.primaryAccent
            )
        )
    }
}
