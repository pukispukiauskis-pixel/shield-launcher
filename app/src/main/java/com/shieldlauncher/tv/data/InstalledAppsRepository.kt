package com.shieldlauncher.tv.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

class InstalledAppsRepository(
    private val context: Context,
) {
    private val packageManager: PackageManager = context.packageManager

    suspend fun loadInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val selfPackage = context.packageName
        val appsByPackage = LinkedHashMap<String, AppInfo>()

        // 1. Android TV (Leanback) apps first so TV activities & banners are preferred
        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        for (info in queryActivitiesCompat(leanbackIntent)) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == selfPackage || appsByPackage.containsKey(pkg)) continue
            buildAppInfo(info, isLeanback = true)?.let { appsByPackage[pkg] = it }
        }

        // 2. Standard launcher apps (includes sideloaded apps on Shield TV Pro)
        val standardIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        for (info in queryActivitiesCompat(standardIntent)) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == selfPackage || appsByPackage.containsKey(pkg)) continue
            buildAppInfo(info, isLeanback = false)?.let { appsByPackage[pkg] = it }
        }

        appsByPackage.values.sortedBy { it.label.lowercase() }
    }

    fun observePackageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun queryActivitiesCompat(intent: Intent): List<ResolveInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
    }

    private fun buildAppInfo(resolveInfo: ResolveInfo, isLeanback: Boolean): AppInfo? {
        val activityInfo = resolveInfo.activityInfo ?: return null
        val packageName = activityInfo.packageName
        val launchIntent = (if (isLeanback) {
            packageManager.getLeanbackLaunchIntentForPackage(packageName)
        } else {
            null
        }) ?: packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(Intent.ACTION_MAIN).apply {
                setClassName(packageName, activityInfo.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val label = runCatching { resolveInfo.loadLabel(packageManager)?.toString() }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: packageName

        // Pre-decode banners and icons off the main UI thread for smooth 60fps TV scrolling
        val bannerBitmap: ImageBitmap? = runCatching {
            val drawable = activityInfo.loadBanner(packageManager)
                ?: packageManager.getApplicationBanner(packageName)
            drawable?.toBitmap(width = 320, height = 180)?.asImageBitmap()
        }.getOrNull()

        val iconBitmap: ImageBitmap? = if (bannerBitmap == null) {
            runCatching {
                val drawable = resolveInfo.loadIcon(packageManager)
                    ?: packageManager.getApplicationIcon(packageName)
                drawable?.toBitmap(width = 128, height = 128)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }

        val appFlags = activityInfo.applicationInfo?.flags ?: 0
        val isSystemApp = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystemApp = (appFlags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val isRemovable = !isSystemApp || isUpdatedSystemApp

        return AppInfo(
            packageName = packageName,
            label = label,
            bannerBitmap = bannerBitmap,
            iconBitmap = iconBitmap,
            launchIntent = launchIntent,
            isLeanback = isLeanback,
            isRemovable = isRemovable,
        )
    }
}
