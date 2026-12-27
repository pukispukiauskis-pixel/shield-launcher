package com.shieldlauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.FocusRequester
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

    // Focus first dock tile automatically on launch
    LaunchedEffect(dockApps.firstOrNull()?.packageName) {
        val firstDock = dockApps.firstOrNull()
        if (firstDock != null && !hasRequestedInitialFocus) {
            hasRequestedInitialFocus = true
            focusedDockApp = firstDock
            runCatching { requesterFor(firstDock.packageName).requestFocus() }
        }
    }

    // Keep focus firmly attached to the moving tile during Reorder Mode
    LaunchedEffect(reorderSession?.packageName, dockApps, gridApps) {
        val targetPkg = reorderSession?.packageName ?: return@LaunchedEffect
        delay(30L)
        runCatching { requesterFor(targetPkg).requestFocus() }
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
                    dockApps.firstOrNull()?.let { first ->
                        runCatching { requesterFor(first.packageName).requestFocus() }
                    }
                }
            }
        }
    }

    val gridRows = remember(gridApps) { gridApps.chunked(GRID_COLUMNS) }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackground(selection = backgroundSelection)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 44.dp,
                end = 44.dp,
                top = 26.dp,
                bottom = 48.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Minimalist Apple TV Top Bar
            item(key = "top_bar") {
                TopBar(
                    weather = weather,
                    networkStatus = networkStatus,
                    updateState = updateState,
                    onUpdateBadgeClick = onInstallUpdate,
                    onNetworkClick = onOpenNetworkSettings,
                    onSettingsClick = { showSettingsDialog = true },
                )
            }

            // 2. Serene open viewport so the animated storm GIF shines above the dock
            item(key = "hero_spacer") {
                Spacer(modifier = Modifier.height(178.dp))
            }

            // 3. Bottom Frosted Dark-Glass 6-Slot Dock
            item(key = "favorites_dock") {
                FavoritesDock(
                    dockApps = dockApps,
                    focusedDockApp = focusedDockApp,
                    reorderingPackage = reorderSession?.takeIf { it.isInDock }?.packageName,
                    reorderingLabel = reorderSession?.takeIf { it.isInDock }?.label,
                    focusRequesterFor = ::requesterFor,
                    onDockAppFocused = { focusedDockApp = it },
                    onLaunchApp = onLaunchApp,
                    onAppOptions = { app -> selectedAppForOptions = app to true },
                    onReorderMove = onReorderMove,
                    onReorderConfirm = onReorderConfirm,
                    onReorderCancel = onReorderCancel,
                )
            }

            // 4. All other installed Android TV apps header (revealed on D-pad Down)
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

            // 5. Scrollable 5-column grid of all other installed Android TV apps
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
                items(
                    items = gridRows,
                    key = { row -> row.joinToString("|") { it.packageName } },
                ) { rowApps ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        for (col in 0 until GRID_COLUMNS) {
                            val app = rowApps.getOrNull(col)
                            if (app != null) {
                                val isMovingThis =
                                    reorderSession != null &&
                                        !reorderSession.isInDock &&
                                        reorderSession.packageName == app.packageName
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(requesterFor(app.packageName)),
                                )
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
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
