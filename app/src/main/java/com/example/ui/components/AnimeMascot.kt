package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AnimationIntensity
import com.example.model.AnimationProfile
import com.example.model.MascotMood
import com.example.model.SeasonalTheme
import com.example.ui.theme.LocalLiquidGlassPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AnimeMascotCompanion(
    mood: MascotMood,
    countdownNumber: Int?,
    animeAnimationsEnabled: Boolean,
    intensity: AnimationIntensity,
    profile: AnimationProfile = AnimationProfile.CUTE,
    reduceMotion: Boolean = false,
    eyeLookTarget: Offset? = null,
    onTapMascot: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    showSpeechBubble: Boolean = true
) {
    if (!animeAnimationsEnabled) return
    val palette = LocalLiquidGlassPalette.current
    val isAppActive = rememberIsAppActive()
    val animateActive = isAppActive && !reduceMotion

    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(animateActive, mood) {
        if (!animateActive) {
            isBlinking = false
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(2100, 4600))
            isBlinking = true
            delay(130)
            isBlinking = false
            if (Random.nextFloat() < 0.22f) {
                delay(180)
                isBlinking = true
                delay(110)
                isBlinking = false
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "lumi_chan_v2")
    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animateActive) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lumi_breath"
    )
    val hairPhysicsPhase by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = if (animateActive) 1f else -1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lumi_hair"
    )
    val accessoryFloat by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = if (animateActive) 3f else -3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lumi_accessory"
    )
    val waveAngle by infiniteTransition.animateFloat(
        initialValue = -18f,
        targetValue = if (animateActive) 24f else -18f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "lumi_wave"
    )

    // Smooth non-jumping transitions between expressions
    val headTiltTarget = when (mood) {
        MascotMood.CURIOUS -> -12f
        MascotMood.FILTER_REACT -> 9f
        MascotMood.WAVING, MascotMood.HAPPY -> 6f
        MascotMood.SLEEPY -> -7f
        MascotMood.SURPRISED -> 4f
        else -> 0f
    }
    val headTilt by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else headTiltTarget,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "lumi_head_tilt"
    )

    val reactionScale by animateFloatAsState(
        targetValue = when {
            reduceMotion -> 1f
            mood == MascotMood.EXCITED || mood == MascotMood.CAPTURING -> 1.14f
            mood == MascotMood.SURPRISED -> 1.08f
            mood == MascotMood.SLEEPY -> 0.96f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "lumi_scale"
    )

    // Smooth eye tracking toward user's touch
    val targetEyeX = ((eyeLookTarget?.x ?: 0.5f) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
    val targetEyeY = ((eyeLookTarget?.y ?: 0.5f) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
    val eyeLookX by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else targetEyeX,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "eye_look_x"
    )
    val eyeLookY by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else targetEyeY,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "eye_look_y"
    )

    val profileBoost = if (profile == AnimationProfile.CUTE) 1.15f else 0.85f
    val effectiveBob = (breathPhase - 0.5f) * 5f * intensity.multiplier.coerceAtMost(1.3f) * profileBoost

    val speech = when {
        countdownNumber != null && countdownNumber > 0 -> "$countdownNumber!"
        mood == MascotMood.LOADING -> "Ready~ ✦"
        mood == MascotMood.WAVING -> "Hi! ✿"
        mood == MascotMood.HAPPY -> "Yay! ♡"
        mood == MascotMood.EXCITED || mood == MascotMood.CAPTURING -> "Cheese! ★"
        mood == MascotMood.CURIOUS -> "Ooh? ✦"
        mood == MascotMood.FILTER_REACT -> "Sparkly! ✨"
        mood == MascotMood.SURPRISED -> "Whoa! !"
        mood == MascotMood.SLEEPY -> "zZz..."
        mood == MascotMood.FOCUSING -> "Lock!"
        mood == MascotMood.RECORDING -> "REC ♡"
        mood == MascotMood.PRO_MODE -> "Pro!"
        mood == MascotMood.NIGHT_MODE -> "Starry~"
        mood == MascotMood.NEED_PERMISSION -> "Camera?"
        else -> null
    }

    Column(
        modifier = modifier
            .scale(reactionScale)
            .testTag("anime_mascot_companion")
            .clickable(onClick = onTapMascot),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = showSpeechBubble && speech != null,
            enter = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut(tween(180)) + scaleOut()
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(14.dp),
                elevated = true,
                accentGlow = true,
                enable3DTilt = false,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = speech ?: "",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary
                )
            }
        }

        if (showSpeechBubble && speech != null) {
            Spacer(modifier = Modifier.height(3.dp))
        }

        LumiChanCanvas(
            mood = mood,
            isBlinking = isBlinking,
            bobOffsetDp = if (animateActive) effectiveBob else 0f,
            hairSway = if (animateActive) hairPhysicsPhase * 6f else 0f,
            accessoryOffsetDp = if (animateActive) accessoryFloat else 0f,
            headTiltDeg = headTilt,
            waveAngle = waveAngle,
            eyeLookX = eyeLookX,
            eyeLookY = eyeLookY,
            primaryAccent = palette.primaryAccent,
            secondaryAccent = palette.secondaryAccent,
            modifier = Modifier.size(size)
        )
    }
}

@Composable
fun LumiChanCanvas(
    mood: MascotMood,
    isBlinking: Boolean,
    bobOffsetDp: Float,
    hairSway: Float,
    accessoryOffsetDp: Float,
    headTiltDeg: Float,
    waveAngle: Float,
    eyeLookX: Float,
    eyeLookY: Float,
    primaryAccent: Color,
    secondaryAccent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bobPx = bobOffsetDp.dp.toPx()
        val accPx = accessoryOffsetDp.dp.toPx()
        val cx = w * 0.5f
        val cy = h * 0.53f + bobPx

        val hairBase = Color(0xFFE9D5FF)
        val hairShadow = Color(0xFFC084FC)
        val skinBase = Color(0xFFFFEFE6)
        val outfitBase = Color(0xFF282046)

        // Back twin-tails with phase-lagged gentle physics sway
        rotate(degrees = hairSway * 1.4f, pivot = Offset(cx - w * 0.22f, cy - h * 0.08f)) {
            drawOval(
                brush = Brush.verticalGradient(listOf(hairBase, hairShadow)),
                topLeft = Offset(cx - w * 0.43f, cy - h * 0.14f),
                size = Size(w * 0.20f, h * 0.42f)
            )
        }
        rotate(degrees = -hairSway * 1.4f, pivot = Offset(cx + w * 0.22f, cy - h * 0.08f)) {
            drawOval(
                brush = Brush.verticalGradient(listOf(hairBase, hairShadow)),
                topLeft = Offset(cx + w * 0.23f, cy - h * 0.14f),
                size = Size(w * 0.20f, h * 0.42f)
            )
        }

        // Cute pastel outfit body with breathing lift
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(outfitBase, Color(0xFF43326B))),
            topLeft = Offset(cx - w * 0.17f, cy + h * 0.17f - bobPx * 0.35f),
            size = Size(w * 0.34f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawTinyHeart(
            center = Offset(cx, cy + h * 0.24f - bobPx * 0.35f),
            sizePx = w * 0.07f,
            color = primaryAccent
        )

        // Waving right hand
        val waving = mood == MascotMood.WAVING ||
            mood == MascotMood.LOADING ||
            mood == MascotMood.CAPTURING ||
            mood == MascotMood.EXCITED ||
            mood == MascotMood.HAPPY
        rotate(
            degrees = if (waving) waveAngle else 8f,
            pivot = Offset(cx + w * 0.16f, cy + h * 0.22f)
        ) {
            drawRoundRect(
                color = skinBase,
                topLeft = Offset(cx + w * 0.17f, cy + h * 0.08f),
                size = Size(w * 0.09f, h * 0.17f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
        }

        // Mini crystal camera prop
        drawRoundRect(
            color = Color(0xFF1F1936),
            topLeft = Offset(cx - w * 0.28f, cy + h * 0.18f),
            size = Size(w * 0.16f, h * 0.11f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(secondaryAccent, Color(0xFF1E1B4B))),
            radius = w * 0.036f,
            center = Offset(cx - w * 0.20f, cy + h * 0.235f)
        )

        // Head group with smooth head-tilt
        rotate(degrees = headTiltDeg, pivot = Offset(cx, cy + h * 0.16f)) {
            // Head
            drawCircle(
                color = skinBase,
                radius = w * 0.25f,
                center = Offset(cx, cy)
            )

            // Cute cat-ear cyber headset
            val earColor = when (mood) {
                MascotMood.RECORDING -> Color(0xFFFF5E7E)
                MascotMood.CURIOUS, MascotMood.FILTER_REACT -> primaryAccent
                else -> secondaryAccent
            }
            drawPath(
                path = Path().apply {
                    moveTo(cx - w * 0.22f, cy - h * 0.16f)
                    lineTo(cx - w * 0.29f, cy - h * 0.34f)
                    lineTo(cx - w * 0.10f, cy - h * 0.24f)
                    close()
                },
                color = earColor.copy(alpha = 0.88f)
            )
            drawPath(
                path = Path().apply {
                    moveTo(cx + w * 0.22f, cy - h * 0.16f)
                    lineTo(cx + w * 0.29f, cy - h * 0.34f)
                    lineTo(cx + w * 0.10f, cy - h * 0.24f)
                    close()
                },
                color = earColor.copy(alpha = 0.88f)
            )

            // Bangs & side locks
            drawArc(
                brush = Brush.verticalGradient(listOf(Color(0xFFF5EBFF), hairBase)),
                startAngle = 185f,
                sweepAngle = 170f,
                useCenter = true,
                topLeft = Offset(cx - w * 0.265f, cy - h * 0.27f),
                size = Size(w * 0.53f, h * 0.38f)
            )
            drawOval(
                color = hairBase,
                topLeft = Offset(cx - w * 0.27f + hairSway * 0.35f, cy - h * 0.12f),
                size = Size(w * 0.08f, h * 0.24f)
            )
            drawOval(
                color = hairBase,
                topLeft = Offset(cx + w * 0.19f + hairSway * 0.35f, cy - h * 0.12f),
                size = Size(w * 0.08f, h * 0.24f)
            )

            // Floating hair accessories (star hairpin + mini floating ribbon heart)
            drawFourPointSparkle(
                center = Offset(cx + w * 0.17f, cy - h * 0.17f + accPx * 0.6f),
                radius = w * 0.058f,
                color = primaryAccent
            )
            drawCuteStar(
                center = Offset(cx - w * 0.22f, cy - h * 0.24f - accPx * 0.7f),
                radius = w * 0.042f,
                color = Color(0xFFFFE58F)
            )

            // Eyes with touch-following pupil/iris offset
            val leftEye = Offset(cx - w * 0.095f, cy + h * 0.01f)
            val rightEye = Offset(cx + w * 0.095f, cy + h * 0.01f)
            val eyeRadius = w * 0.056f
            val lookOffset = Offset(eyeLookX * eyeRadius * 0.34f, eyeLookY * eyeRadius * 0.28f)

            when {
                isBlinking -> {
                    listOf(leftEye, rightEye).forEach { eye ->
                        drawArc(
                            color = Color(0xFF32234E),
                            startAngle = 20f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(eye.x - eyeRadius, eye.y - eyeRadius * 0.5f),
                            size = Size(eyeRadius * 2f, eyeRadius * 1.1f),
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                mood == MascotMood.SLEEPY -> {
                    // Half-lidded sleepy eyes
                    listOf(leftEye, rightEye).forEach { eye ->
                        drawLine(
                            color = Color(0xFF32234E),
                            start = Offset(eye.x - eyeRadius * 0.9f, eye.y),
                            end = Offset(eye.x + eyeRadius * 0.9f, eye.y),
                            strokeWidth = 2.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawArc(
                            color = Color(0xFF32234E).copy(alpha = 0.75f),
                            startAngle = 0f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(eye.x - eyeRadius * 0.7f, eye.y - eyeRadius * 0.2f),
                            size = Size(eyeRadius * 1.4f, eyeRadius * 0.7f),
                            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                mood == MascotMood.CAPTURING || mood == MascotMood.EXCITED -> {
                    // Happy wink left eye + sparkling star right eye
                    drawArc(
                        color = Color(0xFF32234E),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(leftEye.x - eyeRadius, leftEye.y - eyeRadius * 0.4f),
                        size = Size(eyeRadius * 2f, eyeRadius),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawAnimeEye(rightEye, eyeRadius, lookOffset, primaryAccent, secondaryAccent, starCatchlight = true)
                }
                mood == MascotMood.HAPPY -> {
                    // Twin joyful ^ ^ eyes
                    listOf(leftEye, rightEye).forEach { eye ->
                        drawArc(
                            color = Color(0xFF32234E),
                            startAngle = 195f,
                            sweepAngle = 150f,
                            useCenter = false,
                            topLeft = Offset(eye.x - eyeRadius, eye.y - eyeRadius * 0.45f),
                            size = Size(eyeRadius * 2f, eyeRadius * 1.1f),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                else -> {
                    val starEyes = mood == MascotMood.PRO_MODE ||
                        mood == MascotMood.NIGHT_MODE ||
                        mood == MascotMood.FILTER_REACT ||
                        mood == MascotMood.SURPRISED
                    drawAnimeEye(leftEye, eyeRadius, lookOffset, primaryAccent, secondaryAccent, starCatchlight = starEyes)
                    drawAnimeEye(rightEye, eyeRadius, lookOffset, primaryAccent, secondaryAccent, starCatchlight = starEyes)
                }
            }

            // Cute anime blush
            drawOval(
                color = Color(0xFFFF8AB5).copy(alpha = 0.48f),
                topLeft = Offset(cx - w * 0.18f, cy + h * 0.065f),
                size = Size(w * 0.08f, h * 0.04f)
            )
            drawOval(
                color = Color(0xFFFF8AB5).copy(alpha = 0.48f),
                topLeft = Offset(cx + w * 0.10f, cy + h * 0.065f),
                size = Size(w * 0.08f, h * 0.04f)
            )

            // Expressive Mouth
            val mouthColor = Color(0xFFD9487B)
            when (mood) {
                MascotMood.COUNTDOWN, MascotMood.FOCUSING, MascotMood.SURPRISED, MascotMood.CURIOUS -> {
                    drawCircle(
                        color = mouthColor,
                        radius = if (mood == MascotMood.SURPRISED) w * 0.032f else w * 0.023f,
                        center = Offset(cx, cy + h * 0.105f)
                    )
                }
                MascotMood.SLEEPY -> {
                    drawCircle(
                        color = mouthColor.copy(alpha = 0.7f),
                        radius = w * 0.016f,
                        center = Offset(cx, cy + h * 0.105f)
                    )
                }
                MascotMood.CAPTURING, MascotMood.EXCITED, MascotMood.HAPPY, MascotMood.WAVING, MascotMood.LOADING -> {
                    drawArc(
                        color = mouthColor,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - w * 0.046f, cy + h * 0.085f),
                        size = Size(w * 0.092f, h * 0.066f)
                    )
                }
                else -> {
                    drawPath(
                        path = Path().apply {
                            moveTo(cx - w * 0.045f, cy + h * 0.095f)
                            quadraticTo(cx - w * 0.022f, cy + h * 0.13f, cx, cy + h * 0.095f)
                            quadraticTo(cx + w * 0.022f, cy + h * 0.13f, cx + w * 0.045f, cy + h * 0.095f)
                        },
                        color = mouthColor,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawAnimeEye(
    center: Offset,
    radius: Float,
    lookOffset: Offset,
    primaryAccent: Color,
    secondaryAccent: Color,
    starCatchlight: Boolean
) {
    drawCircle(Color.White, radius = radius * 1.05f, center = center)
    val irisCenter = center + lookOffset
    drawCircle(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF3E246E), primaryAccent, secondaryAccent)
        ),
        radius = radius * 0.85f,
        center = irisCenter
    )
    drawCircle(Color(0xFF1A1033), radius = radius * 0.42f, center = irisCenter)
    drawArc(
        color = Color(0xFF23153C),
        startAngle = 190f,
        sweepAngle = 160f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 1.05f, center.y - radius * 1.05f),
        size = Size(radius * 2.1f, radius * 2.0f),
        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
    )
    if (starCatchlight) {
        drawFourPointSparkle(
            center = Offset(irisCenter.x - radius * 0.28f, irisCenter.y - radius * 0.28f),
            radius = radius * 0.42f,
            color = Color.White
        )
    } else {
        drawCircle(
            color = Color.White,
            radius = radius * 0.27f,
            center = Offset(irisCenter.x - radius * 0.30f, irisCenter.y - radius * 0.30f)
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = radius * 0.13f,
        center = Offset(irisCenter.x + radius * 0.26f, irisCenter.y + radius * 0.26f)
    )
}

@Composable
fun CameraLoadingOverlay(
    visible: Boolean,
    animeAnimationsEnabled: Boolean,
    intensity: AnimationIntensity,
    profile: AnimationProfile = AnimationProfile.CUTE,
    seasonalTheme: SeasonalTheme = SeasonalTheme.SPRING_SAKURA,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(420)),
        modifier = modifier
    ) {
        LiquidGlassBackground(
            seasonalTheme = seasonalTheme,
            profile = profile,
            intensity = intensity,
            reduceMotion = reduceMotion
        ) {
            AnimeParticleLayer(
                enabled = animeAnimationsEnabled,
                intensity = intensity,
                profile = profile,
                seasonalTheme = seasonalTheme,
                reduceMotion = reduceMotion,
                burstTrigger = 0
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(36.dp),
                    elevated = true,
                    accentGlow = true,
                    contentPadding = PaddingValues(28.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (animeAnimationsEnabled) {
                            AnimeMascotCompanion(
                                mood = MascotMood.LOADING,
                                countdownNumber = null,
                                animeAnimationsEnabled = true,
                                intensity = intensity,
                                profile = profile,
                                reduceMotion = reduceMotion,
                                onTapMascot = {},
                                size = 148.dp,
                                showSpeechBubble = true
                            )
                        }
                        Text(
                            text = "LumiCam",
                            style = MaterialTheme.typography.displaySmall,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Warming up crystal optics & anime shaders...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }
    }
}

fun DrawScope.drawFourPointSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + radius * 0.18f, center.y - radius * 0.18f, center.x + radius, center.y)
        quadraticTo(center.x + radius * 0.18f, center.y + radius * 0.18f, center.x, center.y + radius)
        quadraticTo(center.x - radius * 0.18f, center.y + radius * 0.18f, center.x - radius, center.y)
        quadraticTo(center.x - radius * 0.18f, center.y - radius * 0.18f, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}

fun DrawScope.drawCuteStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    val innerRadius = radius * 0.46f
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else innerRadius
        val angle = (-PI / 2.0 + i * PI / 5.0).toFloat()
        val x = center.x + cos(angle) * r
        val y = center.y + sin(angle) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

fun DrawScope.drawTinyHeart(center: Offset, sizePx: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + sizePx * 0.42f)
        cubicTo(
            center.x - sizePx * 0.85f, center.y - sizePx * 0.05f,
            center.x - sizePx * 0.42f, center.y - sizePx * 0.65f,
            center.x, center.y - sizePx * 0.18f
        )
        cubicTo(
            center.x + sizePx * 0.42f, center.y - sizePx * 0.65f,
            center.x + sizePx * 0.85f, center.y - sizePx * 0.05f,
            center.x, center.y + sizePx * 0.42f
        )
        close()
    }
    drawPath(path, color)
}

fun DrawScope.drawSakuraPetal(center: Offset, sizePx: Float, angle: Float, color: Color) {
    rotate(degrees = angle, pivot = center) {
        val path = Path().apply {
            moveTo(center.x, center.y + sizePx * 0.5f)
            cubicTo(
                center.x - sizePx * 0.55f, center.y + sizePx * 0.15f,
                center.x - sizePx * 0.4f, center.y - sizePx * 0.55f,
                center.x - sizePx * 0.1f, center.y - sizePx * 0.45f
            )
            lineTo(center.x, center.y - sizePx * 0.25f)
            lineTo(center.x + sizePx * 0.1f, center.y - sizePx * 0.45f)
            cubicTo(
                center.x + sizePx * 0.4f, center.y - sizePx * 0.55f,
                center.x + sizePx * 0.55f, center.y + sizePx * 0.15f,
                center.x, center.y + sizePx * 0.5f
            )
            close()
        }
        drawPath(path, color)
    }
}
