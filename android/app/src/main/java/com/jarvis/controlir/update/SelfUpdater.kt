package com.jarvis.controlir.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.jarvis.controlir.BuildConfig
import com.jarvis.controlir.data.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val releaseNotes: String,
    val sizeBytes: Long,
    val source: String // "github" or "worker"
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val info: ReleaseInfo) : UpdateUiState
    data class Downloading(val info: ReleaseInfo, val progressPct: Int) : UpdateUiState
    data class ReadyToInstall(val info: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * 1-Tap In-App Self-Updater checking BOTH GitHub Releases and the private Worker /updates
 * manifest. Downloads the signed APK (same keystore + package ID) and launches Android's
 * native package installer so updates install in 1 tap without uninstalling or losing data.
 */
class SelfUpdater(
    private val context: Context,
    private val settings: AppSettings
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    suspend fun checkForUpdates(silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (!silent) _state.value = UpdateUiState.Checking

        val candidates = mutableListOf<ReleaseInfo>()

        // 1. Check GitHub Releases (canonical public channel)
        fetchGitHubLatest()?.let { candidates.add(it) }

        // 2. Check private Worker /updates/<TOKEN> manifest (fast instant channel)
        fetchWorkerManifest()?.let { candidates.add(it) }

        val newer = candidates
            .filter { isNewerThanInstalled(it) }
            .maxWithOrNull(compareBy<ReleaseInfo> { it.versionCode }.thenBy { semverScore(it.versionName) })

        if (newer != null) {
            _state.value = UpdateUiState.Available(newer)
        } else if (!silent) {
            _state.value = UpdateUiState.UpToDate
        }
    }

    private fun fetchGitHubLatest(): ReleaseInfo? {
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (repo.isEmpty()) return null
        return try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "JarvisControlIR/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val tag = json.optString("tag_name").removePrefix("v").trim()
                if (tag.isEmpty()) return null
                val assets = json.optJSONArray("assets") ?: return null
                var apkUrl = ""
                var size = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        size = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isEmpty()) return null
                val notes = json.optString("body").trim().take(240)
                ReleaseInfo(
                    versionName = tag,
                    versionCode = semverToApproxCode(tag),
                    apkUrl = apkUrl,
                    releaseNotes = notes.ifBlank { "New signed update ready to install." },
                    sizeBytes = size,
                    source = "github"
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchWorkerManifest(): ReleaseInfo? {
        val url = settings.snapshot.value.updatesUrl
        if (url.isBlank()) return null
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-store")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val vName = json.optString("versionName").trim()
                val vCode = json.optInt("versionCode", 0)
                val apkUrl = json.optString("apkUrl").trim()
                if (vName.isEmpty() || apkUrl.isEmpty()) return null
                val resolvedUrl = if (apkUrl.startsWith("/")) {
                    settings.snapshot.value.cleanBaseUrl + apkUrl
                } else {
                    apkUrl
                }
                ReleaseInfo(
                    versionName = vName,
                    versionCode = vCode,
                    apkUrl = resolvedUrl,
                    releaseNotes = json.optString("releaseNotes", "New update ready.").trim().take(240),
                    sizeBytes = json.optLong("sizeBytes", 0L),
                    source = "worker"
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun downloadAndInstall(info: ReleaseInfo) = withContext(Dispatchers.IO) {
        _state.value = UpdateUiState.Downloading(info, 0)
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetApk = File(updatesDir, "jarvis-control-ir-${info.versionName}.apk")
            if (targetApk.exists()) targetApk.delete()

            val req = Request.Builder()
                .url(info.apkUrl)
                .header("User-Agent", "JarvisControlIR/${BuildConfig.VERSION_NAME}")
                .build()

            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    _state.value = UpdateUiState.Error("Download failed (HTTP ${resp.code})")
                    return@withContext
                }
                val body = resp.body ?: run {
                    _state.value = UpdateUiState.Error("Empty APK download response")
                    return@withContext
                }
                val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(targetApk).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var read: Int
                        var lastPct = -1
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    _state.value = UpdateUiState.Downloading(info, pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!targetApk.exists() || targetApk.length() < 1024) {
                _state.value = UpdateUiState.Error("Downloaded APK is incomplete.")
                return@withContext
            }

            _state.value = UpdateUiState.ReadyToInstall(info, targetApk)
            withContext(Dispatchers.Main) {
                launchApkInstaller(targetApk)
            }
        } catch (t: Throwable) {
            _state.value = UpdateUiState.Error("Update failed: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun launchApkInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    private fun isNewerThanInstalled(info: ReleaseInfo): Boolean {
        val currentSemver = semverScore(BuildConfig.VERSION_NAME)
        val candidateSemver = semverScore(info.versionName)
        if (candidateSemver > currentSemver) return true
        return info.source == "worker" && info.versionCode > BuildConfig.VERSION_CODE
    }

    companion object {
        internal fun semverScore(version: String): Long {
            val parts = version.removePrefix("v").substringBefore("-").split(".")
            val maj = parts.getOrNull(0)?.toLongOrNull() ?: 0L
            val min = parts.getOrNull(1)?.toLongOrNull() ?: 0L
            val pat = parts.getOrNull(2)?.toLongOrNull() ?: 0L
            return maj * 1_000_000L + min * 1_000L + pat
        }

        private fun semverToApproxCode(version: String): Int {
            val parts = version.removePrefix("v").substringBefore("-").split(".")
            val maj = parts.getOrNull(0)?.toIntOrNull() ?: 1
            val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val pat = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return maj * 10000 + min * 100 + pat
        }
    }
}
