package com.mangustpro.subcraft.render

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.mangustpro.subcraft.model.VideoClipInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoMetadataHelper {

    suspend fun inspectClips(context: Context, uris: List<Uri>): List<VideoClipInfo> =
        withContext(Dispatchers.IO) {
            uris.map { uri -> inspectSingle(context, uri) }
        }

    private fun inspectSingle(context: Context, uri: Uri): VideoClipInfo {
        val name = queryDisplayName(context, uri) ?: "shorts_video.mp4"
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1080
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1920
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            VideoClipInfo(
                uriString = uri.toString(),
                displayName = name,
                durationMs = dur,
                width = w,
                height = h,
                rotation = rot
            )
        } catch (_: Throwable) {
            VideoClipInfo(
                uriString = uri.toString(),
                displayName = name,
                durationMs = 0L,
                width = 1080,
                height = 1920,
                rotation = 0
            )
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
