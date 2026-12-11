package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.model.AudioTrack
import com.example.model.MusicPlayerUiState
import com.example.model.MusicRepeatMode
import com.example.permissions.PermissionHelper
import com.example.permissions.PermissionStatus
import com.example.ui.components.AnimeParticleLayer
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.LocalLiquidGlassPalette
import com.example.viewmodel.LumiCamViewModel
import java.util.Locale

@Composable
fun MusicScreen(
    viewModel: LumiCamViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val musicState by viewModel.musicState.collectAsStateWithLifecycle()

    val audioPermission = remember { PermissionHelper.audioPermissionForSdk() }
    var audioPermStatus by remember {
        mutableStateOf(PermissionHelper.getMusicAudioStatus(context))
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioPermStatus = PermissionHelper.onPermissionResult(context, audioPermission, granted)
        if (granted) {
            viewModel.ensureMusicControllerConnected()
            viewModel.refreshMusicLibrary()
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (PermissionHelper.requiresNotificationPermission()) {
            PermissionHelper.onPermissionResult(context, Manifest.permission.POST_NOTIFICATIONS, granted)
        }
    }

    fun maybeRequestNotificationPermOnce() {
        if (PermissionHelper.requiresNotificationPermission() &&
            PermissionHelper.getNotificationStatus(context) == PermissionStatus.NEEDS_REQUEST &&
            !PermissionHelper.wasAskedBefore(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            PermissionHelper.markLaunched(context, Manifest.permission.POST_NOTIFICATIONS)
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(audioPermStatus) {
        when (audioPermStatus) {
            PermissionStatus.GRANTED -> {
                viewModel.ensureMusicControllerConnected()
                viewModel.refreshMusicLibrary()
            }
            PermissionStatus.NEEDS_REQUEST -> {
                if (!PermissionHelper.wasAskedBefore(context, audioPermission)) {
                    PermissionHelper.markLaunched(context, audioPermission)
                    audioPermLauncher.launch(audioPermission)
                }
            }
            else -> Unit
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = PermissionHelper.getMusicAudioStatus(context)
                audioPermStatus = updated
                if (updated == PermissionStatus.GRANTED) {
                    viewModel.ensureMusicControllerConnected()
                    viewModel.refreshMusicLibrary()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filteredTracks = remember(musicState.tracks, musicState.searchQuery) {
        val q = musicState.searchQuery.trim()
        if (q.isEmpty()) {
            musicState.tracks
        } else {
            musicState.tracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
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
            burstTrigger = if (musicState.isPlaying) 1 else 0
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Aura Music",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (audioPermStatus == PermissionStatus.GRANTED) {
                            "${musicState.tracks.size} offline tracks"
                        } else {
                            "Audio permission required"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }

                if (audioPermStatus == PermissionStatus.GRANTED) {
                    LiquidGlassIconButton(
                        onClick = { viewModel.refreshMusicLibrary() },
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Rescan local audio",
                        testTag = "music_refresh_button"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (audioPermStatus != PermissionStatus.GRANTED) {
                val isPermDenied = audioPermStatus == PermissionStatus.PERMANENTLY_DENIED
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        elevated = true,
                        reduceMotion = settings.reduceMotion,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = null,
                                tint = palette.primaryAccent,
                                modifier = Modifier.size(46.dp)
                            )
                            Text(
                                text = if (isPermDenied) {
                                    "Audio Access Disabled"
                                } else {
                                    "Unlock Offline Music"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (isPermDenied) {
                                    "Audio permission was permanently denied. Open App Settings to let LumiCam scan and play your local music files."
                                } else {
                                    "Grant audio access to automatically discover MP3, FLAC, WAV, M4A, AAC, and OGG tracks stored on your device."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    if (isPermDenied) {
                                        PermissionHelper.openAppSettings(context)
                                    } else {
                                        PermissionHelper.markLaunched(context, audioPermission)
                                        audioPermLauncher.launch(audioPermission)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("music_permission_cta")
                            ) {
                                Text(
                                    text = if (isPermDenied) "Open App Settings" else "Allow Audio Access",
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            } else if (musicState.isScanning && musicState.tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = palette.primaryAccent)
                        Text(
                            text = "Scanning local audio library…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }
            } else if (musicState.tracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 104.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(28.dp),
                        elevated = true,
                        reduceMotion = settings.reduceMotion,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = palette.primaryAccent,
                                modifier = Modifier.size(46.dp)
                            )
                            Text(
                                text = "No Local Music Found",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Add MP3, FLAC, WAV, M4A, or OGG files to your device Music folder, then tap Rescan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { viewModel.refreshMusicLibrary() },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Rescan Music", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                // Now Playing Hero Card
                NowPlayingHeroCard(
                    musicState = musicState,
                    reduceMotion = settings.reduceMotion,
                    loadEmbeddedArt = { track -> viewModel.loadTrackEmbeddedArt(track) },
                    onTogglePlayPause = {
                        maybeRequestNotificationPermOnce()
                        viewModel.toggleMusicPlayPause()
                    },
                    onSkipPrevious = {
                        maybeRequestNotificationPermOnce()
                        viewModel.skipMusicPrevious()
                    },
                    onSkipNext = {
                        maybeRequestNotificationPermOnce()
                        viewModel.skipMusicNext()
                    },
                    onSeekTo = { viewModel.seekMusicTo(it) },
                    onToggleShuffle = { viewModel.toggleMusicShuffle() },
                    onCycleRepeat = { viewModel.cycleMusicRepeat() }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Search bar for local library
                OutlinedTextField(
                    value = musicState.searchQuery,
                    onValueChange = { viewModel.updateMusicSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = "Search songs, artists, albums…",
                            color = palette.textSecondary
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search music",
                            tint = palette.primaryAccent
                        )
                    },
                    trailingIcon = {
                        if (musicState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateMusicSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = palette.textSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primaryAccent,
                        unfocusedBorderColor = palette.glassBorderSubtle,
                        focusedContainerColor = palette.glassSurface,
                        unfocusedContainerColor = palette.glassSurface,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = palette.primaryAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_search_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 112.dp)
                ) {
                    items(filteredTracks, key = { it.id }) { track ->
                        val isCurrent = track.id == musicState.currentTrack?.id
                        TrackListItem(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && musicState.isPlaying,
                            reduceMotion = settings.reduceMotion,
                            loadEmbeddedArt = { viewModel.loadTrackEmbeddedArt(track) },
                            onClick = {
                                maybeRequestNotificationPermOnce()
                                viewModel.playMusicTrack(track)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingHeroCard(
    musicState: MusicPlayerUiState,
    reduceMotion: Boolean,
    loadEmbeddedArt: suspend (AudioTrack) -> Bitmap?,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    val activeTrack = musicState.currentTrack ?: musicState.tracks.firstOrNull()
    val totalMs = musicState.durationMs.takeIf { it > 0L } ?: activeTrack?.durationMs ?: 0L

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val liveFraction = if (totalMs > 0L) {
        (musicState.currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPositionMs = if (isScrubbing) {
        (scrubFraction * totalMs).toLong()
    } else {
        musicState.currentPositionMs
    }

    val pulseScale by animateFloatAsState(
        targetValue = if (musicState.isPlaying && !reduceMotion) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.6f),
        label = "artwork_pulse"
    )

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        elevated = true,
        accentGlow = musicState.isPlaying,
        reduceMotion = reduceMotion,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TrackArtworkThumb(
                    track = activeTrack,
                    size = 76.dp,
                    cornerRadius = 18.dp,
                    loadEmbeddedArt = loadEmbeddedArt,
                    modifier = Modifier.scale(pulseScale)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (musicState.isPlaying) "NOW PLAYING" else "READY TO PLAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.primaryAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = activeTrack?.title ?: "Select a Track",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeTrack?.let { "${it.artist} • ${it.album}" } ?: "Offline Library",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Seek bar & timestamps
            Column {
                Slider(
                    value = displayFraction,
                    onValueChange = { next ->
                        isScrubbing = true
                        scrubFraction = next
                    },
                    onValueChangeFinished = {
                        val targetMs = (scrubFraction * totalMs).toLong()
                        onSeekTo(targetMs)
                        isScrubbing = false
                    },
                    enabled = activeTrack != null && totalMs > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.primaryAccent,
                        activeTrackColor = palette.primaryAccent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_seek_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(displayPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    Text(
                        text = formatDurationMs(totalMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }

            // Transport Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onToggleShuffle,
                    icon = Icons.Filled.Shuffle,
                    contentDescription = "Toggle shuffle",
                    active = musicState.shuffleEnabled,
                    tint = if (musicState.shuffleEnabled) palette.primaryAccent else palette.textSecondary,
                    testTag = "music_shuffle_button"
                )

                LiquidGlassIconButton(
                    onClick = onSkipPrevious,
                    icon = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous track",
                    testTag = "music_prev_button"
                )

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(palette.primaryAccent, palette.secondaryAccent)
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.75f), CircleShape)
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("music_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (musicState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (musicState.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                LiquidGlassIconButton(
                    onClick = onSkipNext,
                    icon = Icons.Filled.SkipNext,
                    contentDescription = "Next track",
                    testTag = "music_next_button"
                )

                val repeatActive = musicState.repeatMode != MusicRepeatMode.OFF
                LiquidGlassIconButton(
                    onClick = onCycleRepeat,
                    icon = if (musicState.repeatMode == MusicRepeatMode.ONE) {
                        Icons.Filled.RepeatOne
                    } else {
                        Icons.Filled.Repeat
                    },
                    contentDescription = musicState.repeatMode.label,
                    active = repeatActive,
                    tint = if (repeatActive) palette.primaryAccent else palette.textSecondary,
                    testTag = "music_repeat_button"
                )
            }
        }
    }
}

@Composable
private fun TrackListItem(
    track: AudioTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    reduceMotion: Boolean,
    loadEmbeddedArt: suspend (AudioTrack) -> Bitmap?,
    onClick: () -> Unit
) {
    val palette = LocalLiquidGlassPalette.current
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("music_track_${track.id}"),
        shape = RoundedCornerShape(20.dp),
        accentGlow = isCurrent,
        enable3DTilt = false,
        reduceMotion = reduceMotion,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TrackArtworkThumb(
                track = track,
                size = 48.dp,
                cornerRadius = 12.dp,
                loadEmbeddedArt = loadEmbeddedArt
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) palette.primaryAccent else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${formatDurationMs(track.durationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isPlaying) {
                EqualizerIndicator(
                    color = palette.primaryAccent,
                    reduceMotion = reduceMotion
                )
            } else if (isCurrent) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Selected track",
                    tint = palette.primaryAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TrackArtworkThumb(
    track: AudioTrack?,
    size: Dp,
    cornerRadius: Dp,
    loadEmbeddedArt: suspend (AudioTrack) -> Bitmap?,
    modifier: Modifier = Modifier
) {
    val palette = LocalLiquidGlassPalette.current
    val context = LocalContext.current

    val fallbackBmp by produceState<Bitmap?>(initialValue = null, track?.id) {
        value = track?.let { loadEmbeddedArt(it) }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    listOf(
                        palette.primaryAccent.copy(alpha = 0.28f),
                        palette.secondaryAccent.copy(alpha = 0.22f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        when {
            track?.albumArtUri != null -> {
                val request = remember(track.albumArtUri) {
                    ImageRequest.Builder(context)
                        .data(track.albumArtUri)
                        .size(240)
                        .crossfade(true)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = "${track.title} album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        ArtworkBitmapOrIcon(fallbackBmp, track.title, palette.primaryAccent)
                    }
                )
            }
            else -> ArtworkBitmapOrIcon(fallbackBmp, track?.title ?: "Music", palette.primaryAccent)
        }
    }
}

@Composable
private fun ArtworkBitmapOrIcon(
    bitmap: Bitmap?,
    title: String,
    accent: Color
) {
    if (bitmap != null && !bitmap.isRecycled) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$title artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun EqualizerIndicator(
    color: Color,
    reduceMotion: Boolean
) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val h1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = if (reduceMotion) 0.7f else 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = if (reduceMotion) 0.7f else 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = if (reduceMotion) 0.7f else 0.95f,
        animationSpec = infiniteRepeatable(tween(480, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq_3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(18.dp)
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp * frac)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
