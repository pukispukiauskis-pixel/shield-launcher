package com.shieldlauncher.tv.data

import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap

data class AppInfo(
    val packageName: String,
    val label: String,
    val bannerBitmap: ImageBitmap?,
    val iconBitmap: ImageBitmap?,
    val launchIntent: Intent,
    val isLeanback: Boolean,
    val isRemovable: Boolean,
)
