package com.mangustpro.subcraft.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.mangustpro.subcraft.BuildConfig
import com.mangustpro.subcraft.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object UpdateManager {

    /**
     * Compares semantic version strings like "v1.0.2" vs "1.0.0".
     * Returns true strictly when remote > current.
     */
    fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = parseSemVer(remote)
        val cParts = parseSemVer(current)
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun parseSemVer(raw: String): List<Int> {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split(".").map { seg -> seg.filter { it.isDigit() }.toIntOrNull() ?: 0 }
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
        repo: String = BuildConfig.GITHUB_REPO
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SubCraft-Shorts-Android/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code == 404) return@withContext null // No releases yet
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API повернув HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty()) return@withContext null

            val remoteVer = tagName.removePrefix("v").removePrefix("V")
            if (!isNewerVersion(remoteVer, currentVersion)) {
                return@withContext null
            }

            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apkUrl = ""
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isEmpty()) return@withContext null

            UpdateInfo(
                versionName = remoteVer,
                tagName = tagName,
                releaseNotes = json.optString("body", "").trim(),
                apkUrl = apkUrl,
                apkSizeBytes = apkSize,
                htmlUrl = json.optString("html_url", "https://github.com/$repo/releases")
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        update: UpdateInfo,
        onProgress: (fraction: Float, detail: String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean old cached APKs
        dir.listFiles()?.forEach { it.delete() }

        val target = File(dir, "SubCraft-Shorts-${update.versionName}.apk")
        val tmp = File(dir, "SubCraft-Shorts-${update.versionName}.apk.part")

        var currentUrl = update.apkUrl
        var redirects = 0
        try {
            while (redirects < 8) {
                currentCoroutineContext().ensureActive()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "SubCraft-Shorts-Android")
                }
                try {
                    val code = conn.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val loc = conn.getHeaderField("Location")
                            ?: throw IllegalStateException("Помилка перенаправлення ($code)")
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                        continue
                    }
                    if (code !in 200..299) {
                        throw IllegalStateException("Не вдалося завантажити APK (HTTP $code)")
                    }

                    val total = conn.contentLengthLong.takeIf { it > 0L } ?: update.apkSizeBytes
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastReport = 0L

                    conn.inputStream.use { input ->
                        FileOutputStream(tmp).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buf)
                                if (n <= 0) break
                                output.write(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastReport > 100L) {
                                    lastReport = now
                                    val frac = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                                    onProgress(
                                        frac,
                                        String.format("%.1f / %.1f МБ", downloaded / 1048576f, (total.coerceAtLeast(1L)) / 1048576f)
                                    )
                                }
                            }
                        }
                    }

                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                    onProgress(1f, "Завантаження завершено")
                    return@withContext target
                } finally {
                    conn.disconnect()
                }
            }
            throw IllegalStateException("Забагато перенаправлень при завантаженні оновлення.")
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    /**
     * Launches Android package installer for the downloaded APK.
     * Returns false if user must first enable "Install unknown apps" permission in system settings.
     */
    fun launchApkInstall(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
