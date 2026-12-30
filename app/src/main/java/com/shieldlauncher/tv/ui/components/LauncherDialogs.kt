package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shieldlauncher.tv.BuildConfig
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.config.LauncherDefaults
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.BluetoothA2dpQuickController
import com.shieldlauncher.tv.data.BtConnectionState
import com.shieldlauncher.tv.data.DynamicWallpaperStorage
import com.shieldlauncher.tv.data.DynamicWallpaperUiState
import com.shieldlauncher.tv.data.PairedBluetoothDevice
import com.shieldlauncher.tv.data.WallpaperCatalog
import com.shieldlauncher.tv.data.WallpaperEntry
import com.shieldlauncher.tv.media.MediaHistoryStatus
import com.shieldlauncher.tv.media.MediaHistoryStore
import com.shieldlauncher.tv.server.QrCodeGenerator
import com.shieldlauncher.tv.server.WallpaperUploadServer
import com.shieldlauncher.tv.ui.theme.LocalAccentColor
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.ui.theme.accentBright
import com.shieldlauncher.tv.ui.theme.accentFill
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TvDialogProperties = DialogProperties(
    usePlatformDefaultWidth = false,
)

@Composable
fun AppOptionsDialog(
    app: AppInfo,
    isPinnedInDock: Boolean,
    canMoveLeftInDock: Boolean,
    canMoveRightInDock: Boolean,
    canFreeReorder: Boolean,
    onTogglePin: () -> Unit,
    onMoveLeftInDock: () -> Unit,
    onMoveRightInDock: () -> Unit,
    onStartFreeReorder: () -> Unit,
    onHideApp: () -> Unit,
    onUninstallApp: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = app.label,
            subtitle = app.packageName,
        ) {
            ModalActionRow(
                label = if (isPinnedInDock) "Pašalinti iš juostos" else "Pridėti į juostą",
                detail = if (isPinnedInDock) {
                    "Nuimti programėlę nuo apatinės 6 vietų juostos"
                } else {
                    "Prisegti į apatinę 6 vietų pagrindinę juostą"
                },
                accent = true,
                onClick = {
                    onDismiss()
                    onTogglePin()
                },
                focusModifier = Modifier.focusRequester(firstFocus),
            )

            if (isPinnedInDock && canMoveLeftInDock) {
                ModalActionRow(
                    label = "Perkelti kairėn",
                    detail = "Pastumti viena vieta į kairę juostoje",
                    onClick = {
                        onDismiss()
                        onMoveLeftInDock()
                    },
                )
            }

            if (isPinnedInDock && canMoveRightInDock) {
                ModalActionRow(
                    label = "Perkelti dešinėn",
                    detail = "Pastumti viena vieta į dešinę juostoje",
                    onClick = {
                        onDismiss()
                        onMoveRightInDock()
                    },
                )
            }

            if (!isPinnedInDock && canFreeReorder) {
                ModalActionRow(
                    label = "Perkelti",
                    detail = "Keisti vietą tinklelyje su ◀ ▶ ▲ ▼ · OK išsaugoti",
                    onClick = {
                        onDismiss()
                        onStartFreeReorder()
                    },
                )
            }

            ModalActionRow(
                label = "Slėpti programėlę",
                detail = "Paslėpti paleidyklėje (galėsite atkurti nustatymuose)",
                onClick = {
                    onDismiss()
                    onHideApp()
                },
            )

            if (app.isRemovable) {
                ModalActionRow(
                    label = "Ištrinti programėlę",
                    detail = "Atidaryti standartinį Android šalinimo langą",
                    destructive = true,
                    onClick = {
                        onDismiss()
                        onUninstallApp()
                    },
                )
            }

            ModalActionRow(
                label = "Programėlės informacija",
                onClick = {
                    onDismiss()
                    onOpenAppInfo()
                },
            )

            ModalActionRow(
                label = "Atšaukti",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun LauncherSettingsDialog(
    backgroundSelection: BackgroundSelection,
    dynamicWallpaperState: DynamicWallpaperUiState,
    monochromeDockEnabled: Boolean,
    adaptiveAccentEnabled: Boolean,
    adaptiveAccentDescription: String,
    allAppsCount: Int,
    hiddenAppsCount: Int,
    mediaHistoryStatus: MediaHistoryStatus,
    updateState: UpdateUiState,
    onOpenAllApps: () -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    onOpenDynamicWallpapers: () -> Unit,
    onToggleMonochromeDock: () -> Unit,
    onToggleAdaptiveAccent: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onShowNotificationAccessHelp: () -> Unit,
    onClearMediaHistory: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: (ReleaseInfo) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    val backgroundLabel = when (backgroundSelection.mode) {
        BackgroundMode.DEFAULT_VIDEO -> WallpaperCatalog.formatDisplayName(backgroundSelection.assetFileName)
        BackgroundMode.UPLOADED_FILE -> backgroundSelection.uploadedFileName
            ?.let { "${WallpaperCatalog.formatDisplayName(it)} (įkeltas)" }
            ?: "Įkeltas fonas"

        BackgroundMode.PURE_BLACK -> "Gryna juoda"
        BackgroundMode.CUSTOM_URI -> "Pasirinktas iš saugyklos"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Nustatymai",
            subtitle = "Shield Launcher v${BuildConfig.VERSION_NAME}",
        ) {
            ModalActionRow(
                label = "Visos programėlės ($allAppsCount)",
                detail = "Atidaryti visų įdiegtų programėlių tinklelį",
                onClick = {
                    onDismiss()
                    onOpenAllApps()
                },
                focusModifier = Modifier.focusRequester(firstFocus),
            )

            ModalActionRow(
                label = "Fonas",
                detail = backgroundLabel,
                onClick = {
                    onDismiss()
                    onOpenBackgroundPicker()
                },
            )

            ModalActionRow(
                label = "Dinaminiai fonai (12 mėn. + orai)",
                detail = if (dynamicWallpaperState.enabled) {
                    val activeName = dynamicWallpaperState.matchedFileName ?: "Numatytasis fonas"
                    "Įjungta · $activeName"
                } else {
                    "Išjungta · Automatinis fonas pagal mėnesį, paros metą ir orus"
                },
                accent = dynamicWallpaperState.enabled,
                onClick = {
                    onDismiss()
                    onOpenDynamicWallpapers()
                },
            )

            ModalActionRow(
                label = "Monochrominė juosta",
                detail = if (monochromeDockEnabled) {
                    "Įjungta · Neaktyvios piktogramos nespalvotos"
                } else {
                    "Išjungta · Visos piktogramos spalvotos"
                },
                accent = monochromeDockEnabled,
                onClick = onToggleMonochromeDock,
            )

            ModalActionRow(
                label = "Prisitaikanti fokuso spalva",
                detail = if (adaptiveAccentEnabled) {
                    "Įjungta · $adaptiveAccentDescription (pagal sezoną ir orus)"
                } else {
                    "Išjungta · Klasikinė oranžinė fokuso spalva"
                },
                accent = adaptiveAccentEnabled,
                onClick = onToggleAdaptiveAccent,
            )

            ModalActionRow(
                label = "Paslėptos programėlės",
                detail = if (hiddenAppsCount == 0) {
                    "Nėra paslėptų programėlių"
                } else {
                    "Paslėpta: $hiddenAppsCount · Peržiūrėti ir atkurti"
                },
                onClick = {
                    onDismiss()
                    onOpenHiddenApps()
                },
            )

            ModalActionRow(
                label = "Tęsti žiūrėjimą (būsena)",
                detail = if (mediaHistoryStatus.hasNotificationAccess) {
                    mediaHistoryStatus.formatStatusLine()
                } else {
                    "${mediaHistoryStatus.formatStatusLine()} · OK – nustatymai · Ilgas OK – ADB instrukcija"
                },
                accent = mediaHistoryStatus.hasNotificationAccess,
                onClick = {
                    onDismiss()
                    onOpenNotificationAccess()
                },
                onLongClick = {
                    onDismiss()
                    onShowNotificationAccessHelp()
                },
            )

            ModalActionRow(
                label = "Išvalyti žiūrėjimo istoriją",
                detail = if (mediaHistoryStatus.totalItems == 0) {
                    "Istorija tuščia (0 įrašų)"
                } else {
                    "Ištrinti visus išsaugotus įrašus (${mediaHistoryStatus.totalItems}) ir miniatiūras"
                },
                destructive = mediaHistoryStatus.totalItems > 0,
                onClick = onClearMediaHistory,
            )

            when (updateState) {
                is UpdateUiState.Available -> {
                    ModalActionRow(
                        label = "Atnaujinti į ${updateState.release.tagName}",
                        detail = "Rasta nauja versija GitHub",
                        accent = true,
                        onClick = {
                            onDismiss()
                            onInstallUpdate(updateState.release)
                        },
                    )
                }

                is UpdateUiState.NeedsInstallPermission -> {
                    ModalActionRow(
                        label = "Leisti diegimą (${updateState.release.tagName})",
                        detail = "Atidaryti nežinomų programų leidimą ir tęsti",
                        accent = true,
                        onClick = {
                            onDismiss()
                            onInstallUpdate(updateState.release)
                        },
                    )
                }

                is UpdateUiState.Checking -> {
                    ModalActionRow(
                        label = "Tikrinami atnaujinimai…",
                        detail = "${LauncherDefaults.GITHUB_OWNER}/${LauncherDefaults.GITHUB_REPO}",
                        onClick = {},
                    )
                }

                is UpdateUiState.Downloading -> {
                    val pct = if (updateState.progressPercent >= 0) "${updateState.progressPercent}%" else "…"
                    ModalActionRow(
                        label = "Siunčiama ${updateState.release.tagName} ($pct)",
                        detail = "Diegimo vedlys atsidarys automatiškai",
                        accent = true,
                        onClick = {},
                    )
                }

                is UpdateUiState.UpToDate -> {
                    ModalActionRow(
                        label = "Tikrinti atnaujinimus",
                        detail = "Naudojate naujausią versiją (v${BuildConfig.VERSION_NAME})",
                        onClick = onCheckUpdates,
                    )
                }

                is UpdateUiState.Error -> {
                    ModalActionRow(
                        label = "Tikrinti atnaujinimus",
                        detail = updateState.message,
                        onClick = onCheckUpdates,
                    )
                }

                else -> {
                    ModalActionRow(
                        label = "Tikrinti atnaujinimus",
                        detail = "GitHub: ${LauncherDefaults.GITHUB_OWNER}/${LauncherDefaults.GITHUB_REPO}",
                        onClick = onCheckUpdates,
                    )
                }
            }

            ModalActionRow(
                label = "Android TV sistemos nustatymai",
                detail = "Tinklas, ekranas, garsas, programėlės",
                onClick = {
                    onDismiss()
                    onOpenSystemSettings()
                },
            )

            ModalActionRow(
                label = "Uždaryti",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun BluetoothQuickMenuDialog(
    onOpenSystemBluetoothSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val controller = remember(context) { BluetoothA2dpQuickController(context) }
    val state by controller.state.collectAsState()
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()

    val firstDeviceFocus = remember { FocusRequester() }
    val systemSettingsFocus = remember { FocusRequester() }

    DisposableEffect(controller) {
        controller.start()
        onDispose { controller.stop() }
    }

    LaunchedEffect(state.devices.isEmpty()) {
        val target = if (state.devices.isEmpty()) systemSettingsFocus else firstDeviceFocus
        runCatching { target.requestFocus() }
    }

    val audioDevices = remember(state.devices) { state.devices.filter { it.isAudioDevice } }
    val otherDevices = remember(state.devices) { state.devices.filterNot { it.isAudioDevice } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Bluetooth garsas",
            subtitle = when {
                !state.bluetoothEnabled -> "Bluetooth šiuo metu išjungtas"
                !state.hasPermission -> "Reikalingas Bluetooth leidimas – naudokite sistemos nustatymus"
                audioDevices.isNotEmpty() -> "Paspauskite OK norėdami prijungti arba atjungti ausines / kolonėlę"
                else -> "Nėra suporuotų garso įrenginių – pridėkite per sistemos nustatymus"
            },
            minWidth = 440.dp,
            maxWidth = 560.dp,
        ) {
            val statusMsg = state.statusMessage
            if (!statusMsg.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x990A0C12))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = statusMsg,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentBright,
                    )
                }
            }

            if (audioDevices.isNotEmpty()) {
                SectionMiniLabel("Garso įrenginiai (${audioDevices.size})")
                audioDevices.forEachIndexed { index, device ->
                    key("bt_audio_${device.address}") {
                        BluetoothQuickDeviceRow(
                            device = device,
                            focusModifier = if (index == 0) Modifier.focusRequester(firstDeviceFocus) else Modifier,
                            onClick = {
                                controller.toggleDeviceConnection(
                                    item = device,
                                    onFallbackToSystemSettings = {
                                        onDismiss()
                                        onOpenSystemBluetoothSettings()
                                    },
                                )
                            },
                        )
                    }
                }
            }

            if (otherDevices.isNotEmpty()) {
                SectionMiniLabel("Kiti suporuoti įrenginiai (${otherDevices.size})")
                otherDevices.forEachIndexed { index, device ->
                    key("bt_other_${device.address}") {
                        val isFirstOverall = audioDevices.isEmpty() && index == 0
                        BluetoothQuickDeviceRow(
                            device = device,
                            focusModifier = if (isFirstOverall) Modifier.focusRequester(firstDeviceFocus) else Modifier,
                            onClick = {
                                onDismiss()
                                onOpenSystemBluetoothSettings()
                            },
                        )
                    }
                }
            }

            SectionMiniLabel("Nustatymai")

            ModalActionRow(
                label = "Sistemos Bluetooth nustatymai",
                detail = "Susieti naujas ausines, kolonėles ar pultelius",
                accent = state.devices.isEmpty(),
                onClick = {
                    onDismiss()
                    onOpenSystemBluetoothSettings()
                },
                focusModifier = Modifier.focusRequester(systemSettingsFocus),
            )

            ModalActionRow(
                label = "Uždaryti",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun BluetoothQuickDeviceRow(
    device: PairedBluetoothDevice,
    focusModifier: Modifier,
    onClick: () -> Unit,
) {
    val isConnected = device.connectionState == BtConnectionState.CONNECTED
    val isConnecting = device.connectionState == BtConnectionState.CONNECTING

    val stateLabel = when (device.connectionState) {
        BtConnectionState.CONNECTED -> "Prijungta"
        BtConnectionState.CONNECTING -> "Jungiamasi..."
        BtConnectionState.DISCONNECTED -> "Atjungta"
    }
    val batterySuffix = device.batteryPercent?.let { " · $it%" }.orEmpty()
    val actionHint = when {
        !device.isAudioDevice -> " · Atidaryti nustatymus"
        isConnected -> " · OK – atjungti"
        isConnecting -> ""
        else -> " · OK – prijungti"
    }

    ModalActionRow(
        label = device.name,
        detail = "$stateLabel$batterySuffix$actionHint",
        accent = isConnected,
        leadingIndicatorColor = when {
            isConnected && device.isAudioDevice -> Color(0xFF38BDF8)
            isConnected -> ShieldColors.OnlineGreen
            isConnecting -> LocalAccentColor.current
            else -> null
        },
        onClick = onClick,
        focusModifier = focusModifier,
    )
}

@Composable
fun DynamicWallpapersDialog(
    state: DynamicWallpaperUiState,
    onToggleEnabled: () -> Unit,
    onSaveCity: (String) -> Unit,
    onRefreshNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    var cityInput by remember(state.cityName) { mutableStateOf(state.cityName) }
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Dinaminiai fonai (12 mėn. + orai)",
            subtitle = "Automatiškai parenka 4K vaizdo įrašą arba paveikslėlį pagal mėnesį, paros metą ir orus",
            minWidth = 460.dp,
            maxWidth = 600.dp,
        ) {
            ModalActionRow(
                label = if (state.enabled) "Dinaminiai fonai: Įjungta" else "Dinaminiai fonai: Išjungta",
                detail = if (state.enabled) {
                    "Aktyvuota · Paspauskite OK norėdami išjungti"
                } else {
                    "Išjungta · Paspauskite OK norėdami įjungti (naudoja ${DynamicWallpaperStorage.FOLDER_DISPLAY_PATH})"
                },
                accent = state.enabled,
                onClick = onToggleEnabled,
                focusModifier = Modifier.focusRequester(firstFocus),
            )

            SectionMiniLabel("Miestas orams (Open-Meteo)")

            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Pvz., Vilnius, Kaunas, Pasvalys…",
                        fontSize = 13.sp,
                        color = ShieldColors.TextMuted,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ShieldColors.TextPrimary,
                    unfocusedTextColor = ShieldColors.TextPrimary,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = ShieldColors.GlassBorder,
                    focusedContainerColor = Color(0x880B0D14),
                    unfocusedContainerColor = Color(0x660B0D14),
                    cursorColor = accent,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            ModalActionRow(
                label = if (state.isSavingCity) "Ieškoma miesto…" else "Išsaugoti miestą",
                detail = when {
                    !state.cityFeedback.isNullOrBlank() -> state.cityFeedback
                    state.cityName.isNotBlank() -> "Dabartinis miestas: ${state.cityName}"
                    else -> "Randa koordinates per Open-Meteo (be API rakto)"
                },
                accent = !state.cityFeedbackIsError && !state.cityFeedback.isNullOrBlank(),
                destructive = state.cityFeedbackIsError,
                onClick = {
                    if (!state.isSavingCity) {
                        onSaveCity(cityInput)
                    }
                },
            )

            SectionMiniLabel("Būsena")

            // Compact read-only status summary card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x990A0C12))
                    .border(1.dp, ShieldColors.GlassBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                val permissionLabel = if (state.hasStoragePermission) "Suteiktas" else "Nesuteiktas"
                val matchedLabel = state.matchedFileName ?: "Numatytasis fonas"
                val stateLabel = state.stateSummary.ifBlank { "—" }

                Text(
                    text = "Aplankas: ${DynamicWallpaperStorage.FOLDER_DISPLAY_PATH}",
                    fontSize = 11.5.sp,
                    color = ShieldColors.TextSecondary,
                )
                Text(
                    text = "Leidimas: $permissionLabel · Aptikta failų: ${state.detectedFileCount}",
                    fontSize = 11.5.sp,
                    color = if (state.hasStoragePermission) ShieldColors.TextSecondary else Color(0xFFFFAB91),
                )
                Text(
                    text = "Būsena: $stateLabel",
                    fontSize = 11.5.sp,
                    color = ShieldColors.TextPrimary,
                )
                Text(
                    text = "Aktyvus fonas: $matchedLabel",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = accentBright,
                )
            }

            ModalActionRow(
                label = if (state.isRefreshing) "Atnaujinama…" else "Atnaujinti fonus ir orus",
                detail = "Iš naujo nuskaito aplanką ir atnaujina Open-Meteo orus",
                accent = true,
                onClick = {
                    if (!state.isRefreshing) {
                        onRefreshNow()
                    }
                },
            )

            ModalActionRow(
                label = "Atgal",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun BackgroundPickerDialog(
    currentSelection: BackgroundSelection,
    bundledWallpapers: List<WallpaperEntry>,
    uploadedWallpapers: List<WallpaperEntry>,
    onOpenBrowserUpload: () -> Unit,
    onOpenDeleteUploaded: () -> Unit,
    onSelectBundledWallpaper: (String) -> Unit,
    onSelectUploadedWallpaper: (String) -> Unit,
    onDeleteUploadedWallpaper: (String) -> Unit,
    onSelectPureBlack: () -> Unit,
    onPickFromStorage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Fonas",
            subtitle = "Pasirinkite įmontuotą arba per naršyklę įkeltą 4K foną",
        ) {
            ModalActionRow(
                label = "Įkelti foną per naršyklę",
                detail = "Nuskenuokite QR kodą ir įkelkite .mp4, .jpg ar .png iš telefono / PC",
                accent = true,
                onClick = {
                    onDismiss()
                    onOpenBrowserUpload()
                },
                focusModifier = Modifier.focusRequester(firstFocus),
            )

            if (uploadedWallpapers.isNotEmpty()) {
                SectionMiniLabel("Įkelti fonai (${uploadedWallpapers.size})")
                uploadedWallpapers.forEach { wallpaper ->
                    key("up_${wallpaper.fileName}") {
                        val isActive = currentSelection.mode == BackgroundMode.UPLOADED_FILE &&
                            currentSelection.uploadedFileName == wallpaper.fileName
                        val typeText = if (wallpaper.isVideo) "MP4 vaizdo įrašas" else "Paveikslėlis"
                        ModalActionRow(
                            label = wallpaper.displayName,
                            detail = if (isActive) {
                                "Aktyvus · $typeText · Ilgas OK – ištrinti"
                            } else {
                                "$typeText · Ilgas OK – ištrinti"
                            },
                            accent = isActive,
                            onClick = {
                                onSelectUploadedWallpaper(wallpaper.fileName)
                                onDismiss()
                            },
                            onLongClick = { onDeleteUploadedWallpaper(wallpaper.fileName) },
                        )
                    }
                }

                ModalActionRow(
                    label = "Ištrinti įkeltą foną…",
                    detail = "Pašalinti pasirinktinius fonus iš Shield atminties",
                    destructive = true,
                    onClick = {
                        onDismiss()
                        onOpenDeleteUploaded()
                    },
                )
            }

            if (bundledWallpapers.isNotEmpty()) {
                SectionMiniLabel("Integruoti vaizdo fonai")
                bundledWallpapers.forEach { wallpaper ->
                    key("asset_${wallpaper.fileName}") {
                        val isActive = currentSelection.mode == BackgroundMode.DEFAULT_VIDEO &&
                            currentSelection.assetFileName == wallpaper.fileName
                        ModalActionRow(
                            label = wallpaper.displayName,
                            detail = if (isActive) "Aktyvus" else "Ciklinis 4K vaizdo fonas",
                            accent = isActive,
                            onClick = {
                                onSelectBundledWallpaper(wallpaper.fileName)
                                onDismiss()
                            },
                        )
                    }
                }
            }

            SectionMiniLabel("Kitos parinktys")

            ModalActionRow(
                label = "Gryna juoda",
                detail = if (currentSelection.mode == BackgroundMode.PURE_BLACK) "Aktyvus" else "Minimalistinis OLED juodas fonas",
                accent = currentSelection.mode == BackgroundMode.PURE_BLACK,
                onClick = {
                    onSelectPureBlack()
                    onDismiss()
                },
            )

            ModalActionRow(
                label = "Pasirinkti iš Shield saugyklos",
                detail = if (currentSelection.mode == BackgroundMode.CUSTOM_URI) {
                    "Aktyvus · Paspauskite norėdami pakeisti"
                } else {
                    "Palaiko PNG, JPG, WebP ir animuotus GIF"
                },
                accent = currentSelection.mode == BackgroundMode.CUSTOM_URI,
                onClick = {
                    onDismiss()
                    onPickFromStorage()
                },
            )

            ModalActionRow(
                label = "Atgal",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun BrowserUploadDialog(
    onWallpapersChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val closeFocus = remember { FocusRequester() }

    val server = remember(context) {
        WallpaperUploadServer(
            targetDir = WallpaperCatalog.getUploadedWallpapersDir(context),
            onWallpapersChanged = onWallpapersChanged,
        )
    }

    val status by server.status.collectAsState()
    var qrBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()

    // Start embedded HTTP server ONLY while this dialog is open, stop immediately on dismiss/background
    DisposableEffect(server, lifecycleOwner) {
        server.start()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                server.stop()
                onDismiss()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            server.stop()
        }
    }

    LaunchedEffect(status.url) {
        val url = status.url
        qrBitmap = if (!url.isNullOrBlank()) {
            withContext(Dispatchers.IO) { QrCodeGenerator.generateQrBitmap(url, sizePx = 360) }
        } else {
            null
        }
    }

    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Įkelti foną per naršyklę",
            subtitle = "Serveris veikia tik kol šis langas atidarytas (vietinis tinklas)",
            minWidth = 520.dp,
            maxWidth = 640.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Crisp scannable QR code on a clean white card
                Box(
                    modifier = Modifier
                        .size(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = qrBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "QR kodas fonų įkėlimui",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = "…",
                            fontSize = 20.sp,
                            color = Color.Black,
                        )
                    }
                }

                // URL + Instructions + Live upload progress
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Atidarykite naršyklėje:",
                        fontSize = 12.sp,
                        color = ShieldColors.TextMuted,
                    )
                    Text(
                        text = status.url ?: "Ieškomas tinklo adresas…",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentBright,
                    )
                    Text(
                        text = "Nuskenuokite QR kodą telefonu arba suveskite adresą kompiuteryje (tame pačiame Wi-Fi / LAN tinkle). Palaikoma: .mp4, .jpg, .png.",
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = ShieldColors.TextSecondary,
                    )
                    Text(
                        text = status.statusMessage,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ShieldColors.TextPrimary,
                    )

                    val pct = status.activeUploadPercent
                    if (pct != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0x28FFFFFF)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(accent),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            ModalActionRow(
                label = "Uždaryti ir sustabdyti serverį",
                accent = true,
                onClick = onDismiss,
                focusModifier = Modifier.focusRequester(closeFocus),
            )
        }
    }
}

@Composable
fun DeleteUploadedWallpaperDialog(
    uploadedWallpapers: List<WallpaperEntry>,
    onDeleteWallpaper: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(uploadedWallpapers.isEmpty(), uploadedWallpapers.firstOrNull()?.fileName) {
        val target = if (uploadedWallpapers.isEmpty()) closeFocus else firstFocus
        runCatching { target.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Ištrinti įkeltą foną",
            subtitle = if (uploadedWallpapers.isEmpty()) {
                "Neliko jokių įkeltų pasirinktinių fonų"
            } else {
                "Paspauskite OK ant fono, kurį norite ištrinti"
            },
        ) {
            uploadedWallpapers.forEachIndexed { index, wallpaper ->
                key("del_${wallpaper.fileName}") {
                    val sizeMb = if (wallpaper.fileSizeBytes > 0) {
                        String.format("%.1f MB", wallpaper.fileSizeBytes / (1024.0 * 1024.0))
                    } else {
                        ""
                    }
                    ModalActionRow(
                        label = wallpaper.displayName,
                        detail = if (sizeMb.isNotBlank()) "Ištrinti (${wallpaper.fileName} · $sizeMb)" else "Ištrinti",
                        destructive = true,
                        onClick = { onDeleteWallpaper(wallpaper.fileName) },
                        focusModifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
            }

            ModalActionRow(
                label = "Atgal",
                onClick = onDismiss,
                focusModifier = Modifier.focusRequester(closeFocus),
            )
        }
    }
}

@Composable
fun NotificationAccessGuideDialog(
    hasAccess: Boolean,
    onTryOpenSystemScreen: () -> Unit,
    onRecheck: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val adbCommand = remember(context) { MediaHistoryStore.adbAllowListenerCommand(context) }
    val firstFocus = remember { FocusRequester() }
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Pranešimų prieiga (Notification Access)",
            subtitle = if (hasAccess) {
                "Leidimas jau aktyvuotas · Žiūrėjimo istorija įrašoma automatiškai"
            } else {
                "Nvidia Shield TV dažnai slepia šį sistemos langą – leidimą galima suteikti viena ADB komanda"
            },
            minWidth = 480.dp,
            maxWidth = 640.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xB80A0C12))
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = adbCommand,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = accentBright,
                )
            }

            ModalActionRow(
                label = "Atidaryti Android TV pranešimų prieigos langą",
                detail = "Jei paslėptas jūsų Shield sistemoje, naudokite komandą viršuje",
                onClick = onTryOpenSystemScreen,
                focusModifier = Modifier.focusRequester(firstFocus),
            )

            ModalActionRow(
                label = "Patikrinti būseną dar kartą",
                accent = true,
                onClick = onRecheck,
            )

            ModalActionRow(
                label = "Uždaryti",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun HiddenAppsDialog(
    hiddenApps: List<AppInfo>,
    onRestoreApp: (AppInfo) -> Unit,
    onRestoreAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstItemFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(hiddenApps.isEmpty(), hiddenApps.firstOrNull()?.packageName) {
        val target = if (hiddenApps.isEmpty()) closeFocus else firstItemFocus
        runCatching { target.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = TvDialogProperties,
    ) {
        GlassModalSurface(
            title = "Paslėptos programėlės",
            subtitle = if (hiddenApps.isEmpty()) {
                "Šiuo metu visos programėlės yra matomos"
            } else {
                "Paspauskite OK ant programėlės, kad ją atkurtumėte"
            },
        ) {
            hiddenApps.forEachIndexed { index, app ->
                key(app.packageName) {
                    ModalActionRow(
                        label = app.label,
                        detail = "Atkurti paleidyklėje",
                        onClick = { onRestoreApp(app) },
                        focusModifier = if (index == 0) {
                            Modifier.focusRequester(firstItemFocus)
                        } else {
                            Modifier
                        },
                    )
                }
            }

            if (hiddenApps.size > 1) {
                ModalActionRow(
                    label = "Atkurti visas (${hiddenApps.size})",
                    accent = true,
                    onClick = {
                        onRestoreAll()
                        onDismiss()
                    },
                )
            }

            ModalActionRow(
                label = "Uždaryti",
                onClick = onDismiss,
                focusModifier = Modifier.focusRequester(closeFocus),
            )
        }
    }
}

@Composable
private fun SectionMiniLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = ShieldColors.TextMuted,
        modifier = Modifier.padding(top = 6.dp, bottom = 1.dp, start = 4.dp),
    )
}

@Composable
private fun GlassModalSurface(
    title: String,
    subtitle: String,
    minWidth: Dp = 380.dp,
    maxWidth: Dp = 500.dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = minWidth, max = maxWidth)
                .heightIn(max = 500.dp)
                .clip(shape)
                .background(ShieldColors.ModalGlass)
                .border(1.dp, ShieldColors.GlassBorder, shape)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text(
                text = title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Medium,
                color = ShieldColors.TextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = ShieldColors.TextMuted,
            )
            Spacer(modifier = Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun ModalActionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    detail: String? = null,
    accent: Boolean = false,
    destructive: Boolean = false,
    leadingIndicatorColor: Color? = null,
    onLongClick: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val activeAccent = LocalAccentColor.current
    val activeAccentFill = activeAccent.accentFill()
    val activeAccentBright = activeAccent.accentBright()

    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused && destructive -> Color(0x55EF4444)
            isFocused -> activeAccentFill
            accent -> activeAccent.copy(alpha = 0.16f)
            destructive -> Color(0x1FEF4444)
            else -> Color(0x18FFFFFF)
        },
        label = "modalRowBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused && destructive -> Color(0xFFF87171)
            isFocused -> activeAccent
            else -> Color.Transparent
        },
        label = "modalRowBorder",
    )
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(1.5.dp, borderColor, shape)
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { isFocused = it },
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingIndicatorColor != null) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(leadingIndicatorColor),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isFocused || accent) FontWeight.Medium else FontWeight.Normal,
                color = when {
                    destructive -> Color(0xFFFCA5A5)
                    accent && !isFocused -> activeAccentBright
                    else -> ShieldColors.TextPrimary
                },
            )
            if (!detail.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = detail,
                    fontSize = 11.sp,
                    color = ShieldColors.TextSecondary,
                )
            }
        }
    }
}
