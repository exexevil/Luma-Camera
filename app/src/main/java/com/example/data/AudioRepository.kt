package com.example.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import com.example.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

class AudioRepository(private val context: Context) {

    private val embeddedArtCache = object : LruCache<Long, Bitmap>(24) {}

    suspend fun loadLocalAudioTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val resolver = context.contentResolver

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED
        )

        val selection = buildString {
            append("(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR (")
            append("${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND ")
            append("${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND ")
            append("${MediaStore.Audio.Media.IS_ALARM} = 0 AND ")
            append("${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'))")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                append(" AND ${MediaStore.MediaColumns.IS_PENDING} = 0")
            }
        }

        val albumArtBase = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                    val displayName = cursor.getString(displayCol)?.trim().orEmpty()
                    val cleanTitle = rawTitle.ifBlank {
                        displayName.substringBeforeLast('.').ifBlank { "Untitled Track" }
                    }
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val cleanArtist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Unknown Artist"
                    } else rawArtist
                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val cleanAlbum = if (rawAlbum.isBlank() || rawAlbum.equals("<unknown>", ignoreCase = true)) {
                        "Local Library"
                    } else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)
                    val artUri = if (albumId > 0L) ContentUris.withAppendedId(albumArtBase, albumId) else null
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

                    tracks += AudioTrack(
                        id = id,
                        uri = contentUri,
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        albumId = albumId,
                        albumArtUri = artUri,
                        durationMs = duration,
                        mimeType = cursor.getString(mimeCol) ?: "audio/*",
                        dateAddedSec = cursor.getLong(dateCol)
                    )
                }
            }
        }
        tracks
    }

    suspend fun loadEmbeddedArtFallback(track: AudioTrack): Bitmap? = withContext(Dispatchers.IO) {
        embeddedArtCache.get(track.id)?.let { if (!it.isRecycled) return@withContext it }
        val bmp = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, track.uri)
                val bytes = retriever.embeddedPicture ?: return@runCatching null
                val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        if (bmp != null && !bmp.isRecycled) {
            embeddedArtCache.put(track.id, bmp)
        }
        bmp
    }

    fun observeAudioStoreChanges(): Flow<Unit> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val resolver = context.contentResolver
        runCatching {
            resolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        }
        awaitClose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
}
