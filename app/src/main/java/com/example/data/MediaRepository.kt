package com.example.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.model.GalleryMediaItem
import com.example.model.MediaExifInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaRepository(private val context: Context) {

    suspend fun loadCapturedMedia(): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<GalleryMediaItem>()
        val resolver = context.contentResolver

        // Query app-created photos in MediaStore (no broad storage permission needed on API 29+)
        val imageProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE
        )
        val imageSelection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
        val imageArgs = arrayOf("LumiCam_%")
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imageProjection,
                imageSelection,
                imageArgs,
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
                        displayName = cursor.getString(nameCol) ?: "LumiCam Photo",
                        isVideo = false,
                        dateAddedSec = cursor.getLong(dateCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol),
                        sizeBytes = cursor.getLong(sizeCol)
                    )
                }
            }
        }

        // Query app-created videos in MediaStore
        val videoProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE
        )
        val videoSelection = "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?"
        val videoArgs = arrayOf("LumiCam_%")
        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProjection,
                videoSelection,
                videoArgs,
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
                        displayName = cursor.getString(nameCol) ?: "LumiCam Video",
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

        items.sortedByDescending { it.dateAddedSec }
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

    suspend fun deleteMedia(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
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
