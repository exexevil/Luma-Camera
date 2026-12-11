package com.example.music

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.AudioRepository
import com.example.model.AudioTrack
import com.example.model.MusicPlayerUiState
import com.example.model.MusicRepeatMode
import com.example.permissions.PermissionHelper
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class MusicPlayerController(
    private val context: Context,
    private val audioRepository: AudioRepository,
    private val scope: CoroutineScope,
    private val onStatusMessage: (String, Boolean) -> Unit
) {
    private val _state = MutableStateFlow(MusicPlayerUiState())
    val state: StateFlow<MusicPlayerUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var pendingTrackIdOnConnect: Long? = null
    private var pendingToggleOnConnect: Boolean = false
    private var lastLoadedTrackIds: List<Long> = emptyList()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
            if (isPlaying) startPositionTicker() else tickerJob?.cancel()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            onStatusMessage("Unable to play track: ${error.localizedMessage ?: "Unsupported format"}", true)
            syncFromController()
        }
    }

    init {
        scope.launch {
            audioRepository.observeAudioStoreChanges()
                .debounce(450L)
                .collect {
                    if (PermissionHelper.hasMusicAudioPermission(context)) {
                        refreshTracks()
                    }
                }
        }
    }

    fun ensureConnected() {
        if (controller != null || controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, LumiMusicService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    controller = mc
                    mc.addListener(playerListener)
                    _state.update { it.copy(controllerConnected = true) }
                    syncFromController()
                    if (mc.isPlaying) startPositionTicker()

                    val queuedTrackId = pendingTrackIdOnConnect
                    val shouldToggle = pendingToggleOnConnect
                    pendingTrackIdOnConnect = null
                    pendingToggleOnConnect = false

                    if (queuedTrackId != null) {
                        val target = _state.value.tracks.firstOrNull { it.id == queuedTrackId }
                        if (target != null) playTrack(target)
                    } else if (shouldToggle) {
                        togglePlayPause()
                    }
                }.onFailure {
                    controllerFuture = null
                    _state.update { it.copy(controllerConnected = false) }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun refreshTracks() {
        if (!PermissionHelper.hasMusicAudioPermission(context)) {
            _state.update { it.copy(tracks = emptyList(), isScanning = false) }
            return
        }
        scope.launch {
            _state.update { it.copy(isScanning = true) }
            val loaded = audioRepository.loadLocalAudioTracks()
            _state.update { current ->
                val resolvedIdx = if (current.currentTrackId != null) {
                    loaded.indexOfFirst { it.id == current.currentTrackId }
                } else {
                    current.currentTrackIndex.takeIf { it in loaded.indices } ?: -1
                }
                current.copy(
                    tracks = loaded,
                    isScanning = false,
                    currentTrackIndex = resolvedIdx
                )
            }
            if (loaded.isNotEmpty() && controller == null) {
                ensureConnected()
            }
        }
    }

    suspend fun loadEmbeddedArtFallback(track: AudioTrack): Bitmap? =
        audioRepository.loadEmbeddedArtFallback(track)

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun playTrack(track: AudioTrack) {
        val tracks = _state.value.tracks
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index < 0) return

        val mc = controller
        if (mc == null) {
            pendingTrackIdOnConnect = track.id
            ensureConnected()
            return
        }

        val trackIds = tracks.map { it.id }
        if (lastLoadedTrackIds != trackIds || mc.mediaItemCount != tracks.size) {
            mc.setMediaItems(tracks.map { it.toMediaItem() }, index, 0L)
            lastLoadedTrackIds = trackIds
        } else {
            mc.seekTo(index, 0L)
        }
        mc.prepare()
        mc.play()
        syncFromController()
    }

    fun togglePlayPause() {
        val mc = controller
        if (mc == null) {
            pendingToggleOnConnect = true
            ensureConnected()
            return
        }

        val tracks = _state.value.tracks
        if (mc.mediaItemCount == 0 && tracks.isNotEmpty()) {
            playTrack(tracks.first())
            return
        }

        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE || mc.playbackState == Player.STATE_ENDED) {
                if (mc.playbackState == Player.STATE_ENDED) {
                    mc.seekToDefaultPosition(0)
                }
                mc.prepare()
            }
            mc.play()
        }
        syncFromController()
    }

    fun skipNext() {
        val mc = controller ?: return
        val tracks = _state.value.tracks
        if (mc.mediaItemCount == 0 && tracks.isNotEmpty()) {
            playTrack(tracks.first())
            return
        }
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (tracks.isNotEmpty()) {
            mc.seekTo(0, 0L)
        }
        mc.prepare()
        mc.play()
        syncFromController()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        val tracks = _state.value.tracks
        if (mc.mediaItemCount == 0 && tracks.isNotEmpty()) {
            playTrack(tracks.first())
            return
        }
        mc.seekToPrevious()
        mc.prepare()
        mc.play()
        syncFromController()
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val safePos = positionMs.coerceAtLeast(0L)
        mc.seekTo(safePos)
        _state.update { it.copy(currentPositionMs = safePos) }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
        syncFromController()
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController()
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    val dur = mc.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs
                        ?: 0L
                    _state.update {
                        it.copy(
                            currentPositionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = dur
                        )
                    }
                } else {
                    break
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController() {
        val mc = controller ?: return
        val mediaId = mc.currentMediaItem?.mediaId?.toLongOrNull()
        val tracks = _state.value.tracks
        val matchedIndex = when {
            mediaId != null -> tracks.indexOfFirst { it.id == mediaId }
            mc.currentMediaItemIndex in tracks.indices -> mc.currentMediaItemIndex
            else -> -1
        }
        val activeTrack = tracks.getOrNull(matchedIndex)
        val dur = mc.duration.takeIf { it > 0L } ?: activeTrack?.durationMs ?: 0L
        val mappedRepeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> MusicRepeatMode.ALL
            Player.REPEAT_MODE_ONE -> MusicRepeatMode.ONE
            else -> MusicRepeatMode.OFF
        }
        _state.update {
            it.copy(
                currentTrackIndex = matchedIndex,
                currentTrackId = activeTrack?.id ?: mediaId,
                isPlaying = mc.isPlaying,
                currentPositionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mappedRepeat
            )
        }
    }

    private fun AudioTrack.toMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(meta)
            .build()
    }

    fun release() {
        tickerJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }
}
