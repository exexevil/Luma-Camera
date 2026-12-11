package com.example.viewmodel

import android.app.Application
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraEngine
import com.example.camera.ImageProcessor
import com.example.camera.SoundHapticsHelper
import com.example.data.AudioRepository
import com.example.data.MediaDeleteResult
import com.example.data.MediaRepository
import com.example.data.SettingsRepository
import com.example.model.AnimeStickerKind
import com.example.model.AppSection
import com.example.model.AspectRatioOption
import com.example.model.AudioTrack
import com.example.model.CaptureMode
import com.example.model.CreativeState
import com.example.model.CropAspect
import com.example.model.FilterPreset
import com.example.model.FlashMode
import com.example.model.GalleryMediaItem
import com.example.model.GridType
import com.example.model.MascotMood
import com.example.model.MediaExifInfo
import com.example.model.MusicPlayerUiState
import com.example.model.PhotoEditState
import com.example.model.PlacedSticker
import com.example.model.PlacedTextOverlay
import com.example.model.ProManualState
import com.example.model.TimerOption
import com.example.model.UserSettings
import com.example.music.MusicPlayerController
import com.example.permissions.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class CameraHudUiState(
    val currentSection: AppSection = AppSection.CAMERA,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val useBackCamera: Boolean = true,
    val flashMode: FlashMode = FlashMode.AUTO,
    val hdrEnabled: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val timerOption: TimerOption = TimerOption.OFF,
    val countdownSeconds: Int? = null,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingElapsedSec: Int = 0,
    val timeLapseIntervalSec: Int = 2,
    val isCapturingPhoto: Boolean = false,
    val shutterFlashPulse: Boolean = false,
    val shutterIrisTrigger: Int = 0,
    val captureFlyTrigger: Int = 0,
    val lastCapturedUri: Uri? = null,
    val tapFocusNormalized: Offset? = null,
    val eyeLookNormalized: Offset? = null,
    val mascotMood: MascotMood = MascotMood.LOADING,
    val mascotOverlayVisible: Boolean = true,
    val particleBurstTrigger: Int = 0,
    val filterWaveTrigger: Int = 0,
    val filterWaveColorArgb: Long = 0xFFFF7EB6,
    val statusToast: String? = null,
    val isToastError: Boolean = false
)

@OptIn(FlowPreview::class)
class LumiCamViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val mediaRepo = MediaRepository(application)
    private val audioRepo = AudioRepository(application)
    private val soundHaptics = SoundHapticsHelper(application)
    val cameraEngine = CameraEngine(application, mediaRepo, viewModelScope)

    private val musicController = MusicPlayerController(
        context = application,
        audioRepository = audioRepo,
        scope = viewModelScope,
        onStatusMessage = { msg, isErr -> showToast(msg, isErr) }
    )
    val musicState: StateFlow<MusicPlayerUiState> = musicController.state

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val customPresets: StateFlow<List<FilterPreset>> = settingsRepo.customPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteUris: StateFlow<Set<String>> = settingsRepo.favoriteUrisFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _hudState = MutableStateFlow(CameraHudUiState())
    val hudState: StateFlow<CameraHudUiState> = _hudState.asStateFlow()

    private val _proState = MutableStateFlow(ProManualState())
    val proState: StateFlow<ProManualState> = _proState.asStateFlow()

    private val _creativeState = MutableStateFlow(CreativeState())
    val creativeState: StateFlow<CreativeState> = _creativeState.asStateFlow()

    private val _galleryItems = MutableStateFlow<List<GalleryMediaItem>>(emptyList())
    val galleryItems: StateFlow<List<GalleryMediaItem>> = _galleryItems.asStateFlow()

    private val _isGalleryLoading = MutableStateFlow(false)
    val isGalleryLoading: StateFlow<Boolean> = _isGalleryLoading.asStateFlow()

    private val _pendingDeleteItem = MutableStateFlow<GalleryMediaItem?>(null)
    val pendingDeleteItem: StateFlow<GalleryMediaItem?> = _pendingDeleteItem.asStateFlow()

    private val _pendingDeleteConfirmSender = MutableStateFlow<IntentSender?>(null)
    val pendingDeleteConfirmSender: StateFlow<IntentSender?> = _pendingDeleteConfirmSender.asStateFlow()

    private val _viewerStartIndex = MutableStateFlow<Int?>(null)
    val viewerStartIndex: StateFlow<Int?> = _viewerStartIndex.asStateFlow()

    private val _activeExif = MutableStateFlow<MediaExifInfo?>(null)
    val activeExif: StateFlow<MediaExifInfo?> = _activeExif.asStateFlow()

    private val _editState = MutableStateFlow<PhotoEditState?>(null)
    val editState: StateFlow<PhotoEditState?> = _editState.asStateFlow()

    private val _editOriginalBitmap = MutableStateFlow<Bitmap?>(null)
    val editOriginalBitmap: StateFlow<Bitmap?> = _editOriginalBitmap.asStateFlow()

    private val _editProcessedBitmap = MutableStateFlow<Bitmap?>(null)
    val editProcessedBitmap: StateFlow<Bitmap?> = _editProcessedBitmap.asStateFlow()

    private val _isSavingEdit = MutableStateFlow(false)
    val isSavingEdit: StateFlow<Boolean> = _isSavingEdit.asStateFlow()

    private var timerJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var editRenderJob: Job? = null
    private var sleepyJob: Job? = null
    private var deleteCommitJob: Job? = null
    private var moodResetJob: Job? = null

    init {
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            _hudState.update { it.copy(captureMode = initial.defaultCaptureMode) }
            refreshGallery()
        }
        viewModelScope.launch {
            cameraEngine.isCameraReady.collect { ready ->
                if (ready && _hudState.value.mascotMood == MascotMood.LOADING) {
                    setTemporaryMood(MascotMood.WAVING, durationMs = 2400L)
                }
            }
        }
        viewModelScope.launch {
            mediaRepo.observeMediaStoreChanges()
                .debounce(400L)
                .collect {
                    refreshGallery()
                }
        }
        cameraEngine.onPreviewTapNormalized = { nx, ny, vx, vy ->
            onPreviewTap(Offset(nx, ny), vx, vy)
        }
        cameraEngine.onWarningMessage = { msg ->
            showToast(msg, isError = false)
        }
        cameraEngine.onLensFallback = { actualUseBack ->
            _hudState.update { it.copy(useBackCamera = actualUseBack) }
        }
        scheduleSleepyCheck()
    }

    private fun scheduleSleepyCheck() {
        sleepyJob?.cancel()
        sleepyJob = viewModelScope.launch {
            delay(20_000L)
            val hud = _hudState.value
            if (!hud.isRecording && hud.countdownSeconds == null && hud.mascotMood == MascotMood.IDLE) {
                _hudState.update { it.copy(mascotMood = MascotMood.SLEEPY) }
            }
        }
    }

    private fun wakeUpMascot() {
        scheduleSleepyCheck()
        if (_hudState.value.mascotMood == MascotMood.SLEEPY) {
            setTemporaryMood(MascotMood.SURPRISED, 1100L)
        }
    }

    private fun setTemporaryMood(mood: MascotMood, durationMs: Long = 1600L) {
        moodResetJob?.cancel()
        _hudState.update { it.copy(mascotMood = mood) }
        moodResetJob = viewModelScope.launch {
            delay(durationMs)
            val current = _hudState.value
            val fallback = when {
                current.isRecording -> MascotMood.RECORDING
                current.currentSection == AppSection.PRO -> MascotMood.PRO_MODE
                current.captureMode == CaptureMode.NIGHT -> MascotMood.NIGHT_MODE
                else -> MascotMood.IDLE
            }
            _hudState.update { it.copy(mascotMood = fallback) }
        }
    }

    fun updateEyeLook(normalizedOffset: Offset?) {
        wakeUpMascot()
        _hudState.update { it.copy(eyeLookNormalized = normalizedOffset) }
    }

    private fun computeNeedsAnalysis(): Boolean {
        val hud = _hudState.value
        val pro = _proState.value
        val isVideoFamily = hud.captureMode == CaptureMode.VIDEO || hud.captureMode == CaptureMode.SLOW_MOTION
        return !isVideoFamily &&
            hud.currentSection == AppSection.PRO &&
            (pro.showHistogram || pro.focusPeakingEnabled || pro.zebraEnabled)
    }

    fun selectSection(section: AppSection) {
        wakeUpMascot()
        val prev = _hudState.value.currentSection
        if (prev == section) return
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update {
            it.copy(
                currentSection = section,
                mascotMood = when (section) {
                    AppSection.PRO -> MascotMood.PRO_MODE
                    AppSection.FILTERS -> MascotMood.FILTER_REACT
                    else -> if (it.captureMode == CaptureMode.NIGHT) MascotMood.NIGHT_MODE else MascotMood.IDLE
                }
            )
        }
        updateAnalyzerFlags()
        val isCameraHost = section == AppSection.CAMERA || section == AppSection.PRO || section == AppSection.FILTERS
        if (isCameraHost && computeNeedsAnalysis() != cameraEngine.isImageAnalysisActive()) {
            rebindCamera()
        }
        if (section == AppSection.GALLERY) {
            refreshGallery()
        }
        if (section == AppSection.MUSIC) {
            if (PermissionHelper.hasMusicAudioPermission(getApplication())) {
                musicController.ensureConnected()
                musicController.refreshTracks()
            }
        }
    }

    fun attachCamera(previewView: PreviewView, lifecycleOwner: LifecycleOwner) {
        val hud = _hudState.value
        cameraEngine.attachPreviewView(
            previewView = previewView,
            lifecycleOwner = lifecycleOwner,
            useBackCamera = hud.useBackCamera,
            captureMode = hud.captureMode,
            hdrEnabled = hud.hdrEnabled,
            aspectRatio = hud.aspectRatio,
            flashMode = hud.flashMode,
            settings = settings.value,
            proState = _proState.value,
            needsAnalysis = computeNeedsAnalysis()
        )
        updateAnalyzerFlags()
    }

    fun detachCamera(previewView: PreviewView) {
        cameraEngine.detachPreviewView(previewView)
    }

    fun onCameraPermissionRevoked() {
        timerJob?.cancel()
        recordingTimerJob?.cancel()
        _hudState.update {
            it.copy(
                isRecording = false,
                isRecordingPaused = false,
                recordingElapsedSec = 0,
                countdownSeconds = null,
                isCapturingPhoto = false,
                mascotMood = MascotMood.NEED_PERMISSION
            )
        }
        cameraEngine.releaseCamera()
    }

    fun rebindCamera() {
        val hud = _hudState.value
        cameraEngine.bindCamera(
            useBackCamera = hud.useBackCamera,
            captureMode = hud.captureMode,
            hdrEnabled = hud.hdrEnabled,
            aspectRatio = hud.aspectRatio,
            flashMode = hud.flashMode,
            settings = settings.value,
            proState = _proState.value,
            needsAnalysis = computeNeedsAnalysis()
        )
        updateAnalyzerFlags()
    }

    fun retryCamera() {
        rebindCamera()
    }

    private fun updateAnalyzerFlags() {
        val section = _hudState.value.currentSection
        val pro = _proState.value
        cameraEngine.frameAnalyzer.computeHistogram =
            section == AppSection.PRO && pro.showHistogram
        cameraEngine.frameAnalyzer.computeFocusPeaking =
            section == AppSection.PRO && pro.focusPeakingEnabled
        cameraEngine.frameAnalyzer.computeZebra =
            section == AppSection.PRO && pro.zebraEnabled
    }

    fun selectCaptureMode(mode: CaptureMode) {
        wakeUpMascot()
        if (_hudState.value.isRecording) return
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update { it.copy(captureMode = mode) }
        if (mode == CaptureMode.NIGHT) {
            setTemporaryMood(MascotMood.NIGHT_MODE, 2000L)
        } else {
            setTemporaryMood(MascotMood.CURIOUS, 1700L)
        }
        rebindCamera()
    }

    fun toggleCameraLens() {
        wakeUpMascot()
        if (_hudState.value.isRecording) return
        val nextUseBack = !_hudState.value.useBackCamera
        val caps = cameraEngine.capabilities.value
        if (nextUseBack && !caps.hasBackCamera) {
            showToast("Rear camera is not available on this device", isError = true)
            return
        }
        if (!nextUseBack && !caps.hasFrontCamera) {
            showToast("Front camera is not available on this device", isError = true)
            return
        }
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update { it.copy(useBackCamera = nextUseBack) }
        setTemporaryMood(MascotMood.SURPRISED, 1400L)
        rebindCamera()
    }

    fun cycleFlashMode() {
        wakeUpMascot()
        val isVideo = _hudState.value.captureMode == CaptureMode.VIDEO ||
            _hudState.value.captureMode == CaptureMode.SLOW_MOTION
        val next = when (_hudState.value.flashMode) {
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> if (isVideo) FlashMode.TORCH else FlashMode.OFF
            FlashMode.TORCH -> FlashMode.OFF
            FlashMode.OFF -> FlashMode.AUTO
        }
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update { it.copy(flashMode = next) }
        cameraEngine.setFlashMode(next)
    }

    fun toggleHdr() {
        wakeUpMascot()
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        val next = !_hudState.value.hdrEnabled
        _hudState.update {
            it.copy(
                hdrEnabled = next,
                statusToast = if (next && !cameraEngine.capabilities.value.isHdrExtensionSupported) {
                    "HDR tone enhancement enabled"
                } else null,
                isToastError = false
            )
        }
        rebindCamera()
    }

    fun cycleAspectRatio() {
        wakeUpMascot()
        val entries = AspectRatioOption.entries
        val next = entries[(entries.indexOf(_hudState.value.aspectRatio) + 1) % entries.size]
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update { it.copy(aspectRatio = next) }
        rebindCamera()
    }

    fun cycleTimer() {
        wakeUpMascot()
        val entries = TimerOption.entries
        val next = entries[(entries.indexOf(_hudState.value.timerOption) + 1) % entries.size]
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _hudState.update { it.copy(timerOption = next) }
    }

    fun cycleGridType() {
        wakeUpMascot()
        val entries = GridType.entries
        val next = entries[(entries.indexOf(settings.value.gridType) + 1) % entries.size]
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        updateSettings { it.copy(gridType = next) }
    }

    fun toggleMascotOverlay() {
        wakeUpMascot()
        _hudState.update { it.copy(mascotOverlayVisible = !it.mascotOverlayVisible) }
    }

    fun pokeMascot() {
        wakeUpMascot()
        soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 1046.5)
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        val moods = listOf(MascotMood.HAPPY, MascotMood.EXCITED, MascotMood.WAVING, MascotMood.SURPRISED)
        val pick = moods.filter { it != _hudState.value.mascotMood }.random()
        _hudState.update { it.copy(particleBurstTrigger = it.particleBurstTrigger + 1) }
        setTemporaryMood(pick, 1700L)
    }

    fun setZoom(ratio: Float) {
        wakeUpMascot()
        cameraEngine.setZoomRatio(ratio)
    }

    fun onPreviewTap(normalizedOffset: Offset, viewX: Float, viewY: Float) {
        wakeUpMascot()
        cameraEngine.tapToFocus(viewX, viewY)
        soundHaptics.playFocus(settings.value.soundEffectsEnabled, settings.value.hapticFeedbackEnabled)
        _hudState.update {
            it.copy(
                tapFocusNormalized = normalizedOffset,
                eyeLookNormalized = normalizedOffset
            )
        }
        setTemporaryMood(MascotMood.FOCUSING, 1500L)
        viewModelScope.launch {
            delay(1500)
            _hudState.update { it.copy(tapFocusNormalized = null) }
            delay(800)
            _hudState.update { it.copy(eyeLookNormalized = null) }
        }
    }

    fun setTimeLapseInterval(seconds: Int) {
        _hudState.update { it.copy(timeLapseIntervalSec = seconds) }
    }

    fun onShutterPressed(hasAudioPermission: Boolean, onRequestAudio: () -> Unit) {
        wakeUpMascot()
        val hud = _hudState.value
        val mode = hud.captureMode

        if (mode == CaptureMode.VIDEO || mode == CaptureMode.SLOW_MOTION) {
            if (hud.isRecording) {
                stopVideoCapture()
            } else {
                if (!hasAudioPermission) {
                    onRequestAudio()
                    return
                }
                startVideoCapture(withAudio = true)
            }
            return
        }

        if (mode == CaptureMode.TIME_LAPSE) {
            if (hud.isRecording) {
                stopTimeLapseCapture()
            } else {
                startTimeLapseCapture()
            }
            return
        }

        if (hud.isCapturingPhoto) return
        if (timerJob?.isActive == true) {
            timerJob?.cancel()
            _hudState.update { it.copy(countdownSeconds = null, mascotMood = MascotMood.IDLE) }
            return
        }

        val timerSec = hud.timerOption.seconds
        if (timerSec > 0) {
            timerJob = viewModelScope.launch {
                _hudState.update { it.copy(mascotMood = MascotMood.COUNTDOWN) }
                for (sec in timerSec downTo 1) {
                    _hudState.update { it.copy(countdownSeconds = sec) }
                    soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, if (sec == 1) 1174.6 else 880.0)
                    soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
                    delay(1000)
                }
                _hudState.update { it.copy(countdownSeconds = null) }
                executePhotoCapture()
            }
        } else {
            executePhotoCapture()
        }
    }

    fun startVideoWithoutAudioIfDeclined() {
        startVideoCapture(withAudio = false)
    }

    private fun executePhotoCapture() {
        val s = settings.value
        val hud = _hudState.value
        soundHaptics.playShutter(s.soundEffectsEnabled, s.hapticFeedbackEnabled)
        _hudState.update {
            it.copy(
                isCapturingPhoto = true,
                shutterFlashPulse = true,
                shutterIrisTrigger = it.shutterIrisTrigger + 1,
                particleBurstTrigger = it.particleBurstTrigger + 1
            )
        }
        setTemporaryMood(MascotMood.EXCITED, 1800L)
        viewModelScope.launch {
            delay(150)
            _hudState.update { it.copy(shutterFlashPulse = false) }
        }
        cameraEngine.capturePhoto(
            captureMode = hud.captureMode,
            aspectRatio = hud.aspectRatio,
            creative = _creativeState.value,
            settings = s,
            useBackCamera = hud.useBackCamera
        ) { success, err ->
            _hudState.update {
                it.copy(
                    isCapturingPhoto = false,
                    captureFlyTrigger = if (success) it.captureFlyTrigger + 1 else it.captureFlyTrigger,
                    statusToast = if (success) "Saved to LumiCam Gallery ✦" else err ?: "Capture failed",
                    isToastError = !success
                )
            }
            if (success) refreshGallery()
        }
    }

    private fun startVideoCapture(withAudio: Boolean) {
        val s = settings.value
        soundHaptics.playVideoStart(s.soundEffectsEnabled, s.hapticFeedbackEnabled)
        cameraEngine.startVideoRecording(
            withAudio = withAudio,
            onStarted = {
                _hudState.update {
                    it.copy(
                        isRecording = true,
                        isRecordingPaused = false,
                        recordingElapsedSec = 0,
                        mascotMood = MascotMood.RECORDING
                    )
                }
                startRecordingClock()
            },
            onFinalized = { ok, err ->
                recordingTimerJob?.cancel()
                _hudState.update {
                    it.copy(
                        isRecording = false,
                        isRecordingPaused = false,
                        recordingElapsedSec = 0,
                        statusToast = if (ok) "Video saved to Gallery ♡" else err,
                        isToastError = !ok
                    )
                }
                setTemporaryMood(if (ok) MascotMood.HAPPY else MascotMood.SURPRISED, 1500L)
                if (ok) refreshGallery()
            }
        )
    }

    fun togglePauseVideo() {
        val next = !_hudState.value.isRecordingPaused
        cameraEngine.pauseOrResumeVideo(next)
        _hudState.update { it.copy(isRecordingPaused = next) }
    }

    private fun stopVideoCapture() {
        val s = settings.value
        soundHaptics.playVideoStop(s.soundEffectsEnabled, s.hapticFeedbackEnabled)
        cameraEngine.stopVideoRecording()
    }

    private fun startTimeLapseCapture() {
        val s = settings.value
        soundHaptics.playVideoStart(s.soundEffectsEnabled, s.hapticFeedbackEnabled)
        cameraEngine.startTimeLapse(
            intervalMs = _hudState.value.timeLapseIntervalSec * 1000L,
            onStarted = {
                _hudState.update {
                    it.copy(
                        isRecording = true,
                        recordingElapsedSec = 0,
                        mascotMood = MascotMood.RECORDING
                    )
                }
                startRecordingClock()
            },
            onFinalized = { ok, err ->
                recordingTimerJob?.cancel()
                _hudState.update {
                    it.copy(
                        isRecording = false,
                        recordingElapsedSec = 0,
                        statusToast = if (ok) "Time-Lapse MP4 saved ✦" else err,
                        isToastError = !ok
                    )
                }
                setTemporaryMood(if (ok) MascotMood.HAPPY else MascotMood.SURPRISED, 1500L)
                if (ok) refreshGallery()
            }
        )
    }

    private fun stopTimeLapseCapture() {
        val s = settings.value
        soundHaptics.playVideoStop(s.soundEffectsEnabled, s.hapticFeedbackEnabled)
        cameraEngine.stopTimeLapse { ok, err ->
            recordingTimerJob?.cancel()
            _hudState.update {
                it.copy(
                    isRecording = false,
                    recordingElapsedSec = 0,
                    statusToast = if (ok) "Time-Lapse MP4 saved ✦" else err,
                    isToastError = !ok
                )
            }
            setTemporaryMood(if (ok) MascotMood.HAPPY else MascotMood.SURPRISED, 1500L)
            if (ok) refreshGallery()
        }
    }

    private fun startRecordingClock() {
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                if (!_hudState.value.isRecordingPaused) {
                    _hudState.update { it.copy(recordingElapsedSec = it.recordingElapsedSec + 1) }
                }
            }
        }
    }

    // Pro Controls
    fun updateProState(transform: (ProManualState) -> ProManualState) {
        wakeUpMascot()
        val prevNeedsAnalysis = computeNeedsAnalysis()
        _proState.update(transform)
        cameraEngine.applyProControls(_proState.value)
        updateAnalyzerFlags()
        val nextNeedsAnalysis = computeNeedsAnalysis()
        if (nextNeedsAnalysis != prevNeedsAnalysis && nextNeedsAnalysis != cameraEngine.isImageAnalysisActive()) {
            rebindCamera()
        }
    }

    // Creative / Filters
    fun selectFilterPreset(preset: FilterPreset) {
        wakeUpMascot()
        soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 987.7)
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _creativeState.update {
            it.copy(
                activeFilterId = preset.id,
                customGrade = preset.grade
            )
        }
        _hudState.update {
            it.copy(
                filterWaveTrigger = it.filterWaveTrigger + 1,
                filterWaveColorArgb = preset.previewTint,
                particleBurstTrigger = it.particleBurstTrigger + 1
            )
        }
        setTemporaryMood(MascotMood.FILTER_REACT, 1600L)
    }

    fun updateCreativeState(transform: (CreativeState) -> CreativeState) {
        wakeUpMascot()
        _creativeState.update(transform)
    }

    fun addLiveArSticker(kind: AnimeStickerKind) {
        wakeUpMascot()
        soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 1100.0)
        val newSticker = PlacedSticker(
            id = UUID.randomUUID().toString(),
            kind = kind,
            normalizedX = 0.5f,
            normalizedY = 0.42f
        )
        _creativeState.update { it.copy(arStickers = it.arStickers + newSticker) }
        setTemporaryMood(MascotMood.HAPPY, 1300L)
    }

    fun moveLiveArSticker(id: String, nx: Float, ny: Float) {
        _creativeState.update { state ->
            state.copy(
                arStickers = state.arStickers.map {
                    if (it.id == id) it.copy(normalizedX = nx.coerceIn(0.08f, 0.92f), normalizedY = ny.coerceIn(0.08f, 0.85f))
                    else it
                }
            )
        }
    }

    fun removeLiveArSticker(id: String) {
        _creativeState.update { state ->
            state.copy(arStickers = state.arStickers.filterNot { it.id == id })
        }
    }

    fun saveCurrentAsCustomPreset(name: String) {
        if (name.isBlank()) return
        val grade = _creativeState.value.customGrade
        val preset = FilterPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim(),
            category = "Custom",
            grade = grade,
            previewTint = settings.value.customAccentArgb,
            isCustom = true
        )
        viewModelScope.launch {
            settingsRepo.saveCustomPreset(preset)
            _creativeState.update { it.copy(activeFilterId = preset.id) }
            showToast("Saved preset '${preset.name}' ✦")
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            settingsRepo.deleteCustomPreset(id)
        }
    }

    // Gallery, Favorites, Undo Deletion & Photo Editor
    fun refreshGallery() {
        viewModelScope.launch {
            _isGalleryLoading.value = true
            val loaded = mediaRepo.loadAllAccessibleMedia()
            val pending = _pendingDeleteItem.value
            _galleryItems.value = if (pending != null) {
                loaded.filterNot { it.uri == pending.uri }
            } else {
                loaded
            }
            _hudState.update { it.copy(lastCapturedUri = loaded.firstOrNull()?.uri) }
            _isGalleryLoading.value = false
        }
    }

    suspend fun loadVideoThumbnail(uri: Uri): Bitmap? = mediaRepo.loadVideoThumbnail(uri)

    fun toggleFavorite(item: GalleryMediaItem) {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        viewModelScope.launch {
            val added = settingsRepo.toggleFavoriteUri(item.uri.toString())
            if (added) {
                soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 1174.6)
            }
        }
    }

    fun openMediaViewer(index: Int) {
        _viewerStartIndex.value = index
        _galleryItems.value.getOrNull(index)?.let { loadExif(it) }
    }

    fun closeMediaViewer() {
        _viewerStartIndex.value = null
        _activeExif.value = null
    }

    fun loadExif(item: GalleryMediaItem) {
        viewModelScope.launch {
            _activeExif.value = mediaRepo.readExifInfo(item)
        }
    }

    fun requestDeleteWithUndo(item: GalleryMediaItem) {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        _pendingDeleteItem.value?.let { prev ->
            deleteCommitJob?.cancel()
            viewModelScope.launch { commitDeleteNow(prev) }
        }
        _pendingDeleteItem.value = item
        _galleryItems.update { list -> list.filterNot { it.uri == item.uri } }
        if (_galleryItems.value.isEmpty()) closeMediaViewer()

        deleteCommitJob = viewModelScope.launch {
            delay(4000L)
            val toCommit = _pendingDeleteItem.value
            if (toCommit != null && toCommit.uri == item.uri) {
                if (!item.isImported) {
                    commitDeleteNow(item)
                }
                _pendingDeleteItem.value = null
            }
        }
    }

    private suspend fun commitDeleteNow(item: GalleryMediaItem) {
        when (val result = mediaRepo.deleteMedia(item.uri)) {
            is MediaDeleteResult.Deleted -> Unit
            is MediaDeleteResult.RequiresConfirmation -> {
                // Restore temporarily until system prompt confirms deletion
                _galleryItems.update { list ->
                    (listOf(item) + list).distinctBy { it.uri }.sortedByDescending { it.dateAddedSec }
                }
                _pendingDeleteConfirmSender.value = result.intentSender
            }
            is MediaDeleteResult.Failed -> {
                _galleryItems.update { list ->
                    (listOf(item) + list).distinctBy { it.uri }.sortedByDescending { it.dateAddedSec }
                }
                showToast("Unable to delete this item", isError = true)
            }
        }
    }

    fun onSystemDeleteConfirmationHandled(confirmed: Boolean) {
        _pendingDeleteConfirmSender.value = null
        if (confirmed) {
            refreshGallery()
        }
    }

    fun undoPendingDelete() {
        deleteCommitJob?.cancel()
        val restored = _pendingDeleteItem.value ?: return
        _pendingDeleteItem.value = null
        _galleryItems.update { list ->
            (listOf(restored) + list).distinctBy { it.uri }.sortedByDescending { it.dateAddedSec }
        }
        soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 987.7)
        showToast("Restored to Gallery ♡")
    }

    fun openEditorForUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = mediaRepo.loadBitmapForEditing(uri, maxDim = 1600)
            if (bmp == null) {
                showToast("Unable to open image for editing", isError = true)
                return@launch
            }
            _editOriginalBitmap.value = bmp
            _editProcessedBitmap.value = bmp
            _editState.value = PhotoEditState(sourceUri = uri)
        }
    }

    fun closeEditor() {
        _editState.value = null
        _editOriginalBitmap.value = null
        _editProcessedBitmap.value = null
    }

    fun updateEditState(transform: (PhotoEditState) -> PhotoEditState) {
        val next = _editState.value?.let(transform) ?: return
        _editState.value = next
        scheduleEditRender(next)
    }

    fun applyEditFilterPreset(preset: FilterPreset) {
        soundHaptics.playCuteChime(settings.value.soundEffectsEnabled, 1046.5)
        updateEditState { it.copy(filterId = preset.id, grade = preset.grade) }
    }

    fun setCropAspect(aspect: CropAspect) {
        updateEditState { state ->
            val ratio = aspect.ratio
            if (ratio == null) {
                state.copy(cropAspect = aspect, cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
            } else {
                val orig = _editOriginalBitmap.value ?: return@updateEditState state
                val imgRatio = orig.width.toFloat() / orig.height.toFloat()
                if (imgRatio > ratio) {
                    val normW = (ratio / imgRatio).coerceIn(0.2f, 1f)
                    val margin = (1f - normW) / 2f
                    state.copy(cropAspect = aspect, cropLeft = margin, cropTop = 0f, cropRight = 1f - margin, cropBottom = 1f)
                } else {
                    val normH = (imgRatio / ratio).coerceIn(0.2f, 1f)
                    val margin = (1f - normH) / 2f
                    state.copy(cropAspect = aspect, cropLeft = 0f, cropTop = margin, cropRight = 1f, cropBottom = 1f - margin)
                }
            }
        }
    }

    fun addEditorSticker(kind: AnimeStickerKind) {
        updateEditState { state ->
            state.copy(
                stickers = state.stickers + PlacedSticker(
                    id = UUID.randomUUID().toString(),
                    kind = kind
                )
            )
        }
    }

    fun addEditorText(text: String, colorArgb: Long) {
        if (text.isBlank()) return
        updateEditState { state ->
            state.copy(
                textOverlays = state.textOverlays + PlacedTextOverlay(
                    id = UUID.randomUUID().toString(),
                    text = text.trim(),
                    colorArgb = colorArgb
                )
            )
        }
    }

    private fun scheduleEditRender(state: PhotoEditState) {
        val orig = _editOriginalBitmap.value ?: return
        editRenderJob?.cancel()
        editRenderJob = viewModelScope.launch {
            delay(40)
            val rendered = withContext(Dispatchers.Default) {
                ImageProcessor.applyPhotoEdits(orig, state)
            }
            _editProcessedBitmap.value = rendered
        }
    }

    fun saveEditedCopy() {
        val state = _editState.value ?: return
        _isSavingEdit.value = true
        viewModelScope.launch {
            val fullResOrig = mediaRepo.loadBitmapForEditing(state.sourceUri, maxDim = 3200)
            val savedUri = if (fullResOrig != null) {
                val finalBmp = withContext(Dispatchers.Default) {
                    ImageProcessor.applyPhotoEdits(fullResOrig, state)
                }
                val uri = mediaRepo.saveBitmapToGallery(
                    bitmap = finalBmp,
                    quality = settings.value.photoQuality.jpegQuality,
                    prefix = "LumiCam_Edit",
                    saveLocation = settings.value.saveLocationEnabled
                )
                if (finalBmp != fullResOrig) finalBmp.recycle()
                fullResOrig.recycle()
                uri
            } else null

            _isSavingEdit.value = false
            if (savedUri != null) {
                refreshGallery()
                closeEditor()
                showToast("Edited copy saved ✦")
            } else {
                showToast("Failed to save edited copy", isError = true)
            }
        }
    }

    // Offline Music Player Actions
    fun ensureMusicControllerConnected() {
        musicController.ensureConnected()
    }

    fun refreshMusicLibrary() {
        musicController.refreshTracks()
    }

    suspend fun loadTrackEmbeddedArt(track: AudioTrack): Bitmap? =
        musicController.loadEmbeddedArtFallback(track)

    fun updateMusicSearchQuery(query: String) {
        musicController.updateSearchQuery(query)
    }

    fun playMusicTrack(track: AudioTrack) {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.playTrack(track)
    }

    fun toggleMusicPlayPause() {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.togglePlayPause()
    }

    fun skipMusicNext() {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.skipNext()
    }

    fun skipMusicPrevious() {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.skipPrevious()
    }

    fun seekMusicTo(positionMs: Long) {
        musicController.seekTo(positionMs)
    }

    fun toggleMusicShuffle() {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.toggleShuffle()
    }

    fun cycleMusicRepeat() {
        soundHaptics.playTick(settings.value.hapticFeedbackEnabled)
        musicController.cycleRepeatMode()
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            settingsRepo.updateSettings(transform)
        }
    }

    fun showToast(message: String, isError: Boolean = false) {
        _hudState.update { it.copy(statusToast = message, isToastError = isError) }
    }

    fun clearToast() {
        _hudState.update { it.copy(statusToast = null, isToastError = false) }
    }

    override fun onCleared() {
        super.onCleared()
        cameraEngine.shutdown()
        musicController.release()
        soundHaptics.release()
    }
}
