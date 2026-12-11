package com.example.model

import android.net.Uri
import androidx.compose.ui.graphics.Color

enum class AppSection(val route: String, val label: String) {
    CAMERA("camera", "Camera"),
    PRO("pro", "Pro Mode"),
    FILTERS("filters", "Filters"),
    GALLERY("gallery", "Gallery"),
    MUSIC("music", "Music"),
    SETTINGS("settings", "Settings")
}

enum class CaptureMode(val label: String, val shortLabel: String) {
    PHOTO("Photo", "PHOTO"),
    PORTRAIT("Portrait", "PORTRAIT"),
    NIGHT("Night", "NIGHT"),
    VIDEO("Video", "VIDEO"),
    SLOW_MOTION("Slow-Mo", "SLO-MO"),
    TIME_LAPSE("Time-Lapse", "LAPSE"),
    MACRO("Macro", "MACRO")
}

enum class FlashMode(val label: String) {
    AUTO("Auto"),
    ON("On"),
    OFF("Off"),
    TORCH("Torch")
}

enum class GridType(val label: String) {
    NONE("Off"),
    THIRDS("3x3 Grid"),
    GOLDEN("Golden"),
    SQUARE("1:1 Box"),
    CROSSHAIR("Crosshair")
}

enum class AspectRatioOption(val label: String, val ratio: Float?) {
    RATIO_4_3("4:3", 3f / 4f),
    RATIO_16_9("16:9", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    FULL("Full", null)
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s")
}

enum class WhiteBalanceMode(val label: String, val kelvin: Int) {
    AUTO("Auto", 5500),
    DAYLIGHT("Daylight", 5600),
    CLOUDY("Cloudy", 6500),
    INCANDESCENT("Tungsten", 3200),
    FLUORESCENT("Fluorescent", 4200),
    SHADE("Shade", 7500)
}

enum class PhotoQuality(val label: String, val jpegQuality: Int) {
    HIGH("Ultra (98%)", 98),
    STANDARD("Balanced (90%)", 90),
    FAST("Compact (82%)", 82)
}

enum class VideoResolutionOption(val label: String, val width: Int, val height: Int) {
    UHD_4K("4K UHD", 3840, 2160),
    FHD_1080P("1080p FHD", 1920, 1080),
    HD_720P("720p HD", 1280, 720),
    SD_480P("480p SD", 720, 480)
}

enum class VideoFpsOption(val fps: Int, val label: String) {
    FPS_24(24, "24 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps")
}

enum class LiquidGlassTheme(val label: String) {
    SAKURA_PRISM("Sakura Prism"),
    CYBER_CYAN("Cyber Cyan"),
    TWILIGHT_LAVENDER("Twilight Lavender"),
    AURORA_MINT("Aurora Mint")
}

enum class AnimationIntensity(val label: String, val multiplier: Float) {
    GENTLE("Gentle", 0.5f),
    SPARKLY("Sparkly", 1.0f),
    MAX("Kawaii Max", 1.5f)
}

enum class AnimationProfile(val label: String, val subtitle: String) {
    CUTE("Cute Mode", "Bouncy anime expressions, hearts & stars"),
    GLASS("Glass Mode", "3D depth tilt, prism refraction & blur"),
    CINEMATIC("Cinematic", "Slow elegant motion & subtle bokeh")
}

enum class SeasonalTheme(val label: String) {
    SPRING_SAKURA("Spring Sakura"),
    SUMMER_PRISM("Summer Prism"),
    AUTUMN_MAPLE("Autumn Maple"),
    WINTER_SNOW("Winter Snow")
}

enum class MascotMood {
    LOADING,
    IDLE,
    WAVING,
    HAPPY,
    SURPRISED,
    SLEEPY,
    EXCITED,
    CURIOUS,
    FILTER_REACT,
    FOCUSING,
    COUNTDOWN,
    CAPTURING,
    RECORDING,
    PRO_MODE,
    NIGHT_MODE,
    NEED_PERMISSION
}

enum class FrameStyle(val label: String) {
    NONE("None"),
    LIQUID_PRISM("Glass Prism"),
    SAKURA_POLAROID("Sakura Frame"),
    FILM_35MM("35mm Film"),
    MANGA_SPARKLE("Anime Panel")
}

data class ColorGradeParams(
    val exposure: Float = 0f,       // -1f..1f
    val contrast: Float = 1f,       // 0.5f..1.6f
    val saturation: Float = 1f,     // 0f..1.8f
    val temperature: Float = 0f,    // -1f..1f (cool to warm)
    val tint: Float = 0f,           // -1f..1f (green to magenta)
    val fade: Float = 0f,           // 0f..0.4f
    val vignette: Float = 0f,       // 0f..0.8f
    val sharpness: Float = 0f,      // 0f..1f
    val clarity: Float = 0f,        // 0f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f         // -1f..1f
)

data class FilterPreset(
    val id: String,
    val name: String,
    val category: String,
    val grade: ColorGradeParams,
    val previewTint: Long,
    val isCustom: Boolean = false
)

enum class AnimeStickerKind(val label: String, val emojiFallback: String) {
    SPARKLE("Sparkles", "✦"),
    CAT_EARS("Neko Ears", "ฅ^•ﻌ•^ฅ"),
    HEART_RIBBON("Love Ribbon", "♡"),
    STAR_CROWN("Star Crown", "★"),
    SAKURA("Sakura", "✿"),
    KAWAII_BLUSH("Blush", "〃")
}

data class PlacedSticker(
    val id: String,
    val kind: AnimeStickerKind,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.45f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f
)

data class PlacedTextOverlay(
    val id: String,
    val text: String,
    val colorArgb: Long = 0xFFFFFFFF,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.78f,
    val scale: Float = 1f
)

data class HistogramData(
    val lumaBins: List<Float> = List(48) { 0f },
    val redBins: List<Float> = List(48) { 0f },
    val greenBins: List<Float> = List(48) { 0f },
    val blueBins: List<Float> = List(48) { 0f }
)

data class CameraCapabilities(
    val hasBackCamera: Boolean = true,
    val hasFrontCamera: Boolean = true,
    val hasFlash: Boolean = false,
    val minZoom: Float = 1f,
    val maxZoom: Float = 4f,
    val minEv: Int = -6,
    val maxEv: Int = 6,
    val evStep: Float = 0.33f,
    val isHdrExtensionSupported: Boolean = false,
    val isNightExtensionSupported: Boolean = false,
    val isBokehExtensionSupported: Boolean = false,
    val isManualSensorSupported: Boolean = false,
    val minIso: Int = 100,
    val maxIso: Int = 3200,
    val minExposureNs: Long = 100_000L,
    val maxExposureNs: Long = 250_000_000L,
    val minFocusDistance: Float = 0f,
    val isRawSupported: Boolean = false,
    val isStabilizationSupported: Boolean = false,
    val isPreviewStabilizationSupported: Boolean = false,
    val isLiveAnalysisSupported: Boolean = true,
    val supportedVideoResolutions: List<VideoResolutionOption> = listOf(
        VideoResolutionOption.FHD_1080P,
        VideoResolutionOption.HD_720P
    ),
    val supportedHighSpeedFps: List<Int> = emptyList(),
    val isSlowMotionSupported: Boolean = false
)

data class ProManualState(
    val manualModeEnabled: Boolean = false,
    val iso: Int = 400,
    val autoIso: Boolean = true,
    val shutterSpeedNs: Long = 8_333_333L, // 1/120s
    val autoShutter: Boolean = true,
    val whiteBalance: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val manualFocusNormalized: Float = 0f, // 0 = infinity, 1 = macro close
    val autoFocus: Boolean = true,
    val evIndex: Int = 0,
    val rawEnabled: Boolean = false,
    val showHistogram: Boolean = true,
    val focusPeakingEnabled: Boolean = false,
    val zebraEnabled: Boolean = false
)

data class CreativeState(
    val activeFilterId: String = "original",
    val filterIntensity: Float = 1f,
    val beautyIntensity: Float = 0f,
    val portraitBlurStrength: Float = 0.45f,
    val customGrade: ColorGradeParams = ColorGradeParams(),
    val watermarkEnabled: Boolean = false,
    val frameStyle: FrameStyle = FrameStyle.NONE,
    val arStickers: List<PlacedSticker> = emptyList()
)

data class UserSettings(
    val darkTheme: Boolean = true,
    val glassTheme: LiquidGlassTheme = LiquidGlassTheme.SAKURA_PRISM,
    val customAccentArgb: Long = 0xFFFF7EB6,
    val animeAnimationsEnabled: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.SPARKLY,
    val animationProfile: AnimationProfile = AnimationProfile.CUTE,
    val seasonalTheme: SeasonalTheme = SeasonalTheme.SPRING_SAKURA,
    val reduceMotion: Boolean = false,
    val shutterBuddyEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val soundEffectsEnabled: Boolean = true,
    val saveLocationEnabled: Boolean = false,
    val photoQuality: PhotoQuality = PhotoQuality.HIGH,
    val videoResolution: VideoResolutionOption = VideoResolutionOption.FHD_1080P,
    val videoFps: VideoFpsOption = VideoFpsOption.FPS_30,
    val videoStabilizationEnabled: Boolean = true,
    val defaultCaptureMode: CaptureMode = CaptureMode.PHOTO,
    val gridType: GridType = GridType.THIRDS
)

data class GalleryMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean,
    val dateAddedSec: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val isImported: Boolean = false
)

data class MediaExifInfo(
    val resolution: String,
    val fileSize: String,
    val dateTaken: String,
    val iso: String,
    val exposureTime: String,
    val aperture: String,
    val focalLength: String,
    val deviceModel: String
)

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT_3_4("3:4", 3f / 4f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f)
}

data class PhotoEditState(
    val sourceUri: Uri,
    val rotationQuarterTurns: Int = 0,
    val straightenDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val grade: ColorGradeParams = ColorGradeParams(),
    val filterId: String = "original",
    val frameStyle: FrameStyle = FrameStyle.NONE,
    val stickers: List<PlacedSticker> = emptyList(),
    val textOverlays: List<PlacedTextOverlay> = emptyList(),
    val compareWipePosition: Float = 1f,
    val showBeforeOnly: Boolean = false
)

object BuiltInPresets {
    val presets: List<FilterPreset> = listOf(
        FilterPreset(
            id = "original",
            name = "Original",
            category = "Natural",
            grade = ColorGradeParams(),
            previewTint = 0xFFFFFFFF
        ),
        FilterPreset(
            id = "sakura_pastel",
            name = "Sakura Glow",
            category = "Anime",
            grade = ColorGradeParams(
                exposure = 0.08f,
                contrast = 0.94f,
                saturation = 1.15f,
                temperature = 0.14f,
                tint = 0.25f,
                fade = 0.08f,
                highlights = 0.15f,
                shadows = 0.2f
            ),
            previewTint = 0xFFFFB6D9
        ),
        FilterPreset(
            id = "neo_tokyo",
            name = "Neo Tokyo",
            category = "Cyber",
            grade = ColorGradeParams(
                contrast = 1.22f,
                saturation = 1.25f,
                temperature = -0.22f,
                tint = 0.18f,
                highlights = -0.1f,
                shadows = -0.15f,
                clarity = 0.28f,
                vignette = 0.25f
            ),
            previewTint = 0xFF66E8FF
        ),
        FilterPreset(
            id = "kawaii_dream",
            name = "Kawaii Dream",
            category = "Anime",
            grade = ColorGradeParams(
                exposure = 0.12f,
                contrast = 0.88f,
                saturation = 1.18f,
                temperature = 0.1f,
                tint = 0.18f,
                fade = 0.14f,
                shadows = 0.3f
            ),
            previewTint = 0xFFE3C2FF
        ),
        FilterPreset(
            id = "velvet_vintage",
            name = "Velvet 90s",
            category = "Vintage",
            grade = ColorGradeParams(
                contrast = 1.08f,
                saturation = 0.84f,
                temperature = 0.24f,
                tint = -0.06f,
                fade = 0.16f,
                vignette = 0.32f
            ),
            previewTint = 0xFFFFCFA3
        ),
        FilterPreset(
            id = "cinematic_teal",
            name = "Cine Teal",
            category = "Cinema",
            grade = ColorGradeParams(
                contrast = 1.18f,
                saturation = 1.06f,
                temperature = -0.12f,
                tint = -0.14f,
                highlights = -0.18f,
                shadows = 0.1f,
                clarity = 0.22f,
                vignette = 0.3f
            ),
            previewTint = 0xFF5EEAD4
        ),
        FilterPreset(
            id = "peach_soda",
            name = "Peach Soda",
            category = "Pastel",
            grade = ColorGradeParams(
                exposure = 0.1f,
                contrast = 0.96f,
                saturation = 1.22f,
                temperature = 0.28f,
                tint = 0.12f,
                fade = 0.06f
            ),
            previewTint = 0xFFFFB4A2
        ),
        FilterPreset(
            id = "moonlight_anime",
            name = "Moonlight",
            category = "Anime",
            grade = ColorGradeParams(
                exposure = -0.04f,
                contrast = 1.1f,
                saturation = 0.95f,
                temperature = -0.3f,
                tint = 0.16f,
                highlights = 0.2f,
                vignette = 0.22f
            ),
            previewTint = 0xFFA5B4FC
        ),
        FilterPreset(
            id = "noir_manga",
            name = "Manga Noir",
            category = "Mono",
            grade = ColorGradeParams(
                contrast = 1.32f,
                saturation = 0f,
                clarity = 0.35f,
                vignette = 0.28f
            ),
            previewTint = 0xFFD4D4D8
        )
    )
}

val AccentSwatches = listOf(
    Color(0xFFFF7EB6), // Sakura Pink
    Color(0xFF5CE1E6), // Cyber Cyan
    Color(0xFFC084FC), // Twilight Lavender
    Color(0xFF6EE7B7), // Aurora Mint
    Color(0xFFFFB86C), // Peach Sunset
    Color(0xFF60A5FA)  // Sky Prism
)

data class AudioTrack(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri?,
    val durationMs: Long,
    val mimeType: String,
    val dateAddedSec: Long
)

enum class MusicRepeatMode(val label: String) {
    OFF("Repeat Off"),
    ALL("Repeat All"),
    ONE("Repeat One")
}

data class MusicPlayerUiState(
    val tracks: List<AudioTrack> = emptyList(),
    val isScanning: Boolean = false,
    val currentTrackIndex: Int = -1,
    val currentTrackId: Long? = null,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: MusicRepeatMode = MusicRepeatMode.OFF,
    val searchQuery: String = "",
    val controllerConnected: Boolean = false
) {
    val currentTrack: AudioTrack?
        get() = tracks.firstOrNull { it.id == currentTrackId } ?: tracks.getOrNull(currentTrackIndex)
}

