package com.example.data

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.core.content.ContextCompat
import com.example.model.GalleryMediaItem
import com.example.model.MediaExifInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class MediaDeleteResult {
    data object Deleted : MediaDeleteResult()
    data class RequiresConfirmation(val intentSender: IntentSender) : MediaDeleteResult()
    data object Failed : MediaDeleteResult()
}

class MediaRepository(private val context: Context) {

    private val videoThumbnailCache = object : LruCache<String, Bitmap>(48) {}

    /**
     * Automatically loads all accessible images and videos from MediaStore,
     * sorted newest first by DATE_ADDED.
     */
    suspend fun loadAllAccessibleMedia(): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<GalleryMediaItem>()
        val resolver = context.contentResolver

        val pendingSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            null
        }

        val imageProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE
        )
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imageProjection,
                pendingSelection,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    items += GalleryMediaItem(
                        id = id,
                        uri = uri,
                        displayName = cursor.getString(nameCol) ?: "Photo",
                        isVideo = false,
                        dateAddedSec = cursor.getLong(dateCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol),
                        sizeBytes = cursor.getLong(sizeCol)
                    )
                }
            }
        }

        val videoProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE
        )
        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProjection,
                pendingSelection,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    items += GalleryMediaItem(
                        id = -id,
                        uri = uri,
                        displayName = cursor.getString(nameCol) ?: "Video",
                        isVideo = true,
                        dateAddedSec = cursor.getLong(dateCol),
                        durationMs = cursor.getLong(durCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol),
                        sizeBytes = cursor.getLong(sizeCol)
                    )
                }
            }
        }

        items.sortedWith(
            compareByDescending<GalleryMediaItem> { it.dateAddedSec }
                .thenByDescending { kotlin.math.abs(it.id) }
        )
    }

    /**
     * Emits whenever MediaStore image or video collections change externally or internally.
     */
    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val resolver = context.contentResolver
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            resolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        }
        awaitClose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }

    suspend fun loadVideoThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        videoThumbnailCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.loadThumbnail(uri, Size(360, 360), null)
            }.getOrNull()
        } else {
            null
        } ?: runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 360, 360)
                } else {
                    retriever.getFrameAtTime(0L)
                }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (bitmap != null && !bitmap.isRecycled) {
            videoThumbnailCache.put(key, bitmap)
        }
        bitmap
    }

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        quality: Int,
        prefix: String = "LumiCam",
        saveLocation: Boolean = false
    ): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val filename = "${prefix}_${timestamp}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/LumiCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null

        try {
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(70, 100), out)
            }

            if (saveLocation) {
                val loc = getCoarseLocationOrNull()
                if (loc != null) {
                    resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                        runCatching {
                            val exif = ExifInterface(pfd.fileDescriptor)
                            writeGpsTags(exif, loc)
                            exif.saveAttributes()
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    suspend fun saveRawDngToGallery(dngBytes: ByteArray): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "LumiCam_RAW_${timestamp}.dng"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/LumiCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { it.write(dngBytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    fun createVideoMediaStoreValues(prefix: String = "LumiCam_VID"): ContentValues {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "${prefix}_${timestamp}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LumiCam")
            }
        }
    }

    suspend fun saveVideoFileToGallery(tempFile: File, prefix: String = "LumiCam_LAPSE"): Uri? =
        withContext(Dispatchers.IO) {
            val values = createVideoMediaStoreValues(prefix).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            } finally {
                tempFile.delete()
            }
        }

    suspend fun deleteMedia(uri: Uri): MediaDeleteResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            val deleted = resolver.delete(uri, null, null) > 0
            if (deleted) MediaDeleteResult.Deleted else MediaDeleteResult.Failed
        } catch (e: SecurityException) {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val pi = MediaStore.createDeleteRequest(resolver, listOf(uri))
                    MediaDeleteResult.RequiresConfirmation(pi.intentSender)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException -> {
                    MediaDeleteResult.RequiresConfirmation(e.userAction.actionIntent.intentSender)
                }
                else -> MediaDeleteResult.Failed
            }
        } catch (_: Exception) {
            MediaDeleteResult.Failed
        }
    }

    suspend fun loadBitmapForEditing(uri: Uri, maxDim: Int = 2048): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsBounds)
            }
            var sample = 1
            val longest = maxOf(optsBounds.outWidth, optsBounds.outHeight)
            while (longest / sample > maxDim) {
                sample *= 2
            }
            val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsDecode)
            } ?: return@runCatching null

            // Apply EXIF orientation if needed
            val orientation = context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            applyExifOrientation(decoded, orientation)
        }.getOrNull()
    }

    suspend fun readExifInfo(item: GalleryMediaItem): MediaExifInfo = withContext(Dispatchers.IO) {
        var iso = "Auto"
        var exposure = "Auto"
        var aperture = "f/1.8"
        var focal = "24mm"
        var model = Build.MODEL
        var dateStr = SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US)
            .format(Date(item.dateAddedSec * 1000L))

        if (!item.isVideo) {
            runCatching {
                context.contentResolver.openInputStream(item.uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    @Suppress("DEPRECATION")
                    exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { iso = "ISO $it" }
                    exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                        exposure = if (sec < 1.0 && sec > 0.0) "1/${(1.0 / sec).toInt()}s" else "${sec}s"
                    }
                    exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { aperture = "f/$it" }
                    exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { focal = "${it}mm" }
                    exif.getAttribute(ExifInterface.TAG_MODEL)?.let { model = it }
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { dateStr = it }
                }
            }
        }

        val sizeMb = item.sizeBytes / (1024f * 1024f)
        val sizeText = if (sizeMb >= 1f) String.format(Locale.US, "%.2f MB", sizeMb)
        else "${(item.sizeBytes / 1024L).coerceAtLeast(1)} KB"
        val res = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "HD"

        MediaExifInfo(
            resolution = res,
            fileSize = sizeText,
            dateTaken = dateStr,
            iso = iso,
            exposureTime = exposure,
            aperture = aperture,
            focalLength = focal,
            deviceModel = model
        )
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    @Suppress("MissingPermission")
    private fun getCoarseLocationOrNull(): Location? {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return runCatching {
            lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        }.getOrNull()
    }

    private fun writeGpsTags(exif: ExifInterface, loc: Location) {
        val lat = kotlin.math.abs(loc.latitude)
        val lon = kotlin.math.abs(loc.longitude)
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, formatDms(lat))
        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (loc.latitude >= 0) "N" else "S")
        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, formatDms(lon))
        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (loc.longitude >= 0) "E" else "W")
    }

    private fun formatDms(coord: Double): String {
        val deg = coord.toInt()
        val minFloat = (coord - deg) * 60.0
        val min = minFloat.toInt()
        val sec = ((minFloat - min) * 60.0 * 1000.0).toInt()
        return "$deg/1,$min/1,$sec/1000"
    }
}
