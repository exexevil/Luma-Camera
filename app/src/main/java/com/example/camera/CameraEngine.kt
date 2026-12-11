package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.CameraUnavailableException
import androidx.camera.core.DynamicRange
import androidx.camera.core.ExperimentalSessionConfig
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalHighSpeedVideo
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.HighSpeedVideoSessionConfig
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.example.data.MediaRepository
import com.example.model.AspectRatioOption
import com.example.model.CameraCapabilities
import com.example.model.CaptureMode
import com.example.model.CreativeState
import com.example.model.FlashMode
import com.example.model.HistogramData
import com.example.model.ProManualState
import com.example.model.UserSettings
import com.example.model.VideoResolutionOption
import com.example.model.WhiteBalanceMode
import com.example.permissions.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "LumiCamEngine"

class CameraEngine(
    private val context: Context,
    private val mediaRepository: MediaRepository,
    private val scope: CoroutineScope
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var isProviderInitializing = false

    private var boundCamera: Camera? = null
    private var observedCameraStateLiveData: LiveData<CameraState>? = null
    private var cameraStateObserver: Observer<CameraState>? = null

    private var previewUseCase: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var isAnalysisCurrentlyBound: Boolean = false

    private var activeRecording: Recording? = null
    private var timeLapseRecorder: TimeLapseRecorder? = null
    private var timeLapseJob: Job? = null
    private var currentPreviewView: PreviewView? = null
    private var currentLifecycleOwner: LifecycleOwner? = null

    @Volatile
    private var attachGeneration: Long = 0L

    private val _isCameraReady = MutableStateFlow(false)
    val isCameraReady: StateFlow<Boolean> = _isCameraReady.asStateFlow()

    private val _cameraError = MutableStateFlow<String?>(null)
    val cameraError: StateFlow<String?> = _cameraError.asStateFlow()

    private val _capabilities = MutableStateFlow(CameraCapabilities())
    val capabilities: StateFlow<CameraCapabilities> = _capabilities.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _histogram = MutableStateFlow(HistogramData())
    val histogram: StateFlow<HistogramData> = _histogram.asStateFlow()

    private val _focusPeakingBitmap = MutableStateFlow<Bitmap?>(null)
    val focusPeakingBitmap: StateFlow<Bitmap?> = _focusPeakingBitmap.asStateFlow()

    private val _zebraBitmap = MutableStateFlow<Bitmap?>(null)
    val zebraBitmap: StateFlow<Bitmap?> = _zebraBitmap.asStateFlow()

    private val _audioAmplitude = MutableStateFlow(0.0)
    val audioAmplitude: StateFlow<Double> = _audioAmplitude.asStateFlow()

    var onPreviewTapNormalized: ((Float, Float, Float, Float) -> Unit)? = null
    var onWarningMessage: ((String) -> Unit)? = null
    var onLensFallback: ((Boolean) -> Unit)? = null

    val frameAnalyzer = FrameAnalyzer { hist, peak, zebra ->
        _histogram.value = hist
        _focusPeakingBitmap.value = peak
        _zebraBitmap.value = zebra
    }

    fun isImageAnalysisActive(): Boolean = isAnalysisCurrentlyBound

    fun attachPreviewView(
        previewView: PreviewView,
        lifecycleOwner: LifecycleOwner,
        useBackCamera: Boolean,
        captureMode: CaptureMode,
        hdrEnabled: Boolean,
        aspectRatio: AspectRatioOption,
        flashMode: FlashMode,
        settings: UserSettings,
        proState: ProManualState,
        needsAnalysis: Boolean
    ) {
        if (!PermissionHelper.hasCameraPermission(context)) {
            Log.w(TAG, "Refusing to attach PreviewView without CAMERA permission")
            releaseCamera()
            return
        }

        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            return
        }

        val generation = ++attachGeneration
        currentPreviewView = previewView
        currentLifecycleOwner = lifecycleOwner
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        setupPreviewGestures(previewView)

        val existingProvider = cameraProvider
        if (existingProvider != null) {
            bindCamera(
                useBackCamera = useBackCamera,
                captureMode = captureMode,
                hdrEnabled = hdrEnabled,
                aspectRatio = aspectRatio,
                flashMode = flashMode,
                settings = settings,
                proState = proState,
                needsAnalysis = needsAnalysis
            )
            return
        }

        if (isProviderInitializing) {
            return
        }

        isProviderInitializing = true
        _cameraError.value = null

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider

                val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                extFuture.addListener({
                    isProviderInitializing = false
                    runCatching {
                        extensionsManager = extFuture.get()
                    }.onFailure { err ->
                        Log.w(TAG, "CameraX Extensions unavailable on this device", err)
                        extensionsManager = null
                    }

                    if (generation != attachGeneration) {
                        Log.d(TAG, "Ignoring stale attach generation $generation")
                        return@addListener
                    }
                    if (!PermissionHelper.hasCameraPermission(context)) {
                        releaseCamera()
                        return@addListener
                    }
                    val owner = currentLifecycleOwner ?: return@addListener
                    if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                        return@addListener
                    }

                    bindCamera(
                        useBackCamera = useBackCamera,
                        captureMode = captureMode,
                        hdrEnabled = hdrEnabled,
                        aspectRatio = aspectRatio,
                        flashMode = flashMode,
                        settings = settings,
                        proState = proState,
                        needsAnalysis = needsAnalysis
                    )
                }, mainExecutor)
            }.onFailure { err ->
                isProviderInitializing = false
                Log.e(TAG, "Failed to obtain ProcessCameraProvider", err)
                _cameraError.value = friendlyCameraError(err)
                _isCameraReady.value = true
            }
        }, mainExecutor)
    }

    fun detachPreviewView(previewView: PreviewView) {
        if (currentPreviewView === previewView) {
            attachGeneration++
            clearCameraStateObserver()
            runCatching { cameraProvider?.unbindAll() }
            boundCamera = null
            previewUseCase = null
            imageCapture = null
            videoCapture = null
            imageAnalysis = null
            isAnalysisCurrentlyBound = false
            currentPreviewView = null
            currentLifecycleOwner = null
        }
    }

    fun releaseCamera() {
        attachGeneration++
        timeLapseJob?.cancel()
        timeLapseJob = null
        runCatching { activeRecording?.stop() }
        activeRecording = null
        clearCameraStateObserver()
        runCatching { cameraProvider?.unbindAll() }
        boundCamera = null
        previewUseCase = null
        imageCapture = null
        videoCapture = null
        imageAnalysis = null
        isAnalysisCurrentlyBound = false
        currentPreviewView = null
        currentLifecycleOwner = null
        _isCameraReady.value = false
        _cameraError.value = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPreviewGestures(previewView: PreviewView) {
        val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val caps = _capabilities.value
                    val next = (_zoomRatio.value * detector.scaleFactor).coerceIn(caps.minZoom, caps.maxZoom)
                    setZoomRatio(next)
                    return true
                }
            }
        )
        previewView.setOnTouchListener { v, event ->
            scaleDetector.onTouchEvent(event)
            if (event.action == MotionEvent.ACTION_UP && event.pointerCount == 1 && !scaleDetector.isInProgress) {
                val nx = (event.x / previewView.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                val ny = (event.y / previewView.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                onPreviewTapNormalized?.invoke(nx, ny, event.x, event.y) ?: tapToFocus(event.x, event.y)
                v.performClick()
            }
            true
        }
    }

    @OptIn(
        ExperimentalCamera2Interop::class,
        ExperimentalHighSpeedVideo::class,
        ExperimentalSessionConfig::class
    )
    fun bindCamera(
        useBackCamera: Boolean,
        captureMode: CaptureMode,
        hdrEnabled: Boolean,
        aspectRatio: AspectRatioOption,
        flashMode: FlashMode,
        settings: UserSettings,
        proState: ProManualState,
        needsAnalysis: Boolean
    ) {
        if (!PermissionHelper.hasCameraPermission(context)) {
            releaseCamera()
            return
        }
        val provider = cameraProvider ?: return
        val owner = currentLifecycleOwner ?: return
        val previewView = currentPreviewView ?: return

        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            return
        }

        _cameraError.value = null
        clearCameraStateObserver()
        runCatching { provider.unbindAll() }
        isAnalysisCurrentlyBound = false

        val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
        val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)

        var resolvedUseBack = useBackCamera
        val baseSelector = when {
            useBackCamera && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
            !useBackCamera && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
            hasBack -> {
                resolvedUseBack = true
                if (!useBackCamera) {
                    onLensFallback?.invoke(true)
                    onWarningMessage?.invoke("Front camera unavailable; switched to rear camera")
                }
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            hasFront -> {
                resolvedUseBack = false
                if (useBackCamera) {
                    onLensFallback?.invoke(false)
                    onWarningMessage?.invoke("Rear camera unavailable; switched to front camera")
                }
                CameraSelector.DEFAULT_FRONT_CAMERA
            }
            else -> {
                _cameraError.value = "No camera hardware was detected on this device."
                _isCameraReady.value = true
                return
            }
        }

        val baseCameraInfo = runCatching { provider.getCameraInfo(baseSelector) }.getOrNull()
        val previewStabSupported = baseCameraInfo?.let {
            runCatching { Preview.getPreviewCapabilities(it).isStabilizationSupported }.getOrDefault(false)
        } ?: false
        val videoStabSupported = baseCameraInfo?.let {
            runCatching { Recorder.getVideoCapabilities(it).isStabilizationSupported }.getOrDefault(false)
        } ?: false

        val ratioConstant = when (aspectRatio) {
            AspectRatioOption.RATIO_16_9, AspectRatioOption.FULL -> AspectRatio.RATIO_16_9
            else -> AspectRatio.RATIO_4_3
        }
        val standardResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(
                AspectRatioStrategy(ratioConstant, AspectRatioStrategy.FALLBACK_RULE_AUTO)
            )
            .build()

        val analysisResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(
                AspectRatioStrategy(ratioConstant, AspectRatioStrategy.FALLBACK_RULE_AUTO)
            )
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(640, 480),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                )
            )
            .build()

        val validViewPort: ViewPort? = if (previewView.width > 0 && previewView.height > 0) {
            previewView.viewPort
        } else {
            null
        }

        val isVideoFamily = captureMode == CaptureMode.VIDEO || captureMode == CaptureMode.SLOW_MOTION

        if (isVideoFamily) {
            val boundVideo = bindVideoSessionWithFallback(
                provider = provider,
                owner = owner,
                previewView = previewView,
                baseSelector = baseSelector,
                baseCameraInfo = baseCameraInfo,
                captureMode = captureMode,
                resolutionSelector = standardResolutionSelector,
                viewPort = validViewPort,
                settings = settings,
                previewStabSupported = previewStabSupported,
                videoStabSupported = videoStabSupported,
                hasBack = hasBack,
                hasFront = hasFront
            )
            if (boundVideo != null) {
                finalizeBoundCamera(
                    camera = boundVideo,
                    owner = owner,
                    baseSelector = baseSelector,
                    hasBack = hasBack,
                    hasFront = hasFront,
                    extMgr = extensionsManager,
                    flashMode = flashMode,
                    captureMode = captureMode,
                    proState = proState,
                    previewStabSupported = previewStabSupported,
                    videoStabSupported = videoStabSupported,
                    liveAnalysisSupported = true
                )
            }
            return
        }

        // Photo-family modes (PHOTO, PORTRAIT, NIGHT, TIME_LAPSE, MACRO)
        val extMgr = extensionsManager
        val desiredExtension = when {
            captureMode == CaptureMode.NIGHT -> ExtensionMode.NIGHT
            captureMode == CaptureMode.PORTRAIT -> ExtensionMode.BOKEH
            hdrEnabled && captureMode == CaptureMode.PHOTO -> ExtensionMode.HDR
            else -> ExtensionMode.NONE
        }
        val extensionAvailable = extMgr != null &&
            desiredExtension != ExtensionMode.NONE &&
            runCatching { extMgr.isExtensionAvailable(baseSelector, desiredExtension) }.getOrDefault(false)

        val extensionSelector = if (extensionAvailable) {
            runCatching {
                extMgr!!.getExtensionEnabledCameraSelector(baseSelector, desiredExtension)
            }.getOrNull()
        } else {
            null
        }

        val captureQualityMode = when (settings.photoQuality) {
            com.example.model.PhotoQuality.HIGH -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            else -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }

        fun buildPreview(useResSelector: Boolean): Preview {
            return Preview.Builder().apply {
                if (useResSelector) setResolutionSelector(standardResolutionSelector)
            }.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
        }

        fun buildImageCapture(useResSelector: Boolean, qualityMode: Int): ImageCapture {
            return ImageCapture.Builder().apply {
                setCaptureMode(qualityMode)
                setFlashMode(mapFlashMode(flashMode))
                setJpegQuality(settings.photoQuality.jpegQuality)
                if (useResSelector) setResolutionSelector(standardResolutionSelector)
            }.build()
        }

        fun buildAnalysis(): ImageAnalysis {
            return ImageAnalysis.Builder()
                .setResolutionSelector(analysisResolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, frameAnalyzer) }
        }

        // Tiered binding to guarantee compatibility across diverse Camera2 HAL levels:
        // Note: Vendor Extensions generally only support Preview + ImageCapture (never ImageAnalysis).
        val preferAnalysis = needsAnalysis && extensionSelector == null

        var bound: Camera? = null
        var lastError: Throwable? = null
        var liveAnalysisSucceeded = true

        // Tier 1: Preferred configuration (Extension if available without analysis, OR Preview+ImageCapture+Analysis when Pro tools active)
        if (preferAnalysis) {
            val attempt = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = baseSelector,
                viewPort = validViewPort,
                useCases = listOf(
                    buildPreview(useResSelector = true),
                    buildImageCapture(useResSelector = true, qualityMode = captureQualityMode),
                    buildAnalysis()
                )
            )
            attempt.onSuccess { cam ->
                bound = cam
                isAnalysisCurrentlyBound = true
            }.onFailure { err ->
                Log.w(TAG, "Tier 1 (Preview + ImageCapture + ImageAnalysis) unsupported; falling back", err)
                lastError = err
                liveAnalysisSucceeded = false
            }
        } else if (extensionSelector != null) {
            val attempt = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = extensionSelector,
                viewPort = validViewPort,
                useCases = listOf(
                    buildPreview(useResSelector = true),
                    buildImageCapture(useResSelector = true, qualityMode = captureQualityMode)
                )
            )
            attempt.onSuccess { cam ->
                bound = cam
            }.onFailure { err ->
                Log.w(TAG, "Tier 1 (Extension Preview + ImageCapture) unsupported; falling back to base camera", err)
                lastError = err
            }
        }

        // Tier 2: Preview + ImageCapture with AspectRatioStrategy + ViewPort on baseSelector (prioritizes core photography over ImageAnalysis/Extensions)
        if (bound == null) {
            val attempt = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = baseSelector,
                viewPort = validViewPort,
                useCases = listOf(
                    buildPreview(useResSelector = true),
                    buildImageCapture(useResSelector = true, qualityMode = captureQualityMode)
                )
            )
            attempt.onSuccess { cam ->
                bound = cam
                if (preferAnalysis) {
                    onWarningMessage?.invoke("Live histogram & peaking disabled to keep camera preview stable on this device")
                } else if (extensionSelector != null) {
                    onWarningMessage?.invoke("Hardware extension mode unavailable with current settings; using standard capture")
                }
            }.onFailure { err ->
                Log.w(TAG, "Tier 2 (Preview + ImageCapture + ResolutionSelector) failed; trying without ViewPort/ResolutionSelector", err)
                lastError = err
            }
        }

        // Tier 3: Safe minimal baseline (no ResolutionSelector, no ViewPort, minimize latency)
        if (bound == null) {
            val attempt = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = baseSelector,
                viewPort = null,
                useCases = listOf(
                    buildPreview(useResSelector = false),
                    buildImageCapture(useResSelector = false, qualityMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                )
            )
            attempt.onSuccess { cam ->
                bound = cam
                if (preferAnalysis) liveAnalysisSucceeded = false
            }.onFailure { err ->
                Log.e(TAG, "Tier 3 minimal Preview + ImageCapture failed", err)
                lastError = err
            }
        }

        // Tier 4: Preview-only emergency fallback OR fallback to opposite lens if lens switching failed
        if (bound == null && hasBack && !resolvedUseBack) {
            val fallbackAttempt = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                viewPort = null,
                useCases = listOf(
                    buildPreview(useResSelector = false),
                    buildImageCapture(useResSelector = false, qualityMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                )
            )
            fallbackAttempt.onSuccess { cam ->
                bound = cam
                resolvedUseBack = true
                onLensFallback?.invoke(true)
                onWarningMessage?.invoke("Front camera unavailable for this mode; switched back to rear camera")
            }.onFailure { err ->
                lastError = err
            }
        }

        if (bound == null) {
            _cameraError.value = friendlyCameraError(lastError)
            _isCameraReady.value = true
            return
        }

        finalizeBoundCamera(
            camera = bound!!,
            owner = owner,
            baseSelector = if (resolvedUseBack) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA,
            hasBack = hasBack,
            hasFront = hasFront,
            extMgr = extMgr,
            flashMode = flashMode,
            captureMode = captureMode,
            proState = proState,
            previewStabSupported = previewStabSupported,
            videoStabSupported = videoStabSupported,
            liveAnalysisSupported = liveAnalysisSucceeded
        )
    }

    @OptIn(ExperimentalHighSpeedVideo::class, ExperimentalSessionConfig::class)
    private fun bindVideoSessionWithFallback(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        previewView: PreviewView,
        baseSelector: CameraSelector,
        baseCameraInfo: CameraInfo?,
        captureMode: CaptureMode,
        resolutionSelector: ResolutionSelector,
        viewPort: ViewPort?,
        settings: UserSettings,
        previewStabSupported: Boolean,
        videoStabSupported: Boolean,
        hasBack: Boolean,
        hasFront: Boolean
    ): Camera? {
        // Attempt High-Speed Slow-Motion session if requested & supported
        if (captureMode == CaptureMode.SLOW_MOTION && baseCameraInfo != null) {
            val hsCaps = runCatching { Recorder.getHighSpeedVideoCapabilities(baseCameraInfo) }.getOrNull()
            if (hsCaps != null) {
                val hsQualities = hsCaps.getSupportedQualities(DynamicRange.SDR)
                if (hsQualities.isNotEmpty()) {
                    val hsAttempt = runCatching {
                        provider.unbindAll()
                        val hsPreview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val hsRecorder = Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(hsQualities.first()))
                            .build()
                        val hsVideoCapture = VideoCapture.withOutput(hsRecorder)
                        val hsConfigBuilder = HighSpeedVideoSessionConfig.Builder(hsVideoCapture)
                            .setPreview(hsPreview)
                            .setSlowMotionEnabled(true)
                        val fpsRanges = baseCameraInfo.getSupportedFrameRateRanges(hsConfigBuilder.build())
                        if (fpsRanges.isEmpty()) {
                            throw IllegalStateException("No supported high-speed frame rate ranges")
                        }
                        hsConfigBuilder.setFrameRateRange(
                            fpsRanges.maxByOrNull { it.upper } ?: fpsRanges.first()
                        )
                        val cam = provider.bindToLifecycle(owner, baseSelector, hsConfigBuilder.build())
                        previewUseCase = hsPreview
                        videoCapture = hsVideoCapture
                        imageCapture = null
                        imageAnalysis = null
                        cam
                    }
                    if (hsAttempt.isSuccess) {
                        return hsAttempt.getOrNull()
                    } else {
                        Log.w(TAG, "High-speed slow-motion bind failed; falling back to standard video", hsAttempt.exceptionOrNull())
                        onWarningMessage?.invoke("High-speed slow-motion unsupported here; switched to standard video")
                    }
                }
            }
        }

        val recorderQuality = mapQuality(settings.videoResolution)

        fun buildVideoPreview(useResSelector: Boolean, enablePreviewStab: Boolean): Preview {
            return Preview.Builder().apply {
                if (useResSelector) setResolutionSelector(resolutionSelector)
                if (enablePreviewStab) setPreviewStabilizationEnabled(true)
            }.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
        }

        fun buildVideoCapture(fallback: FallbackStrategy, enableVideoStab: Boolean): VideoCapture<Recorder> {
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(recorderQuality, fallback))
                .build()
            return VideoCapture.Builder(recorder).apply {
                if (enableVideoStab) setVideoStabilizationEnabled(true)
            }.build()
        }

        // Video Tier 1: Requested quality + supported stabilization + ResolutionSelector
        val usePreviewStab = settings.videoStabilizationEnabled && previewStabSupported
        val useVideoStab = settings.videoStabilizationEnabled && videoStabSupported

        var lastError: Throwable? = null
        val tier1 = tryBindGroup(
            provider = provider,
            owner = owner,
            selector = baseSelector,
            viewPort = viewPort,
            useCases = listOf(
                buildVideoPreview(useResSelector = true, enablePreviewStab = usePreviewStab),
                buildVideoCapture(FallbackStrategy.higherQualityOrLowerThan(Quality.HD), useVideoStab)
            )
        )
        if (tier1.isSuccess) return tier1.getOrNull()
        lastError = tier1.exceptionOrNull()
        Log.w(TAG, "Video Tier 1 failed; falling back without stabilization/ViewPort", lastError)

        // Video Tier 2: Drop stabilization and ViewPort, broaden quality fallback
        val tier2 = tryBindGroup(
            provider = provider,
            owner = owner,
            selector = baseSelector,
            viewPort = null,
            useCases = listOf(
                buildVideoPreview(useResSelector = true, enablePreviewStab = false),
                buildVideoCapture(FallbackStrategy.lowerQualityOrHigherThan(Quality.SD), false)
            )
        )
        if (tier2.isSuccess) {
            if (usePreviewStab || useVideoStab) {
                onWarningMessage?.invoke("Stabilization disabled for compatibility with this video resolution")
            }
            return tier2.getOrNull()
        }
        lastError = tier2.exceptionOrNull()
        Log.w(TAG, "Video Tier 2 failed; trying minimal Recorder defaults", lastError)

        // Video Tier 3: Minimal defaults
        val tier3 = tryBindGroup(
            provider = provider,
            owner = owner,
            selector = baseSelector,
            viewPort = null,
            useCases = listOf(
                buildVideoPreview(useResSelector = false, enablePreviewStab = false),
                VideoCapture.withOutput(Recorder.Builder().build())
            )
        )
        if (tier3.isSuccess) return tier3.getOrNull()
        lastError = tier3.exceptionOrNull()

        // If front camera video failed, try back camera
        if (hasBack && baseSelector == CameraSelector.DEFAULT_FRONT_CAMERA) {
            val backFallback = tryBindGroup(
                provider = provider,
                owner = owner,
                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                viewPort = null,
                useCases = listOf(
                    buildVideoPreview(useResSelector = false, enablePreviewStab = false),
                    VideoCapture.withOutput(Recorder.Builder().build())
                )
            )
            if (backFallback.isSuccess) {
                onLensFallback?.invoke(true)
                onWarningMessage?.invoke("Front camera video unsupported; switched to rear camera")
                return backFallback.getOrNull()
            }
            lastError = backFallback.exceptionOrNull()
        }

        _cameraError.value = friendlyCameraError(lastError)
        _isCameraReady.value = true
        return null
    }

    private fun tryBindGroup(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        selector: CameraSelector,
        viewPort: ViewPort?,
        useCases: List<UseCase>
    ): Result<Camera> {
        return runCatching {
            provider.unbindAll()
            val groupBuilder = UseCaseGroup.Builder()
            useCases.forEach { groupBuilder.addUseCase(it) }
            if (viewPort != null) {
                groupBuilder.setViewPort(viewPort)
            }
            val cam = provider.bindToLifecycle(owner, selector, groupBuilder.build())

            previewUseCase = useCases.filterIsInstance<Preview>().firstOrNull()
            imageCapture = useCases.filterIsInstance<ImageCapture>().firstOrNull()
            @Suppress("UNCHECKED_CAST")
            videoCapture = useCases.filterIsInstance<VideoCapture<Recorder>>().firstOrNull()
            imageAnalysis = useCases.filterIsInstance<ImageAnalysis>().firstOrNull()
            cam
        }.onFailure {
            runCatching { provider.unbindAll() }
            previewUseCase = null
            imageCapture = null
            videoCapture = null
            imageAnalysis = null
        }
    }

    private fun finalizeBoundCamera(
        camera: Camera,
        owner: LifecycleOwner,
        baseSelector: CameraSelector,
        hasBack: Boolean,
        hasFront: Boolean,
        extMgr: ExtensionsManager?,
        flashMode: FlashMode,
        captureMode: CaptureMode,
        proState: ProManualState,
        previewStabSupported: Boolean,
        videoStabSupported: Boolean,
        liveAnalysisSupported: Boolean
    ) {
        boundCamera = camera
        observeCameraState(camera.cameraInfo, owner)

        updateCapabilities(
            cameraInfo = camera.cameraInfo,
            selector = baseSelector,
            hasBack = hasBack,
            hasFront = hasFront,
            extMgr = extMgr,
            previewStabSupported = previewStabSupported,
            videoStabSupported = videoStabSupported,
            liveAnalysisSupported = liveAnalysisSupported
        )

        applyTorch(flashMode == FlashMode.TORCH)
        if (captureMode == CaptureMode.MACRO) {
            val macroZoom = 1.6f.coerceIn(_capabilities.value.minZoom, _capabilities.value.maxZoom)
            setZoomRatio(macroZoom)
        }
        applyProControls(proState)
        _isCameraReady.value = true
    }

    private fun observeCameraState(cameraInfo: CameraInfo, owner: LifecycleOwner) {
        clearCameraStateObserver()
        val liveData = cameraInfo.cameraState
        val observer = Observer<CameraState> { state ->
            val err = state.error
            if (err != null) {
                val msg = when (err.code) {
                    CameraState.ERROR_CAMERA_IN_USE ->
                        "Camera is currently in use by another app. Close it and tap Retry."
                    CameraState.ERROR_MAX_CAMERAS_IN_USE ->
                        "Too many camera streams are active right now. Tap Retry to reconnect."
                    CameraState.ERROR_CAMERA_DISABLED ->
                        "Camera access is restricted by device policy."
                    CameraState.ERROR_STREAM_CONFIG ->
                        "Camera configuration could not be started on this lens. Tap Retry."
                    CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
                        "Camera audio/recording is blocked while Do Not Disturb is active."
                    else ->
                        "Camera connection was interrupted. Tap Retry to reconnect."
                }
                Log.w(TAG, "CameraState error code=${err.code}", err.cause)
                _cameraError.value = msg
            } else if (state.type == CameraState.Type.OPEN) {
                _cameraError.value = null
            }
        }
        observedCameraStateLiveData = liveData
        cameraStateObserver = observer
        liveData.observe(owner, observer)
    }

    private fun clearCameraStateObserver() {
        val observer = cameraStateObserver
        val liveData = observedCameraStateLiveData
        if (observer != null && liveData != null) {
            runCatching { liveData.removeObserver(observer) }
        }
        cameraStateObserver = null
        observedCameraStateLiveData = null
    }

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalHighSpeedVideo::class)
    private fun updateCapabilities(
        cameraInfo: CameraInfo,
        selector: CameraSelector,
        hasBack: Boolean,
        hasFront: Boolean,
        extMgr: ExtensionsManager?,
        previewStabSupported: Boolean,
        videoStabSupported: Boolean,
        liveAnalysisSupported: Boolean
    ) {
        val zoom = cameraInfo.zoomState.value
        val exp = cameraInfo.exposureState

        var minIso = 100
        var maxIso = 3200
        var minExpNs = 100_000L
        var maxExpNs = 250_000_000L
        var minFocusDist = 0f
        var manualSupported = false
        var rawSupported = false

        runCatching {
            val c2 = Camera2CameraInfo.from(cameraInfo)
            val caps = c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            if (caps != null) {
                manualSupported = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
                rawSupported = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
            }
            c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { range ->
                minIso = range.lower
                maxIso = range.upper
            }
            c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let { range ->
                minExpNs = range.lower
                maxExpNs = range.upper
            }
            c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)?.let { d ->
                minFocusDist = d
            }
        }

        val videoCaps = runCatching { Recorder.getVideoCapabilities(cameraInfo) }.getOrNull()
        val supportedQualities = videoCaps?.getSupportedQualities(DynamicRange.SDR).orEmpty()
        val resOptions = buildList {
            if (supportedQualities.contains(Quality.UHD)) add(VideoResolutionOption.UHD_4K)
            if (supportedQualities.contains(Quality.FHD)) add(VideoResolutionOption.FHD_1080P)
            if (supportedQualities.contains(Quality.HD)) add(VideoResolutionOption.HD_720P)
            if (supportedQualities.contains(Quality.SD)) add(VideoResolutionOption.SD_480P)
        }.ifEmpty { listOf(VideoResolutionOption.FHD_1080P, VideoResolutionOption.HD_720P) }

        val hsCaps = runCatching { Recorder.getHighSpeedVideoCapabilities(cameraInfo) }.getOrNull()
        val hsFps = if (hsCaps != null) listOf(120, 240) else emptyList()

        _capabilities.value = CameraCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasFlash = cameraInfo.hasFlashUnit(),
            minZoom = zoom?.minZoomRatio ?: 1f,
            maxZoom = zoom?.maxZoomRatio ?: 4f,
            minEv = exp.exposureCompensationRange.lower,
            maxEv = exp.exposureCompensationRange.upper,
            evStep = exp.exposureCompensationStep.toFloat(),
            isHdrExtensionSupported = extMgr?.let {
                runCatching { it.isExtensionAvailable(selector, ExtensionMode.HDR) }.getOrDefault(false)
            } == true,
            isNightExtensionSupported = extMgr?.let {
                runCatching { it.isExtensionAvailable(selector, ExtensionMode.NIGHT) }.getOrDefault(false)
            } == true,
            isBokehExtensionSupported = extMgr?.let {
                runCatching { it.isExtensionAvailable(selector, ExtensionMode.BOKEH) }.getOrDefault(false)
            } == true,
            isManualSensorSupported = manualSupported,
            minIso = minIso,
            maxIso = maxIso,
            minExposureNs = minExpNs,
            maxExposureNs = maxExpNs,
            minFocusDistance = minFocusDist,
            isRawSupported = rawSupported,
            isStabilizationSupported = previewStabSupported || videoStabSupported,
            isPreviewStabilizationSupported = previewStabSupported,
            isLiveAnalysisSupported = liveAnalysisSupported,
            supportedVideoResolutions = resOptions,
            supportedHighSpeedFps = hsFps,
            isSlowMotionSupported = hsCaps != null
        )
    }

    fun setZoomRatio(ratio: Float) {
        val caps = _capabilities.value
        val clamped = ratio.coerceIn(caps.minZoom, caps.maxZoom)
        _zoomRatio.value = clamped
        runCatching { boundCamera?.cameraControl?.setZoomRatio(clamped) }
    }

    fun setExposureCompensation(index: Int) {
        val caps = _capabilities.value
        val clamped = index.coerceIn(caps.minEv, caps.maxEv)
        runCatching { boundCamera?.cameraControl?.setExposureCompensationIndex(clamped) }
    }

    fun setFlashMode(flashMode: FlashMode) {
        imageCapture?.flashMode = mapFlashMode(flashMode)
        applyTorch(flashMode == FlashMode.TORCH)
    }

    private fun applyTorch(enabled: Boolean) {
        if (_capabilities.value.hasFlash) {
            runCatching { boundCamera?.cameraControl?.enableTorch(enabled) }
        }
    }

    fun tapToFocus(x: Float, y: Float) {
        val previewView = currentPreviewView ?: return
        val camera = boundCamera ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        runCatching { camera.cameraControl.startFocusAndMetering(action) }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProControls(proState: ProManualState) {
        val camera = boundCamera ?: return
        val c2Control = Camera2CameraControl.from(camera.cameraControl)
        val caps = _capabilities.value

        val optionsBuilder = CaptureRequestOptions.Builder()

        if (proState.autoIso && proState.autoShutter) {
            setExposureCompensation(proState.evIndex)
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_ON
            )
        } else if (caps.isManualSensorSupported) {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_OFF
            )
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.SENSOR_SENSITIVITY,
                proState.iso.coerceIn(caps.minIso, caps.maxIso)
            )
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.SENSOR_EXPOSURE_TIME,
                proState.shutterSpeedNs.coerceIn(caps.minExposureNs, caps.maxExposureNs)
            )
        }

        val wbMode = when (proState.whiteBalance) {
            WhiteBalanceMode.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
            WhiteBalanceMode.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            WhiteBalanceMode.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            WhiteBalanceMode.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            WhiteBalanceMode.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
            WhiteBalanceMode.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, wbMode)

        if (!proState.autoFocus && caps.minFocusDistance > 0f) {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_OFF
            )
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                proState.manualFocusNormalized.coerceIn(0f, 1f) * caps.minFocusDistance
            )
        } else {
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
        }

        runCatching {
            c2Control.captureRequestOptions = optionsBuilder.build()
        }
    }

    fun capturePhoto(
        captureMode: CaptureMode,
        aspectRatio: AspectRatioOption,
        creative: CreativeState,
        settings: UserSettings,
        useBackCamera: Boolean,
        onCaptured: (Boolean, String?) -> Unit
    ) {
        if (!PermissionHelper.hasCameraPermission(context)) {
            onCaptured(false, "Camera permission is required to take photos.")
            return
        }
        val imgCap = imageCapture
        if (imgCap == null) {
            onCaptured(false, "Camera is still initializing. Please wait a moment.")
            return
        }

        runCatching {
            imgCap.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        scope.launch {
                            val savedUri = withContext(Dispatchers.Default) {
                                val bmp = try {
                                    imageProxyToBitmap(image)
                                } finally {
                                    image.close()
                                }
                                val rot = image.imageInfo.rotationDegrees
                                if (bmp == null) return@withContext null

                                val rotated = rotateBitmap(bmp, rot)
                                val processed = ImageProcessor.applyCapturePipeline(
                                    source = rotated,
                                    aspectRatio = aspectRatio,
                                    grade = creative.customGrade,
                                    beautyIntensity = creative.beautyIntensity,
                                    portraitBlurStrength = creative.portraitBlurStrength,
                                    isPortraitMode = captureMode == CaptureMode.PORTRAIT,
                                    isNightMode = captureMode == CaptureMode.NIGHT,
                                    watermarkEnabled = creative.watermarkEnabled,
                                    frameStyle = creative.frameStyle,
                                    stickers = creative.arStickers,
                                    mirrorHorizontally = !useBackCamera
                                )
                                if (rotated != bmp) bmp.recycle()
                                if (processed != rotated) rotated.recycle()
                                val uri = mediaRepository.saveBitmapToGallery(
                                    bitmap = processed,
                                    quality = settings.photoQuality.jpegQuality,
                                    saveLocation = settings.saveLocationEnabled
                                )
                                processed.recycle()
                                uri
                            }
                            onCaptured(
                                savedUri != null,
                                if (savedUri != null) null else "Could not save photo to gallery."
                            )
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e(TAG, "ImageCapture failed: ${exception.imageCaptureError}", exception)
                        scope.launch(Dispatchers.Main) {
                            onCaptured(false, friendlyCaptureError(exception))
                        }
                    }
                }
            )
        }.onFailure { err ->
            Log.e(TAG, "Failed to invoke takePicture", err)
            onCaptured(false, "Unable to capture photo right now.")
        }
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        withAudio: Boolean,
        onStarted: () -> Unit,
        onFinalized: (Boolean, String?) -> Unit
    ) {
        if (!PermissionHelper.hasCameraPermission(context)) {
            onFinalized(false, "Camera permission is required for video recording.")
            return
        }
        val vidCap = videoCapture ?: run {
            onFinalized(false, "Video capture is not ready on this device.")
            return
        }

        val audioAllowed = withAudio && PermissionHelper.hasAudioPermission(context)

        runCatching {
            val outputOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            )
                .setContentValues(mediaRepository.createVideoMediaStoreValues("LumiCam_VID"))
                .build()

            var pending = vidCap.output.prepareRecording(context, outputOptions)
            if (audioAllowed) {
                pending = pending.withAudioEnabled()
            }

            activeRecording = pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> onStarted()
                    is VideoRecordEvent.Status -> {
                        val audio = event.recordingStats.audioStats
                        if (audio.hasAudio()) {
                            _audioAmplitude.value = audio.audioAmplitude
                        }
                    }
                    is VideoRecordEvent.Finalize -> {
                        activeRecording = null
                        _audioAmplitude.value = 0.0
                        if (event.hasError()) {
                            Log.e(TAG, "Video recording finalized with error=${event.error}", event.cause)
                            onFinalized(false, friendlyVideoError(event.error))
                        } else {
                            onFinalized(true, null)
                        }
                    }
                }
            }
        }.onFailure { err ->
            activeRecording = null
            _audioAmplitude.value = 0.0
            Log.e(TAG, "Failed to start video recording", err)
            onFinalized(false, "Could not start video recording.")
        }
    }

    fun pauseOrResumeVideo(pause: Boolean) {
        runCatching {
            if (pause) activeRecording?.pause() else activeRecording?.resume()
        }
    }

    fun stopVideoRecording() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun startTimeLapse(
        intervalMs: Long = 1000L,
        onStarted: () -> Unit,
        onFinalized: (Boolean, String?) -> Unit
    ) {
        if (!PermissionHelper.hasCameraPermission(context)) {
            onFinalized(false, "Camera permission is required for time-lapse.")
            return
        }
        val previewView = currentPreviewView ?: run {
            onFinalized(false, "Camera preview is not ready.")
            return
        }
        val tempFile = File(context.cacheDir, "lumicam_timelapse_${System.currentTimeMillis()}.mp4")
        val recorder = TimeLapseRecorder(tempFile, width = 1080, height = 1920, outputFps = 30)
        runCatching {
            recorder.start()
            timeLapseRecorder = recorder
            onStarted()
            timeLapseJob = scope.launch(Dispatchers.Main) {
                while (isActive && recorder.isStarted) {
                    val frame = previewView.bitmap
                    if (frame != null) {
                        withContext(Dispatchers.Default) {
                            recorder.appendFrame(frame)
                            frame.recycle()
                        }
                    }
                    delay(intervalMs)
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "Time-lapse start failed", err)
            onFinalized(false, "Unable to start time-lapse recording on this device.")
        }
    }

    fun stopTimeLapse(onFinalized: (Boolean, String?) -> Unit) {
        timeLapseJob?.cancel()
        timeLapseJob = null
        val recorder = timeLapseRecorder
        timeLapseRecorder = null
        scope.launch(Dispatchers.IO) {
            val ok = recorder?.stop() ?: false
            val cacheFile = context.cacheDir.listFiles()
                ?.filter { it.name.startsWith("lumicam_timelapse_") }
                ?.maxByOrNull { it.lastModified() }
            val uri = if (ok && cacheFile != null && cacheFile.exists()) {
                mediaRepository.saveVideoFileToGallery(cacheFile, "LumiCam_LAPSE")
            } else {
                cacheFile?.delete()
                null
            }
            withContext(Dispatchers.Main) {
                onFinalized(uri != null, if (uri != null) null else "Time-lapse recording was too short to save.")
            }
        }
    }

    fun shutdown() {
        releaseCamera()
        cameraExecutor.shutdown()
    }

    private fun friendlyCameraError(err: Throwable?): String {
        val cause = err?.cause ?: err
        return when (cause) {
            is CameraUnavailableException ->
                "Camera is unavailable or currently in use by another app. Close other camera apps and tap Retry."
            is SecurityException ->
                "Camera permission is required before opening the viewfinder."
            is IllegalArgumentException ->
                "This camera configuration is not supported by your device hardware. Tap Retry to use safe defaults."
            else ->
                "Unable to initialize camera on this device. Tap Retry to reconnect."
        }
    }

    private fun friendlyCaptureError(exception: ImageCaptureException): String {
        return when (exception.imageCaptureError) {
            ImageCapture.ERROR_CAMERA_CLOSED -> "Camera session closed during capture. Please try again."
            ImageCapture.ERROR_CAPTURE_FAILED -> "Photo capture failed. Hold steady and try again."
            ImageCapture.ERROR_FILE_IO -> "Could not write photo to storage."
            else -> "Unable to capture photo right now. Please try again."
        }
    }

    private fun friendlyVideoError(errorCode: Int): String {
        return when (errorCode) {
            VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE ->
                "Not enough storage space to finish saving the video."
            VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA ->
                "Recording was too short to save."
            VideoRecordEvent.Finalize.ERROR_RECORDER_ERROR ->
                "Video encoder encountered an error. Try a lower resolution in Settings."
            else -> "Video recording could not be saved."
        }
    }

    private fun mapFlashMode(mode: FlashMode): Int = when (mode) {
        FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashMode.ON -> ImageCapture.FLASH_MODE_ON
        FlashMode.OFF, FlashMode.TORCH -> ImageCapture.FLASH_MODE_OFF
    }

    private fun mapQuality(res: VideoResolutionOption): Quality = when (res) {
        VideoResolutionOption.UHD_4K -> Quality.UHD
        VideoResolutionOption.FHD_1080P -> Quality.FHD
        VideoResolutionOption.HD_720P -> Quality.HD
        VideoResolutionOption.SD_480P -> Quality.SD
    }

    private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
        val buffer: ByteBuffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun rotateBitmap(bmp: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bmp
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }
}
