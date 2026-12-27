package com.shieldlauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.WatchHistoryItem
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.ui.components.AllAppsDrawerOverlay
import com.shieldlauncher.tv.ui.components.AppOptionsDialog
import com.shieldlauncher.tv.ui.components.BackgroundPickerDialog
import com.shieldlauncher.tv.ui.components.FavoritesDock
import com.shieldlauncher.tv.ui.components.HiddenAppsDialog
import com.shieldlauncher.tv.ui.components.LauncherSettingsDialog
import com.shieldlauncher.tv.ui.components.TopBar
import com.shieldlauncher.tv.ui.components.WallpaperBackground
import com.shieldlauncher.tv.ui.components.WatchHistoryStrip
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ReorderSession(
    val packageName: String,
    val label: String,
    val isInDock: Boolean,
)

@Composable
fun LauncherScreen(
    backgroundSelection: BackgroundSelection,
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    dockApps: List<AppInfo>,
    drawerApps: List<AppInfo>,
    hiddenApps: List<AppInfo>,
    watchHistoryByPackage: Map<String, List<WatchHistoryItem>>,
    updateState: UpdateUiState,
    reorderSession: ReorderSession?,
    onStartReorder: (app: AppInfo, isInDock: Boolean) -> Unit,
    onReorderMove: (delta: Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onLaunchWatchHistoryItem: (WatchHistoryItem) -> Unit,
    onTogglePin: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onRestoreHiddenApp: (AppInfo) -> Unit,
    onRestoreAllHiddenApps: () -> Unit,
    onUninstallApp: (AppInfo) -> Unit,
    onOpenAppInfo: (AppInfo) -> Unit,
    onSelectDefaultStorm: () -> Unit,
    onSelectPureBlack: () -> Unit,
    onPickBackgroundFromStorage: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onOpenSystemSettings: () -> Unit,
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
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    val activeDockTarget: AppInfo? = focusedDockApp ?: activeHistoryApp ?: dockApps.firstOrNull()
    val activeDockFocusRequester: FocusRequester? = activeDockTarget?.let { dockRequesterFor(it.packageName) }

    // Contextual watch history for the currently selected dock app (completely hidden if empty or drawer open)
    val contextualHistoryItems: List<WatchHistoryItem> = remember(activeHistoryApp?.packageName, watchHistoryByPackage) {
        val pkg = activeHistoryApp?.packageName ?: return@remember emptyList()
        watchHistoryByPackage[pkg].orEmpty()
    }
    val showHistoryStrip = !showAllAppsDrawer &&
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

    // Focus first dock tile automatically on launch (fallback to Settings pill if dock is empty)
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

    // Keep focus locked to the moving dock tile during Dock Reorder Mode
    LaunchedEffect(reorderSession?.packageName, dockApps) {
        val session = reorderSession ?: return@LaunchedEffect
        if (!session.isInDock) return@LaunchedEffect
        delay(24L)
        runCatching { dockRequesterFor(session.packageName).requestFocus() }
    }

    // Back button behavior across overlays, drawer, history strip, and dock
    BackHandler(enabled = true) {
        when {
            reorderSession != null -> onReorderCancel()
            selectedAppForOptions != null -> selectedAppForOptions = null
            showBackgroundDialog -> showBackgroundDialog = false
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
        // Layer 0: 4K OLED storm background with 60 FPS subtle Ken Burns & lightning flash glow
        WallpaperBackground(selection = backgroundSelection)

        // Layer 1: Minimalist Top Bar (Top-Left 3-line stack, Top-Right frosted pills)
        TopBar(
            weather = weather,
            networkStatus = networkStatus,
            updateState = updateState,
            settingsFocusRequester = settingsFocusRequester,
            downFocusRequester = if (showHistoryStrip) {
                historyFirstFocusRequester
            } else {
                activeDockFocusRequester
            },
            onTopBarFocused = {
                focusedDockApp = null
                activeHistoryApp = null
                isHistoryStripFocused = false
            },
            onUpdateBadgeClick = onInstallUpdate,
            onNetworkClick = onOpenNetworkSettings,
            onSettingsClick = { showSettingsDialog = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 44.dp, vertical = 22.dp),
        )

        // Center (80%+ of screen) stays completely open & unobstructed for the lightning strike & storm sky!

        // Layer 2: Bottom Anchor — Contextual Watch History Strip + Compact 6-Slot Dock + All Apps Hint
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 44.dp, end = 44.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            WatchHistoryStrip(
                visible = showHistoryStrip,
                appLabel = activeHistoryApp?.label.orEmpty(),
                items = contextualHistoryItems,
                firstItemFocusRequester = historyFirstFocusRequester,
                topBarFocusRequester = settingsFocusRequester,
                returnToDockFocusRequester = activeDockFocusRequester,
                onHistoryFocusedChanged = { focused ->
                    isHistoryStripFocused = focused
                },
                onItemClick = onLaunchWatchHistoryItem,
            )

            FavoritesDock(
                dockApps = dockApps,
                totalVisibleAppsCount = drawerApps.size,
                focusedDockApp = focusedDockApp,
                isHistoryStripVisible = showHistoryStrip,
                reorderingPackage = reorderSession?.takeIf { it.isInDock }?.packageName,
                reorderingLabel = reorderSession?.takeIf { it.isInDock }?.label,
                historyFirstFocusRequester = historyFirstFocusRequester,
                topBarFocusRequester = settingsFocusRequester,
                hasHistoryForPackage = { pkg -> !watchHistoryByPackage[pkg].isNullOrEmpty() },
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
        }

        // Layer 3: Full All Apps Drawer Overlay (opened via D-pad DOWN from dock, closed via BACK / UP)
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
        val moveInDock = !showAllAppsDrawer && isPinnedInDock
        val canMove = if (moveInDock) dockApps.size > 1 else drawerApps.size > 1
        AppOptionsDialog(
            app = targetApp,
            isPinnedInDock = isPinnedInDock,
            canMove = canMove,
            onStartMove = { onStartReorder(targetApp, moveInDock) },
            onTogglePin = { onTogglePin(targetApp) },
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
            hiddenAppsCount = hiddenApps.size,
            updateState = updateState,
            onOpenBackgroundPicker = { showBackgroundDialog = true },
            onOpenHiddenApps = { showHiddenAppsDialog = true },
            onCheckUpdates = onCheckUpdates,
            onInstallUpdate = onInstallUpdate,
            onOpenSystemSettings = onOpenSystemSettings,
            onDismiss = { showSettingsDialog = false },
        )
    }

    // Background switcher modal
    if (showBackgroundDialog) {
        BackgroundPickerDialog(
            currentSelection = backgroundSelection,
            onSelectDefaultGif = onSelectDefaultStorm,
            onSelectPureBlack = onSelectPureBlack,
            onPickFromStorage = onPickBackgroundFromStorage,
            onDismiss = { showBackgroundDialog = false },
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
