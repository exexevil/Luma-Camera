package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.DngCreator
import android.media.Image
import android.provider.MediaStore
import android.util.Range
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
import androidx.camera.core.ExperimentalSessionConfig
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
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
import androidx.lifecycle.LifecycleOwner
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CameraEngine(
    private val context: Context,
    private val mediaRepository: MediaRepository,
    private val scope: CoroutineScope
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var boundCamera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var timeLapseRecorder: TimeLapseRecorder? = null
    private var timeLapseJob: Job? = null
    private var currentPreviewView: PreviewView? = null
    private var currentLifecycleOwner: LifecycleOwner? = null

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

    val frameAnalyzer = FrameAnalyzer { hist, peak, zebra ->
        _histogram.value = hist
        _focusPeakingBitmap.value = peak
        _zebraBitmap.value = zebra
    }

    fun attachPreviewView(
        previewView: PreviewView,
        lifecycleOwner: LifecycleOwner,
        useBackCamera: Boolean,
        captureMode: CaptureMode,
        hdrEnabled: Boolean,
        aspectRatio: AspectRatioOption,
        flashMode: FlashMode,
        settings: UserSettings,
        proState: ProManualState
    ) {
        currentPreviewView = previewView
        currentLifecycleOwner = lifecycleOwner
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER

        // Setup pinch-to-zoom & tap-to-focus on PreviewView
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

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                extFuture.addListener({
                    runCatching {
                        extensionsManager = extFuture.get()
                    }
                    bindCamera(
                        useBackCamera = useBackCamera,
                        captureMode = captureMode,
                        hdrEnabled = hdrEnabled,
                        aspectRatio = aspectRatio,
                        flashMode = flashMode,
                        settings = settings,
                        proState = proState
                    )
                }, mainExecutor)
            }.onFailure { err ->
                _cameraError.value = err.message ?: "Camera unavailable on this device"
                _isCameraReady.value = true
            }
        }, mainExecutor)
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
        proState: ProManualState
    ) {
        val provider = cameraProvider ?: return
        val owner = currentLifecycleOwner ?: return
        val previewView = currentPreviewView ?: return

        runCatching {
            _cameraError.value = null
            provider.unbindAll()

            val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            val baseSelector = when {
                useBackCamera && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                !useBackCamera && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> {
                    _cameraError.value = "No camera hardware detected"
                    _isCameraReady.value = true
                    return
                }
            }

            // Pick ExtensionMode if supported
            val extMgr = extensionsManager
            var finalSelector = baseSelector
            val desiredExtension = when {
                captureMode == CaptureMode.NIGHT -> ExtensionMode.NIGHT
                captureMode == CaptureMode.PORTRAIT -> ExtensionMode.BOKEH
                hdrEnabled && captureMode == CaptureMode.PHOTO -> ExtensionMode.HDR
                else -> ExtensionMode.NONE
            }
            if (extMgr != null && desiredExtension != ExtensionMode.NONE &&
                extMgr.isExtensionAvailable(baseSelector, desiredExtension)
            ) {
                finalSelector = extMgr.getExtensionEnabledCameraSelector(baseSelector, desiredExtension)
            }

            val ratioConstant = when (aspectRatio) {
                AspectRatioOption.RATIO_16_9, AspectRatioOption.FULL -> AspectRatio.RATIO_16_9
                else -> AspectRatio.RATIO_4_3
            }
            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(
                    AspectRatioStrategy(ratioConstant, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                )
                .build()

            val previewBuilder = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
            if (settings.videoStabilizationEnabled) {
                previewBuilder.setPreviewStabilizationEnabled(true)
            }
            val preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            previewUseCase = preview

            val captureQualityMode = when (settings.photoQuality) {
                com.example.model.PhotoQuality.HIGH -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                else -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            }
            val imgCaptureBuilder = ImageCapture.Builder()
                .setCaptureMode(captureQualityMode)
                .setResolutionSelector(resolutionSelector)
                .setFlashMode(mapFlashMode(flashMode))
                .setJpegQuality(settings.photoQuality.jpegQuality)
            val imgCap = imgCaptureBuilder.build()
            imageCapture = imgCap

            val recorderQuality = mapQuality(settings.videoResolution)
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        recorderQuality,
                        FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                    )
                )
                .build()
            val vidCapBuilder = VideoCapture.Builder(recorder)
                .setVideoStabilizationEnabled(settings.videoStabilizationEnabled)
            val vidCap = vidCapBuilder.build()
            videoCapture = vidCap

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, frameAnalyzer) }
            imageAnalysis = analysis

            val isVideoFamily = captureMode == CaptureMode.VIDEO || captureMode == CaptureMode.SLOW_MOTION

            // Slow-Motion high-speed session if supported
            if (captureMode == CaptureMode.SLOW_MOTION) {
                val baseCameraInfo = provider.getCameraInfo(baseSelector)
                val hsCaps = Recorder.getHighSpeedVideoCapabilities(baseCameraInfo)
                if (hsCaps != null) {
                    val hsQualities = hsCaps.getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
                    if (hsQualities.isNotEmpty()) {
                        val hsRecorder = Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(hsQualities.first()))
                            .build()
                        val hsVideoCapture = VideoCapture.withOutput(hsRecorder)
                        val hsConfigBuilder = HighSpeedVideoSessionConfig.Builder(hsVideoCapture)
                            .setPreview(preview)
                            .setSlowMotionEnabled(true)
                        val fpsRanges = baseCameraInfo.getSupportedFrameRateRanges(hsConfigBuilder.build())
                        if (fpsRanges.isNotEmpty()) {
                            hsConfigBuilder.setFrameRateRange(fpsRanges.maxByOrNull { it.upper } ?: fpsRanges.first())
                            videoCapture = hsVideoCapture
                            val cam = provider.bindToLifecycle(owner, baseSelector, hsConfigBuilder.build())
                            boundCamera = cam
                            updateCapabilities(cam.cameraInfo, baseSelector, hasBack, hasFront, extMgr)
                            _isCameraReady.value = true
                            return
                        }
                    }
                }
            }

            // Standard use-case binding
            val useCases = mutableListOf<UseCase>(preview)
            if (isVideoFamily) {
                useCases += vidCap
            } else {
                useCases += imgCap
                useCases += analysis
            }

            val groupBuilder = UseCaseGroup.Builder()
            useCases.forEach { groupBuilder.addUseCase(it) }
            previewView.viewPort?.let { groupBuilder.setViewPort(it) }

            val camera = provider.bindToLifecycle(owner, finalSelector, groupBuilder.build())
            boundCamera = camera

            updateCapabilities(camera.cameraInfo, baseSelector, hasBack, hasFront, extMgr)

            // Apply torch, macro zoom, and manual pro controls
            applyTorch(flashMode == FlashMode.TORCH)
            if (captureMode == CaptureMode.MACRO) {
                val macroZoom = 1.6f.coerceIn(_capabilities.value.minZoom, _capabilities.value.maxZoom)
                setZoomRatio(macroZoom)
            }
            applyProControls(proState)
            _isCameraReady.value = true
        }.onFailure { err ->
            _cameraError.value = err.message ?: "Unable to initialize camera session"
            _isCameraReady.value = true
        }
    }

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalHighSpeedVideo::class)
    private fun updateCapabilities(
        cameraInfo: CameraInfo,
        selector: CameraSelector,
        hasBack: Boolean,
        hasFront: Boolean,
        extMgr: ExtensionsManager?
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

        val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
        val supportedQualities = videoCaps.getSupportedQualities(androidx.camera.core.DynamicRange.SDR)
        val resOptions = buildList {
            if (supportedQualities.contains(Quality.UHD)) add(VideoResolutionOption.UHD_4K)
            if (supportedQualities.contains(Quality.FHD)) add(VideoResolutionOption.FHD_1080P)
            if (supportedQualities.contains(Quality.HD)) add(VideoResolutionOption.HD_720P)
            if (supportedQualities.contains(Quality.SD)) add(VideoResolutionOption.SD_480P)
        }.ifEmpty { listOf(VideoResolutionOption.FHD_1080P, VideoResolutionOption.HD_720P) }

        val hsCaps = Recorder.getHighSpeedVideoCapabilities(cameraInfo)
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
            isHdrExtensionSupported = extMgr?.isExtensionAvailable(selector, ExtensionMode.HDR) == true,
            isNightExtensionSupported = extMgr?.isExtensionAvailable(selector, ExtensionMode.NIGHT) == true,
            isBokehExtensionSupported = extMgr?.isExtensionAvailable(selector, ExtensionMode.BOKEH) == true,
            isManualSensorSupported = manualSupported,
            minIso = minIso,
            maxIso = maxIso,
            minExposureNs = minExpNs,
            maxExposureNs = maxExpNs,
            minFocusDistance = minFocusDist,
            isRawSupported = rawSupported,
            isStabilizationSupported = true,
            supportedVideoResolutions = resOptions,
            supportedHighSpeedFps = hsFps,
            isSlowMotionSupported = hsCaps != null
        )
    }

    fun setZoomRatio(ratio: Float) {
        val caps = _capabilities.value
        val clamped = ratio.coerceIn(caps.minZoom, caps.maxZoom)
        _zoomRatio.value = clamped
        boundCamera?.cameraControl?.setZoomRatio(clamped)
    }

    fun setExposureCompensation(index: Int) {
        val caps = _capabilities.value
        val clamped = index.coerceIn(caps.minEv, caps.maxEv)
        boundCamera?.cameraControl?.setExposureCompensationIndex(clamped)
    }

    fun setFlashMode(flashMode: FlashMode) {
        imageCapture?.flashMode = mapFlashMode(flashMode)
        applyTorch(flashMode == FlashMode.TORCH)
    }

    private fun applyTorch(enabled: Boolean) {
        if (_capabilities.value.hasFlash) {
            boundCamera?.cameraControl?.enableTorch(enabled)
        }
    }

    fun tapToFocus(x: Float, y: Float) {
        val previewView = currentPreviewView ?: return
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        boundCamera?.cameraControl?.startFocusAndMetering(action)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyProControls(proState: ProManualState) {
        val camera = boundCamera ?: return
        val c2Control = Camera2CameraControl.from(camera.cameraControl)
        val caps = _capabilities.value

        val optionsBuilder = CaptureRequestOptions.Builder()

        // Exposure compensation when AE is active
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

        // White Balance
        val wbMode = when (proState.whiteBalance) {
            WhiteBalanceMode.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
            WhiteBalanceMode.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            WhiteBalanceMode.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
            WhiteBalanceMode.INCANDESCENT -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            WhiteBalanceMode.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
            WhiteBalanceMode.SHADE -> CaptureRequest.CONTROL_AWB_MODE_SHADE
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, wbMode)

        // Manual Focus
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
        val imgCap = imageCapture
        if (imgCap == null) {
            onCaptured(false, "Camera not ready")
            return
        }

        imgCap.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    scope.launch {
                        val savedUri = withContext(Dispatchers.Default) {
                            val bmp = imageProxyToBitmap(image)
                            val rot = image.imageInfo.rotationDegrees
                            image.close()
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
                        onCaptured(savedUri != null, if (savedUri != null) null else "Failed to save photo")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    scope.launch(Dispatchers.Main) {
                        onCaptured(false, exception.message ?: "Capture failed")
                    }
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        withAudio: Boolean,
        onStarted: () -> Unit,
        onFinalized: (Boolean, String?) -> Unit
    ) {
        val vidCap = videoCapture ?: run {
            onFinalized(false, "Video capture unavailable")
            return
        }
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(mediaRepository.createVideoMediaStoreValues("LumiCam_VID"))
            .build()

        var pending = vidCap.output.prepareRecording(context, outputOptions)
        if (withAudio) {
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
                        onFinalized(false, "Video recording error (${event.error})")
                    } else {
                        onFinalized(true, null)
                    }
                }
            }
        }
    }

    fun pauseOrResumeVideo(pause: Boolean) {
        if (pause) activeRecording?.pause() else activeRecording?.resume()
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    fun startTimeLapse(
        intervalMs: Long = 1000L,
        onStarted: () -> Unit,
        onFinalized: (Boolean, String?) -> Unit
    ) {
        val previewView = currentPreviewView ?: run {
            onFinalized(false, "Preview not ready")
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
        }.onFailure {
            onFinalized(false, it.message ?: "Time-lapse initialization failed")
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
                onFinalized(uri != null, if (uri != null) null else "Time-lapse too short")
            }
        }
    }

    fun shutdown() {
        timeLapseJob?.cancel()
        activeRecording?.stop()
        cameraExecutor.shutdown()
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
