package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AnimationProfile
import com.example.model.AppSection
import com.example.model.HistogramData
import com.example.ui.theme.LocalLiquidGlassPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevated: Boolean = false,
    accentGlow: Boolean = false,
    enable3DTilt: Boolean = true,
    profile: AnimationProfile = AnimationProfile.GLASS,
    reduceMotion: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    val isAppActive = rememberIsAppActive()
    val baseFill = if (elevated) palette.glassSurfaceElevated else palette.glassSurface
    val sheenAlpha = if (palette.isDark) 0.18f else 0.56f

    var touchNorm by remember { mutableStateOf<Offset?>(null) }
    val rippleAnim = remember { Animatable(0f) }
    var rippleCenter by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    LaunchedEffect(touchNorm) {
        if (touchNorm != null && !reduceMotion) {
            rippleCenter = touchNorm!!
            rippleAnim.snapTo(0f)
            rippleAnim.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        }
    }

    val tiltX by animateFloatAsState(
        targetValue = if (enable3DTilt && !reduceMotion && touchNorm != null) {
            (0.5f - touchNorm!!.y) * (if (profile == AnimationProfile.GLASS) 8f else 4f)
        } else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glass_tilt_x"
    )
    val tiltY by animateFloatAsState(
        targetValue = if (enable3DTilt && !reduceMotion && touchNorm != null) {
            (touchNorm!!.x - 0.5f) * (if (profile == AnimationProfile.GLASS) 8f else 4f)
        } else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glass_tilt_y"
    )

    val borderSweep by rememberInfiniteTransition(label = "border_sweep").animateFloat(
        initialValue = 0f,
        targetValue = if (accentGlow && isAppActive && !reduceMotion) 1f else 0f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "border_sweep_val"
    )

    val borderBrush = if (accentGlow) {
        Brush.linearGradient(
            colors = listOf(
                palette.primaryAccent.copy(alpha = 0.90f),
                palette.secondaryAccent.copy(alpha = 0.65f),
                Color.White.copy(alpha = 0.72f),
                palette.tertiaryAccent.copy(alpha = 0.55f)
            ),
            start = Offset(borderSweep * 300f, 0f),
            end = Offset(300f + borderSweep * 300f, 300f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                palette.glassBorderHighlight,
                palette.secondaryAccent.copy(alpha = 0.30f),
                palette.glassBorderSubtle,
                palette.glassBorderHighlight.copy(alpha = 0.45f)
            )
        )
    }

    val density = LocalDensity.current.density

    Box(
        modifier = modifier
            .graphicsLayer {
                rotationX = tiltX
                rotationY = tiltY
                cameraDistance = 14f * density
            }
            .then(
                if (enable3DTilt && !reduceMotion) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            touchNorm = Offset(
                                (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            )
                            do {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull()
                                if (ch != null && ch.pressed) {
                                    touchNorm = Offset(
                                        (ch.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        (ch.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                }
                            } while (event.changes.any { it.pressed })
                            touchNorm = null
                        }
                    }
                } else Modifier
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        baseFill.copy(alpha = (baseFill.alpha + 0.14f).coerceAtMost(0.96f)),
                        baseFill,
                        palette.primaryAccent.copy(alpha = if (accentGlow) 0.16f else 0.06f)
                    )
                )
            )
            .drawBehind {
                // Specular top sheen
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.48f
                    )
                )
                // Dynamic reflection following touch
                val t = touchNorm
                if (t != null && !reduceMotion) {
                    val spot = Offset(t.x * size.width, t.y * size.height)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                            center = spot,
                            radius = size.maxDimension * 0.45f
                        ),
                        radius = size.maxDimension * 0.45f,
                        center = spot
                    )
                }
                // Realistic glass ripple on touch
                val rProg = rippleAnim.value
                if (rProg > 0.01f && rProg < 0.99f) {
                    val origin = Offset(rippleCenter.x * size.width, rippleCenter.y * size.height)
                    drawCircle(
                        color = Color.White.copy(alpha = (1f - rProg) * 0.35f),
                        radius = size.maxDimension * rProg * 0.75f,
                        center = origin,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    active: Boolean = false,
    tint: Color? = null,
    testTag: String? = null
) {
    val palette = LocalLiquidGlassPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_btn_scale"
    )
    val iconColor by animateColorAsState(
        targetValue = tint ?: if (active) palette.primaryAccent else palette.textPrimary,
        label = "glass_btn_tint"
    )

    LiquidGlassSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .scale(scale)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            ),
        shape = CircleShape,
        elevated = active,
        accentGlow = active
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier
                .align(Alignment.Center)
                .size(22.dp)
        )
    }
}

@Composable
fun LiquidGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    testTag: String? = null
) {
    val palette = LocalLiquidGlassPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.92f
            selected -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "chip_scale"
    )

    LiquidGlassSurface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(scale)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            ),
        shape = RoundedCornerShape(50),
        elevated = selected,
        accentGlow = selected,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) palette.primaryAccent else palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) palette.textPrimary else palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 4.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "glass_switch_thumb"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) palette.primaryAccent.copy(alpha = 0.55f)
        else palette.glassSurfaceElevated,
        label = "glass_switch_track"
    )

    Box(
        modifier = modifier
            .width(52.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .border(
                width = 1.dp,
                color = if (checked) palette.primaryAccent else palette.glassBorderSubtle,
                shape = RoundedCornerShape(50)
            )
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color.White, if (checked) palette.secondaryAccent.copy(alpha = 0.6f) else Color(0xFFE2E8F0))
                    )
                )
                .border(1.dp, Color.White, CircleShape)
        )
    }
}

@Composable
fun FloatingGlassBottomNav(
    currentSection: AppSection,
    onSelectSection: (AppSection) -> Unit,
    animeAnimationsEnabled: Boolean,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val sections = AppSection.entries
    val selectedIdx = sections.indexOf(currentSection).coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            elevated = true,
            accentGlow = true,
            enable3DTilt = false,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val tabWidth = maxWidth / sections.size
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIdx,
                    animationSpec = if (reduceMotion) tween(100) else spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "nav_morph_pill"
                )

                // Morphing glowing glass pill + animated underline indicator
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .height(48.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.primaryAccent.copy(alpha = 0.28f),
                                    palette.secondaryAccent.copy(alpha = 0.18f)
                                )
                            )
                        )
                        .border(
                            width = 0.8.dp,
                            color = palette.primaryAccent.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 3.dp)
                            .width(22.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(palette.primaryAccent)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sections.forEach { section ->
                        val selected = section == currentSection
                        val icon = when (section) {
                            AppSection.CAMERA -> if (selected) Icons.Filled.CameraAlt else Icons.Outlined.CameraAlt
                            AppSection.PRO -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
                            AppSection.FILTERS -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
                            AppSection.GALLERY -> if (selected) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary
                            AppSection.MUSIC -> if (selected) Icons.Filled.MusicNote else Icons.Outlined.MusicNote
                            AppSection.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                        }
                        val scale by animateFloatAsState(
                            targetValue = if (selected && animeAnimationsEnabled && !reduceMotion) 1.12f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "nav_bounce_${section.name}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(
                                    role = Role.Tab,
                                    onClick = { onSelectSection(section) }
                                )
                                .testTag("nav_${section.route}")
                                .semantics(mergeDescendants = true) {}
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.scale(scale)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = section.label,
                                    tint = if (selected) palette.primaryAccent else palette.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) palette.textPrimary else palette.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    shutterBuddyEnabled: Boolean,
    animeAnimationsEnabled: Boolean,
    reduceMotion: Boolean = false,
    irisTrigger: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val isAppActive = rememberIsAppActive()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "shutter_aura_v2")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (isAppActive && !reduceMotion) 360f else 0f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing)),
        label = "shutter_rot"
    )

    val rippleProgress = remember { Animatable(0f) }
    val irisCloseProgress = remember { Animatable(0f) }

    LaunchedEffect(irisTrigger) {
        if (irisTrigger > 0 && !reduceMotion) {
            irisCloseProgress.snapTo(0f)
            irisCloseProgress.animateTo(1f, tween(95, easing = FastOutSlowInEasing))
            irisCloseProgress.animateTo(0f, tween(160, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(irisTrigger) {
        if (irisTrigger > 0 && !reduceMotion) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "shutter_scale"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (isRecording) 14.dp else 34.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_corner"
    )
    val innerSize by animateDpAsState(
        targetValue = if (isRecording) 32.dp else 60.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shutter_inner_size"
    )

    Box(
        modifier = modifier
            .size(94.dp)
            .scale(scale)
            .testTag("camera_shutter_button")
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Expanding capture ripple ring
        val rp = rippleProgress.value
        if (rp > 0.01f && rp < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = palette.primaryAccent.copy(alpha = (1f - rp) * 0.75f),
                    radius = (size.minDimension * 0.42f) + (rp * 20.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx() * (1f - rp * 0.5f))
                )
            }
        }

        // Outer luminous aura
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reduceMotion) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .blur(12.dp)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                palette.primaryAccent.copy(alpha = 0.55f),
                                palette.secondaryAccent.copy(alpha = 0.45f),
                                palette.tertiaryAccent.copy(alpha = 0.50f),
                                palette.primaryAccent.copy(alpha = 0.55f)
                            )
                        ),
                        CircleShape
                    )
            )
        }

        // Rotating iridescent glass ring + animated iris blades
        Canvas(modifier = Modifier.size(80.dp)) {
            rotate(degrees = ringRotation) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            palette.primaryAccent,
                            palette.secondaryAccent,
                            Color.White,
                            palette.tertiaryAccent,
                            palette.primaryAccent
                        )
                    ),
                    style = Stroke(width = 3.5.dp.toPx())
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.minDimension / 2f - 4.dp.toPx()
            )
        }

        // Core shutter button + iris blade overlay
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(RoundedCornerShape(innerCorner))
                .background(
                    when {
                        isRecording -> Brush.linearGradient(listOf(Color(0xFFFF3B6B), Color(0xFFFF6B8B)))
                        isVideoMode -> Brush.linearGradient(listOf(Color(0xFFFF5C8A), palette.primaryAccent))
                        else -> Brush.linearGradient(
                            listOf(Color.White, Color(0xFFFDF2F8), palette.secondaryAccent.copy(alpha = 0.35f))
                        )
                    }
                )
                .border(
                    width = 1.5.dp,
                    color = Color.White.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(innerCorner)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (shutterBuddyEnabled && animeAnimationsEnabled && !isRecording) {
                ShutterBuddyFace(
                    isVideo = isVideoMode,
                    isPressed = pressed || irisCloseProgress.value > 0.25f,
                    accent = palette.primaryAccent
                )
            }
            // Mechanical iris shutter blades closing & opening on snap
            val iris = irisCloseProgress.value
            if (iris > 0.02f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val blades = 6
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension / 2f
                    for (i in 0 until blades) {
                        val angle = (i * (360f / blades)) + iris * 35f
                        rotate(angle, pivot = Offset(cx, cy)) {
                            drawArc(
                                color = Color(0xFF1A122E).copy(alpha = 0.85f * iris),
                                startAngle = 0f,
                                sweepAngle = 62f,
                                useCenter = true,
                                topLeft = Offset(cx - maxR, cy - maxR),
                                size = androidx.compose.ui.geometry.Size(maxR * 2f * iris, maxR * 2f * iris)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShutterBuddyFace(
    isVideo: Boolean,
    isPressed: Boolean,
    accent: Color
) {
    Canvas(modifier = Modifier.size(34.dp)) {
        val w = size.width
        val h = size.height
        val faceColor = if (isVideo) Color.White else Color(0xFF2B2240)
        val cheekColor = if (isVideo) Color(0xFFFFD1E3) else accent.copy(alpha = 0.7f)

        if (isPressed) {
            drawPath(
                path = Path().apply {
                    moveTo(w * 0.22f, h * 0.38f)
                    lineTo(w * 0.36f, h * 0.45f)
                    lineTo(w * 0.22f, h * 0.52f)
                },
                color = faceColor,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = Path().apply {
                    moveTo(w * 0.78f, h * 0.38f)
                    lineTo(w * 0.64f, h * 0.45f)
                    lineTo(w * 0.78f, h * 0.52f)
                },
                color = faceColor,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else {
            drawCircle(faceColor, radius = 3.2.dp.toPx(), center = Offset(w * 0.31f, h * 0.44f))
            drawCircle(faceColor, radius = 3.2.dp.toPx(), center = Offset(w * 0.69f, h * 0.44f))
            drawCircle(Color.White, radius = 1.2.dp.toPx(), center = Offset(w * 0.29f, h * 0.41f))
            drawCircle(Color.White, radius = 1.2.dp.toPx(), center = Offset(w * 0.67f, h * 0.41f))
        }

        drawCircle(cheekColor, radius = 3.4.dp.toPx(), center = Offset(w * 0.22f, h * 0.58f))
        drawCircle(cheekColor, radius = 3.4.dp.toPx(), center = Offset(w * 0.78f, h * 0.58f))

        drawPath(
            path = Path().apply {
                moveTo(w * 0.39f, h * 0.58f)
                quadraticTo(w * 0.445f, h * 0.67f, w * 0.5f, h * 0.58f)
                quadraticTo(w * 0.555f, h * 0.67f, w * 0.61f, h * 0.58f)
            },
            color = faceColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun GlassZoomSelector(
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float,
    onSelectZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val presets = remember(minZoom, maxZoom) {
        buildList {
            if (minZoom < 0.85f) add(minZoom)
            add(1f)
            if (maxZoom >= 2f) add(2f)
            if (maxZoom >= 5f) add(5f)
        }
    }

    LiquidGlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { target ->
                val isSelected = kotlin.math.abs(currentZoom - target) < 0.15f
                val label = if (target < 1f) {
                    "${(target * 10).roundToInt() / 10f}x"
                } else if (isSelected && kotlin.math.abs(currentZoom - target) >= 0.05f) {
                    "${(currentZoom * 10).roundToInt() / 10f}x"
                } else {
                    "${target.roundToInt()}x"
                }
                val scale by animateFloatAsState(
                    targetValue = if (isSelected) 1.1f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "zoom_pill_scale"
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .scale(scale)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) palette.primaryAccent.copy(alpha = 0.34f)
                            else Color.Transparent
                        )
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) palette.primaryAccent else Color.Transparent,
                            shape = CircleShape
                        )
                        .clickable { onSelectZoom(target) }
                        .testTag("zoom_preset_$label"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) Color.White else palette.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun HistogramOverlay(
    histogram: HistogramData,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    LiquidGlassSurface(
        modifier = modifier
            .width(142.dp)
            .height(62.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val bins = histogram.lumaBins
            if (bins.size < 2) return@Canvas
            val stepX = size.width / (bins.size - 1).coerceAtLeast(1)

            fun drawChannel(values: List<Float>, color: Color, fillAlpha: Float) {
                val path = Path().apply {
                    moveTo(0f, size.height)
                    values.forEachIndexed { index, v ->
                        val x = index * stepX
                        val y = size.height - (v.coerceIn(0f, 1f) * size.height * 0.92f)
                        lineTo(x, y)
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path, color.copy(alpha = fillAlpha))
            }

            drawChannel(histogram.redBins, Color(0xFFFF6B8B), 0.25f)
            drawChannel(histogram.greenBins, Color(0xFF5EEAD4), 0.25f)
            drawChannel(histogram.blueBins, Color(0xFF60A5FA), 0.25f)

            val lumaStroke = Path().apply {
                bins.forEachIndexed { index, v ->
                    val x = index * stepX
                    val y = size.height - (v.coerceIn(0f, 1f) * size.height * 0.92f)
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            drawPath(
                path = lumaStroke,
                color = palette.textPrimary.copy(alpha = 0.9f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun AnimatedToastPill(
    message: String,
    isError: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val shakeX = remember { Animatable(0f) }

    LaunchedEffect(message, isError) {
        if (isError && !reduceMotion) {
            shakeX.snapTo(0f)
            listOf(12f, -12f, 8f, -8f, 4f, 0f).forEach { target ->
                shakeX.animateTo(target, tween(45))
            }
        }
    }

    LiquidGlassSurface(
        modifier = modifier.offset(x = shakeX.value.dp),
        shape = RoundedCornerShape(24.dp),
        elevated = true,
        accentGlow = !isError,
        enable3DTilt = false,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isError) {
                Text(text = "✦", color = palette.primaryAccent, fontSize = 14.sp)
            }
            Text(
                text = message,
                style = MaterialTheme.typography.labelLarge,
                color = if (isError) palette.danger else palette.textPrimary
            )
        }
    }
}
