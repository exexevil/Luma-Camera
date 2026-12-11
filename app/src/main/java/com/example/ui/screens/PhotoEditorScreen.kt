package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AnimeStickerKind
import com.example.model.BuiltInPresets
import com.example.model.CropAspect
import com.example.model.FrameStyle
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.LocalLiquidGlassPalette
import com.example.viewmodel.LumiCamViewModel
import kotlin.math.roundToInt

@Composable
fun PhotoEditorScreen(
    viewModel: LumiCamViewModel,
    modifier: Modifier = Modifier
) {
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    val origBitmap by viewModel.editOriginalBitmap.collectAsStateWithLifecycle()
    val processedBitmap by viewModel.editProcessedBitmap.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSavingEdit.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()

    val state = editState ?: return
    val palette = LocalLiquidGlassPalette.current

    BackHandler { viewModel.closeEditor() }

    var activeToolTab by remember { mutableIntStateOf(0) } // 0=Adjust, 1=Filters, 2=Crop/Rotate, 3=Stickers/Text
    var showTextDialog by remember { mutableStateOf(false) }
    var textDraft by remember { mutableStateOf("") }

    val compareInteraction = remember { MutableInteractionSource() }
    val holdingBefore by compareInteraction.collectIsPressedAsState()

    val allPresets = remember(customPresets) { customPresets + BuiltInPresets.presets }

    LiquidGlassBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Editor Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = { viewModel.closeEditor() },
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Cancel editing",
                    testTag = "editor_cancel_button"
                )

                LiquidGlassChip(
                    label = if (holdingBefore) "Original" else "Hold Compare",
                    selected = holdingBefore,
                    leadingIcon = Icons.Filled.Compare,
                    onClick = {},
                    modifier = Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val down = event.changes.any { it.pressed }
                                viewModel.updateEditState { it.copy(showBeforeOnly = down) }
                            }
                        }
                    },
                    testTag = "editor_compare_button"
                )

                LiquidGlassChip(
                    label = if (isSaving) "Saving..." else "Save Copy",
                    selected = true,
                    leadingIcon = Icons.Filled.Check,
                    onClick = { if (!isSaving) viewModel.saveEditedCopy() },
                    testTag = "editor_save_copy_button"
                )
            }

            // Canvas Preview + Split-Screen Before/After Wipe + Interactive Overlays
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }
                val boxH = with(density) { maxHeight.toPx() }

                val displayBmp = if (state.showBeforeOnly || holdingBefore) origBitmap else processedBitmap
                if (origBitmap != null && processedBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        // Original layer (Before)
                        Image(
                            bitmap = origBitmap!!.asImageBitmap(),
                            contentDescription = "Original photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Edited layer clipped horizontally by compareWipePosition (After)
                        if (!state.showBeforeOnly && !holdingBefore) {
                            Image(
                                bitmap = displayBmp!!.asImageBitmap(),
                                contentDescription = "Edited photo",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        clip = true
                                        shape = GenericShape { size, _ ->
                                            moveTo(0f, 0f)
                                            lineTo(size.width * state.compareWipePosition, 0f)
                                            lineTo(size.width * state.compareWipePosition, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                    }
                            )

                            // Split wipe divider handle when wipe < 0.99f or draggable from right edge
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            ((state.compareWipePosition * boxW) - 18.dp.toPx()).roundToInt(),
                                            0
                                        )
                                    }
                                    .width(36.dp)
                                    .fillMaxHeight()
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val next = (state.compareWipePosition * boxW + drag.x) / boxW
                                            viewModel.updateEditState {
                                                it.copy(compareWipePosition = next.coerceIn(0.05f, 1f))
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (state.compareWipePosition < 0.98f) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(Color.White.copy(alpha = 0.85f))
                                    )
                                    LiquidGlassSurface(
                                        shape = CircleShape,
                                        elevated = true,
                                        accentGlow = true,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Text(
                                            text = "↔",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }
                                }
                            }
                        }

                        // Draggable Stickers on canvas
                        state.stickers.forEach { st ->
                            val sx = (st.normalizedX * boxW).roundToInt() - 36
                            val sy = (st.normalizedY * boxH).roundToInt() - 36
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(sx, sy) }
                                    .size(72.dp)
                                    .pointerInput(st.id) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val nx = (st.normalizedX * boxW + drag.x) / boxW
                                            val ny = (st.normalizedY * boxH + drag.y) / boxH
                                            viewModel.updateEditState { cur ->
                                                cur.copy(
                                                    stickers = cur.stickers.map {
                                                        if (it.id == st.id) it.copy(
                                                            normalizedX = nx.coerceIn(0.08f, 0.92f),
                                                            normalizedY = ny.coerceIn(0.08f, 0.92f)
                                                        ) else it
                                                    }
                                                )
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = st.kind.emojiFallback, fontSize = 28.sp)
                            }
                        }

                        // Draggable Text Overlays
                        state.textOverlays.forEach { txt ->
                            val tx = (txt.normalizedX * boxW).roundToInt() - 80
                            val ty = (txt.normalizedY * boxH).roundToInt() - 24
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(tx, ty) }
                                    .pointerInput(txt.id) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val nx = (txt.normalizedX * boxW + drag.x) / boxW
                                            val ny = (txt.normalizedY * boxH + drag.y) / boxH
                                            viewModel.updateEditState { cur ->
                                                cur.copy(
                                                    textOverlays = cur.textOverlays.map {
                                                        if (it.id == txt.id) it.copy(
                                                            normalizedX = nx.coerceIn(0.1f, 0.9f),
                                                            normalizedY = ny.coerceIn(0.1f, 0.9f)
                                                        ) else it
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = txt.text,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color(txt.colorArgb)
                                )
                            }
                        }

                        if (isSaving) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = palette.primaryAccent)
                            }
                        }
                    }
                }
            }

            // Tool Deck
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(26.dp),
                elevated = true,
                contentPadding = PaddingValues(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassChip("Adjust", activeToolTab == 0, { activeToolTab = 0 }, leadingIcon = Icons.Filled.Tune)
                        LiquidGlassChip("Filters", activeToolTab == 1, { activeToolTab = 1 })
                        LiquidGlassChip("Crop & Rotate", activeToolTab == 2, { activeToolTab = 2 }, leadingIcon = Icons.Filled.Crop)
                        LiquidGlassChip("Stickers & Text", activeToolTab == 3, { activeToolTab = 3 }, leadingIcon = Icons.Filled.TextFields)
                    }

                    when (activeToolTab) {
                        0 -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                EditSlider("Brightness", state.grade.exposure, -0.8f..0.8f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(exposure = v)) }
                                }
                                EditSlider("Contrast", state.grade.contrast, 0.5f..1.6f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(contrast = v)) }
                                }
                                EditSlider("Saturation", state.grade.saturation, 0f..1.8f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(saturation = v)) }
                                }
                                EditSlider("Sharpness", state.grade.sharpness, 0f..1f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(sharpness = v)) }
                                }
                                EditSlider("Clarity", state.grade.clarity, 0f..1f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(clarity = v)) }
                                }
                                EditSlider("Highlights", state.grade.highlights, -1f..1f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(highlights = v)) }
                                }
                                EditSlider("Shadows", state.grade.shadows, -1f..1f) { v ->
                                    viewModel.updateEditState { it.copy(grade = it.grade.copy(shadows = v)) }
                                }
                            }
                        }
                        1 -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(allPresets, key = { it.id }) { preset ->
                                    LiquidGlassChip(
                                        label = preset.name,
                                        selected = state.filterId == preset.id,
                                        onClick = { viewModel.applyEditFilterPreset(preset) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(FrameStyle.entries) { frame ->
                                    LiquidGlassChip(
                                        label = frame.label,
                                        selected = state.frameStyle == frame,
                                        onClick = { viewModel.updateEditState { it.copy(frameStyle = frame) } }
                                    )
                                }
                            }
                        }
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LiquidGlassChip(
                                        label = "Rotate 90°",
                                        selected = false,
                                        leadingIcon = Icons.Filled.Rotate90DegreesCw,
                                        onClick = {
                                            viewModel.updateEditState {
                                                it.copy(rotationQuarterTurns = (it.rotationQuarterTurns + 1) % 4)
                                            }
                                        }
                                    )
                                    LiquidGlassChip(
                                        label = "Flip",
                                        selected = state.flipHorizontal,
                                        leadingIcon = Icons.Filled.Flip,
                                        onClick = {
                                            viewModel.updateEditState { it.copy(flipHorizontal = !it.flipHorizontal) }
                                        }
                                    )
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(CropAspect.entries) { aspect ->
                                        LiquidGlassChip(
                                            label = aspect.label,
                                            selected = state.cropAspect == aspect,
                                            onClick = { viewModel.setCropAspect(aspect) }
                                        )
                                    }
                                }
                                EditSlider("Straighten", state.straightenDegrees, -25f..25f) { v ->
                                    viewModel.updateEditState { it.copy(straightenDegrees = v) }
                                }
                            }
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AnimeStickerKind.entries) { kind ->
                                        LiquidGlassChip(
                                            label = "${kind.emojiFallback} ${kind.label}",
                                            selected = false,
                                            leadingIcon = Icons.Filled.Add,
                                            onClick = { viewModel.addEditorSticker(kind) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LiquidGlassChip(
                                        label = "Add Text Overlay",
                                        selected = true,
                                        leadingIcon = Icons.Filled.TextFields,
                                        onClick = { showTextDialog = true }
                                    )
                                    if (state.stickers.isNotEmpty() || state.textOverlays.isNotEmpty()) {
                                        LiquidGlassChip(
                                            label = "Clear Overlays",
                                            selected = false,
                                            onClick = {
                                                viewModel.updateEditState {
                                                    it.copy(stickers = emptyList(), textOverlays = emptyList())
                                                }
                                            }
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

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Text Overlay") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Caption or Tag") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addEditorText(textDraft, 0xFFFFFFFF)
                        textDraft = ""
                        showTextDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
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
            modifier = Modifier.width(74.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = palette.primaryAccent,
                activeTrackColor = palette.primaryAccent
            )
        )
    }
}
