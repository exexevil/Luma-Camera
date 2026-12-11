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

object PermissionHelper {
    private const val PREFS_NAME = "lumicam_permission_prefs"
    private const val KEY_PERMANENTLY_DENIED = "perm_denied_"
    private const val KEY_ASKED_BEFORE = "perm_asked_"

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
     * Android 10 (API 29) and higher use Scoped Storage for app-owned MediaStore items
     * and the zero-permission Photo Picker for importing external media.
     * Pre-Android 10 devices (API 24-28) require WRITE_EXTERNAL_STORAGE.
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
