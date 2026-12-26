package com.mangustpro.subcraft.stt

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object ModelManager {

    const val MODEL_NAME = "NVIDIA Parakeet-TDT-0.6B v3 (int8)"
    const val MODEL_ARCHIVE_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2"

    private val REQUIRED_FILES = listOf(
        "encoder.int8.onnx",
        "decoder.int8.onnx",
        "joiner.int8.onnx",
        "tokens.txt"
    )

    fun getModelDir(context: Context): File = File(context.filesDir, "models/parakeet-v3")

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

    fun deleteModel(context: Context) {
        getModelDir(context).deleteRecursively()
        File(context.filesDir, "models/parakeet-v3.tmp").deleteRecursively()
        File(context.cacheDir, "parakeet-v3.tar.bz2.part").delete()
    }

    suspend fun downloadAndExtractModel(
        context: Context,
        onProgress: (phase: String, progress: Float, detail: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val modelsRoot = File(context.filesDir, "models").apply { mkdirs() }
        val archiveFile = File(context.cacheDir, "parakeet-v3.tar.bz2.part")
        val tmpDir = File(modelsRoot, "parakeet-v3.tmp")
        val targetDir = getModelDir(context)

        try {
            if (archiveFile.exists()) archiveFile.delete()
            if (tmpDir.exists()) tmpDir.deleteRecursively()
            tmpDir.mkdirs()

            onProgress("Завантаження Parakeet v3…", 0.01f, "Підключення до GitHub…")
            downloadWithRedirects(MODEL_ARCHIVE_URL, archiveFile) { downloaded, total ->
                val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                val mbDone = downloaded / (1024f * 1024f)
                val mbTotal = if (total > 0L) total / (1024f * 1024f) else 466f
                onProgress(
                    "Завантаження Parakeet v3…",
                    frac * 0.78f,
                    String.format("%.0f / %.0f МБ", mbDone, mbTotal)
                )
            }

            currentCoroutineContext().ensureActive()
            onProgress("Розпакування моделі…", 0.80f, "Підготовка файлів нейромережі…")

            val totalArchiveBytes = archiveFile.length().coerceAtLeast(1L)
            var extractedFiles = 0

            FileInputStream(archiveFile).use { fis ->
                val countingStream = CountingInputStream(fis)
                BufferedInputStream(countingStream, 64 * 1024).use { bis ->
                    BZip2CompressorInputStream(bis, true).use { bzis ->
                        TarArchiveInputStream(bzis).use { tis ->
                            var entry = tis.nextEntry
                            val buffer = ByteArray(64 * 1024)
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
                                                val frac = (countingStream.bytesRead.toFloat() / totalArchiveBytes)
                                                    .coerceIn(0f, 1f)
                                                onProgress(
                                                    "Розпакування моделі…",
                                                    0.80f + frac * 0.19f,
                                                    "Файл: $baseName"
                                                )
                                            }
                                        }
                                        extractedFiles++
                                    }
                                }
                                entry = tis.nextEntry
                            }
                        }
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            val valid = REQUIRED_FILES.all { name ->
                val f = File(tmpDir, name)
                f.exists() && f.length() > 1024L
            }
            if (!valid || extractedFiles < REQUIRED_FILES.size) {
                throw IllegalStateException("Архів моделі пошкоджений або неповний.")
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!tmpDir.renameTo(targetDir)) {
                tmpDir.copyRecursively(targetDir, overwrite = true)
                tmpDir.deleteRecursively()
            }
            archiveFile.delete()
            onProgress("Готово", 1f, "Parakeet v3 встановлено локально")
        } catch (t: Throwable) {
            tmpDir.deleteRecursively()
            archiveFile.delete()
            throw t
        }
    }

    private suspend fun downloadWithRedirects(
        startUrl: String,
        destFile: File,
        onBytes: (downloaded: Long, total: Long) -> Unit
    ) {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < 8) {
            currentCoroutineContext().ensureActive()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SubCraft-Shorts-Android/1.0")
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
                    throw IllegalStateException("Помилка завантаження моделі (HTTP $code)")
                }

                val total = conn.contentLengthLong
                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                var lastReportMs = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs > 120L) {
                                lastReportMs = now
                                onBytes(downloaded, total)
                            }
                        }
                    }
                }
                onBytes(downloaded, total)
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Забагато перенаправлень під час завантаження моделі.")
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
