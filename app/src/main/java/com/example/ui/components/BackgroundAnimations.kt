package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AnimationIntensity
import com.example.model.AnimationProfile
import com.example.model.SeasonalTheme
import com.example.ui.theme.LocalLiquidGlassPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun rememberIsAppActive(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isActive by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isActive = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> isActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isActive
}

private data class AtmosphereParticle(
    val xFraction: Float,
    val startYFraction: Float,
    val speed: Float,
    val sizeDp: Float,
    val kind: Int,
    val phaseOffset: Float
)

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    seasonalTheme: SeasonalTheme = SeasonalTheme.SPRING_SAKURA,
    profile: AnimationProfile = AnimationProfile.CUTE,
    intensity: AnimationIntensity = AnimationIntensity.SPARKLY,
    reduceMotion: Boolean = false,
    parallaxOffset: Offset = Offset.Zero,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    val isAppActive = rememberIsAppActive()
    val animateBg = isAppActive && !reduceMotion

    val infiniteTransition = rememberInfiniteTransition(label = "atmosphere_bg")
    val orbShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animateBg) 1f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (profile == AnimationProfile.CINEMATIC) 20000 else 13000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_shift"
    )
    val cloudDrift by infiniteTransition.animateFloat(
        initialValue = -0.15f,
        targetValue = if (animateBg) 1.15f else -0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cloud_drift"
    )
    val rayPulse by infiniteTransition.animateFloat(
        initialValue = 0.04f,
        targetValue = if (animateBg) 0.14f else 0.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(6500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ray_pulse"
    )

    val seasonalTint = when (seasonalTheme) {
        SeasonalTheme.SPRING_SAKURA -> Color(0xFFFFB6D9)
        SeasonalTheme.SUMMER_PRISM -> Color(0xFF7DD3FC)
        SeasonalTheme.AUTUMN_MAPLE -> Color(0xFFFFB37B)
        SeasonalTheme.WINTER_SNOW -> Color(0xFFE0F2FE)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.backgroundTop,
                        palette.backgroundMid,
                        palette.backgroundBottom
                    )
                )
            )
            .drawBehind {
                // Moving soft gradient orbs + subtle parallax
                val px = parallaxOffset.x * 18.dp.toPx()
                val py = parallaxOffset.y * 18.dp.toPx()

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primaryAccent.copy(alpha = if (palette.isDark) 0.24f else 0.20f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.2f + orbShift * 0.25f) + px, size.height * 0.18f + py),
                        radius = size.width * 0.8f
                    ),
                    radius = size.width * 0.8f,
                    center = Offset(size.width * (0.2f + orbShift * 0.25f) + px, size.height * 0.18f + py)
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.secondaryAccent.copy(alpha = if (palette.isDark) 0.20f else 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * (0.85f - orbShift * 0.22f) - px, size.height * 0.78f - py),
                        radius = size.width * 0.82f
                    ),
                    radius = size.width * 0.82f,
                    center = Offset(size.width * (0.85f - orbShift * 0.22f) - px, size.height * 0.78f - py)
                )

                // Gentle light rays from top-left
                if (!reduceMotion) {
                    val rayAlpha = rayPulse * intensity.multiplier.coerceAtMost(1.2f)
                    val rayPath = Path().apply {
                        moveTo(size.width * 0.1f, 0f)
                        lineTo(size.width * 0.38f, 0f)
                        lineTo(size.width * 0.92f, size.height * 0.75f)
                        lineTo(size.width * 0.45f, size.height * 0.75f)
                        close()
                    }
                    drawPath(
                        path = rayPath,
                        brush = Brush.linearGradient(
                            listOf(seasonalTint.copy(alpha = rayAlpha), Color.Transparent)
                        )
                    )

                    // Animated dreamy pastel clouds drifting softly
                    val cloudX = size.width * cloudDrift
                    val cloudColor = seasonalTint.copy(alpha = if (palette.isDark) 0.06f else 0.16f)
                    drawSoftCloud(Offset(cloudX, size.height * 0.15f), size.width * 0.34f, cloudColor)
                    drawSoftCloud(Offset(size.width - cloudX * 0.75f, size.height * 0.82f), size.width * 0.28f, cloudColor)

                    // Subtle bokeh circles
                    val bokehAlpha = if (profile == AnimationProfile.CINEMATIC) 0.14f else 0.09f
                    drawCircle(
                        color = palette.tertiaryAccent.copy(alpha = bokehAlpha),
                        radius = 44.dp.toPx(),
                        center = Offset(size.width * 0.76f, size.height * (0.28f + orbShift * 0.05f))
                    )
                    drawCircle(
                        color = seasonalTint.copy(alpha = bokehAlpha * 0.8f),
                        radius = 28.dp.toPx(),
                        center = Offset(size.width * 0.18f, size.height * (0.64f - orbShift * 0.06f))
                    )
                }
            },
        content = content
    )
}

private fun DrawScope.drawSoftCloud(center: Offset, widthPx: Float, color: Color) {
    drawOval(color, Offset(center.x - widthPx * 0.5f, center.y), Size(widthPx, widthPx * 0.34f))
    drawCircle(color, widthPx * 0.24f, Offset(center.x - widthPx * 0.18f, center.y + widthPx * 0.04f))
    drawCircle(color, widthPx * 0.28f, Offset(center.x + widthPx * 0.12f, center.y + widthPx * 0.02f))
}

@Composable
fun AnimeParticleLayer(
    enabled: Boolean,
    intensity: AnimationIntensity,
    burstTrigger: Int,
    modifier: Modifier = Modifier,
    profile: AnimationProfile = AnimationProfile.CUTE,
    seasonalTheme: SeasonalTheme = SeasonalTheme.SPRING_SAKURA,
    reduceMotion: Boolean = false
) {
    if (!enabled || reduceMotion) return
    val isAppActive = rememberIsAppActive()
    if (!isAppActive) return

    val palette = LocalLiquidGlassPalette.current
    val baseCount = when (intensity) {
        AnimationIntensity.GENTLE -> 10
        AnimationIntensity.SPARKLY -> 18
        AnimationIntensity.MAX -> 28
    }
    val count = when (profile) {
        AnimationProfile.CUTE -> (baseCount * 1.2f).toInt()
        AnimationProfile.GLASS -> baseCount
        AnimationProfile.CINEMATIC -> (baseCount * 0.6f).toInt().coerceAtLeast(6)
    }

    val particles = remember(count) {
        List(count) { idx ->
            AtmosphereParticle(
                xFraction = (idx * 0.137f + Random(idx * 31).nextFloat() * 0.25f) % 1f,
                startYFraction = Random(idx * 73).nextFloat(),
                speed = 0.45f + Random(idx * 19).nextFloat() * 0.65f,
                sizeDp = 6f + Random(idx * 47).nextFloat() * 8f,
                kind = idx % 4,
                phaseOffset = Random(idx * 97).nextFloat() * (2f * PI.toFloat())
            )
        }
    }

    var burstActive by remember { mutableStateOf(false) }
    LaunchedEffect(burstTrigger) {
        if (burstTrigger > 0) {
            burstActive = true
            delay(850)
            burstActive = false
        }
    }
    val burstProgress by animateFloatAsState(
        targetValue = if (burstActive) 1f else 0f,
        animationSpec = tween(780, easing = FastOutSlowInEasing),
        label = "particle_burst"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "anime_particles_v2")
    val clock by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (profile == AnimationProfile.CINEMATIC) 22000 else 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_clock"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val dirFall = seasonalTheme == SeasonalTheme.WINTER_SNOW || seasonalTheme == SeasonalTheme.AUTUMN_MAPLE
        particles.forEach { p ->
            val progress = (p.startYFraction + clock * p.speed) % 1f
            val y = if (dirFall) size.height * progress else size.height * (1f - progress)
            val sway = sin(progress * 4f * PI.toFloat() + p.phaseOffset) * 18.dp.toPx()
            val x = size.width * p.xFraction + sway
            val alpha = (sin(progress * PI.toFloat()).coerceIn(0f, 1f)) *
                (if (profile == AnimationProfile.CINEMATIC) 0.35f else 0.58f) *
                intensity.multiplier.coerceAtMost(1.2f)
            val radius = p.sizeDp.dp.toPx()

            when (seasonalTheme) {
                SeasonalTheme.SPRING_SAKURA -> {
                    when (p.kind) {
                        0 -> drawFourPointSparkle(Offset(x, y), radius, palette.secondaryAccent.copy(alpha = alpha))
                        1 -> drawCuteStar(Offset(x, y), radius * 0.9f, Color(0xFFFFE58F).copy(alpha = alpha))
                        2 -> drawTinyHeart(Offset(x, y), radius * 1.15f, palette.primaryAccent.copy(alpha = alpha))
                        else -> drawSakuraPetal(Offset(x, y), radius, progress * 360f, Color(0xFFFFC1DF).copy(alpha = alpha))
                    }
                }
                SeasonalTheme.SUMMER_PRISM -> {
                    when (p.kind) {
                        0, 1 -> drawFourPointSparkle(Offset(x, y), radius, Color(0xFF7DD3FC).copy(alpha = alpha))
                        2 -> drawCircle(Color(0xFFFFF3B0).copy(alpha = alpha * 0.7f), radius * 0.7f, Offset(x, y))
                        else -> drawCuteStar(Offset(x, y), radius * 0.85f, palette.primaryAccent.copy(alpha = alpha))
                    }
                }
                SeasonalTheme.AUTUMN_MAPLE -> {
                    when (p.kind) {
                        0, 3 -> drawSakuraPetal(Offset(x, y), radius * 1.15f, progress * 320f, Color(0xFFFF9F68).copy(alpha = alpha))
                        1 -> drawCuteStar(Offset(x, y), radius * 0.8f, Color(0xFFFFD166).copy(alpha = alpha))
                        else -> drawFourPointSparkle(Offset(x, y), radius * 0.9f, Color(0xFFFFB5A7).copy(alpha = alpha))
                    }
                }
                SeasonalTheme.WINTER_SNOW -> {
                    when (p.kind) {
                        0, 3 -> drawCircle(Color.White.copy(alpha = alpha * 0.85f), radius * 0.55f, Offset(x, y))
                        1 -> drawFourPointSparkle(Offset(x, y), radius * 0.9f, Color(0xFFBAE6FD).copy(alpha = alpha))
                        else -> drawCuteStar(Offset(x, y), radius * 0.7f, Color.White.copy(alpha = alpha))
                    }
                }
            }
        }

        // Shutter / Filter burst sparkles & hearts
        if (burstProgress > 0.01f && burstProgress < 0.99f) {
            val origin = Offset(size.width * 0.5f, size.height * 0.80f)
            val burstAlpha = (1f - burstProgress) * 0.92f
            for (i in 0 until 14) {
                val angle = (i / 14f) * (2f * PI.toFloat())
                val dist = burstProgress * 165.dp.toPx()
                val pos = Offset(
                    origin.x + cos(angle) * dist,
                    origin.y + sin(angle) * dist - burstProgress * 44.dp.toPx()
                )
                if (i % 2 == 0) {
                    drawFourPointSparkle(
                        center = pos,
                        radius = 10.dp.toPx() * (1f - burstProgress * 0.4f),
                        color = palette.primaryAccent.copy(alpha = burstAlpha)
                    )
                } else {
                    drawTinyHeart(
                        center = pos,
                        sizePx = 11.dp.toPx() * (1f - burstProgress * 0.4f),
                        color = palette.secondaryAccent.copy(alpha = burstAlpha)
                    )
                }
            }
        }
    }
}

@Composable
fun FilterColorWaveOverlay(
    trigger: Int,
    waveColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    if (reduceMotion) return
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        if (trigger > 0) {
            active = true
            delay(540)
            active = false
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "filter_wave"
    )
    if (progress <= 0.01f || progress >= 0.99f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val radius = size.maxDimension * progress * 1.15f
        val alpha = (1f - progress) * 0.42f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, waveColor.copy(alpha = alpha), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.72f),
                radius = radius.coerceAtLeast(1f)
            ),
            radius = radius,
            center = Offset(size.width * 0.5f, size.height * 0.72f)
        )
    }
}
