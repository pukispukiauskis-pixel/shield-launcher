package com.shieldlauncher.tv

import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.config.LauncherDefaults
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.BluetoothMonitor
import com.shieldlauncher.tv.data.BluetoothStatus
import com.shieldlauncher.tv.data.DeviceStatusMonitor
import com.shieldlauncher.tv.data.InstalledAppsRepository
import com.shieldlauncher.tv.data.LauncherPreferences
import com.shieldlauncher.tv.data.NetworkMonitor
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.TopBarDeviceIndicators
import com.shieldlauncher.tv.data.WallpaperCatalog
import com.shieldlauncher.tv.data.WallpaperEntry
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.data.WeatherRepository
import com.shieldlauncher.tv.media.MediaHistoryBus
import com.shieldlauncher.tv.media.MediaHistoryItem
import com.shieldlauncher.tv.media.MediaHistoryListenerService
import com.shieldlauncher.tv.media.MediaHistoryLogic
import com.shieldlauncher.tv.media.MediaHistoryStatus
import com.shieldlauncher.tv.media.MediaHistoryStore
import com.shieldlauncher.tv.media.MediaLaunchPlan
import com.shieldlauncher.tv.ui.LauncherScreen
import com.shieldlauncher.tv.ui.ReorderSession
import com.shieldlauncher.tv.ui.theme.ShieldLauncherTheme
import com.shieldlauncher.tv.update.UpdateManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var appsRepository: InstalledAppsRepository
    private lateinit var mediaHistoryStore: MediaHistoryStore
    private lateinit var preferences: LauncherPreferences
    private lateinit var updateManager: UpdateManager
    private lateinit var weatherRepository: WeatherRepository
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var bluetoothMonitor: BluetoothMonitor
    private lateinit var deviceStatusMonitor: DeviceStatusMonitor

    private var allInstalledApps by mutableStateOf<List<AppInfo>>(emptyList())
    private var dockApps by mutableStateOf<List<AppInfo>>(emptyList())
    private var drawerApps by mutableStateOf<List<AppInfo>>(emptyList())
    private var hiddenApps by mutableStateOf<List<AppInfo>>(emptyList())
    private var mediaHistoryByPackage by mutableStateOf<Map<String, List<MediaHistoryItem>>>(emptyMap())
    private var mediaHistoryStatus by mutableStateOf(MediaHistoryStatus())
    private var showNotificationAccessGuide by mutableStateOf(false)
    private var bundledWallpapers by mutableStateOf<List<WallpaperEntry>>(emptyList())
    private var uploadedWallpapers by mutableStateOf<List<WallpaperEntry>>(emptyList())
    private var backgroundSelection by mutableStateOf(BackgroundSelection(BackgroundMode.DEFAULT_VIDEO))
    private var monochromeDockEnabled by mutableStateOf(LauncherDefaults.DEFAULT_MONOCHROME_DOCK)
    private var forcePauseVideo by mutableStateOf(false)
    private var weatherInfo by mutableStateOf<WeatherInfo?>(null)
    private var networkStatus by mutableStateOf(NetworkStatus.CONNECTED)
    private var bluetoothStatus by mutableStateOf(BluetoothStatus.ON_IDLE)
    private var deviceIndicators by mutableStateOf(TopBarDeviceIndicators())

    // OLED Auto-Hide / Ambient Mode inactivity tracking
    private var lastInteractionTick by mutableLongStateOf(0L)
    private var isAmbientMode by mutableStateOf(false)
    private var swallowedWakeKeyCode: Int? = null

    // Interactive Reorder Mode state
    private var reorderSession by mutableStateOf<ReorderSession?>(null)
    private var reorderOriginalDock: List<AppInfo>? = null
    private var reorderOriginalDrawer: List<AppInfo>? = null

    private val backgroundDocumentPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val selection = backgroundSelection.copy(
                mode = BackgroundMode.CUSTOM_URI,
                customUri = uri.toString(),
            )
            preferences.setBackgroundSelection(selection)
            backgroundSelection = selection
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appsRepository = InstalledAppsRepository(applicationContext)
        mediaHistoryStore = MediaHistoryStore(applicationContext)
        preferences = LauncherPreferences(applicationContext)
        updateManager = UpdateManager(applicationContext)
        weatherRepository = WeatherRepository()
        networkMonitor = NetworkMonitor(applicationContext)
        bluetoothMonitor = BluetoothMonitor(applicationContext)
        deviceStatusMonitor = DeviceStatusMonitor(applicationContext)

        monochromeDockEnabled = preferences.isMonochromeDockEnabled()

        val discoveredBundled = WallpaperCatalog.listBundledWallpapers(applicationContext)
        val discoveredUploaded = WallpaperCatalog.listUploadedWallpapers(applicationContext)
        bundledWallpapers = discoveredBundled
        uploadedWallpapers = discoveredUploaded

        val savedBackground = preferences.getBackgroundSelection()
        val resolvedAsset = WallpaperCatalog.resolveValidAssetFileName(
            savedBackground.assetFileName,
            discoveredBundled,
        )
        backgroundSelection = if (savedBackground.mode == BackgroundMode.UPLOADED_FILE &&
            discoveredUploaded.none { it.fileName == savedBackground.uploadedFileName }
        ) {
            BackgroundSelection(
                mode = BackgroundMode.DEFAULT_VIDEO,
                assetFileName = resolvedAsset,
            )
        } else {
            savedBackground.copy(assetFileName = resolvedAsset)
        }

        refreshApps()
        refreshMediaHistory()
        observeMediaHistoryUpdates()
        observeInstalledApps()
        observeNetwork()
        observeBluetooth()
        observeDeviceIndicators()
        startWeatherRefreshLoop()

        // Silently check latest GitHub Release on launch
        lifecycleScope.launch {
            updateManager.checkForUpdates(silentOnFailure = true)
        }

        setContent {
            val updateState by updateManager.state.collectAsState()

            ShieldLauncherTheme {
                LauncherScreen(
                    backgroundSelection = backgroundSelection,
                    bundledWallpapers = bundledWallpapers,
                    uploadedWallpapers = uploadedWallpapers,
                    monochromeDockEnabled = monochromeDockEnabled,
                    forcePauseVideo = forcePauseVideo,
                    weather = weatherInfo,
                    networkStatus = networkStatus,
                    bluetoothStatus = bluetoothStatus,
                    deviceIndicators = deviceIndicators,
                    dockApps = dockApps,
                    drawerApps = drawerApps,
                    hiddenApps = hiddenApps,
                    mediaHistoryByPackage = mediaHistoryByPackage,
                    mediaHistoryStatus = mediaHistoryStatus,
                    showNotificationAccessGuide = showNotificationAccessGuide,
                    updateState = updateState,
                    reorderSession = reorderSession,
                    lastInteractionTick = lastInteractionTick,
                    isAmbientMode = isAmbientMode,
                    onAmbientModeChanged = { ambient -> isAmbientMode = ambient },
                    onStartReorder = ::startReorderMode,
                    onMoveDockAppStep = ::moveDockAppStep,
                    onReorderMove = ::moveReorderingApp,
                    onReorderConfirm = ::confirmReorderMode,
                    onReorderCancel = ::cancelReorderMode,
                    onLaunchApp = ::launchApp,
                    onLaunchMediaHistoryItem = ::launchMediaHistoryItem,
                    onTogglePin = ::togglePinApp,
                    onHideApp = ::hideApp,
                    onRestoreHiddenApp = ::restoreHiddenApp,
                    onRestoreAllHiddenApps = ::restoreAllHiddenApps,
                    onUninstallApp = ::uninstallApp,
                    onOpenAppInfo = ::openAppInfo,
                    onToggleMonochromeDock = ::toggleMonochromeDock,
                    onSelectBundledWallpaper = { fileName ->
                        selectBackground(
                            backgroundSelection.copy(
                                mode = BackgroundMode.DEFAULT_VIDEO,
                                assetFileName = fileName,
                            ),
                        )
                    },
                    onSelectUploadedWallpaper = { fileName ->
                        selectBackground(
                            backgroundSelection.copy(
                                mode = BackgroundMode.UPLOADED_FILE,
                                uploadedFileName = fileName,
                            ),
                        )
                    },
                    onDeleteUploadedWallpaper = ::deleteUploadedWallpaper,
                    onWallpapersChanged = ::refreshUploadedWallpapers,
                    onSelectPureBlack = {
                        selectBackground(
                            backgroundSelection.copy(mode = BackgroundMode.PURE_BLACK),
                        )
                    },
                    onPickBackgroundFromStorage = ::launchBackgroundPicker,
                    onOpenUsbFileManager = ::openUsbFileManager,
                    onOpenBluetoothSettings = ::openBluetoothSettings,
                    onOpenNetworkSettings = ::openNetworkSettings,
                    onOpenSystemSettings = ::openSystemSettings,
                    onOpenNotificationAccess = ::openNotificationListenerSettings,
                    onShowNotificationAccessGuide = { showNotificationAccessGuide = true },
                    onDismissNotificationAccessGuide = { showNotificationAccessGuide = false },
                    onRecheckMediaHistory = ::refreshMediaHistory,
                    onClearMediaHistory = ::clearMediaHistory,
                    onCheckUpdates = {
                        lifecycleScope.launch {
                            updateManager.checkForUpdates(silentOnFailure = false)
                        }
                    },
                    onInstallUpdate = { release ->
                        lifecycleScope.launch {
                            updateManager.downloadAndInstall(release)
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        forcePauseVideo = false
        recordUserActivity()
        refreshUploadedWallpapers()
        updateManager.resumePendingInstallIfPermitted()
        refreshMediaHistory()
        lifecycleScope.launch {
            updateManager.checkForUpdatesIfStale()
        }
    }

    override fun onPause() {
        forcePauseVideo = true
        super.onPause()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isVolumeKey = code == KeyEvent.KEYCODE_VOLUME_UP ||
            code == KeyEvent.KEYCODE_VOLUME_DOWN ||
            code == KeyEvent.KEYCODE_VOLUME_MUTE
        if (isVolumeKey) {
            return super.dispatchKeyEvent(event)
        }

        if (swallowedWakeKeyCode == code) {
            if (event.action == KeyEvent.ACTION_UP) {
                swallowedWakeKeyCode = null
            }
            recordUserActivity()
            return true
        }

        if (isAmbientMode && event.action == KeyEvent.ACTION_DOWN) {
            swallowedWakeKeyCode = code
            isAmbientMode = false
            recordUserActivity()
            return true
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            recordUserActivity()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.action == MotionEvent.ACTION_DOWN) {
            if (isAmbientMode) {
                isAmbientMode = false
                recordUserActivity()
                return true
            }
            recordUserActivity()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent?): Boolean {
        recordUserActivity()
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun recordUserActivity() {
        lastInteractionTick += 1L
    }

    private fun refreshApps() {
        lifecycleScope.launch {
            val loaded = appsRepository.loadInstalledApps()
            allInstalledApps = loaded
            recomputeAppLists()
        }
    }

    private fun refreshMediaHistory() {
        lifecycleScope.launch {
            val (items, status) = withContext(Dispatchers.IO) {
                MediaHistoryListenerService.snapshotActiveSessions(applicationContext, mediaHistoryStore)
                mediaHistoryStore.loadAllByPackage() to mediaHistoryStore.buildStatus()
            }
            mediaHistoryByPackage = items
            mediaHistoryStatus = status
        }
    }

    private fun clearMediaHistory() {
        lifecycleScope.launch {
            val status = withContext(Dispatchers.IO) {
                mediaHistoryStore.clearAllHistory()
                mediaHistoryStore.buildStatus()
            }
            mediaHistoryByPackage = emptyMap()
            mediaHistoryStatus = status
            Toast.makeText(this@MainActivity, "Žiūrėjimo istorija išvalyta", Toast.LENGTH_SHORT).show()
        }
    }

    private fun observeMediaHistoryUpdates() {
        lifecycleScope.launch {
            MediaHistoryBus.revision.collect {
                val (items, status) = withContext(Dispatchers.IO) {
                    mediaHistoryStore.loadAllByPackage() to mediaHistoryStore.buildStatus()
                }
                mediaHistoryByPackage = items
                mediaHistoryStatus = status
            }
        }
    }

    private fun refreshUploadedWallpapers() {
        lifecycleScope.launch {
            val updated = withContext(Dispatchers.IO) {
                WallpaperCatalog.listUploadedWallpapers(applicationContext)
            }
            uploadedWallpapers = updated
            if (backgroundSelection.mode == BackgroundMode.UPLOADED_FILE &&
                updated.none { it.fileName == backgroundSelection.uploadedFileName }
            ) {
                val fallback = backgroundSelection.copy(
                    mode = BackgroundMode.DEFAULT_VIDEO,
                    uploadedFileName = null,
                )
                preferences.setBackgroundSelection(fallback)
                backgroundSelection = fallback
            }
        }
    }

    private fun deleteUploadedWallpaper(fileName: String) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                WallpaperCatalog.deleteUploadedWallpaper(applicationContext, fileName)
            }
            refreshUploadedWallpapers()
        }
    }

    private fun toggleMonochromeDock() {
        val next = !monochromeDockEnabled
        monochromeDockEnabled = next
        preferences.setMonochromeDockEnabled(next)
    }

    private fun recomputeAppLists() {
        dockApps = preferences.resolveDockApps(allInstalledApps)
        drawerApps = preferences.resolveVisibleDrawerApps(allInstalledApps)
        hiddenApps = preferences.resolveHiddenApps(allInstalledApps)
    }

    private fun observeInstalledApps() {
        lifecycleScope.launch {
            appsRepository.observePackageChanges().collect {
                refreshApps()
                refreshMediaHistory()
            }
        }
    }

    private fun observeNetwork() {
        lifecycleScope.launch {
            networkMonitor.observeStatus().collect { status ->
                val wasOffline = networkStatus == NetworkStatus.OFFLINE
                networkStatus = status
                if (wasOffline && status != NetworkStatus.OFFLINE) {
                    weatherRepository.fetchCurrentWeather()?.let { weatherInfo = it }
                }
            }
        }
    }

    private fun observeBluetooth() {
        lifecycleScope.launch {
            bluetoothMonitor.observeStatus().collect { status ->
                bluetoothStatus = status
            }
        }
    }

    private fun observeDeviceIndicators() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                deviceStatusMonitor.observeIndicators().collect { indicators ->
                    deviceIndicators = indicators
                }
            }
        }
    }

    private fun startWeatherRefreshLoop() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    weatherRepository.fetchCurrentWeather()?.let { weatherInfo = it }
                    delay(30 * 60 * 1000L)
                }
            }
        }
    }

    // --- Dock & Drawer Reordering ---

    private fun moveDockAppStep(app: AppInfo, delta: Int) {
        val list = dockApps.map { it.packageName }.toMutableList()
        val index = list.indexOf(app.packageName)
        if (index == -1) return
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return
        val pkg = list.removeAt(index)
        list.add(target, pkg)
        preferences.savePinnedPackages(list)
        recomputeAppLists()
    }

    private fun startReorderMode(app: AppInfo, isInDock: Boolean) {
        reorderOriginalDock = dockApps
        reorderOriginalDrawer = drawerApps
        reorderSession = ReorderSession(
            packageName = app.packageName,
            label = app.label,
            isInDock = isInDock,
        )
    }

    private fun moveReorderingApp(delta: Int) {
        val session = reorderSession ?: return
        if (session.isInDock) {
            val list = dockApps.toMutableList()
            val index = list.indexOfFirst { it.packageName == session.packageName }
            if (index == -1) return
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (target == index) return
            val item = list.removeAt(index)
            list.add(target, item)
            dockApps = list
        } else {
            val list = drawerApps.toMutableList()
            val index = list.indexOfFirst { it.packageName == session.packageName }
            if (index == -1) return
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (target == index) return
            val item = list.removeAt(index)
            list.add(target, item)
            drawerApps = list
        }
    }

    private fun confirmReorderMode() {
        val session = reorderSession ?: return
        if (session.isInDock) {
            preferences.savePinnedPackages(dockApps.map { it.packageName })
        } else {
            preferences.saveGridOrderPackages(drawerApps.map { it.packageName })
        }
        reorderSession = null
        reorderOriginalDock = null
        reorderOriginalDrawer = null
    }

    private fun cancelReorderMode() {
        reorderOriginalDock?.let { dockApps = it }
        reorderOriginalDrawer?.let { drawerApps = it }
        reorderSession = null
        reorderOriginalDock = null
        reorderOriginalDrawer = null
    }

    // --- App & Watch History deep-link launching (immediately pause background video) ---

    private fun launchApp(app: AppInfo) {
        forcePauseVideo = true
        runCatching {
            startActivity(app.launchIntent)
        }.onFailure {
            forcePauseVideo = false
            Toast.makeText(this, "Nepavyko paleisti ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchMediaHistoryItem(item: MediaHistoryItem) {
        when (val plan = MediaHistoryLogic.resolveLaunchPlan(item)) {
            is MediaLaunchPlan.DeepLink -> {
                val deepIntent = Intent(Intent.ACTION_VIEW, Uri.parse(plan.uri)).apply {
                    setPackage(item.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                forcePauseVideo = true
                if (runCatching { startActivity(deepIntent) }.isSuccess) return
                forcePauseVideo = false
            }

            is MediaLaunchPlan.YouTubeTitleSearch -> {
                // a) Try YouTube search results URL targeted to SmartTube / YouTube
                val encodedQuery = Uri.encode(plan.query)
                val searchViewIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encodedQuery"),
                ).apply {
                    setPackage(item.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                forcePauseVideo = true
                if (runCatching { startActivity(searchViewIntent) }.isSuccess) return

                // b) Fallback to ACTION_SEARCH with SearchManager.QUERY
                val actionSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage(item.packageName)
                    putExtra(SearchManager.QUERY, plan.query)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (runCatching { startActivity(actionSearchIntent) }.isSuccess) return
                forcePauseVideo = false
            }

            MediaLaunchPlan.AppMainLaunch -> Unit
        }

        // c) Clean fallback to the app's main Leanback / launch intent
        val normPkg = MediaHistoryLogic.normalizePackage(item.packageName)
        val app = allInstalledApps.firstOrNull {
            MediaHistoryLogic.normalizePackage(it.packageName) == normPkg
        }
        if (app != null) {
            launchApp(app)
            return
        }
        forcePauseVideo = true
        val fallbackIntent = packageManager.getLeanbackLaunchIntentForPackage(item.packageName)
            ?: packageManager.getLaunchIntentForPackage(item.packageName)
        if (fallbackIntent != null) {
            fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(fallbackIntent) }.onFailure {
                forcePauseVideo = false
                Toast.makeText(this, "Nepavyko atidaryti „${item.title}“", Toast.LENGTH_SHORT).show()
            }
        } else {
            forcePauseVideo = false
            Toast.makeText(this, "Programėlė nerasta", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canResolve = runCatching {
            intent.resolveActivity(packageManager) != null
        }.getOrDefault(false)

        if (!canResolve) {
            showNotificationAccessGuide = true
            return
        }

        val opened = runCatching {
            startActivity(intent)
        }.isSuccess

        if (!opened) {
            showNotificationAccessGuide = true
        }
    }

    private fun togglePinApp(app: AppInfo) {
        val isPinned = dockApps.any { it.packageName == app.packageName }
        if (isPinned) {
            preferences.unpinFromDock(app.packageName, dockApps)
        } else {
            preferences.pinToDock(app.packageName, dockApps)
        }
        recomputeAppLists()
    }

    private fun hideApp(app: AppInfo) {
        if (dockApps.any { it.packageName == app.packageName }) {
            preferences.unpinFromDock(app.packageName, dockApps)
        }
        preferences.hidePackage(app.packageName)
        recomputeAppLists()
    }

    private fun restoreHiddenApp(app: AppInfo) {
        preferences.unhidePackage(app.packageName)
        recomputeAppLists()
    }

    private fun restoreAllHiddenApps() {
        preferences.clearHiddenPackages()
        recomputeAppLists()
    }

    private fun uninstallApp(app: AppInfo) {
        val intent = Intent(
            Intent.ACTION_DELETE,
            Uri.parse("package:${app.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            startActivity(intent)
        }.onFailure {
            Toast.makeText(this, "Nepavyko atidaryti šalinimo lango", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openAppInfo(app: AppInfo) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${app.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    // --- Background & system settings ---

    private fun selectBackground(selection: BackgroundSelection) {
        preferences.setBackgroundSelection(selection)
        backgroundSelection = selection
    }

    private fun launchBackgroundPicker() {
        runCatching {
            backgroundDocumentPicker.launch(arrayOf("image/*"))
        }.onFailure {
            Toast.makeText(
                this,
                "Nerasta failų naršyklė paveikslėlio pasirinkimui",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openUsbFileManager() {
        // 1. Try known installed Android TV file managers first
        val knownFileManagers = listOf(
            "com.lonelycatgames.Xplore",
            "nextapp.fx",
            "pl.solidexplorer2",
            "com.mixplorer",
            "dev.dworks.apps.anexplorer",
            "com.alphainventor.filemanager",
        )
        for (pkg in knownFileManagers) {
            val intent = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                forcePauseVideo = true
                if (runCatching { startActivity(intent) }.isSuccess) return
                forcePauseVideo = false
            }
        }

        // 2. Fallback to Android document tree / internal storage settings
        val docTreeIntent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val canResolveDocTree = runCatching {
            docTreeIntent.resolveActivity(packageManager) != null
        }.getOrDefault(false)
        if (canResolveDocTree && runCatching { startActivity(docTreeIntent) }.isSuccess) return

        val storageIntent = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { startActivity(storageIntent) }.isSuccess) return

        // 3. Final fallback to Android TV system settings
        openSystemSettings()
    }

    private fun openBluetoothSettings() {
        // 1. Direct Android TV "Remotes & Accessories" screen
        val accessoriesIntent = Intent().apply {
            component = ComponentName(
                "com.android.tv.settings",
                "com.android.tv.settings.accessories.AccessoriesActivity",
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { startActivity(accessoriesIntent) }.isSuccess) return

        // 2. Fallback to standard Bluetooth settings
        val btIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { startActivity(btIntent) }.isSuccess) return

        // 3. Final fallback to Android TV system settings
        openSystemSettings()
    }

    private fun openNetworkSettings() {
        val wifiIntent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            startActivity(wifiIntent)
        }.onFailure {
            openSystemSettings()
        }
    }

    private fun openSystemSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }
}
