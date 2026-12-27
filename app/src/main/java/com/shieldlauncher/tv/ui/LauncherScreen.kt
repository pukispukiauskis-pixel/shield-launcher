package com.shieldlauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.BluetoothStatus
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.WallpaperEntry
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.media.MediaHistoryItem
import com.shieldlauncher.tv.media.MediaHistoryLogic
import com.shieldlauncher.tv.media.MediaHistoryStatus
import com.shieldlauncher.tv.ui.components.AllAppsDrawerOverlay
import com.shieldlauncher.tv.ui.components.AppOptionsDialog
import com.shieldlauncher.tv.ui.components.BackgroundPickerDialog
import com.shieldlauncher.tv.ui.components.BrowserUploadDialog
import com.shieldlauncher.tv.ui.components.DeleteUploadedWallpaperDialog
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
    bundledWallpapers: List<WallpaperEntry>,
    uploadedWallpapers: List<WallpaperEntry>,
    monochromeDockEnabled: Boolean,
    ambientAudioEnabled: Boolean,
    forceSilenceAndPauseVideo: Boolean,
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    bluetoothStatus: BluetoothStatus,
    dockApps: List<AppInfo>,
    drawerApps: List<AppInfo>,
    hiddenApps: List<AppInfo>,
    mediaHistoryByPackage: Map<String, List<MediaHistoryItem>>,
    mediaHistoryStatus: MediaHistoryStatus,
    showNotificationAccessGuide: Boolean,
    updateState: UpdateUiState,
    reorderSession: ReorderSession?,
    lastInteractionTick: Long,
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
    onToggleAmbientAudio: () -> Unit,
    onSelectBundledWallpaper: (String) -> Unit,
    onSelectUploadedWallpaper: (String) -> Unit,
    onDeleteUploadedWallpaper: (String) -> Unit,
    onWallpapersChanged: () -> Unit,
    onSelectPureBlack: () -> Unit,
    onPickBackgroundFromStorage: () -> Unit,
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
    var activeHistoryApp by remember { mutableStateOf<AppInfo?>(null) }
    var isHistoryStripFocused by remember { mutableStateOf(false) }

    var showAllAppsDrawer by remember { mutableStateOf(false) }
    var selectedAppForOptions by remember { mutableStateOf<Pair<AppInfo, Boolean>?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showBackgroundDialog by remember { mutableStateOf(false) }
    var showBrowserUploadDialog by remember { mutableStateOf(false) }
    var showDeleteWallpaperDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    // OLED Auto-Hide / Ambient Mode: trigger after 12s of remote inactivity on main screen
    val canEnterAmbientMode = !showAllAppsDrawer &&
        reorderSession == null &&
        selectedAppForOptions == null &&
        !showSettingsDialog &&
        !showBackgroundDialog &&
        !showBrowserUploadDialog &&
        !showDeleteWallpaperDialog &&
        !showHiddenAppsDialog &&
        !showNotificationAccessGuide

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

    val activeDockTarget: AppInfo? = focusedDockApp ?: activeHistoryApp ?: dockApps.firstOrNull()
    val activeDockFocusRequester: FocusRequester? = activeDockTarget?.let { dockRequesterFor(it.packageName) }

    val contextualHistoryItems: List<MediaHistoryItem> = remember(activeHistoryApp?.packageName, mediaHistoryByPackage) {
        val pkg = MediaHistoryLogic.normalizePackage(activeHistoryApp?.packageName)
            ?: return@remember emptyList()
        mediaHistoryByPackage[pkg].orEmpty()
    }
    val showHistoryStrip = !showAllAppsDrawer &&
        !isAmbientMode &&
        reorderSession == null &&
        contextualHistoryItems.isNotEmpty()

    fun focusDockTile(targetApp: AppInfo? = activeDockTarget) {
        val app = targetApp ?: dockApps.firstOrNull()
        scope.launch {
            delay(28L)
            if (app != null) {
                focusedDockApp = app
                activeHistoryApp = app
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
                activeHistoryApp = firstDock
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

    BackHandler(enabled = true) {
        when {
            isAmbientMode -> onAmbientModeChanged(false)
            reorderSession != null -> onReorderCancel()
            selectedAppForOptions != null -> selectedAppForOptions = null
            showBrowserUploadDialog -> showBrowserUploadDialog = false
            showDeleteWallpaperDialog -> showDeleteWallpaperDialog = false
            showBackgroundDialog -> showBackgroundDialog = false
            showNotificationAccessGuide -> onDismissNotificationAccessGuide()
            showHiddenAppsDialog -> showHiddenAppsDialog = false
            showSettingsDialog -> showSettingsDialog = false
            showAllAppsDrawer -> {
                showAllAppsDrawer = false
                focusDockTile()
            }

            isHistoryStripFocused -> {
                isHistoryStripFocused = false
                focusDockTile()
            }

            else -> {
                focusDockTile(dockApps.firstOrNull())
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 0: Hardware-accelerated 4K OLED video or static wallpaper with optional ambient audio
        WallpaperBackground(
            selection = backgroundSelection,
            ambientAudioEnabled = ambientAudioEnabled,
            forceSilenceAndPause = forceSilenceAndPauseVideo,
        )

        // Layer 1: Minimalist Top Bar
        TopBar(
            weather = weather,
            networkStatus = networkStatus,
            bluetoothStatus = bluetoothStatus,
            ambientAudioEnabled = ambientAudioEnabled,
            updateState = updateState,
            clockAlpha = clockAlpha,
            controlsAlpha = chromeAlpha,
            settingsFocusRequester = settingsFocusRequester,
            downFocusRequester = activeDockFocusRequester,
            onTopBarFocused = {
                focusedDockApp = null
                activeHistoryApp = null
                isHistoryStripFocused = false
            },
            onUpdateBadgeClick = onInstallUpdate,
            onToggleAmbientAudio = onToggleAmbientAudio,
            onBluetoothClick = onOpenBluetoothSettings,
            onNetworkClick = onOpenNetworkSettings,
            onSettingsClick = { showSettingsDialog = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 44.dp, vertical = 22.dp),
        )

        // Layer 2: Bottom Anchor — Monochrome Glass 6-Slot Dock + Contextual Watch History Strip BELOW + All Apps Hint
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .alpha(chromeAlpha)
                .animateContentSize(animationSpec = tween(durationMillis = 240))
                .padding(start = 44.dp, end = 44.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FavoritesDock(
                dockApps = dockApps,
                focusedDockApp = focusedDockApp,
                monochromeDockEnabled = monochromeDockEnabled,
                isHistoryStripVisible = showHistoryStrip,
                reorderingPackage = reorderSession?.takeIf { it.isInDock }?.packageName,
                reorderingLabel = reorderSession?.takeIf { it.isInDock }?.label,
                historyFirstFocusRequester = historyFirstFocusRequester,
                topBarFocusRequester = settingsFocusRequester,
                hasHistoryForPackage = { pkg ->
                    val normalized = MediaHistoryLogic.normalizePackage(pkg)
                    normalized != null && !mediaHistoryByPackage[normalized].isNullOrEmpty()
                },
                focusRequesterFor = ::dockRequesterFor,
                onDockAppFocused = { app ->
                    focusedDockApp = app
                    if (app != null) {
                        activeHistoryApp = app
                        isHistoryStripFocused = false
                    }
                },
                onOpenAllAppsDrawer = {
                    showAllAppsDrawer = true
                },
                onLaunchApp = onLaunchApp,
                onAppOptions = { app -> selectedAppForOptions = app to true },
                onReorderMove = onReorderMove,
                onReorderConfirm = onReorderConfirm,
                onReorderCancel = onReorderCancel,
            )

            WatchHistoryStrip(
                visible = showHistoryStrip,
                appLabel = activeHistoryApp?.label.orEmpty(),
                items = contextualHistoryItems,
                firstItemFocusRequester = historyFirstFocusRequester,
                returnToDockFocusRequester = activeDockFocusRequester,
                onHistoryFocusedChanged = { focused ->
                    isHistoryStripFocused = focused
                },
                onOpenAllAppsDrawer = {
                    showAllAppsDrawer = true
                },
                onItemClick = onLaunchMediaHistoryItem,
            )

            Spacer(modifier = Modifier.height(7.dp))

            // Subtle "↓ Visos programėlės (N)" hint at the very bottom edge
            Text(
                text = "↓  Visos programėlės (${drawerApps.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
                color = ShieldColors.TextMuted.copy(alpha = 0.85f),
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { showAllAppsDrawer = true })
                    }
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }

        // Layer 3: Full All Apps Drawer Overlay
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
            monochromeDockEnabled = monochromeDockEnabled,
            hiddenAppsCount = hiddenApps.size,
            mediaHistoryStatus = mediaHistoryStatus,
            updateState = updateState,
            onOpenBackgroundPicker = { showBackgroundDialog = true },
            onToggleMonochromeDock = onToggleMonochromeDock,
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

    // Fallback Notification Access setup guide (shows exact ADB command if Shield hides system screen)
    if (showNotificationAccessGuide) {
        NotificationAccessGuideDialog(
            hasAccess = mediaHistoryStatus.hasNotificationAccess,
            onTryOpenSystemScreen = onOpenNotificationAccess,
            onRecheck = onRecheckMediaHistory,
            onDismiss = onDismissNotificationAccessGuide,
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
