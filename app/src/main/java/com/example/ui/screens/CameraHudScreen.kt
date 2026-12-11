package com.example.ui.screens

import android.Manifest
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.camera.ImageProcessor
import com.example.model.AnimeStickerKind
import com.example.model.AppSection
import com.example.model.AspectRatioOption
import com.example.model.CaptureMode
import com.example.model.FlashMode
import com.example.model.FrameStyle
import com.example.model.GridType
import com.example.model.MascotMood
import com.example.ui.components.AnimatedShutterButton
import com.example.ui.components.AnimeMascotCompanion
import com.example.ui.components.AnimeParticleLayer
import com.example.ui.components.CameraLoadingOverlay
import com.example.ui.components.FilterColorWaveOverlay
import com.example.ui.components.GlassZoomSelector
import com.example.ui.components.HistogramOverlay
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassChip
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassSurface
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionStatus
import com.example.ui.theme.LocalLiquidGlassPalette
import com.example.viewmodel.LumiCamViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun CameraHudScreen(
    viewModel: LumiCamViewModel,
    onNavigateToGallery: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalLiquidGlassPalette.current

    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val proState by viewModel.proState.collectAsStateWithLifecycle()
    val creative by viewModel.creativeState.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()
    val galleryItems by viewModel.galleryItems.collectAsStateWithLifecycle()

    val isCameraReady by viewModel.cameraEngine.isCameraReady.collectAsStateWithLifecycle()
    val cameraError by viewModel.cameraEngine.cameraError.collectAsStateWithLifecycle()
    val capabilities by viewModel.cameraEngine.capabilities.collectAsStateWithLifecycle()
    val zoomRatio by viewModel.cameraEngine.zoomRatio.collectAsStateWithLifecycle()
    val histogram by viewModel.cameraEngine.histogram.collectAsStateWithLifecycle()
    val peakingBmp by viewModel.cameraEngine.focusPeakingBitmap.collectAsStateWithLifecycle()
    val zebraBmp by viewModel.cameraEngine.zebraBitmap.collectAsStateWithLifecycle()
    val audioAmplitude by viewModel.cameraEngine.audioAmplitude.collectAsStateWithLifecycle()

    var cameraPermStatus by remember {
        mutableStateOf(PermissionHelper.getStatus(context, Manifest.permission.CAMERA))
    }
    var audioPermStatus by remember {
        mutableStateOf(PermissionHelper.getStatus(context, Manifest.permission.RECORD_AUDIO))
    }
    var showAudioDialog by remember { mutableStateOf(false) }

    val hasCameraPermission = cameraPermStatus == PermissionStatus.GRANTED
    val hasAudioPermission = audioPermStatus == PermissionStatus.GRANTED

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val next = PermissionHelper.onPermissionResult(context, Manifest.permission.CAMERA, granted)
        cameraPermStatus = next
        if (!granted) {
            viewModel.onCameraPermissionRevoked()
            previewViewRef = null
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val next = PermissionHelper.onPermissionResult(context, Manifest.permission.RECORD_AUDIO, granted)
        audioPermStatus = next
        if (granted) {
            showAudioDialog = false
            viewModel.onShutterPressed(hasAudioPermission = true, onRequestAudio = {})
        } else {
            showAudioDialog = true
        }
    }

    // Recheck all permissions whenever the app resumes from background or App Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val prevCamGranted = cameraPermStatus == PermissionStatus.GRANTED
                val updatedCam = PermissionHelper.getStatus(context, Manifest.permission.CAMERA)
                val updatedAudio = PermissionHelper.getStatus(context, Manifest.permission.RECORD_AUDIO)
                cameraPermStatus = updatedCam
                audioPermStatus = updatedAudio

                if (prevCamGranted && updatedCam != PermissionStatus.GRANTED) {
                    viewModel.onCameraPermissionRevoked()
                    previewViewRef = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Prompt for CAMERA permission on initial launch only if never asked before
    LaunchedEffect(Unit) {
        val status = PermissionHelper.getStatus(context, Manifest.permission.CAMERA)
        cameraPermStatus = status
        if (status == PermissionStatus.NEEDS_REQUEST &&
            !PermissionHelper.wasAskedBefore(context, Manifest.permission.CAMERA)
        ) {
            PermissionHelper.markLaunched(context, Manifest.permission.CAMERA)
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionPrompt(
            status = cameraPermStatus,
            animeEnabled = settings.animeAnimationsEnabled,
            intensity = settings.animationIntensity,
            profile = settings.animationProfile,
            seasonalTheme = settings.seasonalTheme,
            reduceMotion = settings.reduceMotion,
            onRequestPermission = {
                PermissionHelper.clearPermanentlyDeniedForRetry(context, Manifest.permission.CAMERA)
                PermissionHelper.markLaunched(context, Manifest.permission.CAMERA)
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onOpenSettings = {
                if (!PermissionHelper.openAppSettings(context)) {
                    viewModel.showToast("Open Android Settings -> Apps -> LumiCam to allow Camera access", isError = true)
                }
            },
            modifier = modifier
        )
        return
    }

    // Build real-time ColorMatrix filter for PreviewView
    val liveRenderEffect = remember(creative.customGrade, creative.beautyIntensity, hud.captureMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val effectiveGrade = if (hud.captureMode == CaptureMode.NIGHT) {
                creative.customGrade.copy(exposure = (creative.customGrade.exposure + 0.16f).coerceAtMost(0.8f))
            } else {
                creative.customGrade
            }
            val cm = ImageProcessor.buildColorMatrix(effectiveGrade, creative.beautyIntensity)
            android.graphics.RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
                .asComposeRenderEffect()
        } else {
            null
        }
    }

    DisposableEffect(lifecycleOwner, previewViewRef) {
        val pv = previewViewRef
        if (pv != null && hasCameraPermission) {
            viewModel.attachCamera(pv, lifecycleOwner)
        }
        onDispose {
            if (pv != null) {
                viewModel.detachCamera(pv)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Live CameraX PreviewView with GPU RenderEffect
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { pv ->
                    pv.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    pv.scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = pv
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (liveRenderEffect != null) {
                        renderEffect = liveRenderEffect
                    }
                }
        )

        // Fallback soft tint overlay on API < 31
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && creative.activeFilterId != "original") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.primaryAccent.copy(alpha = 0.09f))
            )
        }

        // 2. Focus Peaking & Zebra Overlays (Pro Mode)
        if (hud.currentSection == AppSection.PRO && proState.focusPeakingEnabled && peakingBmp != null) {
            Image(
                bitmap = peakingBmp!!.asImageBitmap(),
                contentDescription = "Focus peaking overlay",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (hud.currentSection == AppSection.PRO && proState.zebraEnabled && zebraBmp != null) {
            Image(
                bitmap = zebraBmp!!.asImageBitmap(),
                contentDescription = "Zebra exposure overlay",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 3. Aspect ratio framing mask + Grid Lines + Frame Style preview
        AspectMaskAndGridOverlay(
            aspectRatio = hud.aspectRatio,
            gridType = settings.gridType,
            frameStyle = creative.frameStyle
        )

        // 4. Draggable Live AR Stickers Overlay
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }

            creative.arStickers.forEach { sticker ->
                val xPx = (sticker.normalizedX * widthPx).roundToInt() - 42
                val yPx = (sticker.normalizedY * heightPx).roundToInt() - 42
                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .size(84.dp)
                        .pointerInput(sticker.id) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val nextX = (sticker.normalizedX * widthPx + dragAmount.x) / widthPx
                                val nextY = (sticker.normalizedY * heightPx + dragAmount.y) / heightPx
                                viewModel.moveLiveArSticker(sticker.id, nextX, nextY)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = CircleShape,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Text(
                            text = sticker.kind.emojiFallback,
                            fontSize = 26.sp,
                            color = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(palette.danger)
                            .clickable { viewModel.removeLiveArSticker(sticker.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove sticker",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // 4b. Filter Color Wave Sweep
        FilterColorWaveOverlay(
            trigger = hud.filterWaveTrigger,
            waveColor = Color(hud.filterWaveColorArgb),
            reduceMotion = settings.reduceMotion
        )

        // 5. Anime Floating Particles & Shutter Burst
        AnimeParticleLayer(
            enabled = settings.animeAnimationsEnabled && hud.mascotOverlayVisible,
            intensity = settings.animationIntensity,
            profile = settings.animationProfile,
            seasonalTheme = settings.seasonalTheme,
            reduceMotion = settings.reduceMotion,
            burstTrigger = hud.particleBurstTrigger
        )

        // 5b. Animated Photo Capture Fly Confirmation
        var showFlyPreview by remember { mutableStateOf(false) }
        LaunchedEffect(hud.captureFlyTrigger) {
            if (hud.captureFlyTrigger > 0 && !settings.reduceMotion) {
                showFlyPreview = true
                delay(520)
                showFlyPreview = false
            }
        }
        val flyProgress by animateFloatAsState(
            targetValue = if (showFlyPreview) 1f else 0f,
            animationSpec = tween(480),
            label = "capture_fly"
        )
        if (showFlyPreview && hud.lastCapturedUri != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val startX = maxWidth * 0.5f - 36.dp
                val startY = maxHeight * 0.45f - 36.dp
                val endX = 32.dp
                val endY = maxHeight - 160.dp
                val curX = startX + (endX - startX) * flyProgress
                val curY = startY + (endY - startY) * flyProgress
                val curScale = 1.1f - (0.6f * flyProgress)
                LiquidGlassSurface(
                    modifier = Modifier
                        .offset(x = curX, y = curY)
                        .size(72.dp)
                        .graphicsLayer {
                            scaleX = curScale
                            scaleY = curScale
                            alpha = 1f - flyProgress * 0.35f
                        },
                    shape = RoundedCornerShape(16.dp),
                    elevated = true,
                    accentGlow = true
                ) {
                    AsyncImage(
                        model = hud.lastCapturedUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // 6. Tap-to-focus reticle
        hud.tapFocusNormalized?.let { pt ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val x = (maxWidth * pt.x) - 34.dp
                val y = (maxHeight * pt.y) - 34.dp
                Box(
                    modifier = Modifier
                        .offset(x = x, y = y)
                        .size(68.dp)
                        .border(2.dp, palette.primaryAccent, CircleShape)
                        .background(palette.primaryAccent.copy(alpha = 0.14f), CircleShape)
                )
            }
        }

        // 7. Shutter Flash Pulse
        val flashAlpha by animateFloatAsState(
            targetValue = if (hud.shutterFlashPulse) 0.75f else 0f,
            animationSpec = tween(120),
            label = "shutter_flash"
        )
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        // 8. Center Countdown Display
        AnimatedVisibility(
            visible = hud.countdownSeconds != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            LiquidGlassSurface(
                shape = CircleShape,
                elevated = true,
                accentGlow = true,
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 22.dp)
            ) {
                Text(
                    text = "${hud.countdownSeconds ?: ""}",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 64.sp),
                    color = Color.White
                )
            }
        }

        // 9. Error Banner with Recovery Retry if device camera unavailable
        if (cameraError != null) {
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                contentPadding = PaddingValues(20.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = cameraError ?: "",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { viewModel.retryCamera() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("retry_camera_button")
                    ) {
                        Text("Retry Camera", color = Color.White)
                    }
                }
            }
        }

        // 10. TOP LIQUID GLASS UTILITY BAR
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassIconButton(
                        onClick = { viewModel.cycleFlashMode() },
                        icon = when (hud.flashMode) {
                            FlashMode.AUTO -> Icons.Filled.FlashAuto
                            FlashMode.ON -> Icons.Filled.FlashOn
                            FlashMode.TORCH -> Icons.Filled.Highlight
                            FlashMode.OFF -> Icons.Filled.FlashOff
                        },
                        contentDescription = "Flash ${hud.flashMode.label}",
                        active = hud.flashMode != FlashMode.OFF,
                        size = 44.dp,
                        testTag = "top_flash_button"
                    )

                    LiquidGlassChip(
                        label = "HDR",
                        selected = hud.hdrEnabled,
                        leadingIcon = Icons.Filled.HdrOn,
                        onClick = { viewModel.toggleHdr() },
                        testTag = "top_hdr_button"
                    )

                    LiquidGlassChip(
                        label = hud.timerOption.label,
                        selected = hud.timerOption.seconds > 0,
                        leadingIcon = Icons.Filled.Timer,
                        onClick = { viewModel.cycleTimer() },
                        testTag = "top_timer_button"
                    )

                    LiquidGlassChip(
                        label = hud.aspectRatio.label,
                        selected = false,
                        leadingIcon = Icons.Filled.AspectRatio,
                        onClick = { viewModel.cycleAspectRatio() },
                        testTag = "top_aspect_button"
                    )

                    LiquidGlassIconButton(
                        onClick = { viewModel.cycleGridType() },
                        icon = Icons.Filled.GridOn,
                        contentDescription = "Grid ${settings.gridType.label}",
                        active = settings.gridType != GridType.NONE,
                        size = 44.dp,
                        testTag = "top_grid_button"
                    )

                    if (settings.animeAnimationsEnabled) {
                        LiquidGlassIconButton(
                            onClick = { viewModel.toggleMascotOverlay() },
                            icon = Icons.Filled.Face,
                            contentDescription = "Toggle mascot",
                            active = hud.mascotOverlayVisible,
                            size = 44.dp,
                            testTag = "top_mascot_toggle"
                        )
                    }
                }
            }

            // Recording clock + audio meter OR Pro Live Histogram
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (hud.isRecording) {
                    val mins = hud.recordingElapsedSec / 60
                    val secs = hud.recordingElapsedSec % 60
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        elevated = true,
                        accentGlow = true,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF3B6B))
                            )
                            Text(
                                text = String.format("%02d:%02d", mins, secs),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            if (hud.captureMode == CaptureMode.VIDEO || hud.captureMode == CaptureMode.SLOW_MOTION) {
                                // Live audio amplitude bar
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.2f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(audioAmplitude.toFloat().coerceIn(0.1f, 1f))
                                            .height(6.dp)
                                            .background(palette.primaryAccent)
                                    )
                                }
                                Icon(
                                    imageVector = if (hud.isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                    contentDescription = if (hud.isRecordingPaused) "Resume recording" else "Pause recording",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable { viewModel.togglePauseVideo() }
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (hud.currentSection == AppSection.PRO && proState.showHistogram) {
                    HistogramOverlay(histogram = histogram)
                }
            }
        }

        // 11. LOWER CONTROL DECK (positioned cleanly above floating bottom nav)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 14.dp, end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mascot companion & Zoom Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                if (settings.animeAnimationsEnabled && hud.mascotOverlayVisible) {
                    AnimeMascotCompanion(
                        mood = hud.mascotMood,
                        countdownNumber = hud.countdownSeconds,
                        animeAnimationsEnabled = true,
                        intensity = settings.animationIntensity,
                        profile = settings.animationProfile,
                        reduceMotion = settings.reduceMotion,
                        eyeLookTarget = hud.eyeLookNormalized,
                        onTapMascot = { viewModel.pokeMascot() },
                        size = 76.dp
                    )
                } else {
                    Spacer(modifier = Modifier.width(76.dp))
                }

                GlassZoomSelector(
                    currentZoom = zoomRatio,
                    minZoom = capabilities.minZoom,
                    maxZoom = capabilities.maxZoom,
                    onSelectZoom = { viewModel.setZoom(it) }
                )

                Spacer(modifier = Modifier.width(44.dp))
            }

            // Section-specific control panel
            when (hud.currentSection) {
                AppSection.PRO -> {
                    ProModeDeck(
                        proState = proState,
                        capabilities = capabilities,
                        onUpdatePro = { viewModel.updateProState(it) }
                    )
                }
                AppSection.FILTERS -> {
                    CreativeFiltersDeck(
                        creative = creative,
                        customPresets = customPresets,
                        onSelectPreset = { viewModel.selectFilterPreset(it) },
                        onUpdateCreative = { viewModel.updateCreativeState(it) },
                        onAddSticker = { viewModel.addLiveArSticker(it) },
                        onSavePreset = { viewModel.saveCurrentAsCustomPreset(it) },
                        onDeletePreset = { viewModel.deleteCustomPreset(it) }
                    )
                }
                else -> {
                    // Contextual Portrait / Time-Lapse / Exposure strip
                    if (hud.captureMode == CaptureMode.PORTRAIT) {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Bokeh",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                                Slider(
                                    value = creative.portraitBlurStrength,
                                    onValueChange = { v ->
                                        viewModel.updateCreativeState { it.copy(portraitBlurStrength = v) }
                                    },
                                    modifier = Modifier.width(170.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = palette.primaryAccent,
                                        activeTrackColor = palette.primaryAccent
                                    )
                                )
                            }
                        }
                    } else if (hud.captureMode == CaptureMode.TIME_LAPSE && !hud.isRecording) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 5).forEach { sec ->
                                LiquidGlassChip(
                                    label = "${sec}s int",
                                    selected = hud.timeLapseIntervalSec == sec,
                                    onClick = { viewModel.setTimeLapseInterval(sec) }
                                )
                            }
                        }
                    }

                    // Mode carousel
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        items(CaptureMode.entries) { mode ->
                            val label = if (mode == CaptureMode.SLOW_MOTION && !capabilities.isSlowMotionSupported) {
                                "Slow-Mo (N/A)"
                            } else {
                                mode.shortLabel
                            }
                            LiquidGlassChip(
                                label = label,
                                selected = hud.captureMode == mode,
                                onClick = {
                                    if (mode == CaptureMode.SLOW_MOTION && !capabilities.isSlowMotionSupported) {
                                        viewModel.showToast("High-speed slow-motion not supported by device hardware")
                                    } else {
                                        viewModel.selectCaptureMode(mode)
                                    }
                                },
                                testTag = "capture_mode_${mode.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Shutter Row (available across Camera, Pro Mode, and Filters!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gallery Thumbnail Preview
                val latest = galleryItems.firstOrNull()
                LiquidGlassSurface(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNavigateToGallery() }
                        .testTag("camera_gallery_thumb"),
                    shape = RoundedCornerShape(16.dp),
                    elevated = true
                ) {
                    if (latest != null) {
                        AsyncImage(
                            model = latest.uri,
                            contentDescription = "Latest photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = "Open Gallery",
                            tint = palette.textPrimary,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(24.dp)
                        )
                    }
                }

                AnimatedShutterButton(
                    isVideoMode = hud.captureMode == CaptureMode.VIDEO ||
                        hud.captureMode == CaptureMode.SLOW_MOTION ||
                        hud.captureMode == CaptureMode.TIME_LAPSE,
                    isRecording = hud.isRecording,
                    shutterBuddyEnabled = settings.shutterBuddyEnabled,
                    animeAnimationsEnabled = settings.animeAnimationsEnabled,
                    reduceMotion = settings.reduceMotion,
                    irisTrigger = hud.shutterIrisTrigger,
                    onClick = {
                        viewModel.onShutterPressed(
                            hasAudioPermission = hasAudioPermission,
                            onRequestAudio = {
                                val currentAudioStatus = PermissionHelper.getStatus(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                )
                                audioPermStatus = currentAudioStatus
                                when (currentAudioStatus) {
                                    PermissionStatus.GRANTED -> {
                                        viewModel.onShutterPressed(hasAudioPermission = true, onRequestAudio = {})
                                    }
                                    PermissionStatus.NEEDS_REQUEST -> {
                                        PermissionHelper.markLaunched(context, Manifest.permission.RECORD_AUDIO)
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                    PermissionStatus.SHOULD_SHOW_RATIONALE,
                                    PermissionStatus.PERMANENTLY_DENIED -> {
                                        showAudioDialog = true
                                    }
                                }
                            }
                        )
                    }
                )

                LiquidGlassIconButton(
                    onClick = { viewModel.toggleCameraLens() },
                    icon = Icons.Filled.FlipCameraAndroid,
                    contentDescription = "Switch front or rear camera",
                    size = 52.dp,
                    testTag = "camera_switch_lens"
                )
            }
        }

        // 12. Animated Anime Camera Loading Overlay
        CameraLoadingOverlay(
            visible = !isCameraReady,
            animeAnimationsEnabled = settings.animeAnimationsEnabled,
            intensity = settings.animationIntensity,
            profile = settings.animationProfile,
            seasonalTheme = settings.seasonalTheme,
            reduceMotion = settings.reduceMotion
        )
    }

    if (showAudioDialog) {
        val isPermDenied = audioPermStatus == PermissionStatus.PERMANENTLY_DENIED
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = {
                Text(
                    text = if (isPermDenied) "Microphone Disabled in Settings" else "Microphone Access for Video"
                )
            },
            text = {
                Text(
                    text = if (isPermDenied) {
                        "Microphone permission was permanently denied. Open App Settings to allow audio recording, or continue recording silent video."
                    } else {
                        "LumiCam uses your microphone only while recording Video or Slow-Motion clips so your videos include sound."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAudioDialog = false
                        if (isPermDenied) {
                            PermissionHelper.openAppSettings(context)
                        } else {
                            PermissionHelper.markLaunched(context, Manifest.permission.RECORD_AUDIO)
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                ) {
                    Text(if (isPermDenied) "Open Settings" else "Allow Microphone")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAudioDialog = false
                        viewModel.startVideoWithoutAudioIfDeclined()
                    }
                ) {
                    Text("Record Without Audio")
                }
            }
        )
    }
}

@Composable
private fun AspectMaskAndGridOverlay(
    aspectRatio: AspectRatioOption,
    gridType: GridType,
    frameStyle: FrameStyle
) {
    val palette = LocalLiquidGlassPalette.current
    Canvas(modifier = Modifier.fillMaxSize()) {
        val targetRatio = aspectRatio.ratio
        var frameLeft = 0f
        var frameTop = 0f
        var frameWidth = size.width
        var frameHeight = size.height

        if (targetRatio != null) {
            val viewRatio = size.width / size.height
            if (viewRatio < targetRatio) {
                frameHeight = size.width / targetRatio
                frameTop = (size.height - frameHeight) / 2f
            } else {
                frameWidth = size.height * targetRatio
                frameLeft = (size.width - frameWidth) / 2f
            }
            // Letterbox / pillarbox scrims
            if (frameTop > 0f) {
                drawRect(Color.Black.copy(alpha = 0.65f), Offset.Zero, Size(size.width, frameTop))
                drawRect(Color.Black.copy(alpha = 0.65f), Offset(0f, frameTop + frameHeight), Size(size.width, frameTop))
            }
            if (frameLeft > 0f) {
                drawRect(Color.Black.copy(alpha = 0.65f), Offset.Zero, Size(frameLeft, size.height))
                drawRect(Color.Black.copy(alpha = 0.65f), Offset(frameLeft + frameWidth, 0f), Size(frameLeft, size.height))
            }
        }

        // Grid overlay
        val lineColor = Color.White.copy(alpha = 0.36f)
        when (gridType) {
            GridType.NONE -> Unit
            GridType.THIRDS -> {
                for (i in 1..2) {
                    val x = frameLeft + frameWidth * (i / 3f)
                    val y = frameTop + frameHeight * (i / 3f)
                    drawLine(lineColor, Offset(x, frameTop), Offset(x, frameTop + frameHeight), 1.dp.toPx())
                    drawLine(lineColor, Offset(frameLeft, y), Offset(frameLeft + frameWidth, y), 1.dp.toPx())
                }
            }
            GridType.GOLDEN -> {
                val g1 = 0.382f
                val g2 = 0.618f
                listOf(g1, g2).forEach { f ->
                    drawLine(lineColor, Offset(frameLeft + frameWidth * f, frameTop), Offset(frameLeft + frameWidth * f, frameTop + frameHeight), 1.dp.toPx())
                    drawLine(lineColor, Offset(frameLeft, frameTop + frameHeight * f), Offset(frameLeft + frameWidth, frameTop + frameHeight * f), 1.dp.toPx())
                }
            }
            GridType.SQUARE -> {
                val side = minOf(frameWidth, frameHeight) * 0.82f
                val l = frameLeft + (frameWidth - side) / 2f
                val t = frameTop + (frameHeight - side) / 2f
                drawRect(lineColor, Offset(l, t), Size(side, side), style = Stroke(1.5.dp.toPx()))
            }
            GridType.CROSSHAIR -> {
                val cx = frameLeft + frameWidth / 2f
                val cy = frameTop + frameHeight / 2f
                drawLine(lineColor, Offset(cx - 24.dp.toPx(), cy), Offset(cx + 24.dp.toPx(), cy), 1.5.dp.toPx())
                drawLine(lineColor, Offset(cx, cy - 24.dp.toPx()), Offset(cx, cy + 24.dp.toPx()), 1.5.dp.toPx())
            }
        }

        // Live Frame preview border
        if (frameStyle != FrameStyle.NONE) {
            val borderBrush = when (frameStyle) {
                FrameStyle.LIQUID_PRISM -> Brush.linearGradient(listOf(palette.primaryAccent, palette.secondaryAccent, palette.tertiaryAccent))
                FrameStyle.SAKURA_POLAROID -> Brush.linearGradient(listOf(Color(0xFFFFF0F6), Color(0xFFFFE4F0)))
                FrameStyle.FILM_35MM -> Brush.linearGradient(listOf(Color(0xFF14141A), Color(0xFF22222A)))
                FrameStyle.MANGA_SPARKLE -> Brush.linearGradient(listOf(Color.White, Color(0xFFDDD6FE)))
                FrameStyle.NONE -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
            }
            drawRect(
                brush = borderBrush,
                topLeft = Offset(frameLeft + 4.dp.toPx(), frameTop + 4.dp.toPx()),
                size = Size(frameWidth - 8.dp.toPx(), frameHeight - 8.dp.toPx()),
                style = Stroke(width = 8.dp.toPx())
            )
        }
    }
}

@Composable
private fun CameraPermissionPrompt(
    status: PermissionStatus,
    animeEnabled: Boolean,
    intensity: com.example.model.AnimationIntensity,
    profile: com.example.model.AnimationProfile,
    seasonalTheme: com.example.model.SeasonalTheme,
    reduceMotion: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val isPermanentlyDenied = status == PermissionStatus.PERMANENTLY_DENIED
    val isRationale = status == PermissionStatus.SHOULD_SHOW_RATIONALE

    LiquidGlassBackground(
        modifier = modifier,
        seasonalTheme = seasonalTheme,
        profile = profile,
        intensity = intensity,
        reduceMotion = reduceMotion
    ) {
        AnimeParticleLayer(
            enabled = animeEnabled,
            intensity = intensity,
            profile = profile,
            seasonalTheme = seasonalTheme,
            reduceMotion = reduceMotion,
            burstTrigger = 0
        )
        LiquidGlassSurface(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(24.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            elevated = true,
            accentGlow = true,
            contentPadding = PaddingValues(28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (animeEnabled) {
                    AnimeMascotCompanion(
                        mood = MascotMood.NEED_PERMISSION,
                        countdownNumber = null,
                        animeAnimationsEnabled = true,
                        intensity = intensity,
                        profile = profile,
                        reduceMotion = reduceMotion,
                        onTapMascot = {},
                        size = 116.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = palette.primaryAccent,
                        modifier = Modifier.size(54.dp)
                    )
                }
                Text(
                    text = when {
                        isPermanentlyDenied -> "Camera Permission Disabled"
                        isRationale -> "Why LumiCam Needs Camera"
                        else -> "Enable Camera Access"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = when {
                        isPermanentlyDenied ->
                            "Camera access was permanently denied. Please open Android App Settings, enable Camera permission for LumiCam, and return to the app."
                        isRationale ->
                            "Without Camera permission, LumiCam cannot show the live viewfinder, capture photos, or run Pro controls. Grant Camera access to continue."
                        else ->
                            "LumiCam needs your camera permission to launch the live crystal viewfinder, Pro controls, and filters."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                if (isPermanentlyDenied) {
                    Button(
                        onClick = onOpenSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("open_camera_settings_button")
                    ) {
                        Text(
                            text = "Open App Settings",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("grant_camera_permission_button")
                    ) {
                        Text(
                            text = "Request Again",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textPrimary
                        )
                    }
                } else {
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("grant_camera_permission_button")
                    ) {
                        Text(
                            text = "Allow Camera",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
