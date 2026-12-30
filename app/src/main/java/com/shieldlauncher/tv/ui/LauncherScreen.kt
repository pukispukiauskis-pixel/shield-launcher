package com.shieldlauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.BluetoothStatus
import com.shieldlauncher.tv.data.DynamicWallpaperUiState
import com.shieldlauncher.tv.data.ExternalWallpaperRef
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.TopBarDeviceIndicators
import com.shieldlauncher.tv.data.WallpaperEntry
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.media.MediaHistoryItem
import com.shieldlauncher.tv.media.MediaHistoryLogic
import com.shieldlauncher.tv.media.MediaHistoryStatus
import com.shieldlauncher.tv.ui.components.AllAppsDrawerOverlay
import com.shieldlauncher.tv.ui.components.AppOptionsDialog
import com.shieldlauncher.tv.ui.components.BackgroundPickerDialog
import com.shieldlauncher.tv.ui.components.BluetoothQuickMenuDialog
import com.shieldlauncher.tv.ui.components.BrowserUploadDialog
import com.shieldlauncher.tv.ui.components.DeleteUploadedWallpaperDialog
import com.shieldlauncher.tv.ui.components.DynamicWallpapersDialog
import com.shieldlauncher.tv.ui.components.FavoritesDock
import com.shieldlauncher.tv.ui.components.HiddenAppsDialog
import com.shieldlauncher.tv.ui.components.LauncherSettingsDialog
import com.shieldlauncher.tv.ui.components.NotificationAccessGuideDialog
import com.shieldlauncher.tv.ui.components.TopBar
import com.shieldlauncher.tv.ui.components.WallpaperBackground
import com.shieldlauncher.tv.ui.components.WatchHistoryStrip
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val OLED_AMBIENT_TIMEOUT_MS = 12_000L

data class ReorderSession(
    val packageName: String,
    val label: String,
    val isInDock: Boolean,
)

@Composable
fun LauncherScreen(
    backgroundSelection: BackgroundSelection,
    dynamicWallpaperRef: ExternalWallpaperRef?,
    dynamicWallpaperState: DynamicWallpaperUiState,
    bundledWallpapers: List<WallpaperEntry>,
    uploadedWallpapers: List<WallpaperEntry>,
    monochromeDockEnabled: Boolean,
    adaptiveAccentEnabled: Boolean,
    adaptiveAccentDescription: String,
    isBackgroundVideoMuted: Boolean,
    forcePauseVideo: Boolean,
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    bluetoothStatus: BluetoothStatus,
    deviceIndicators: TopBarDeviceIndicators,
    dockApps: List<AppInfo>,
    drawerApps: List<AppInfo>,
    hiddenApps: List<AppInfo>,
    mediaHistoryByPackage: Map<String, List<MediaHistoryItem>>,
    mediaHistoryStatus: MediaHistoryStatus,
    showNotificationAccessGuide: Boolean,
    updateState: UpdateUiState,
    reorderSession: ReorderSession?,
    lastInteractionTick: Long,
    resumeTick: Long,
    homePressTick: Long,
    isAmbientMode: Boolean,
    onAmbientModeChanged: (Boolean) -> Unit,
    onStartReorder: (app: AppInfo, isInDock: Boolean) -> Unit,
    onMoveDockAppStep: (app: AppInfo, delta: Int) -> Unit,
    onReorderMove: (delta: Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onLaunchMediaHistoryItem: (MediaHistoryItem) -> Unit,
    onTogglePin: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onRestoreHiddenApp: (AppInfo) -> Unit,
    onRestoreAllHiddenApps: () -> Unit,
    onUninstallApp: (AppInfo) -> Unit,
    onOpenAppInfo: (AppInfo) -> Unit,
    onToggleMonochromeDock: () -> Unit,
    onToggleAdaptiveAccent: () -> Unit,
    onToggleBackgroundVideoMute: () -> Unit,
    onSelectBundledWallpaper: (String) -> Unit,
    onSelectUploadedWallpaper: (String) -> Unit,
    onDeleteUploadedWallpaper: (String) -> Unit,
    onWallpapersChanged: () -> Unit,
    onSelectPureBlack: () -> Unit,
    onPickBackgroundFromStorage: () -> Unit,
    onToggleDynamicWallpapers: () -> Unit,
    onSaveDynamicCity: (String) -> Unit,
    onRefreshDynamicWallpapers: () -> Unit,
    onOpenUsbFileManager: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onShowNotificationAccessGuide: () -> Unit,
    onDismissNotificationAccessGuide: () -> Unit,
    onRecheckMediaHistory: () -> Unit,
    onClearMediaHistory: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (ReleaseInfo) -> Unit,
) {
    val scope = rememberCoroutineScope()

    val settingsFocusRequester = remember { FocusRequester() }
    val historyFirstFocusRequester = remember { FocusRequester() }
    val dockFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val drawerFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }

    fun dockRequesterFor(packageName: String): FocusRequester {
        return dockFocusRequesters.getOrPut(packageName) { FocusRequester() }
    }

    fun drawerRequesterFor(packageName: String): FocusRequester {
        return drawerFocusRequesters.getOrPut(packageName) { FocusRequester() }
    }

    var focusedDockApp by remember { mutableStateOf<AppInfo?>(null) }
    var lastFocusedDockApp by remember { mutableStateOf<AppInfo?>(null) }
    var historyOverlayApp by remember { mutableStateOf<AppInfo?>(null) }
    val showWatchHistoryOverlay = historyOverlayApp != null

    var showAllAppsDrawer by remember { mutableStateOf(false) }
    var isWeatherForecastExpanded by remember { mutableStateOf(false) }
    var selectedAppForOptions by remember { mutableStateOf<Pair<AppInfo, Boolean>?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showBluetoothQuickMenu by remember { mutableStateOf(false) }
    var showBackgroundDialog by remember { mutableStateOf(false) }
    var showDynamicWallpapersDialog by remember { mutableStateOf(false) }
    var showBrowserUploadDialog by remember { mutableStateOf(false) }
    var showDeleteWallpaperDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }
    var hadModalOpen by remember { mutableStateOf(false) }

    val anyModalOpen = selectedAppForOptions != null ||
        showSettingsDialog ||
        showBluetoothQuickMenu ||
        showBackgroundDialog ||
        showDynamicWallpapersDialog ||
        showBrowserUploadDialog ||
        showDeleteWallpaperDialog ||
        showHiddenAppsDialog ||
        showNotificationAccessGuide

    // OLED Auto-Hide / Ambient Mode: trigger after 12s of remote inactivity on main screen
    val canEnterAmbientMode = !showAllAppsDrawer &&
        !showWatchHistoryOverlay &&
        reorderSession == null &&
        !anyModalOpen

    LaunchedEffect(lastInteractionTick, canEnterAmbientMode) {
        if (!canEnterAmbientMode) {
            if (isAmbientMode) onAmbientModeChanged(false)
            return@LaunchedEffect
        }
        if (isAmbientMode) onAmbientModeChanged(false)
        delay(OLED_AMBIENT_TIMEOUT_MS)
        onAmbientModeChanged(true)
    }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (isAmbientMode) 0f else 1f,
        animationSpec = tween(durationMillis = if (isAmbientMode) 900 else 220),
        label = "oledChromeAlpha",
    )
    val clockAlpha by animateFloatAsState(
        targetValue = if (isAmbientMode) 0.34f else 1f,
        animationSpec = tween(durationMillis = if (isAmbientMode) 900 else 220),
        label = "oledClockAlpha",
    )

    val activeDockTarget: AppInfo? = historyOverlayApp ?: focusedDockApp ?: lastFocusedDockApp ?: dockApps.firstOrNull()
    val activeDockFocusRequester: FocusRequester? = activeDockTarget?.let { dockRequesterFor(it.packageName) }

    // Per-app Watch History for the active overlay app ONLY (up to 6 most recent items, on-demand only!)
    val activeOverlayHistoryItems: List<MediaHistoryItem> = remember(historyOverlayApp?.packageName, mediaHistoryByPackage) {
        MediaHistoryLogic.historyForPackage(mediaHistoryByPackage, historyOverlayApp?.packageName)
    }

    // Auto-close history overlay if history was cleared
    LaunchedEffect(activeOverlayHistoryItems.isEmpty(), showWatchHistoryOverlay) {
        if (showWatchHistoryOverlay && activeOverlayHistoryItems.isEmpty()) {
            historyOverlayApp = null
        }
    }

    fun focusDockTile(targetApp: AppInfo? = activeDockTarget) {
        val app = targetApp ?: dockApps.firstOrNull()
        scope.launch {
            delay(28L)
            if (app != null) {
                focusedDockApp = app
                lastFocusedDockApp = app
                runCatching { dockRequesterFor(app.packageName).requestFocus() }
            } else {
                runCatching { settingsFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(dockApps.firstOrNull()?.packageName) {
        if (!hasRequestedInitialFocus) {
            val firstDock = dockApps.firstOrNull()
            if (firstDock != null) {
                hasRequestedInitialFocus = true
                focusedDockApp = firstDock
                lastFocusedDockApp = firstDock
                delay(24L)
                runCatching { dockRequesterFor(firstDock.packageName).requestFocus() }
            }
        }
    }

    LaunchedEffect(reorderSession?.packageName, dockApps) {
        val session = reorderSession ?: return@LaunchedEffect
        if (!session.isInDock) return@LaunchedEffect
        delay(24L)
        runCatching { dockRequesterFor(session.packageName).requestFocus() }
    }

    // Restore D-pad focus to the dock whenever any modal dialog is dismissed back to the home screen
    LaunchedEffect(anyModalOpen, showAllAppsDrawer, showWatchHistoryOverlay) {
        if (anyModalOpen) {
            hadModalOpen = true
        } else if (hadModalOpen) {
            hadModalOpen = false
            if (!showAllAppsDrawer && !showWatchHistoryOverlay) {
                focusDockTile()
            }
        }
    }

    // Restore D-pad focus when returning from another app if focus was lost
    LaunchedEffect(resumeTick) {
        if (resumeTick > 1L &&
            !anyModalOpen &&
            !showAllAppsDrawer &&
            !showWatchHistoryOverlay &&
            !isAmbientMode &&
            focusedDockApp == null
        ) {
            focusDockTile()
        }
    }

    // If the currently focused dock app was unpinned/hidden/uninstalled, recover focus cleanly
    LaunchedEffect(dockApps) {
        val current = focusedDockApp
        if (current != null && dockApps.none { it.packageName == current.packageName }) {
            focusedDockApp = null
            if (!anyModalOpen && !showAllAppsDrawer && !showWatchHistoryOverlay && !isAmbientMode) {
                focusDockTile(dockApps.firstOrNull())
            }
        }
    }

    // Auto-collapse 5-day weather forecast card when entering Ambient Mode or opening any dialog/overlay
    LaunchedEffect(
        isAmbientMode,
        anyModalOpen,
        showAllAppsDrawer,
        showWatchHistoryOverlay,
        weather?.dailyForecast.isNullOrEmpty(),
    ) {
        if (isAmbientMode ||
            anyModalOpen ||
            showAllAppsDrawer ||
            showWatchHistoryOverlay ||
            weather?.dailyForecast.isNullOrEmpty()
        ) {
            isWeatherForecastExpanded = false
        }
    }

    // Pressing the Shield remote's Home button dismisses all open dialogs/overlays and returns to the dock
    LaunchedEffect(homePressTick) {
        if (homePressTick > 0L) {
            isWeatherForecastExpanded = false
            selectedAppForOptions = null
            showSettingsDialog = false
            showBluetoothQuickMenu = false
            showBackgroundDialog = false
            showDynamicWallpapersDialog = false
            showBrowserUploadDialog = false
            showDeleteWallpaperDialog = false
            showHiddenAppsDialog = false
            showAllAppsDrawer = false
            historyOverlayApp = null
            focusDockTile(dockApps.firstOrNull())
        }
    }

    BackHandler(enabled = true) {
        when {
            isAmbientMode -> onAmbientModeChanged(false)
            reorderSession != null -> onReorderCancel()
            selectedAppForOptions != null -> selectedAppForOptions = null
            showBrowserUploadDialog -> showBrowserUploadDialog = false
            showDeleteWallpaperDialog -> showDeleteWallpaperDialog = false
            showDynamicWallpapersDialog -> showDynamicWallpapersDialog = false
            showBackgroundDialog -> showBackgroundDialog = false
            showNotificationAccessGuide -> onDismissNotificationAccessGuide()
            showHiddenAppsDialog -> showHiddenAppsDialog = false
            showBluetoothQuickMenu -> showBluetoothQuickMenu = false
            showSettingsDialog -> showSettingsDialog = false
            isWeatherForecastExpanded -> isWeatherForecastExpanded = false
            showAllAppsDrawer -> {
                showAllAppsDrawer = false
                focusDockTile()
            }

            showWatchHistoryOverlay -> {
                val returnTarget = historyOverlayApp
                historyOverlayApp = null
                focusDockTile(returnTarget)
            }

            else -> {
                focusDockTile(dockApps.firstOrNull())
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 0: Hardware-accelerated 4K OLED video or static wallpaper
        WallpaperBackground(
            selection = backgroundSelection,
            isMuted = isBackgroundVideoMuted,
            forcePauseVideo = forcePauseVideo,
            dynamicWallpaperRef = dynamicWallpaperRef,
        )

        // Layer 1: Minimalist Top Bar (Mute, USB, Bluetooth, Network, Settings + Update pill)
        TopBar(
            weather = weather,
            networkStatus = networkStatus,
            bluetoothStatus = bluetoothStatus,
            deviceIndicators = deviceIndicators,
            isBackgroundVideoMuted = isBackgroundVideoMuted,
            updateState = updateState,
            isAmbientMode = isAmbientMode,
            isWeatherForecastExpanded = isWeatherForecastExpanded,
            clockAlpha = clockAlpha,
            controlsAlpha = chromeAlpha,
            canFocusControls = !isAmbientMode && !showAllAppsDrawer && !showWatchHistoryOverlay,
            settingsFocusRequester = settingsFocusRequester,
            downFocusRequester = activeDockFocusRequester,
            onTopBarFocused = {
                focusedDockApp = null
                historyOverlayApp = null
            },
            onWeatherForecastExpandedChanged = { expanded ->
                isWeatherForecastExpanded = expanded
            },
            onUpdateBadgeClick = onInstallUpdate,
            onToggleBackgroundVideoMute = onToggleBackgroundVideoMute,
            onUsbClick = onOpenUsbFileManager,
            onBluetoothClick = { showBluetoothQuickMenu = true },
            onNetworkClick = onOpenNetworkSettings,
            onSettingsClick = { showSettingsDialog = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 44.dp, vertical = 22.dp),
        )

        // Layer 2: Stationary Bottom Anchor — Monochrome Glass 6-Slot Dock (never shifts upward)
        val dockHidden = showWatchHistoryOverlay || isAmbientMode || showAllAppsDrawer
        FavoritesDock(
            dockApps = dockApps,
            focusedDockApp = focusedDockApp,
            monochromeDockEnabled = monochromeDockEnabled,
            canFocus = !dockHidden,
            reorderingPackage = reorderSession?.takeIf { it.isInDock }?.packageName,
            reorderingLabel = reorderSession?.takeIf { it.isInDock }?.label,
            topBarFocusRequester = settingsFocusRequester,
            focusRequesterFor = ::dockRequesterFor,
            onDockAppFocused = { app ->
                focusedDockApp = app
                if (app != null) {
                    lastFocusedDockApp = app
                }
            },
            onDpadDownFromDock = {
                val targetApp = focusedDockApp ?: lastFocusedDockApp
                if (targetApp != null && reorderSession == null) {
                    val itemsForApp = MediaHistoryLogic.historyForPackage(
                        mediaHistoryByPackage,
                        targetApp.packageName,
                    )
                    if (itemsForApp.isNotEmpty()) {
                        historyOverlayApp = targetApp
                    }
                }
            },
            onLaunchApp = onLaunchApp,
            onAppOptions = { app -> selectedAppForOptions = app to true },
            onReorderMove = onReorderMove,
            onReorderConfirm = onReorderConfirm,
            onReorderCancel = onReorderCancel,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .alpha(if (showWatchHistoryOverlay) 0f else chromeAlpha)
                .padding(start = 44.dp, end = 44.dp, bottom = 22.dp),
        )

        // Layer 3: On-Demand Per-App Watch History Overlay (shown ONLY when DOWN pressed on a dock app with history)
        WatchHistoryStrip(
            visible = showWatchHistoryOverlay && !showAllAppsDrawer && !isAmbientMode,
            appLabel = historyOverlayApp?.label.orEmpty(),
            items = activeOverlayHistoryItems,
            firstItemFocusRequester = historyFirstFocusRequester,
            onDismiss = {
                val returnTarget = historyOverlayApp
                historyOverlayApp = null
                focusDockTile(returnTarget)
            },
            onItemClick = { item ->
                historyOverlayApp = null
                onLaunchMediaHistoryItem(item)
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 44.dp, end = 44.dp, bottom = 22.dp),
        )

        // Layer 4: Full All Apps Drawer Overlay (accessible from Settings)
        AllAppsDrawerOverlay(
            visible = showAllAppsDrawer,
            apps = drawerApps,
            reorderSession = reorderSession,
            focusRequesterFor = ::drawerRequesterFor,
            onCloseDrawer = {
                showAllAppsDrawer = false
                focusDockTile()
            },
            onLaunchApp = { app ->
                showAllAppsDrawer = false
                onLaunchApp(app)
            },
            onAppOptions = { app ->
                val isPinned = dockApps.any { it.packageName == app.packageName }
                selectedAppForOptions = app to isPinned
            },
            onReorderMove = onReorderMove,
            onReorderConfirm = onReorderConfirm,
            onReorderCancel = onReorderCancel,
        )
    }

    // Long-press OK glass context menu
    val optionsPair = selectedAppForOptions
    if (optionsPair != null) {
        val (targetApp, isPinnedInDock) = optionsPair
        val dockIndex = dockApps.indexOfFirst { it.packageName == targetApp.packageName }
        AppOptionsDialog(
            app = targetApp,
            isPinnedInDock = isPinnedInDock,
            canMoveLeftInDock = dockIndex > 0,
            canMoveRightInDock = dockIndex in 0 until dockApps.lastIndex,
            canFreeReorder = drawerApps.size > 1,
            onTogglePin = { onTogglePin(targetApp) },
            onMoveLeftInDock = {
                onMoveDockAppStep(targetApp, -1)
                if (!showAllAppsDrawer) focusDockTile(targetApp)
            },
            onMoveRightInDock = {
                onMoveDockAppStep(targetApp, 1)
                if (!showAllAppsDrawer) focusDockTile(targetApp)
            },
            onStartFreeReorder = { onStartReorder(targetApp, false) },
            onHideApp = { onHideApp(targetApp) },
            onUninstallApp = { onUninstallApp(targetApp) },
            onOpenAppInfo = { onOpenAppInfo(targetApp) },
            onDismiss = { selectedAppForOptions = null },
        )
    }

    // Launcher Settings modal
    if (showSettingsDialog) {
        LauncherSettingsDialog(
            backgroundSelection = backgroundSelection,
            dynamicWallpaperState = dynamicWallpaperState,
            monochromeDockEnabled = monochromeDockEnabled,
            adaptiveAccentEnabled = adaptiveAccentEnabled,
            adaptiveAccentDescription = adaptiveAccentDescription,
            allAppsCount = drawerApps.size,
            hiddenAppsCount = hiddenApps.size,
            mediaHistoryStatus = mediaHistoryStatus,
            updateState = updateState,
            onOpenAllApps = { showAllAppsDrawer = true },
            onOpenBackgroundPicker = { showBackgroundDialog = true },
            onOpenDynamicWallpapers = { showDynamicWallpapersDialog = true },
            onToggleMonochromeDock = onToggleMonochromeDock,
            onToggleAdaptiveAccent = onToggleAdaptiveAccent,
            onOpenHiddenApps = { showHiddenAppsDialog = true },
            onOpenNotificationAccess = onOpenNotificationAccess,
            onShowNotificationAccessHelp = onShowNotificationAccessGuide,
            onClearMediaHistory = onClearMediaHistory,
            onCheckUpdates = onCheckUpdates,
            onInstallUpdate = onInstallUpdate,
            onOpenSystemSettings = onOpenSystemSettings,
            onDismiss = { showSettingsDialog = false },
        )
    }

    // Quick Bluetooth Audio Menu modal (1-click A2DP connect/disconnect + system settings fallback)
    if (showBluetoothQuickMenu) {
        BluetoothQuickMenuDialog(
            onOpenSystemBluetoothSettings = onOpenBluetoothSettings,
            onDismiss = { showBluetoothQuickMenu = false },
        )
    }

    // Fallback Notification Access setup guide (shows exact ADB command if Shield hides system screen)
    if (showNotificationAccessGuide) {
        NotificationAccessGuideDialog(
            hasAccess = mediaHistoryStatus.hasNotificationAccess,
            onTryOpenSystemScreen = onOpenNotificationAccess,
            onRecheck = onRecheckMediaHistory,
            onDismiss = onDismissNotificationAccessGuide,
        )
    }

    // Dynamic Wallpapers (12 months + sunrise/sunset + live weather) modal
    if (showDynamicWallpapersDialog) {
        DynamicWallpapersDialog(
            state = dynamicWallpaperState,
            onToggleEnabled = onToggleDynamicWallpapers,
            onSaveCity = onSaveDynamicCity,
            onRefreshNow = onRefreshDynamicWallpapers,
            onDismiss = { showDynamicWallpapersDialog = false },
        )
    }

    // Background switcher modal
    if (showBackgroundDialog) {
        BackgroundPickerDialog(
            currentSelection = backgroundSelection,
            bundledWallpapers = bundledWallpapers,
            uploadedWallpapers = uploadedWallpapers,
            onOpenBrowserUpload = { showBrowserUploadDialog = true },
            onOpenDeleteUploaded = { showDeleteWallpaperDialog = true },
            onSelectBundledWallpaper = onSelectBundledWallpaper,
            onSelectUploadedWallpaper = onSelectUploadedWallpaper,
            onDeleteUploadedWallpaper = onDeleteUploadedWallpaper,
            onSelectPureBlack = onSelectPureBlack,
            onPickFromStorage = onPickBackgroundFromStorage,
            onDismiss = { showBackgroundDialog = false },
        )
    }

    // Embedded Browser QR Wallpaper Uploader modal (server runs ONLY while open)
    if (showBrowserUploadDialog) {
        BrowserUploadDialog(
            onWallpapersChanged = onWallpapersChanged,
            onDismiss = {
                showBrowserUploadDialog = false
                onWallpapersChanged()
            },
        )
    }

    // Delete custom uploaded wallpaper modal
    if (showDeleteWallpaperDialog) {
        DeleteUploadedWallpaperDialog(
            uploadedWallpapers = uploadedWallpapers,
            onDeleteWallpaper = onDeleteUploadedWallpaper,
            onDismiss = { showDeleteWallpaperDialog = false },
        )
    }

    // Hidden apps restore modal
    if (showHiddenAppsDialog) {
        HiddenAppsDialog(
            hiddenApps = hiddenApps,
            onRestoreApp = onRestoreHiddenApp,
            onRestoreAll = onRestoreAllHiddenApps,
            onDismiss = { showHiddenAppsDialog = false },
        )
    }
}
