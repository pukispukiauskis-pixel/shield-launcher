package com.shieldlauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.ui.components.AppOptionsDialog
import com.shieldlauncher.tv.ui.components.AppTile
import com.shieldlauncher.tv.ui.components.BackgroundPickerDialog
import com.shieldlauncher.tv.ui.components.FavoritesDock
import com.shieldlauncher.tv.ui.components.HiddenAppsDialog
import com.shieldlauncher.tv.ui.components.LauncherSettingsDialog
import com.shieldlauncher.tv.ui.components.TopBar
import com.shieldlauncher.tv.ui.components.WallpaperBackground
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val GRID_COLUMNS = 5
private const val GRID_FIRST_LAZY_INDEX = 3 // 0=hero_spacer, 1=favorites_dock, 2=all_apps_header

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
    gridApps: List<AppInfo>,
    hiddenApps: List<AppInfo>,
    updateState: UpdateUiState,
    reorderSession: ReorderSession?,
    onStartReorder: (app: AppInfo, isInDock: Boolean) -> Unit,
    onReorderMove: (delta: Int) -> Unit,
    onReorderConfirm: () -> Unit,
    onReorderCancel: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onTogglePin: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onRestoreHiddenApp: (AppInfo) -> Unit,
    onRestoreAllHiddenApps: () -> Unit,
    onUninstallApp: (AppInfo) -> Unit,
    onOpenAppInfo: (AppInfo) -> Unit,
    onSelectDefaultGif: () -> Unit,
    onSelectPureBlack: () -> Unit,
    onPickBackgroundFromStorage: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (ReleaseInfo) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val settingsFocusRequester = remember { FocusRequester() }
    val tileFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requesterFor(packageName: String): FocusRequester {
        return tileFocusRequesters.getOrPut(packageName) { FocusRequester() }
    }

    var focusedDockApp by remember { mutableStateOf<AppInfo?>(null) }
    var selectedAppForOptions by remember { mutableStateOf<Pair<AppInfo, Boolean>?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showBackgroundDialog by remember { mutableStateOf(false) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    val primaryContentFocusRequester: FocusRequester? = when {
        dockApps.isNotEmpty() -> requesterFor(dockApps.first().packageName)
        gridApps.isNotEmpty() -> requesterFor(gridApps.first().packageName)
        else -> null
    }

    // Focus first dock tile (or fallback to first grid tile / settings pill if dock is empty)
    LaunchedEffect(dockApps.firstOrNull()?.packageName, gridApps.firstOrNull()?.packageName) {
        if (!hasRequestedInitialFocus) {
            val firstDock = dockApps.firstOrNull()
            val firstGrid = gridApps.firstOrNull()
            when {
                firstDock != null -> {
                    hasRequestedInitialFocus = true
                    focusedDockApp = firstDock
                    runCatching { requesterFor(firstDock.packageName).requestFocus() }
                }

                firstGrid != null -> {
                    hasRequestedInitialFocus = true
                    runCatching { requesterFor(firstGrid.packageName).requestFocus() }
                }
            }
        }
    }

    // Keep focus firmly attached to the moving tile during Reorder Mode (and scroll if row changed)
    LaunchedEffect(reorderSession?.packageName, dockApps, gridApps) {
        val session = reorderSession ?: return@LaunchedEffect
        if (session.isInDock) {
            listState.animateScrollToItem(0)
        } else {
            val indexInGrid = gridApps.indexOfFirst { it.packageName == session.packageName }
            if (indexInGrid >= 0) {
                val targetRow = indexInGrid / GRID_COLUMNS
                listState.animateScrollToItem(GRID_FIRST_LAZY_INDEX + targetRow)
            }
        }
        delay(24L)
        runCatching { requesterFor(session.packageName).requestFocus() }
    }

    // Back button behavior for Home launcher
    BackHandler(enabled = true) {
        when {
            reorderSession != null -> onReorderCancel()
            selectedAppForOptions != null -> selectedAppForOptions = null
            showBackgroundDialog -> showBackgroundDialog = false
            showHiddenAppsDialog -> showHiddenAppsDialog = false
            showSettingsDialog -> showSettingsDialog = false
            else -> {
                scope.launch {
                    listState.animateScrollToItem(0)
                    val target = primaryContentFocusRequester ?: settingsFocusRequester
                    runCatching { target.requestFocus() }
                }
            }
        }
    }

    val gridRows = remember(gridApps) { gridApps.chunked(GRID_COLUMNS) }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackground(selection = backgroundSelection)

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar pinned outside LazyColumn so it is ALWAYS composed and reachable via D-pad Up
            TopBar(
                weather = weather,
                networkStatus = networkStatus,
                updateState = updateState,
                settingsFocusRequester = settingsFocusRequester,
                downFocusRequester = primaryContentFocusRequester,
                onUpdateBadgeClick = onInstallUpdate,
                onNetworkClick = onOpenNetworkSettings,
                onSettingsClick = { showSettingsDialog = true },
                modifier = Modifier.padding(
                    start = 44.dp,
                    end = 44.dp,
                    top = 24.dp,
                    bottom = 6.dp,
                ),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 44.dp,
                    end = 44.dp,
                    top = 0.dp,
                    bottom = 48.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // 0. Open hero viewport so the animated storm GIF shines above the dock
                item(key = "hero_spacer") {
                    Spacer(modifier = Modifier.height(162.dp))
                }

                // 1. Bottom Frosted Dark-Glass 6-Slot Dock
                item(key = "favorites_dock") {
                    FavoritesDock(
                        dockApps = dockApps,
                        focusedDockApp = focusedDockApp,
                        reorderingPackage = reorderSession?.takeIf { it.isInDock }?.packageName,
                        reorderingLabel = reorderSession?.takeIf { it.isInDock }?.label,
                        topBarFocusRequester = settingsFocusRequester,
                        focusRequesterFor = ::requesterFor,
                        onDockAppFocused = { focused ->
                            focusedDockApp = focused
                            if (focused != null && listState.firstVisibleItemIndex > 0) {
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        },
                        onLaunchApp = onLaunchApp,
                        onAppOptions = { app -> selectedAppForOptions = app to true },
                        onReorderMove = onReorderMove,
                        onReorderConfirm = onReorderConfirm,
                        onReorderCancel = onReorderCancel,
                    )
                }

                // 2. All other installed Android TV apps header (revealed on D-pad Down)
                item(key = "all_apps_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp, start = 6.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val headerText = if (reorderSession != null && !reorderSession.isInDock) {
                            "Perkėlimas: ${reorderSession.label}  ·  ◀ ▶ ▲ ▼ perkelti  ·  OK išsaugoti  ·  Atgal atšaukti"
                        } else {
                            "Visos programėlės"
                        }
                        Text(
                            text = headerText,
                            fontSize = if (reorderSession != null && !reorderSession.isInDock) 13.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (reorderSession != null && !reorderSession.isInDock) {
                                ShieldColors.AmberBright
                            } else {
                                ShieldColors.TextSecondary
                            },
                        )
                        if (reorderSession == null || reorderSession.isInDock) {
                            Text(
                                text = "${gridApps.size} programėlių",
                                fontSize = 12.sp,
                                color = ShieldColors.TextMuted,
                            )
                        }
                    }
                }

                // 3+. Scrollable 5-column grid of all other installed Android TV apps
                if (gridRows.isEmpty()) {
                    item(key = "empty_grid") {
                        Text(
                            text = if (dockApps.isEmpty()) {
                                "Kraunamos programėlės…"
                            } else {
                                "Visos matomos programėlės jau yra pagrindinėje juostoje."
                            },
                            fontSize = 13.sp,
                            color = ShieldColors.TextMuted,
                            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                        )
                    }
                } else {
                    itemsIndexed(
                        items = gridRows,
                        key = { rowIndex, _ -> "grid_row_$rowIndex" },
                    ) { rowIndex, rowApps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            for (col in 0 until GRID_COLUMNS) {
                                val app = rowApps.getOrNull(col)
                                if (app != null) {
                                    key(app.packageName) {
                                        val isMovingThis =
                                            reorderSession != null &&
                                                !reorderSession.isInDock &&
                                                reorderSession.packageName == app.packageName
                                        val upModifier = if (rowIndex == 0 && dockApps.isEmpty()) {
                                            Modifier.focusProperties { up = settingsFocusRequester }
                                        } else {
                                            Modifier
                                        }
                                        AppTile(
                                            app = app,
                                            onLaunch = onLaunchApp,
                                            onLongPress = { target -> selectedAppForOptions = target to false },
                                            focusScale = 1.07f,
                                            showLabelBelow = true,
                                            isReordering = isMovingThis,
                                            onReorderMove = onReorderMove,
                                            onReorderConfirm = onReorderConfirm,
                                            onReorderCancel = onReorderCancel,
                                            modifier = Modifier.weight(1f),
                                            focusModifier = Modifier
                                                .focusRequester(requesterFor(app.packageName))
                                                .then(upModifier),
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press OK glass context menu
    val optionsPair = selectedAppForOptions
    if (optionsPair != null) {
        val (targetApp, isInDock) = optionsPair
        val canMove = if (isInDock) dockApps.size > 1 else gridApps.size > 1
        AppOptionsDialog(
            app = targetApp,
            isPinnedInDock = isInDock,
            canMove = canMove,
            onStartMove = { onStartReorder(targetApp, isInDock) },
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
            onSelectDefaultGif = onSelectDefaultGif,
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
