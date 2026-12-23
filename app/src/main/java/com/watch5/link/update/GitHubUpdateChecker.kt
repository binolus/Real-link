package com.watch5.link.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.watch5.link.protocol.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class GitHubUpdateChecker(private val context: Context) {

    suspend fun checkLatestRelease(repoSlug: String, currentVersion: String): Result<UpdateInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
                require(cleanSlug.contains("/")) { "Use owner/repo format (for example: username/real-link)" }

                val conn = (URL("https://api.github.com/repos/$cleanSlug/releases/latest").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Real-link-Android/$currentVersion")
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }

                val code = conn.responseCode
                if (code == 404) {
                    error("No GitHub release published yet for $cleanSlug")
                }
                if (code !in 200..299) {
                    error("GitHub API returned HTTP $code")
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                val notes = json.optString("body", "").trim()
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                            break
                        }
                    }
                }

                UpdateInfo(
                    versionTag = tag.ifBlank { currentVersion },
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl,
                    isNewer = isRemoteVersionNewer(tag, currentVersion)
                )
            }
        }

    suspend fun downloadAndTriggerInstall(apkUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(dir, "real-link-update.apk")

                val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                if (conn.responseCode !in 200..299) {
                    error("APK download failed (HTTP ${conn.responseCode})")
                }
                conn.inputStream.use { input ->
                    apkFile.outputStream().use { output -> input.copyTo(output) }
                }
                conn.disconnect()

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(installIntent)
            }
        }

    companion object {
        fun isRemoteVersionNewer(remoteTag: String, currentVersion: String): Boolean {
            val remote = parseSemver(remoteTag)
            val current = parseSemver(currentVersion)
            for (i in 0 until 3) {
                if (remote[i] != current[i]) return remote[i] > current[i]
            }
            return false
        }

        private fun parseSemver(raw: String): IntArray {
            val parts = raw.trim().removePrefix("v").removePrefix("V").split(".")
            return IntArray(3) { idx ->
                parts.getOrNull(idx)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
            }
        }
    }
}
