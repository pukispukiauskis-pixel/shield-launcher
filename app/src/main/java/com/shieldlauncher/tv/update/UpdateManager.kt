package com.shieldlauncher.tv.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import com.shieldlauncher.tv.BuildConfig
import com.shieldlauncher.tv.config.LauncherDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo, val progressPercent: Int) : UpdateUiState
    data class NeedsInstallPermission(val release: ReleaseInfo, val apkFile: File) : UpdateUiState
    data class Installing(val release: ReleaseInfo) : UpdateUiState
    data class Error(val message: String, val release: ReleaseInfo? = null) : UpdateUiState
}

class UpdateManager(
    private val context: Context,
) {
    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var pendingInstallApk: Pair<ReleaseInfo, File>? = null
    private var lastCheckElapsedMs: Long = 0L

    /**
     * Automatically re-checks GitHub Releases on launcher resume if enough time has elapsed
     * (important for a singleTask Home launcher whose onCreate only runs once per boot).
     */
    suspend fun checkForUpdatesIfStale(minIntervalMs: Long = 15 * 60 * 1000L) {
        val current = _state.value
        if (current is UpdateUiState.Checking ||
            current is UpdateUiState.Downloading ||
            current is UpdateUiState.Installing ||
            current is UpdateUiState.NeedsInstallPermission
        ) {
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (lastCheckElapsedMs == 0L || (now - lastCheckElapsedMs) >= minIntervalMs) {
            checkForUpdates(silentOnFailure = true)
        }
    }

    suspend fun checkForUpdates(silentOnFailure: Boolean = true) {
        val currentState = _state.value
        if (currentState is UpdateUiState.Downloading || currentState is UpdateUiState.Installing) {
            return
        }

        _state.value = UpdateUiState.Checking
        val result = withContext(Dispatchers.IO) { fetchLatestRelease() }

        result.fold(
            onSuccess = { release ->
                lastCheckElapsedMs = SystemClock.elapsedRealtime()
                if (release != null &&
                    VersionComparator.isNewer(release.tagName, BuildConfig.VERSION_NAME)
                ) {
                    _state.value = UpdateUiState.Available(release)
                } else {
                    _state.value = UpdateUiState.UpToDate
                }
            },
            onFailure = { error ->
                _state.value = if (silentOnFailure) {
                    UpdateUiState.Idle
                } else {
                    UpdateUiState.Error(error.message ?: "Nepavyko patikrinti atnaujinimų")
                }
            },
        )
    }

    suspend fun downloadAndInstall(release: ReleaseInfo) {
        when (val current = _state.value) {
            is UpdateUiState.Downloading, is UpdateUiState.Installing -> return

            is UpdateUiState.NeedsInstallPermission -> {
                if (current.apkFile.exists()) {
                    installApkOrRequestPermission(current.release, current.apkFile)
                    return
                }
            }

            else -> Unit
        }

        _state.value = UpdateUiState.Downloading(release, 0)
        val downloadResult = withContext(Dispatchers.IO) {
            downloadApk(release) { progress ->
                _state.value = UpdateUiState.Downloading(release, progress)
            }
        }

        downloadResult.fold(
            onSuccess = { apkFile ->
                installApkOrRequestPermission(release, apkFile)
            },
            onFailure = { error ->
                _state.value = UpdateUiState.Error(
                    message = error.message ?: "Nepavyko atsisiųsti APK",
                    release = release,
                )
            },
        )
    }

    /**
     * Call from Activity.onResume():
     * 1. If the user just granted "Install unknown apps", immediately launch the package installer.
     * 2. If the user canceled Android's package installer and returned, reset Installing -> Available.
     */
    fun resumePendingInstallIfPermitted() {
        val pending = pendingInstallApk
        if (pending != null) {
            val (release, apkFile) = pending
            if (!apkFile.exists()) {
                pendingInstallApk = null
                _state.value = UpdateUiState.Available(release)
                return
            }
            if (canInstallPackages()) {
                pendingInstallApk = null
                launchPackageInstaller(release, apkFile)
            }
            return
        }

        val current = _state.value
        if (current is UpdateUiState.Installing) {
            _state.value = UpdateUiState.Available(current.release)
        }
    }

    private fun openInstallUnknownAppsSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun installApkOrRequestPermission(release: ReleaseInfo, apkFile: File) {
        if (!canInstallPackages()) {
            pendingInstallApk = release to apkFile
            _state.value = UpdateUiState.NeedsInstallPermission(release, apkFile)
            openInstallUnknownAppsSettings()
            return
        }
        launchPackageInstaller(release, apkFile)
    }

    private fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    private fun launchPackageInstaller(release: ReleaseInfo, apkFile: File) {
        _state.value = UpdateUiState.Installing(release)
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("", apkUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(installIntent)
        }.onFailure { error ->
            _state.value = UpdateUiState.Error(
                message = error.message ?: "Nepavyko atidaryti diegimo vedlio",
                release = release,
            )
        }
    }

    private fun fetchLatestRelease(): Result<ReleaseInfo?> = runCatching {
        val apiUrl =
            "https://api.github.com/repos/${LauncherDefaults.GITHUB_OWNER}/${LauncherDefaults.GITHUB_REPO}/releases/latest"
        val connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            useCaches = false
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "ShieldLauncher/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@runCatching null
            }
            if (code !in 200..299) {
                error("GitHub API klaida (HTTP $code)")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            GitHubReleaseParser.parseLatestRelease(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadApk(
        release: ReleaseInfo,
        onProgress: (Int) -> Unit,
    ): Result<File> = runCatching {
        val updatesDir = File(context.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                file.delete()
            }
        }

        val safeName = release.apkName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "shield-launcher-${release.versionName}.apk" }
        val targetFile = File(updatesDir, safeName)

        val connection = openFollowingRedirects(release.apkDownloadUrl)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                error("Atsisiuntimo klaida (HTTP $code)")
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        } else if (lastReported != -1) {
                            lastReported = -1
                            onProgress(-1)
                        }
                    }
                    output.flush()
                }
            }
        } finally {
            connection.disconnect()
        }

        if (!targetFile.exists() || targetFile.length() == 0L) {
            error("Atsisiųstas APK failas tuščias")
        }
        targetFile
    }

    private fun openFollowingRedirects(urlString: String, maxRedirects: Int = 5): HttpURLConnection {
        var currentUrl = urlString
        repeat(maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "ShieldLauncher/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    error("Trūksta peradresavimo adreso")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        error("Per daug peradresavimų siunčiant atnaujinimą")
    }
}
