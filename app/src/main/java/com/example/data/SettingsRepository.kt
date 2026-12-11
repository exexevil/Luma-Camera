package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AnimationIntensity
import com.example.model.AnimationProfile
import com.example.model.CaptureMode
import com.example.model.ColorGradeParams
import com.example.model.FilterPreset
import com.example.model.GridType
import com.example.model.LiquidGlassTheme
import com.example.model.PhotoQuality
import com.example.model.SeasonalTheme
import com.example.model.UserSettings
import com.example.model.VideoFpsOption
import com.example.model.VideoResolutionOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lumicam_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val GLASS_THEME = stringPreferencesKey("glass_theme")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent")
        val ANIME_ANIMATIONS = booleanPreferencesKey("anime_animations")
        val ANIMATION_INTENSITY = stringPreferencesKey("animation_intensity")
        val ANIMATION_PROFILE = stringPreferencesKey("animation_profile")
        val SEASONAL_THEME = stringPreferencesKey("seasonal_theme")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val SHUTTER_BUDDY = booleanPreferencesKey("shutter_buddy")
        val HAPTICS = booleanPreferencesKey("haptics")
        val SOUNDS = booleanPreferencesKey("sounds")
        val SAVE_LOCATION = booleanPreferencesKey("save_location")
        val PHOTO_QUALITY = stringPreferencesKey("photo_quality")
        val VIDEO_RES = stringPreferencesKey("video_res")
        val VIDEO_FPS = stringPreferencesKey("video_fps")
        val VIDEO_STAB = booleanPreferencesKey("video_stab")
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val GRID_TYPE = stringPreferencesKey("grid_type")
        val CUSTOM_PRESETS = stringPreferencesKey("custom_presets")
        val FAVORITE_URIS = stringSetPreferencesKey("favorite_uris")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        readSettings(prefs)
    }

    val customPresetsFlow: Flow<List<FilterPreset>> = context.dataStore.data.map { prefs ->
        deserializePresets(prefs[Keys.CUSTOM_PRESETS].orEmpty())
    }

    val favoriteUrisFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_URIS] ?: emptySet()
    }

    private fun readSettings(prefs: Preferences): UserSettings {
        return UserSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            glassTheme = enumValueOrDefault(prefs[Keys.GLASS_THEME], LiquidGlassTheme.SAKURA_PRISM),
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT] ?: 0xFFFF7EB6,
            animeAnimationsEnabled = prefs[Keys.ANIME_ANIMATIONS] ?: true,
            animationIntensity = enumValueOrDefault(prefs[Keys.ANIMATION_INTENSITY], AnimationIntensity.SPARKLY),
            animationProfile = enumValueOrDefault(prefs[Keys.ANIMATION_PROFILE], AnimationProfile.CUTE),
            seasonalTheme = enumValueOrDefault(prefs[Keys.SEASONAL_THEME], SeasonalTheme.SPRING_SAKURA),
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
            shutterBuddyEnabled = prefs[Keys.SHUTTER_BUDDY] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTICS] ?: true,
            soundEffectsEnabled = prefs[Keys.SOUNDS] ?: true,
            saveLocationEnabled = prefs[Keys.SAVE_LOCATION] ?: false,
            photoQuality = enumValueOrDefault(prefs[Keys.PHOTO_QUALITY], PhotoQuality.HIGH),
            videoResolution = enumValueOrDefault(prefs[Keys.VIDEO_RES], VideoResolutionOption.FHD_1080P),
            videoFps = enumValueOrDefault(prefs[Keys.VIDEO_FPS], VideoFpsOption.FPS_30),
            videoStabilizationEnabled = prefs[Keys.VIDEO_STAB] ?: true,
            defaultCaptureMode = enumValueOrDefault(prefs[Keys.DEFAULT_MODE], CaptureMode.PHOTO),
            gridType = enumValueOrDefault(prefs[Keys.GRID_TYPE], GridType.THIRDS)
        )
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = readSettings(prefs)
            val next = transform(current)
            prefs[Keys.DARK_THEME] = next.darkTheme
            prefs[Keys.GLASS_THEME] = next.glassTheme.name
            prefs[Keys.CUSTOM_ACCENT] = next.customAccentArgb
            prefs[Keys.ANIME_ANIMATIONS] = next.animeAnimationsEnabled
            prefs[Keys.ANIMATION_INTENSITY] = next.animationIntensity.name
            prefs[Keys.ANIMATION_PROFILE] = next.animationProfile.name
            prefs[Keys.SEASONAL_THEME] = next.seasonalTheme.name
            prefs[Keys.REDUCE_MOTION] = next.reduceMotion
            prefs[Keys.SHUTTER_BUDDY] = next.shutterBuddyEnabled
            prefs[Keys.HAPTICS] = next.hapticFeedbackEnabled
            prefs[Keys.SOUNDS] = next.soundEffectsEnabled
            prefs[Keys.SAVE_LOCATION] = next.saveLocationEnabled
            prefs[Keys.PHOTO_QUALITY] = next.photoQuality.name
            prefs[Keys.VIDEO_RES] = next.videoResolution.name
            prefs[Keys.VIDEO_FPS] = next.videoFps.name
            prefs[Keys.VIDEO_STAB] = next.videoStabilizationEnabled
            prefs[Keys.DEFAULT_MODE] = next.defaultCaptureMode.name
            prefs[Keys.GRID_TYPE] = next.gridType.name
        }
    }

    suspend fun toggleFavoriteUri(uri: String): Boolean {
        var added = false
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_URIS] ?: emptySet()).toMutableSet()
            added = if (current.contains(uri)) {
                current.remove(uri)
                false
            } else {
                current.add(uri)
                true
            }
            prefs[Keys.FAVORITE_URIS] = current
        }
        return added
    }

    suspend fun saveCustomPreset(preset: FilterPreset) {
        context.dataStore.edit { prefs ->
            val current = deserializePresets(prefs[Keys.CUSTOM_PRESETS].orEmpty()).toMutableList()
            current.removeAll { it.id == preset.id }
            current.add(0, preset)
            prefs[Keys.CUSTOM_PRESETS] = serializePresets(current)
        }
    }

    suspend fun deleteCustomPreset(id: String) {
        context.dataStore.edit { prefs ->
            val current = deserializePresets(prefs[Keys.CUSTOM_PRESETS].orEmpty()).filterNot { it.id == id }
            prefs[Keys.CUSTOM_PRESETS] = serializePresets(current)
        }
    }

    private fun serializePresets(list: List<FilterPreset>): String {
        return list.joinToString("\n") { p ->
            val g = p.grade
            listOf(
                p.id,
                p.name.replace("|", " ").replace("\n", " "),
                p.previewTint.toString(),
                g.exposure,
                g.contrast,
                g.saturation,
                g.temperature,
                g.tint,
                g.fade,
                g.vignette,
                g.sharpness,
                g.clarity,
                g.highlights,
                g.shadows
            ).joinToString("|")
        }
    }

    private fun deserializePresets(raw: String): List<FilterPreset> {
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 14) return@mapNotNull null
            runCatching {
                FilterPreset(
                    id = parts[0],
                    name = parts[1],
                    category = "Custom",
                    previewTint = parts[2].toLong(),
                    grade = ColorGradeParams(
                        exposure = parts[3].toFloat(),
                        contrast = parts[4].toFloat(),
                        saturation = parts[5].toFloat(),
                        temperature = parts[6].toFloat(),
                        tint = parts[7].toFloat(),
                        fade = parts[8].toFloat(),
                        vignette = parts[9].toFloat(),
                        sharpness = parts[10].toFloat(),
                        clarity = parts[11].toFloat(),
                        highlights = parts[12].toFloat(),
                        shadows = parts[13].toFloat()
                    ),
                    isCustom = true
                )
            }.getOrNull()
        }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T {
        if (name.isNullOrBlank()) return default
        return enumValues<T>().firstOrNull { it.name == name } ?: default
    }
}
