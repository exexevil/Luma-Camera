package com.example.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

enum class PermissionStatus {
    GRANTED,
    NEEDS_REQUEST,
    SHOULD_SHOW_RATIONALE,
    PERMANENTLY_DENIED
}

enum class GalleryAccessLevel {
    FULL,
    PARTIAL,
    NEEDS_REQUEST,
    SHOULD_SHOW_RATIONALE,
    PERMANENTLY_DENIED
}

object PermissionHelper {
    private const val PREFS_NAME = "lumicam_permission_prefs"
    private const val KEY_PERMANENTLY_DENIED = "perm_denied_"
    private const val KEY_ASKED_BEFORE = "perm_asked_"
    private const val KEY_GALLERY_GROUP = "gallery_media_group"

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasCameraPermission(context: Context): Boolean =
        isGranted(context, Manifest.permission.CAMERA)

    fun hasAudioPermission(context: Context): Boolean =
        isGranted(context, Manifest.permission.RECORD_AUDIO)

    fun hasLocationPermission(context: Context): Boolean =
        isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

    /**
     * Pre-Android 10 (API 24-28) requires WRITE_EXTERNAL_STORAGE when saving captures to shared folders.
     */
    fun requiresLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun hasLegacyStoragePermission(context: Context): Boolean {
        return if (!requiresLegacyStoragePermission()) {
            true
        } else {
            isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun galleryPermissionsForSdk(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    fun getGalleryAccessLevel(context: Context): GalleryAccessLevel {
        val level = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val hasFull = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                    isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                val hasPartial = isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ||
                    isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) ||
                    isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                when {
                    hasFull -> GalleryAccessLevel.FULL
                    hasPartial -> GalleryAccessLevel.PARTIAL
                    else -> null
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val hasFull = isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                    isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
                if (hasFull) GalleryAccessLevel.FULL else null
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                if (isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    GalleryAccessLevel.FULL
                } else null
            }
            else -> {
                if (isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE) &&
                    isGranted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                ) {
                    GalleryAccessLevel.FULL
                } else null
            }
        }

        if (level != null) {
            clearDeniedFlags(context, KEY_GALLERY_GROUP)
            return level
        }

        val activity = context.findActivity()
        val permsToCheck = galleryPermissionsForSdk().filter {
            it != Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        }
        val showRationale = activity != null && permsToCheck.any {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
        if (showRationale) {
            setPermanentlyDeniedFlag(context, KEY_GALLERY_GROUP, false)
            return GalleryAccessLevel.SHOULD_SHOW_RATIONALE
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.getBoolean(KEY_PERMANENTLY_DENIED + KEY_GALLERY_GROUP, false)) {
            GalleryAccessLevel.PERMANENTLY_DENIED
        } else {
            GalleryAccessLevel.NEEDS_REQUEST
        }
    }

    fun markGalleryRequestLaunched(context: Context) {
        markLaunched(context, KEY_GALLERY_GROUP)
    }

    fun wasGalleryAskedBefore(context: Context): Boolean =
        wasAskedBefore(context, KEY_GALLERY_GROUP)

    fun onGalleryPermissionsResult(
        context: Context,
        results: Map<String, Boolean>
    ): GalleryAccessLevel {
        val current = getGalleryAccessLevel(context)
        if (current == GalleryAccessLevel.FULL || current == GalleryAccessLevel.PARTIAL) {
            clearDeniedFlags(context, KEY_GALLERY_GROUP)
            return current
        }

        val activity = context.findActivity()
        val permsToCheck = galleryPermissionsForSdk().filter {
            it != Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        }
        val showRationale = activity != null && permsToCheck.any {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }
        return if (showRationale) {
            setPermanentlyDeniedFlag(context, KEY_GALLERY_GROUP, false)
            GalleryAccessLevel.SHOULD_SHOW_RATIONALE
        } else if (results.isNotEmpty()) {
            setPermanentlyDeniedFlag(context, KEY_GALLERY_GROUP, true)
            GalleryAccessLevel.PERMANENTLY_DENIED
        } else {
            GalleryAccessLevel.NEEDS_REQUEST
        }
    }

    fun audioPermissionForSdk(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasMusicAudioPermission(context: Context): Boolean =
        isGranted(context, audioPermissionForSdk())

    fun getMusicAudioStatus(context: Context): PermissionStatus =
        getStatus(context, audioPermissionForSdk())

    fun requiresNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun getNotificationStatus(context: Context): PermissionStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getStatus(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionStatus.GRANTED
        }
    }

    fun getStatus(context: Context, permission: String): PermissionStatus {
        if (isGranted(context, permission)) {
            clearDeniedFlags(context, permission)
            return PermissionStatus.GRANTED
        }

        val activity = context.findActivity()
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, permission)
        } ?: false

        if (showRationale) {
            setPermanentlyDeniedFlag(context, permission, false)
            return PermissionStatus.SHOULD_SHOW_RATIONALE
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isPermDenied = prefs.getBoolean(KEY_PERMANENTLY_DENIED + permission, false)
        return if (isPermDenied) {
            PermissionStatus.PERMANENTLY_DENIED
        } else {
            PermissionStatus.NEEDS_REQUEST
        }
    }

    fun wasAskedBefore(context: Context, permission: String): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ASKED_BEFORE + permission, false)
    }

    fun markLaunched(context: Context, permission: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ASKED_BEFORE + permission, true)
            .apply()
    }

    fun onPermissionResult(
        context: Context,
        permission: String,
        granted: Boolean
    ): PermissionStatus {
        if (granted) {
            clearDeniedFlags(context, permission)
            return PermissionStatus.GRANTED
        }

        val activity = context.findActivity()
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, permission)
        } ?: false

        return if (showRationale) {
            setPermanentlyDeniedFlag(context, permission, false)
            PermissionStatus.SHOULD_SHOW_RATIONALE
        } else {
            // User denied with "Don't ask again" or exceeded system prompt limit
            setPermanentlyDeniedFlag(context, permission, true)
            PermissionStatus.PERMANENTLY_DENIED
        }
    }

    fun clearPermanentlyDeniedForRetry(context: Context, permission: String) {
        setPermanentlyDeniedFlag(context, permission, false)
    }

    private fun clearDeniedFlags(context: Context, permission: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMANENTLY_DENIED + permission, false)
            .apply()
    }

    private fun setPermanentlyDeniedFlag(
        context: Context,
        permission: String,
        permanentlyDenied: Boolean
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMANENTLY_DENIED + permission, permanentlyDenied)
            .apply()
    }

    fun openAppSettings(context: Context): Boolean {
        return runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
