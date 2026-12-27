package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shieldlauncher.tv.BuildConfig
import com.shieldlauncher.tv.config.BackgroundMode
import com.shieldlauncher.tv.config.BackgroundSelection
import com.shieldlauncher.tv.config.LauncherDefaults
import com.shieldlauncher.tv.data.AppInfo
import com.shieldlauncher.tv.data.BundledWallpaper
import com.shieldlauncher.tv.data.WallpaperCatalog
import com.shieldlauncher.tv.data.WatchHistoryDiagnostics
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState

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
    hiddenAppsCount: Int,
    watchHistoryDiagnostics: WatchHistoryDiagnostics,
    updateState: UpdateUiState,
    onOpenBackgroundPicker: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onRefreshWatchHistory: () -> Unit,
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
                label = "Fonas",
                detail = backgroundLabel,
                onClick = {
                    onDismiss()
                    onOpenBackgroundPicker()
                },
                focusModifier = Modifier.focusRequester(firstFocus),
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
                detail = watchHistoryDiagnostics.formatStatusLine(),
                onClick = onRefreshWatchHistory,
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

            Text(
                text = "Patarimas: ilgai paspauskite OK ant bet kurios programėlės, kad ją pridėtumėte, perkeltumėte ar paslėptumėte.",
                fontSize = 11.sp,
                color = ShieldColors.TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )

            ModalActionRow(
                label = "Uždaryti",
                onClick = onDismiss,
            )
        }
    }
}

@Composable
fun BackgroundPickerDialog(
    currentSelection: BackgroundSelection,
    availableWallpapers: List<BundledWallpaper>,
    onSelectVideoWallpaper: (String) -> Unit,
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
            subtitle = "Pasirinkite nuotaikos vaizdo foną (automatiškai pauzuojamas fone)",
        ) {
            availableWallpapers.forEachIndexed { index, wallpaper ->
                key(wallpaper.fileName) {
                    val isActive = currentSelection.mode == BackgroundMode.DEFAULT_VIDEO &&
                        currentSelection.assetFileName == wallpaper.fileName
                    ModalActionRow(
                        label = wallpaper.displayName,
                        detail = if (isActive) "Aktyvus" else "Ciklinis 4K vaizdo fonas",
                        accent = isActive,
                        onClick = {
                            onSelectVideoWallpaper(wallpaper.fileName)
                            onDismiss()
                        },
                        focusModifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
            }

            ModalActionRow(
                label = "Gryna juoda",
                detail = if (currentSelection.mode == BackgroundMode.PURE_BLACK) "Aktyvus" else "Minimalistinis OLED juodas fonas",
                accent = currentSelection.mode == BackgroundMode.PURE_BLACK,
                onClick = {
                    onSelectPureBlack()
                    onDismiss()
                },
                focusModifier = if (availableWallpapers.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier,
            )

            ModalActionRow(
                label = "Pasirinkti iš Shield saugyklos",
                detail = if (currentSelection.mode == BackgroundMode.CUSTOM_URI) {
                    "Aktyvus · Paspauskite norėdami pakeisti paveikslėlį / GIF"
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
private fun GlassModalSurface(
    title: String,
    subtitle: String,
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
                .widthIn(min = 380.dp, max = 500.dp)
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
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused && destructive -> Color(0x55EF4444)
            isFocused -> Color(0x38FF8C24)
            accent -> ShieldColors.AmberFill
            destructive -> Color(0x1FEF4444)
            else -> Color(0x18FFFFFF)
        },
        label = "modalRowBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused && destructive -> Color(0xFFF87171)
            isFocused -> ShieldColors.FocusOrange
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
            )
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isFocused || accent) FontWeight.Medium else FontWeight.Normal,
                color = when {
                    destructive -> Color(0xFFFCA5A5)
                    accent && !isFocused -> ShieldColors.AmberBright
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
