package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AnimationProfile
import com.example.model.AppSection
import com.example.music.LumiMusicService
import com.example.ui.components.AnimatedToastPill
import com.example.ui.components.FloatingGlassBottomNav
import com.example.ui.screens.CameraHudScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.MusicScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LumiCamTheme
import com.example.viewmodel.LumiCamViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val openMusicSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(LumiMusicService.EXTRA_OPEN_MUSIC_SECTION, false) == true) {
            openMusicSignal.intValue++
        }
        setContent {
            LumiCamRoot(openMusicSignal = openMusicSignal.intValue)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(LumiMusicService.EXTRA_OPEN_MUSIC_SECTION, false)) {
            openMusicSignal.intValue++
        }
    }
}

private enum class TopPane {
    CAMERA_HOST,
    GALLERY,
    MUSIC,
    SETTINGS
}

@Composable
fun LumiCamRoot(
    openMusicSignal: Int = 0,
    viewModel: LumiCamViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val editState by viewModel.editState.collectAsStateWithLifecycle()
    val viewerIndex by viewModel.viewerStartIndex.collectAsStateWithLifecycle()

    LaunchedEffect(openMusicSignal) {
        if (openMusicSignal > 0) {
            viewModel.selectSection(AppSection.MUSIC)
        }
    }

    LumiCamTheme(
        darkTheme = settings.darkTheme,
        glassTheme = settings.glassTheme,
        customAccent = Color(settings.customAccentArgb)
    ) {
        if (hud.currentSection != AppSection.CAMERA && editState == null && viewerIndex == null) {
            BackHandler {
                viewModel.selectSection(AppSection.CAMERA)
            }
        }

        LaunchedEffect(hud.statusToast) {
            if (hud.statusToast != null) {
                delay(2400)
                viewModel.clearToast()
            }
        }

        val currentPane = when (hud.currentSection) {
            AppSection.CAMERA, AppSection.PRO, AppSection.FILTERS -> TopPane.CAMERA_HOST
            AppSection.GALLERY -> TopPane.GALLERY
            AppSection.MUSIC -> TopPane.MUSIC
            AppSection.SETTINGS -> TopPane.SETTINGS
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = currentPane,
                transitionSpec = {
                    if (settings.reduceMotion) {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    } else {
                        val dur = if (settings.animationProfile == AnimationProfile.CINEMATIC) 460 else 320
                        val forward = targetState.ordinal >= initialState.ordinal
                        (slideInHorizontally(
                            animationSpec = spring(
                                dampingRatio = if (settings.animationProfile == AnimationProfile.CUTE) {
                                    Spring.DampingRatioLowBouncy
                                } else {
                                    Spring.DampingRatioNoBouncy
                                },
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { fullWidth -> if (forward) fullWidth / 4 else -fullWidth / 4 } +
                            fadeIn(tween(dur)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(dur)))
                            .togetherWith(
                                slideOutHorizontally(tween(dur)) { fullWidth ->
                                    if (forward) -fullWidth / 5 else fullWidth / 5
                                } + fadeOut(tween(dur)) + scaleOut(targetScale = 0.96f, animationSpec = tween(dur))
                            )
                    }
                },
                label = "main_pane_transition"
            ) { pane ->
                when (pane) {
                    TopPane.CAMERA_HOST -> {
                        CameraHudScreen(
                            viewModel = viewModel,
                            onNavigateToGallery = { viewModel.selectSection(AppSection.GALLERY) }
                        )
                    }
                    TopPane.GALLERY -> {
                        GalleryScreen(viewModel = viewModel)
                    }
                    TopPane.MUSIC -> {
                        MusicScreen(viewModel = viewModel)
                    }
                    TopPane.SETTINGS -> {
                        SettingsScreen(viewModel = viewModel)
                    }
                }
            }

            // Full-screen Photo Editor overlay with smooth spring reveal
            AnimatedVisibility(
                visible = editState != null,
                enter = if (settings.reduceMotion) fadeIn() else scaleIn(initialScale = 0.94f) + fadeIn(),
                exit = if (settings.reduceMotion) fadeOut() else scaleOut(targetScale = 0.94f) + fadeOut()
            ) {
                PhotoEditorScreen(viewModel = viewModel)
            }

            // Floating Liquid Glass Bottom Navigation Bar
            if (editState == null && viewerIndex == null) {
                FloatingGlassBottomNav(
                    currentSection = hud.currentSection,
                    onSelectSection = { viewModel.selectSection(it) },
                    animeAnimationsEnabled = settings.animeAnimationsEnabled,
                    reduceMotion = settings.reduceMotion,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Floating Liquid Glass Status Toast (error shake vs success sparkle)
            AnimatedVisibility(
                visible = hud.statusToast != null,
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp)
            ) {
                AnimatedToastPill(
                    message = hud.statusToast ?: "",
                    isError = hud.isToastError,
                    reduceMotion = settings.reduceMotion
                )
            }
        }
    }
}
