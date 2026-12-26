package com.mangustpro.subcraft.render

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.SubtitleStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SavedExport(
    val galleryUri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Hardware-accelerated GPU + MediaCodec MP4 exporter via AndroidX Media3 Transformer.
 * Supports 1 or multiple merged videos + 1:1 burned-in Canvas subtitles + instant cancellation.
 */
object VideoExporter {

    @OptIn(UnstableApi::class)
    suspend fun exportToGallery(
        context: Context,
        clipUris: List<Uri>,
        cues: List<SubtitleCue>,
        style: SubtitleStyle,
        lumaMap: LumaBandMap?,
        onProgress: (phase: String, fraction: Float) -> Unit
    ): SavedExport {
        if (clipUris.isEmpty()) {
            throw IllegalArgumentException("Не обрано жодного відео.")
        }

        val tempDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val tempFile = File(tempDir, "subcraft_${System.currentTimeMillis()}.mp4")
        val appContext = context.applicationContext

        try {
            onProgress("Підготовка апаратного рендеру…", 0.02f)

            val subtitleOverlay = object : BitmapOverlay() {
                private var frameW = 1080
                private var frameH = 1920
                private var backingBitmap: Bitmap? = null
                private var backingCanvas: Canvas? = null

                override fun configure(videoSize: Size) {
                    super.configure(videoSize)
                    frameW = videoSize.width.coerceAtLeast(2)
                    frameH = videoSize.height.coerceAtLeast(2)
                    backingBitmap?.recycle()
                    val bmp = Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888)
                    backingBitmap = bmp
                    backingCanvas = Canvas(bmp)
                }

                override fun getBitmap(presentationTimeUs: Long): Bitmap {
                    val bmp = backingBitmap ?: Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888).also {
                        backingBitmap = it
                        backingCanvas = Canvas(it)
                    }
                    val canvas = backingCanvas ?: Canvas(bmp).also { backingCanvas = it }
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    val timeSec = presentationTimeUs / 1_000_000f
                    SubtitleRenderer.drawFrame(
                        context = appContext,
                        canvas = canvas,
                        width = bmp.width,
                        height = bmp.height,
                        timeSec = timeSec,
                        cues = cues,
                        style = style,
                        lumaMap = lumaMap
                    )
                    return bmp
                }

                override fun release() {
                    super.release()
                    backingBitmap?.recycle()
                    backingBitmap = null
                    backingCanvas = null
                }
            }

            val editedItems = clipUris.map { uri ->
                EditedMediaItem.Builder(MediaItem.fromUri(uri)).build()
            }
            val sequence = EditedMediaItemSequence.Builder(editedItems).build()

            val videoEffects = if (cues.isNotEmpty()) {
                listOf(OverlayEffect(listOf(subtitleOverlay)))
            } else {
                emptyList()
            }

            val composition = Composition.Builder(listOf(sequence))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            // Transformer requires calls on Main thread
            withContext(Dispatchers.Main) {
                runTransformer(
                    context = appContext,
                    composition = composition,
                    outputPath = tempFile.absolutePath,
                    onProgress = { pct ->
                        onProgress("Рендер відео (GPU)…", (0.04f + pct * 0.90f).coerceIn(0.04f, 0.94f))
                    }
                )
            }

            onProgress("Збереження в Галерею…", 0.96f)
            val saved = withContext(Dispatchers.IO) {
                saveMp4ToGallery(appContext, tempFile)
            }
            onProgress("Готово!", 1f)
            return saved
        } finally {
            tempFile.delete()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun runTransformer(
        context: Context,
        composition: Composition,
        outputPath: String,
        onProgress: (Float) -> Unit
    ) = suspendCancellableCoroutine<Unit> { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        val progressHolder = ProgressHolder()
        var finished = false

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished = true
                    if (cont.isActive) {
                        onProgress(1f)
                        cont.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    finished = true
                    if (cont.isActive) {
                        cont.resumeWithException(exportException)
                    }
                }
            })
            .build()

        val progressRunnable = object : Runnable {
            override fun run() {
                if (finished || !cont.isActive) return
                val state = transformer.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                }
                mainHandler.postDelayed(this, 120L)
            }
        }

        cont.invokeOnCancellation {
            finished = true
            mainHandler.removeCallbacks(progressRunnable)
            mainHandler.post {
                try {
                    transformer.cancel()
                } catch (_: Throwable) {}
            }
        }

        try {
            transformer.start(composition, outputPath)
            mainHandler.postDelayed(progressRunnable, 150L)
        } catch (t: Throwable) {
            finished = true
            mainHandler.removeCallbacks(progressRunnable)
            if (cont.isActive) {
                if (t is CancellationException) cont.cancel(t) else cont.resumeWithException(t)
            }
        }
    }

    private fun saveMp4ToGallery(context: Context, sourceFile: File): SavedExport {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "SubCraft_Shorts_$stamp.mp4"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SubCraft")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Не вдалося створити файл у Галереї.")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Не вдалося записати відео у Галерею.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
            }
        } catch (t: Throwable) {
            resolver.delete(itemUri, null, null)
            throw t
        }

        return SavedExport(
            galleryUri = itemUri,
            displayName = displayName,
            sizeBytes = sourceFile.length()
        )
    }
}
