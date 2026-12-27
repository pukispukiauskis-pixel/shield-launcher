package com.shieldlauncher.tv.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.Locale

enum class WallpaperSourceType {
    BUNDLED_ASSET,
    UPLOADED_FILE,
}

data class WallpaperEntry(
    val fileName: String,
    val displayName: String,
    val sourceType: WallpaperSourceType,
    val isVideo: Boolean,
    val fileSizeBytes: Long = -1L,
)

object WallpaperCatalog {

    const val WALLPAPERS_DIR: String = "wallpapers"
    const val DEFAULT_WALLPAPER_FILE: String = "sunset.mp4"

    private val SUPPORTED_EXTENSIONS = setOf("mp4", "jpg", "jpeg", "png")
    private val UPPERCASE_ACRONYMS = setOf("hdr", "4k", "8k", "oled", "uhd", "tv")

    fun isSupportedWallpaperFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_EXTENSIONS
    }

    fun isVideoFile(fileName: String): Boolean {
        return fileName.endsWith(".mp4", ignoreCase = true)
    }

    fun formatDisplayName(fileName: String): String {
        val base = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("""\.(mp4|jpg|jpeg|png)$""", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()

        if (base.isEmpty()) return fileName

        return base
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                val lower = word.lowercase(Locale.ROOT)
                if (lower in UPPERCASE_ACRONYMS) {
                    lower.uppercase(Locale.ROOT)
                } else {
                    lower.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                    }
                }
            }
    }

    fun buildAssetUri(fileName: String): Uri {
        return Uri.Builder()
            .scheme("asset")
            .authority("")
            .appendPath(WALLPAPERS_DIR)
            .appendPath(fileName)
            .build()
    }

    fun getUploadedWallpapersDir(context: Context): File {
        return File(context.filesDir, WALLPAPERS_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getUploadedFile(context: Context, fileName: String): File? {
        val dir = getUploadedWallpapersDir(context)
        val candidate = File(dir, fileName)
        val canonicalDir = runCatching { dir.canonicalPath }.getOrNull() ?: return null
        val canonicalFile = runCatching { candidate.canonicalPath }.getOrNull() ?: return null
        if (!canonicalFile.startsWith(canonicalDir + File.separator)) return null
        return candidate.takeIf { it.isFile }
    }

    fun deleteUploadedWallpaper(context: Context, fileName: String): Boolean {
        val file = getUploadedFile(context, fileName) ?: return false
        return runCatching { file.delete() }.getOrDefault(false)
    }

    fun listBundledWallpapers(context: Context): List<WallpaperEntry> {
        val files = runCatching {
            context.assets.list(WALLPAPERS_DIR)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        return files
            .filter { isSupportedWallpaperFile(it) }
            .sortedBy { it.lowercase(Locale.ROOT) }
            .map { fileName ->
                WallpaperEntry(
                    fileName = fileName,
                    displayName = formatDisplayName(fileName),
                    sourceType = WallpaperSourceType.BUNDLED_ASSET,
                    isVideo = isVideoFile(fileName),
                )
            }
    }

    fun listUploadedWallpapers(context: Context): List<WallpaperEntry> {
        val dir = getUploadedWallpapersDir(context)
        val files = dir.listFiles()?.filter { it.isFile && isSupportedWallpaperFile(it.name) }
            .orEmpty()
            .sortedByDescending { it.lastModified() }

        return files.map { file ->
            WallpaperEntry(
                fileName = file.name,
                displayName = formatDisplayName(file.name),
                sourceType = WallpaperSourceType.UPLOADED_FILE,
                isVideo = isVideoFile(file.name),
                fileSizeBytes = file.length(),
            )
        }
    }

    fun resolveValidAssetFileName(
        requested: String?,
        available: List<WallpaperEntry>,
    ): String {
        val bundled = available.filter { it.sourceType == WallpaperSourceType.BUNDLED_ASSET }
        if (bundled.isEmpty()) return requested ?: DEFAULT_WALLPAPER_FILE
        if (!requested.isNullOrBlank() && bundled.any { it.fileName == requested }) {
            return requested
        }
        return bundled.firstOrNull { it.fileName.equals(DEFAULT_WALLPAPER_FILE, ignoreCase = true) }
            ?.fileName
            ?: bundled.first().fileName
    }
}
