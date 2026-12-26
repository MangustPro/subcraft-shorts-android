package com.mangustpro.subcraft.stt

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class DecodedAudio(
    val samples: FloatArray,
    val sampleRate: Int = 16000,
    val durationSec: Float
)

/**
 * Pure Android MediaExtractor + MediaCodec decoder (zero FFmpeg bloat).
 * Decodes 1 or multiple videos into 16 kHz mono float PCM [-1, 1] for Parakeet v3.
 */
object AudioDecoder {

    private const val TARGET_SAMPLE_RATE = 16000

    suspend fun decodeClipsTo16kMono(
        context: Context,
        uris: List<Uri>,
        onProgress: (Float) -> Unit = {}
    ): DecodedAudio = withContext(Dispatchers.IO) {
        val parts = mutableListOf<FloatArray>()
        var totalSamples = 0

        uris.forEachIndexed { idx, uri ->
            currentCoroutineContext().ensureActive()
            val clipPcm = decodeSingleClip(context, uri) { clipFrac ->
                val overall = (idx.toFloat() + clipFrac) / uris.size.coerceAtLeast(1)
                onProgress(overall.coerceIn(0f, 1f))
            }
            parts.add(clipPcm)
            totalSamples += clipPcm.size
        }

        val combined = FloatArray(totalSamples)
        var offset = 0
        for (p in parts) {
            System.arraycopy(p, 0, combined, offset, p.size)
            offset += p.size
        }

        DecodedAudio(
            samples = combined,
            sampleRate = TARGET_SAMPLE_RATE,
            durationSec = combined.size.toFloat() / TARGET_SAMPLE_RATE
        )
    }

    private suspend fun decodeSingleClip(
        context: Context,
        uri: Uri,
        onProgress: (Float) -> Unit
    ): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }

            // If clip has no audio track (silent clip in a merge), return matching silence
            if (audioTrackIndex < 0 || inputFormat == null) {
                val durationMs = readDurationMs(context, uri)
                val silentSamples = ((durationMs / 1000.0) * TARGET_SAMPLE_RATE).roundToInt().coerceAtLeast(0)
                onProgress(1f)
                return FloatArray(silentSamples)
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                (readDurationMs(context, uri) * 1000L).coerceAtLeast(1L)
            }

            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            // Dynamic Float buffer for mono source samples
            val monoBuilder = FloatList(initialCapacity = 16000 * 30)

            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                            codec.queueInputBuffer(inIdx, 0, sampleSize, ptsUs, 0)
                            extractor.advance()
                            onProgress((ptsUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.95f))
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val frames = totalShorts / srcChannels
                            for (f in 0 until frames) {
                                var sum = 0f
                                for (c in 0 until srcChannels) {
                                    sum += shortBuf.get().toFloat() / 32768f
                                }
                                monoBuilder.add(sum / srcChannels)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                }
            }

            onProgress(1f)
            val mono = monoBuilder.toFloatArray()
            return if (srcSampleRate == TARGET_SAMPLE_RATE) {
                mono
            } else {
                resampleLinear(mono, srcSampleRate, TARGET_SAMPLE_RATE)
            }
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun resampleLinear(input: FloatArray, srcRate: Int, dstRate: Int): FloatArray {
        if (input.isEmpty() || srcRate <= 0) return FloatArray(0)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ceil(input.size / ratio).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val lastIdx = input.size - 1
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = floor(srcPos).toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceIn(0, lastIdx)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] * (1f - frac) + input[idx1] * frac
        }
        return out
    }

    private fun readDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }
    }

    private class FloatList(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(1024))
        private var size = 0

        fun add(v: Float) {
            if (size >= data.size) {
                val next = FloatArray(data.size * 2)
                System.arraycopy(data, 0, next, 0, size)
                data = next
            }
            data[size++] = v
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }
}
