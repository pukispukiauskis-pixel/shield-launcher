package com.shieldlauncher.tv.data

import android.content.Context
import android.net.Uri
import java.util.Locale

data class BundledWallpaper(
    val fileName: String,
    val displayName: String,
)

object WallpaperCatalog {

    const val WALLPAPERS_DIR: String = "wallpapers"
    const val DEFAULT_WALLPAPER_FILE: String = "sunset.mp4"

    private val UPPERCASE_ACRONYMS = setOf("hdr", "4k", "8k", "oled", "uhd", "tv")

    fun formatDisplayName(fileName: String): String {
        val base = fileName
            .substringAfterLast('/')
            .replace(Regex("""\.mp4$""", RegexOption.IGNORE_CASE), "")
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

    fun listBundledWallpapers(context: Context): List<BundledWallpaper> {
        val files = runCatching {
            context.assets.list(WALLPAPERS_DIR)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        return files
            .filter { it.endsWith(".mp4", ignoreCase = true) }
            .sortedBy { it.lowercase(Locale.ROOT) }
            .map { fileName ->
                BundledWallpaper(
                    fileName = fileName,
                    displayName = formatDisplayName(fileName),
                )
            }
    }

    fun resolveValidAssetFileName(
        requested: String?,
        available: List<BundledWallpaper>,
    ): String {
        if (available.isEmpty()) return requested ?: DEFAULT_WALLPAPER_FILE
        if (!requested.isNullOrBlank() && available.any { it.fileName == requested }) {
            return requested
        }
        return available.firstOrNull { it.fileName.equals(DEFAULT_WALLPAPER_FILE, ignoreCase = true) }
            ?.fileName
            ?: available.first().fileName
    }
}
