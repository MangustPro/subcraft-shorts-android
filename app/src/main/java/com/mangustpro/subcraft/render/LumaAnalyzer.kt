package com.mangustpro.subcraft.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Compact vertical brightness profile sampled across the video(s) once.
 * Stores 8 vertical bands per timestamp so dragging subtitle Y updates adaptive contrast instantaneously!
 */
class LumaBandMap(
    private val timesSec: FloatArray,
    private val bands: Array<FloatArray> // [timeIdx][bandIdx 0..7] -> luma 0..1
) {
    fun sampleLuma(timeSec: Float, yFraction: Float): Float {
        if (timesSec.isEmpty()) return 0.25f
        val bandIdx = (yFraction.coerceIn(0f, 0.999f) * BANDS).toInt().coerceIn(0, BANDS - 1)

        // Binary search nearest time sample
        var lo = 0
        var hi = timesSec.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (timesSec[mid] < timeSec) lo = mid + 1 else hi = mid
        }
        val idx = lo
        if (idx == 0) return bands[0][bandIdx]
        val prevIdx = idx - 1
        val t0 = timesSec[prevIdx]
        val t1 = timesSec[idx]
        val alpha = if (t1 > t0) ((timeSec - t0) / (t1 - t0)).coerceIn(0f, 1f) else 0f
        return bands[prevIdx][bandIdx] * (1f - alpha) + bands[idx][bandIdx] * alpha
    }

    companion object {
        const val BANDS = 8
    }
}

object LumaAnalyzer {

    /**
     * Quickly samples ~1 frame every 1.5s at tiny 72x128 resolution to compute 8 vertical luma bands.
     * Usually completes in < 1 second for a 60s Shorts video.
     */
    suspend fun analyzeClips(
        context: Context,
        uris: List<Uri>,
        clipDurationsMs: List<Long>
    ): LumaBandMap = withContext(Dispatchers.IO) {
        val times = mutableListOf<Float>()
        val allBands = mutableListOf<FloatArray>()
        var offsetMs = 0L

        uris.forEachIndexed { idx, uri ->
            currentCoroutineContext().ensureActive()
            val clipDurMs = clipDurationsMs.getOrElse(idx) { 0L }.coerceAtLeast(1000L)
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val stepMs = when {
                    clipDurMs <= 30_000L -> 1200L
                    clipDurMs <= 120_000L -> 2000L
                    else -> 3500L
                }
                var tMs = 200L
                while (tMs < clipDurMs) {
                    currentCoroutineContext().ensureActive()
                    val bmp = extractTinyFrame(retriever, tMs * 1000L)
                    if (bmp != null) {
                        times.add((offsetMs + tMs) / 1000f)
                        allBands.add(computeVerticalBands(bmp))
                        bmp.recycle()
                    }
                    tMs += stepMs
                }
            } catch (_: Throwable) {
                // Non-fatal: fallback to default luma
            } finally {
                try { retriever.release() } catch (_: Throwable) {}
            }
            offsetMs += clipDurMs
        }

        LumaBandMap(times.toFloatArray(), allBands.toTypedArray())
    }

    private fun extractTinyFrame(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    72,
                    128
                )
            } else {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeVerticalBands(bmp: Bitmap): FloatArray {
        val w = bmp.width
        val h = bmp.height
        val out = FloatArray(LumaBandMap.BANDS) { 0.25f }
        if (w <= 0 || h <= 0) return out

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        val xStart = (w * 0.12f).toInt().coerceIn(0, w - 1)
        val xEnd = (w * 0.88f).toInt().coerceIn(xStart + 1, w)
        val bandH = (h / LumaBandMap.BANDS).coerceAtLeast(1)

        for (b in 0 until LumaBandMap.BANDS) {
            val yStart = b * bandH
            val yEnd = if (b == LumaBandMap.BANDS - 1) h else min(h, (b + 1) * bandH)
            var sumLuma = 0.0
            var count = 0
            for (y in yStart until yEnd step 2) {
                val rowOff = y * w
                for (x in xStart until xEnd step 2) {
                    val c = pixels[rowOff + x]
                    val r = Color.red(c)
                    val g = Color.green(c)
                    val bl = Color.blue(c)
                    sumLuma += (0.2126 * r + 0.7152 * g + 0.0722 * bl) / 255.0
                    count++
                }
            }
            out[b] = if (count > 0) (sumLuma / count).toFloat().coerceIn(0f, 1f) else 0.25f
        }
        return out
    }
}
