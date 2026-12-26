package com.mangustpro.subcraft.stt

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class ModelDownloadProgress(
    val phase: String,
    val progress: Float,
    val detail: String,
    val speedMbps: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

object ModelManager {

    const val MODEL_NAME = "NVIDIA Parakeet-TDT-0.6B v3 (int8)"

    // Primary: Direct uncompressed files on HuggingFace CDN (supports HTTP 206 Range + 6 parallel streams, zero bzip2 CPU overhead!)
    private const val HF_BASE_URL =
        "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main"

    // Fallback: Official GitHub Release tar.bz2 (also supports HTTP 206 Range resume!)
    const val MODEL_ARCHIVE_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2"

    data class ModelFileSpec(
        val name: String,
        val fallbackSizeBytes: Long,
        val splitChunks: Int
    )

    private val DIRECT_FILES = listOf(
        ModelFileSpec("tokens.txt", 93_939L, 1),
        ModelFileSpec("joiner.int8.onnx", 6_355_277L, 1),
        ModelFileSpec("decoder.int8.onnx", 11_845_274L, 1),
        ModelFileSpec("encoder.int8.onnx", 653_312_901L, 16) // 16 chunks x ~40MB downloaded via 6 parallel streams
    )

    private val REQUIRED_FILES = DIRECT_FILES.map { it.name }
    private const val PARALLEL_CONNECTIONS = 6
    private const val IO_BUFFER_BYTES = 256 * 1024 // 256 KB buffer for high-throughput Wi-Fi/5G

    fun getModelDir(context: Context): File = File(context.filesDir, "models/parakeet-v3")
    fun getPartDir(context: Context): File = File(context.filesDir, "models/parakeet-v3.part")
    private fun getFallbackArchiveFile(context: Context): File = File(context.filesDir, "models/parakeet-v3.tar.bz2.part")

    fun isModelReady(context: Context): Boolean {
        val dir = getModelDir(context)
        return REQUIRED_FILES.all { name ->
            val f = File(dir, name)
            f.exists() && f.length() > 1024L
        }
    }

    fun getModelSizeBytes(context: Context): Long {
        val dir = getModelDir(context)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * Returns how many bytes of a previous paused/interrupted download are preserved on disk for resume.
     */
    fun getResumableBytes(context: Context): Long {
        val partDir = getPartDir(context)
        var sum = 0L
        if (partDir.exists()) {
            sum += partDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        val fallback = getFallbackArchiveFile(context)
        if (fallback.exists()) {
            sum += fallback.length()
        }
        return sum
    }

    fun deleteModel(context: Context) {
        getModelDir(context).deleteRecursively()
        getPartDir(context).deleteRecursively()
        File(context.filesDir, "models/parakeet-v3.tmp").deleteRecursively()
        getFallbackArchiveFile(context).delete()
        File(context.cacheDir, "parakeet-v3.tar.bz2.part").delete()
    }

    /**
     * Downloads Parakeet v3 using 6 parallel HTTP Range streams with full byte-level resume.
     * Partial chunks are ALWAYS kept on pause or network drop so restarting resumes seamlessly!
     */
    suspend fun downloadAndExtractModel(
        context: Context,
        onProgress: (ModelDownloadProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (isModelReady(context)) {
            onProgress(ModelDownloadProgress("Готово", 1f, "Parakeet v3 вже встановлено"))
            return@withContext
        }

        File(context.filesDir, "models").mkdirs()

        try {
            downloadDirectMultiStream(context, onProgress)
            return@withContext
        } catch (ce: CancellationException) {
            // Preserve partial files for instant resume!
            throw ce
        } catch (_: Throwable) {
            // If HuggingFace mirror fails (e.g. ISP/DNS issue), fall back to GitHub tar.bz2 with Range resume
            currentCoroutineContext().ensureActive()
            onProgress(
                ModelDownloadProgress(
                    phase = "Перемикання на дзеркало GitHub…",
                    progress = 0.02f,
                    detail = "Докачка з резервного сервера…"
                )
            )
            downloadFallbackGitHubTarBz2(context, onProgress)
        }
    }

    private suspend fun downloadDirectMultiStream(
        context: Context,
        onProgress: (ModelDownloadProgress) -> Unit
    ) = coroutineScope {
        val partDir = getPartDir(context).apply { mkdirs() }
        val targetDir = getModelDir(context)

        onProgress(
            ModelDownloadProgress(
                phase = "Підключення до CDN (6 потоків)…",
                progress = 0.01f,
                detail = "Перевірка файлів для докачки…"
            )
        )

        // Probe exact sizes & final redirected CDN URLs for each file
        data class ResolvedSpec(
            val spec: ModelFileSpec,
            val directUrl: String,
            val totalSize: Long,
            val supportsRange: Boolean
        )

        val resolved = DIRECT_FILES.map { spec ->
            async(Dispatchers.IO) {
                val url = "$HF_BASE_URL/${spec.name}"
                val probe = probeRemoteFile(url, spec.fallbackSizeBytes)
                ResolvedSpec(
                    spec = spec,
                    directUrl = probe.finalUrl,
                    totalSize = probe.contentLength,
                    supportsRange = probe.acceptRanges
                )
            }
        }.awaitAll()

        val grandTotalBytes = resolved.sumOf { it.totalSize }.coerceAtLeast(1L)

        // Build download tasks (small files as 1 task, encoder.int8.onnx split into 16 resumable chunks)
        data class ChunkTask(
            val fileName: String,
            val directUrl: String,
            val fallbackUrl: String,
            val outFile: File,
            val rangeStart: Long,
            val rangeEnd: Long, // inclusive
            val useRange: Boolean
        ) {
            val expectedLen: Long get() = (rangeEnd - rangeStart) + 1L
        }

        val tasks = mutableListOf<ChunkTask>()
        val encoderChunks = mutableListOf<File>()
        var initialDoneBytes = 0L

        for (r in resolved) {
            val finalFile = File(partDir, r.spec.name)
            // If file already completely assembled in partDir, skip completely!
            if (finalFile.exists() && finalFile.length() == r.totalSize) {
                initialDoneBytes += r.totalSize
                continue
            }

            if (r.spec.splitChunks > 1 && r.supportsRange && r.totalSize > 16L * 1024 * 1024) {
                val chunkCount = r.spec.splitChunks
                val chunkSize = r.totalSize / chunkCount
                for (i in 0 until chunkCount) {
                    val start = i * chunkSize
                    val end = if (i == chunkCount - 1) r.totalSize - 1L else (start + chunkSize - 1L)
                    val chunkFile = File(partDir, "${r.spec.name}.chunk_%02d".format(Locale.US, i))
                    encoderChunks.add(chunkFile)

                    val expected = (end - start) + 1L
                    val existing = if (chunkFile.exists()) chunkFile.length() else 0L
                    if (existing > expected) {
                        chunkFile.delete()
                    } else {
                        initialDoneBytes += existing
                    }

                    if (existing != expected) {
                        tasks.add(
                            ChunkTask(
                                fileName = r.spec.name,
                                directUrl = r.directUrl,
                                fallbackUrl = "$HF_BASE_URL/${r.spec.name}",
                                outFile = chunkFile,
                                rangeStart = start,
                                rangeEnd = end,
                                useRange = true
                            )
                        )
                    }
                }
            } else {
                val existing = if (finalFile.exists()) finalFile.length() else 0L
                if (existing > r.totalSize) {
                    finalFile.delete()
                } else {
                    initialDoneBytes += existing
                }
                tasks.add(
                    ChunkTask(
                        fileName = r.spec.name,
                        directUrl = r.directUrl,
                        fallbackUrl = "$HF_BASE_URL/${r.spec.name}",
                        outFile = finalFile,
                        rangeStart = 0L,
                        rangeEnd = r.totalSize - 1L,
                        useRange = r.supportsRange
                    )
                )
            }
        }

        val downloadedAtomic = AtomicLong(initialDoneBytes)
        val sessionBytesAtomic = AtomicLong(0L)
        val startMs = System.currentTimeMillis()
        val lastReportMs = AtomicLong(0L)

        fun reportProgress(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastReportMs.get()
            if (!force && now - prev < 180L) return
            if (!force && !lastReportMs.compareAndSet(prev, now)) return

            val done = downloadedAtomic.get().coerceAtMost(grandTotalBytes)
            val frac = (done.toFloat() / grandTotalBytes.toFloat()).coerceIn(0f, 1f)
            val elapsedSec = ((now - startMs).coerceAtLeast(250L)) / 1000f
            val speedBytesPerSec = sessionBytesAtomic.get() / elapsedSec
            val speedMBs = speedBytesPerSec / (1024f * 1024f)

            val doneMb = done / (1024f * 1024f)
            val totalMb = grandTotalBytes / (1024f * 1024f)
            val etaStr = if (speedBytesPerSec > 50_000f && done < grandTotalBytes) {
                val remSec = ((grandTotalBytes - done) / speedBytesPerSec).toInt().coerceAtLeast(1)
                if (remSec >= 60) " • ~${remSec / 60} хв ${remSec % 60} с" else " • ~${remSec} с"
            } else {
                ""
            }
            val speedStr = if (speedMBs >= 0.1f) String.format(Locale.US, " • %.1f МБ/с", speedMBs) else ""

            onProgress(
                ModelDownloadProgress(
                    phase = "Завантаження Parakeet v3…",
                    progress = frac * 0.94f,
                    detail = String.format(Locale.US, "%.0f / %.0f МБ%s%s", doneMb, totalMb, speedStr, etaStr),
                    speedMbps = speedMBs,
                    downloadedBytes = done,
                    totalBytes = grandTotalBytes
                )
            )
        }

        reportProgress(force = true)

        val semaphore = Semaphore(PARALLEL_CONNECTIONS)
        tasks.map { task ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    downloadChunkWithRetry(
                        primaryUrl = task.directUrl,
                        fallbackUrl = task.fallbackUrl,
                        outFile = task.outFile,
                        rangeStart = task.rangeStart,
                        rangeEnd = task.rangeEnd,
                        useRange = task.useRange,
                        onDeltaBytes = { delta ->
                            downloadedAtomic.addAndGet(delta)
                            sessionBytesAtomic.addAndGet(delta)
                            reportProgress()
                        }
                    )
                }
            }
        }.awaitAll()

        currentCoroutineContext().ensureActive()

        // Assemble encoder.int8.onnx from chunks if split
        val encoderSpec = resolved.first { it.spec.name == "encoder.int8.onnx" }
        val encoderFile = File(partDir, "encoder.int8.onnx")
        if (!(encoderFile.exists() && encoderFile.length() == encoderSpec.totalSize) && encoderChunks.isNotEmpty()) {
            onProgress(
                ModelDownloadProgress(
                    phase = "Збірка моделі…",
                    progress = 0.95f,
                    detail = "Фінальна перевірка файлів…",
                    downloadedBytes = grandTotalBytes,
                    totalBytes = grandTotalBytes
                )
            )
            val assembleTmp = File(partDir, "encoder.int8.onnx.assembling")
            val buf = ByteArray(1024 * 1024) // 1 MB fast copy buffer
            FileOutputStream(assembleTmp).use { fos ->
                encoderChunks.forEachIndexed { idx, chunk ->
                    currentCoroutineContext().ensureActive()
                    FileInputStream(chunk).use { fis ->
                        while (true) {
                            val n = fis.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                        }
                    }
                    onProgress(
                        ModelDownloadProgress(
                            phase = "Збірка моделі…",
                            progress = 0.95f + 0.04f * ((idx + 1f) / encoderChunks.size),
                            detail = "Об'єднання частин ${idx + 1}/${encoderChunks.size}…",
                            downloadedBytes = grandTotalBytes,
                            totalBytes = grandTotalBytes
                        )
                    )
                }
            }
            if (assembleTmp.length() != encoderSpec.totalSize) {
                assembleTmp.delete()
                throw IllegalStateException("Розмір encoder.int8.onnx не співпадає (${assembleTmp.length()} != ${encoderSpec.totalSize})")
            }
            if (encoderFile.exists()) encoderFile.delete()
            if (!assembleTmp.renameTo(encoderFile)) {
                assembleTmp.copyTo(encoderFile, overwrite = true)
                assembleTmp.delete()
            }
            encoderChunks.forEach { it.delete() }
        }

        // Verify all 4 files exist and match size
        val valid = REQUIRED_FILES.all { name ->
            val f = File(partDir, name)
            f.exists() && f.length() > 1024L
        }
        if (!valid) {
            throw IllegalStateException("Не всі файли моделі завантажились повністю.")
        }

        // Move atomically into final model dir
        if (targetDir.exists()) targetDir.deleteRecursively()
        if (!partDir.renameTo(targetDir)) {
            partDir.copyRecursively(targetDir, overwrite = true)
            partDir.deleteRecursively()
        }
        getFallbackArchiveFile(context).delete()

        onProgress(
            ModelDownloadProgress(
                phase = "Готово",
                progress = 1f,
                detail = "Parakeet v3 встановлено локально ✓",
                downloadedBytes = grandTotalBytes,
                totalBytes = grandTotalBytes
            )
        )
    }

    private data class RemoteProbe(
        val finalUrl: String,
        val contentLength: Long,
        val acceptRanges: Boolean
    )

    private suspend fun probeRemoteFile(startUrl: String, fallbackSize: Long): RemoteProbe {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < 8) {
            currentCoroutineContext().ensureActive()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SubCraft-Shorts-Android/1.0.1")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Немає Location при редіректі ($code)")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code при перевірці файлу моделі")
                }
                val len = conn.contentLengthLong.takeIf { it > 0L } ?: fallbackSize
                val ranges = conn.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                return RemoteProbe(currentUrl, len, ranges)
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Забагато перенаправлень при перевірці CDN")
    }

    private suspend fun downloadChunkWithRetry(
        primaryUrl: String,
        fallbackUrl: String,
        outFile: File,
        rangeStart: Long,
        rangeEnd: Long,
        useRange: Boolean,
        onDeltaBytes: (Long) -> Unit
    ) {
        val expectedLen = (rangeEnd - rangeStart) + 1L
        var lastErr: Throwable? = null
        var activeUrl = primaryUrl

        for (attempt in 1..5) {
            currentCoroutineContext().ensureActive()
            val existing = if (outFile.exists()) outFile.length() else 0L
            if (existing == expectedLen) return
            if (existing > expectedLen) {
                outFile.delete()
            }
            val currentOffset = if (outFile.exists()) outFile.length() else 0L
            val reqStart = rangeStart + currentOffset

            try {
                streamRangeIntoFile(
                    startUrl = activeUrl,
                    outFile = outFile,
                    append = currentOffset > 0L && useRange,
                    rangeStart = if (useRange) reqStart else null,
                    rangeEnd = if (useRange) rangeEnd else null,
                    onDeltaBytes = onDeltaBytes
                )
                if (outFile.length() == expectedLen) return
                lastErr = IllegalStateException("Неповний фрагмент (${outFile.length()}/$expectedLen)")
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastErr = t
                // On retry, re-resolve signed CDN URL from fallbackUrl in case signed URL expired
                if (attempt >= 2) {
                    activeUrl = fallbackUrl
                }
                delay(attempt * 800L)
            }
        }
        throw lastErr ?: IllegalStateException("Не вдалося завантажити фрагмент моделі")
    }

    private suspend fun streamRangeIntoFile(
        startUrl: String,
        outFile: File,
        append: Boolean,
        rangeStart: Long?,
        rangeEnd: Long?,
        onDeltaBytes: (Long) -> Unit
    ) {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < 8) {
            currentCoroutineContext().ensureActive()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SubCraft-Shorts-Android/1.0.1")
                setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart != null && rangeEnd != null) {
                    setRequestProperty("Range", "bytes=$rangeStart-$rangeEnd")
                }
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IllegalStateException("Редірект без Location ($code)")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code при завантаженні")
                }

                // If server ignored Range and returned 200 OK instead of 206, overwrite from start
                val shouldAppend = append && code == 206
                if (!shouldAppend && append && outFile.exists()) {
                    val lost = outFile.length()
                    outFile.delete()
                    if (lost > 0L) onDeltaBytes(-lost)
                }

                val buffer = ByteArray(IO_BUFFER_BYTES)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile, shouldAppend).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            onDeltaBytes(n.toLong())
                        }
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Забагато перенаправлень під час завантаження")
    }

    /**
     * Fallback: Resumable GitHub Releases .tar.bz2 download + atomic extraction.
     */
    private suspend fun downloadFallbackGitHubTarBz2(
        context: Context,
        onProgress: (ModelDownloadProgress) -> Unit
    ) {
        val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
        val archiveFile = getFallbackArchiveFile(context)
        val tmpDir = File(modelsRoot, "parakeet-v3.tmp")
        val targetDir = getModelDir(context)

        val probe = probeRemoteFile(MODEL_ARCHIVE_URL, 466L * 1024 * 1024)
        val total = probe.contentLength
        var existing = if (archiveFile.exists()) archiveFile.length() else 0L
        if (existing > total) {
            archiveFile.delete()
            existing = 0L
        }

        val doneAtomic = AtomicLong(existing)
        val sessionBytes = AtomicLong(0L)
        val startMs = System.currentTimeMillis()
        val lastReport = AtomicLong(0L)

        if (existing < total) {
            downloadChunkWithRetry(
                primaryUrl = probe.finalUrl,
                fallbackUrl = MODEL_ARCHIVE_URL,
                outFile = archiveFile,
                rangeStart = 0L,
                rangeEnd = total - 1L,
                useRange = probe.acceptRanges,
                onDeltaBytes = { delta ->
                    val done = doneAtomic.addAndGet(delta).coerceAtMost(total)
                    val sBytes = sessionBytes.addAndGet(delta)
                    val now = System.currentTimeMillis()
                    if (now - lastReport.get() > 180L) {
                        lastReport.set(now)
                        val frac = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val speedMBs = (sBytes / ((now - startMs).coerceAtLeast(250L) / 1000f)) / 1048576f
                        onProgress(
                            ModelDownloadProgress(
                                phase = "Завантаження з GitHub…",
                                progress = frac * 0.78f,
                                detail = String.format(
                                    Locale.US,
                                    "%.0f / %.0f МБ • %.1f МБ/с",
                                    done / 1048576f,
                                    total / 1048576f,
                                    speedMBs
                                ),
                                speedMbps = speedMBs,
                                downloadedBytes = done,
                                totalBytes = total
                            )
                        )
                    }
                }
            )
        }

        currentCoroutineContext().ensureActive()
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()

        onProgress(ModelDownloadProgress("Розпакування архіву…", 0.80f, "Підготовка файлів нейромережі…"))
        val totalArchiveBytes = archiveFile.length().coerceAtLeast(1L)

        FileInputStream(archiveFile).use { fis ->
            val counting = CountingInputStream(fis)
            BufferedInputStream(counting, IO_BUFFER_BYTES).use { bis ->
                BZip2CompressorInputStream(bis, true).use { bzis ->
                    TarArchiveInputStream(bzis).use { tis ->
                        var entry = tis.nextEntry
                        val buffer = ByteArray(IO_BUFFER_BYTES)
                        while (entry != null) {
                            currentCoroutineContext().ensureActive()
                            if (!entry.isDirectory) {
                                val baseName = File(entry.name).name
                                if (baseName in REQUIRED_FILES) {
                                    val outFile = File(tmpDir, baseName)
                                    FileOutputStream(outFile).use { fos ->
                                        while (true) {
                                            currentCoroutineContext().ensureActive()
                                            val read = tis.read(buffer)
                                            if (read <= 0) break
                                            fos.write(buffer, 0, read)
                                            val frac = (counting.bytesRead.toFloat() / totalArchiveBytes).coerceIn(0f, 1f)
                                            onProgress(
                                                ModelDownloadProgress(
                                                    phase = "Розпакування архіву…",
                                                    progress = 0.80f + frac * 0.19f,
                                                    detail = "Файл: $baseName"
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            entry = tis.nextEntry
                        }
                    }
                }
            }
        }

        val valid = REQUIRED_FILES.all { name ->
            val f = File(tmpDir, name)
            f.exists() && f.length() > 1024L
        }
        if (!valid) {
            tmpDir.deleteRecursively()
            throw IllegalStateException("Архів моделі пошкоджений або неповний.")
        }

        if (targetDir.exists()) targetDir.deleteRecursively()
        if (!tmpDir.renameTo(targetDir)) {
            tmpDir.copyRecursively(targetDir, overwrite = true)
            tmpDir.deleteRecursively()
        }
        archiveFile.delete()
        getPartDir(context).deleteRecursively()

        onProgress(ModelDownloadProgress("Готово", 1f, "Parakeet v3 встановлено локально ✓"))
    }

    private class CountingInputStream(private val delegate: FileInputStream) : java.io.InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }

        override fun close() = delegate.close()
    }
}
