package com.example.pz10_pr_24101_karablin_ivan

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MediaEntry(
    val id: Long,
    val uri: Uri,
    val name: String,
    val isVideo: Boolean
)
suspend fun loadMedia(context: Context): List<MediaEntry> =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val result = mutableListOf<MediaEntry>()

        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true
        )
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        collections.forEach { (collection, isVideo) ->


            try {
                resolver.query(collection, projection, null, null, sortOrder)
                    ?.use { cursor ->
                        val idColumn = cursor.getColumnIndexOrThrow(
                            MediaStore.MediaColumns._ID
                        )
                        val nameColumn = cursor.getColumnIndexOrThrow(
                            MediaStore.MediaColumns.DISPLAY_NAME
                        )
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idColumn)
                            val name = cursor.getString(nameColumn)
                            val uri = ContentUris.withAppendedId(collection, id)
                            result.add(
                                MediaEntry(id = id, uri = uri, name = name, isVideo = isVideo)
                            )
                        }
                    }
            } catch (e: SecurityException) {
            }
        }

        result.sortedByDescending { it.id }
    }

fun copyMedia(context: Context, entry: MediaEntry) {
    val resolver = context.contentResolver

    val collection = if (entry.isVideo)
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "copy_${entry.name}")
        put(MediaStore.MediaColumns.MIME_TYPE,
            if (entry.isVideo) "video/mp4" else "image/jpeg")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }

    val newUri = resolver.insert(collection, values) ?: return

    resolver.openInputStream(entry.uri)?.use { input ->
        resolver.openOutputStream(newUri)?.use { output -> input.copyTo(output) }
    }

    resolver.update(
        newUri,
        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
        null, null
    )
}

fun createPhotoOrVideoUri(context: Context, isVideo: Boolean): Uri {
    val collection = if (isVideo)
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME,
            "media_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}")
        put(MediaStore.MediaColumns.MIME_TYPE, if (isVideo) "video/mp4" else "image/jpeg")
        put(MediaStore.MediaColumns.IS_PENDING, 1)   // хоть первой, хоть последней — без разницы
    }
    return context.contentResolver.insert(
        collection,
        values
    ) ?: throw IllegalStateException("MediaStore не создал запись")
}

 suspend fun finalizePhotoOrVideo(context: Context, uri: Uri, isVideo: Boolean) {
    withContext(Dispatchers.IO) {
        context.contentResolver.update(
            uri,
            ContentValues().apply {  if(isVideo) put(MediaStore.Video.Media.IS_PENDING, 0) else put(MediaStore.Images.Media.IS_PENDING, 0) },
            null, null
        )
    }
}

 suspend fun deleteDraft(context: Context, uri: Uri) {
    withContext(Dispatchers.IO) {
        context.contentResolver.delete(uri, null, null)
    }
}