package com.mangustpro.subcraft.stt

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.mangustpro.subcraft.model.SubtitleCue
import com.mangustpro.subcraft.model.TimedWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

/**
 * Local on-device NVIDIA Parakeet-TDT-0.6B v3 (int8) engine powered by sherpa-onnx.
 * Native Ukrainian + mixed English terms (Uklon, IBAN, TikTok) with word-level timestamps.
 */
class ParakeetEngine(private val context: Context) {

    private val mutex = Mutex()
    private var recognizer: OfflineRecognizer? = null

    suspend fun transcribe(
        samples: FloatArray,
        sampleRate: Int = 16000,
        maxWordsPerCue: Int = 3,
        applyAutoKeywords: Boolean = true,
        onProgress: (phase: String, fraction: Float) -> Unit
    ): List<SubtitleCue> = withContext(Dispatchers.Default) {
        if (samples.isEmpty()) return@withContext emptyList()

        onProgress("Завантаження Parakeet v3 у пам'ять…", 0.05f)
        val rec = getOrInitRecognizer()
        currentCoroutineContext().ensureActive()

        // Split audio > 70s at quiet valleys to keep RAM low and allow fast cancellation
        val chunks = splitIntoQuietChunks(samples, sampleRate, maxChunkSec = 65)
        val allWords = mutableListOf<TimedWord>()

        chunks.forEachIndexed { idx, (startSample, endSample) ->
            currentCoroutineContext().ensureActive()
            val pctBase = 0.12f + 0.84f * (idx.toFloat() / chunks.size.coerceAtLeast(1))
            onProgress(
                if (chunks.size == 1) "Розпізнавання мовлення…" else "Розпізнавання частини ${idx + 1}/${chunks.size}…",
                pctBase
            )

            val slice = if (startSample == 0 && endSample == samples.size) {
                samples
            } else {
                samples.copyOfRange(startSample, endSample)
            }

            val result = mutex.withLock {
                val stream = rec.createStream()
                try {
                    stream.acceptWaveform(slice, sampleRate)
                    rec.decode(stream)
                    rec.getResult(stream)
                } finally {
                    stream.release()
                }
            }

            currentCoroutineContext().ensureActive()
            val offsetSec = startSample.toFloat() / sampleRate.toFloat()
            val chunkWords = TextUtils.mergeParakeetTokensToWords(
                tokens = result.tokens,
                timestamps = result.timestamps,
                durations = result.durations,
                timeOffsetSec = offsetSec
            )
            allWords.addAll(chunkWords)
        }

        onProgress("Форматування субтитрів…", 0.98f)
        TextUtils.chunkWordsIntoCues(
            words = allWords,
            maxWords = maxWordsPerCue,
            applyAutoKeywords = applyAutoKeywords
        )
    }

    private suspend fun getOrInitRecognizer(): OfflineRecognizer = mutex.withLock {
        recognizer?.let { return it }

        if (!ModelManager.isModelReady(context)) {
            throw IllegalStateException("Модель Parakeet v3 ще не завантажена.")
        }

        val dir = ModelManager.getModelDir(context)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = File(dir, "encoder.int8.onnx").absolutePath,
                    decoder = File(dir, "decoder.int8.onnx").absolutePath,
                    joiner = File(dir, "joiner.int8.onnx").absolutePath
                ),
                tokens = File(dir, "tokens.txt").absolutePath,
                numThreads = threads,
                debug = false,
                provider = "cpu",
                modelType = "nemo_transducer"
            ),
            decodingMethod = "greedy_search"
        )

        val created = OfflineRecognizer(assetManager = null, config = config)
        recognizer = created
        created
    }

    fun release() {
        recognizer?.release()
        recognizer = null
    }

    /**
     * Splits long audio at lowest-energy 100ms valleys near maxChunkSec so words aren't cut in half.
     */
    private fun splitIntoQuietChunks(
        samples: FloatArray,
        sampleRate: Int,
        maxChunkSec: Int
    ): List<Pair<Int, Int>> {
        val maxSamples = maxChunkSec * sampleRate
        if (samples.size <= maxSamples + 10 * sampleRate) {
            return listOf(0 to samples.size)
        }

        val chunks = mutableListOf<Pair<Int, Int>>()
        var start = 0
        val winSize = (sampleRate * 0.1f).toInt().coerceAtLeast(160) // 100ms window

        while (start < samples.size) {
            val remaining = samples.size - start
            if (remaining <= maxSamples + 10 * sampleRate) {
                chunks.add(start to samples.size)
                break
            }

            // Search for quietest spot between [maxChunkSec - 12s, maxChunkSec]
            val searchStart = (start + (maxChunkSec - 12) * sampleRate).coerceAtMost(samples.size - winSize)
            val searchEnd = (start + maxSamples).coerceAtMost(samples.size - winSize)
            var bestPos = searchEnd
            var minEnergy = Float.MAX_VALUE

            var pos = searchStart
            while (pos < searchEnd) {
                var energy = 0f
                val end = min(pos + winSize, samples.size)
                for (i in pos until end) {
                    val v = samples[i]
                    energy += v * v
                }
                if (energy < minEnergy) {
                    minEnergy = energy
                    bestPos = pos + winSize / 2
                }
                pos += winSize
            }

            chunks.add(start to bestPos)
            start = bestPos
        }

        return chunks
    }
}
