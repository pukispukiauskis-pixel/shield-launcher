package com.shieldlauncher.tv.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import java.io.File

data class DynamicFolderScanResult(
    val hasPermission: Boolean,
    val folderExists: Boolean,
    val supportedFileNames: List<String>,
) {
    val detectedFileCount: Int get() = supportedFileNames.size
}

/**
 * Immutable file snapshot that includes [lastModified] and [sizeBytes] so same-path overwrites
 * (e.g., replacing `01_night.mp4` over SMB) invalidate Compose/ExoPlayer deduplication keys.
 */
data class ExternalWallpaperRef(
    val file: File,
    val lastModified: Long,
    val sizeBytes: Long,
) {
    val fingerprint: String
        get() = "${file.absolutePath}|$lastModified|$sizeBytes"

    companion object {
        fun fromFile(file: File): ExternalWallpaperRef {
            return ExternalWallpaperRef(
                file = file,
                lastModified = file.lastModified(),
                sizeBytes = file.length(),
            )
        }
    }
}

object DynamicWallpaperStorage {

    const val FOLDER_NAME: String = "ShieldWallpapers"
    const val FOLDER_DISPLAY_PATH: String = "Download/ShieldWallpapers/"

    fun getWallpapersDir(): File {
        @Suppress("DEPRECATION")
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloadsDir, FOLDER_NAME)
    }

    fun requiredStoragePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_IMAGES,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun hasStoragePermission(context: Context): Boolean {
        return requiredStoragePermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun scanFolder(context: Context): DynamicFolderScanResult {
        val granted = hasStoragePermission(context)
        if (!granted) {
            return DynamicFolderScanResult(
                hasPermission = false,
                folderExists = false,
                supportedFileNames = emptyList(),
            )
        }

        return runCatching {
            val dir = getWallpapersDir()
            if (!dir.exists() || !dir.isDirectory) {
                return@runCatching DynamicFolderScanResult(
                    hasPermission = true,
                    folderExists = false,
                    supportedFileNames = emptyList(),
                )
            }
            val names = dir.listFiles()
                ?.asSequence()
                ?.filter { it.isFile && it.canRead() && DynamicWallpaperLogic.isSupportedFileName(it.name) }
                ?.map { it.name }
                ?.toList()
                .orEmpty()

            DynamicFolderScanResult(
                hasPermission = true,
                folderExists = true,
                supportedFileNames = names,
            )
        }.getOrElse {
            DynamicFolderScanResult(
                hasPermission = granted,
                folderExists = false,
                supportedFileNames = emptyList(),
            )
        }
    }

    fun resolveExistingFile(matchedFileName: String?): File? {
        if (matchedFileName.isNullOrBlank()) return null
        return runCatching {
            val dir = getWallpapersDir()
            val candidate = File(dir, matchedFileName)
            val canonicalDir = dir.canonicalPath
            val canonicalFile = candidate.canonicalPath
            if (!canonicalFile.startsWith(canonicalDir + File.separator)) return@runCatching null
            candidate.takeIf { it.isFile && it.canRead() }
        }.getOrNull()
    }
}
