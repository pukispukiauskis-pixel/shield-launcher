package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shieldlauncher.tv.data.BluetoothStatus
import com.shieldlauncher.tv.data.DailyForecastDay
import com.shieldlauncher.tv.data.LithuanianTimeHelper
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.TopBarDeviceIndicators
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.ui.theme.LocalAccentColor
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.ui.theme.accentBright
import com.shieldlauncher.tv.ui.theme.accentDarkPillBg
import com.shieldlauncher.tv.ui.theme.accentFocusedGlass
import com.shieldlauncher.tv.ui.theme.accentGlow
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Minimalist 4K OLED Top Bar:
 * - TOP-LEFT: Clean 3-line stack (greeting, bold clock, date + Pasvalys weather), dimmed smoothly in OLED Ambient Mode.
 * - TOP-RIGHT: Sleek circular icon-only frosted-glass buttons (Network icon + dot, Settings gear icon)
 *   plus the "Atnaujinti" pill when an update is available — faded out completely in OLED Ambient Mode.
 */
@Composable
fun TopBar(
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    bluetoothStatus: BluetoothStatus,
    deviceIndicators: TopBarDeviceIndicators,
    isBackgroundVideoMuted: Boolean,
    updateState: UpdateUiState,
    isAmbientMode: Boolean,
    isWeatherForecastExpanded: Boolean,
    clockAlpha: Float,
    controlsAlpha: Float,
    canFocusControls: Boolean,
    settingsFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onTopBarFocused: () -> Unit,
    onWeatherForecastExpandedChanged: (Boolean) -> Unit,
    onUpdateBadgeClick: (ReleaseInfo) -> Unit,
    onToggleBackgroundVideoMute: () -> Unit,
    onUsbClick: () -> Unit,
    onBluetoothClick: () -> Unit,
    onNetworkClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Wake only at exact minute boundaries (no 1-second recomposition churn)
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val msUntilNextMinute = 60_000L - (nowMillis % 60_000L)
            delay(msUntilNextMinute.coerceAtLeast(1_000L) + 50L)
        }
    }

    // OLED Burn-In Protection: gently pixel-shift the ambient clock by ±5 dp every 25s while in Ambient Mode
    var pixelShiftStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(isAmbientMode) {
        if (!isAmbientMode) {
            pixelShiftStep = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(25_000L)
            pixelShiftStep = (pixelShiftStep + 1) % AMBIENT_PIXEL_SHIFT_OFFSETS.size
        }
    }
    val (targetShiftX, targetShiftY) = if (isAmbientMode) {
        AMBIENT_PIXEL_SHIFT_OFFSETS[pixelShiftStep]
    } else {
        0 to 0
    }
    val shiftX by animateDpAsState(
        targetValue = targetShiftX.dp,
        animationSpec = tween(durationMillis = if (isAmbientMode) 1_800 else 240),
        label = "oledPixelShiftX",
    )
    val shiftY by animateDpAsState(
        targetValue = targetShiftY.dp,
        animationSpec = tween(durationMillis = if (isAmbientMode) 1_800 else 240),
        label = "oledPixelShiftY",
    )

    val minuteBucket = nowMillis / 60_000L
    val timeSnapshot = remember(minuteBucket) {
        val cal = Calendar.getInstance()
        Triple(
            LithuanianTimeHelper.greetingForHour(cal.get(Calendar.HOUR_OF_DAY)),
            LithuanianTimeHelper.formatClock(cal),
            LithuanianTimeHelper.formatDate(cal),
        )
    }
    val (greeting, formattedClock, formattedDate) = timeSnapshot

    val controlFocusModifier = Modifier.focusProperties {
        canFocus = canFocusControls
        if (downFocusRequester != null) {
            down = downFocusRequester
        }
    }

    val textShadow = remember {
        Shadow(
            color = Color(0xA6000000),
            offset = Offset(0f, 2f),
            blurRadius = 10f,
        )
    }

    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        // TOP-LEFT: Clean single-layer 3-line stack (dimmed + subtly pixel-shifted in OLED Ambient Mode)
        Column(
            modifier = Modifier
                .offset(x = shiftX, y = shiftY)
                .alpha(clockAlpha),
        ) {
            Text(
                text = greeting,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    color = accentBright.copy(alpha = 0.94f),
                    shadow = textShadow,
                ),
            )

            Text(
                text = formattedClock,
                style = TextStyle(
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.2).sp,
                    lineHeight = 48.sp,
                    fontFeatureSettings = "tnum",
                    color = ShieldColors.TextPrimary,
                    shadow = textShadow,
                ),
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formattedDate,
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ShieldColors.TextSecondary,
                        shadow = textShadow,
                    ),
                )
                if (weather != null) {
                    Text(
                        text = "•",
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            color = ShieldColors.TextMuted,
                            shadow = textShadow,
                        ),
                    )
                    WeatherPillButton(
                        weather = weather,
                        isExpanded = isWeatherForecastExpanded,
                        canFocus = canFocusControls && weather.dailyForecast.isNotEmpty(),
                        downFocusRequester = downFocusRequester,
                        textShadow = textShadow,
                        onFocused = onTopBarFocused,
                        onFocusLost = {
                            if (isWeatherForecastExpanded) {
                                onWeatherForecastExpandedChanged(false)
                            }
                        },
                        onClick = {
                            if (weather.dailyForecast.isNotEmpty()) {
                                onWeatherForecastExpandedChanged(!isWeatherForecastExpanded)
                            }
                        },
                    )
                }
            }

            // Click-to-expand 5-day OLED weather forecast dropdown card
            AnimatedVisibility(
                visible = isWeatherForecastExpanded &&
                    !weather?.dailyForecast.isNullOrEmpty() &&
                    !isAmbientMode,
                enter = fadeIn(tween(180)) + expandVertically(
                    animationSpec = tween(220),
                    expandFrom = Alignment.Top,
                ),
                exit = fadeOut(tween(140)) + shrinkVertically(
                    animationSpec = tween(170),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                val forecastDays = weather?.dailyForecast.orEmpty()
                if (forecastDays.isNotEmpty()) {
                    FiveDayForecastCard(
                        days = forecastDays,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }

        // TOP-RIGHT: Compact frosted-glass icon-only circular buttons (+ subtle Update pill when available)
        Row(
            modifier = Modifier
                .padding(top = 4.dp)
                .alpha(controlsAlpha)
                .focusProperties { canFocus = canFocusControls },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdatePill(
                state = updateState,
                focusModifier = controlFocusModifier,
                onFocused = onTopBarFocused,
                onClick = onUpdateBadgeClick,
            )
            // Subtle non-focusable remote low-battery alert (< 20% only)
            AnimatedVisibility(
                visible = deviceIndicators.remoteBatteryLow,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LowBatteryStatusIcon(
                        tint = Color(0xFFFF7043),
                        size = 18.dp,
                    )
                }
            }
            // Dynamic focusable USB storage button (hidden when no removable drive is mounted)
            AnimatedVisibility(
                visible = deviceIndicators.isUsbStorageConnected,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
            ) {
                UsbStorageIconButton(
                    focusModifier = controlFocusModifier,
                    onFocused = onTopBarFocused,
                    onClick = onUsbClick,
                )
            }
            SoundMuteIconButton(
                isMuted = isBackgroundVideoMuted,
                focusModifier = controlFocusModifier,
                onFocused = onTopBarFocused,
                onClick = onToggleBackgroundVideoMute,
            )
            BluetoothIconButton(
                status = bluetoothStatus,
                isAudioConnected = deviceIndicators.bluetoothAudioConnected,
                audioBatteryPercent = deviceIndicators.connectedAudioBatteryPercent,
                textShadow = textShadow,
                focusModifier = controlFocusModifier,
                onFocused = onTopBarFocused,
                onClick = onBluetoothClick,
            )
            NetworkIconButton(
                status = networkStatus,
                focusModifier = controlFocusModifier,
                onFocused = onTopBarFocused,
                onClick = onNetworkClick,
            )
            SettingsIconButton(
                focusModifier = Modifier
                    .focusRequester(settingsFocusRequester)
                    .then(controlFocusModifier),
                onFocused = onTopBarFocused,
                onClick = onSettingsClick,
            )
        }
    }
}

@Composable
private fun WeatherPillButton(
    weather: WeatherInfo,
    isExpanded: Boolean,
    canFocus: Boolean,
    downFocusRequester: FocusRequester?,
    textShadow: Shadow,
    onFocused: () -> Unit,
    onFocusLost: () -> Unit,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()
    val accentGlow = accent.accentGlow()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "weatherPillScale",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> accent.accentFocusedGlass()
            isExpanded -> ShieldColors.PillGlass
            else -> Color.Transparent
        },
        label = "weatherPillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> accent
            isExpanded -> accent.copy(alpha = 0.55f)
            else -> Color.Transparent
        },
        label = "weatherPillBorder",
    )

    val tempText = if (weather.temperatureCelsius > 0) {
        "+${weather.temperatureCelsius}°C"
    } else {
        "${weather.temperatureCelsius}°C"
    }
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 10.dp else 0.dp,
                shape = pillShape,
                ambientColor = if (isFocused) accentGlow else Color.Transparent,
                spotColor = if (isFocused) accentGlow else Color.Transparent,
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = borderColor,
                shape = pillShape,
            )
            .focusProperties {
                this.canFocus = canFocus
                if (downFocusRequester != null) {
                    down = downFocusRequester
                }
            }
            .tvFocusableAction(
                onFocusChange = { focused ->
                    isFocused = focused
                    if (focused) {
                        onFocused()
                    } else {
                        onFocusLost()
                    }
                },
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        WeatherConditionIcon(
            condition = weather.condition,
            tint = accentBright,
            size = 14.dp,
        )
        Text(
            text = "${weather.city} $tempText",
            style = TextStyle(
                fontSize = 12.5.sp,
                fontWeight = if (isFocused || isExpanded) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
                shadow = textShadow,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun FiveDayForecastCard(
    days: List<DailyForecastDay>,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()
    val cardShape = RoundedCornerShape(16.dp)

    Row(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = cardShape,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(cardShape)
            .background(Color(0xEB0D0F16))
            .border(1.dp, accent.copy(alpha = 0.42f), cardShape)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        days.forEachIndexed { index, day ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(40.dp)
                        .background(Color(0x1EFFFFFF)),
                )
            }
            Column(
                modifier = Modifier.width(64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = day.shortWeekdayLt,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (index == 0) accentBright else ShieldColors.TextSecondary,
                    maxLines = 1,
                )
                WeatherConditionIcon(
                    condition = day.condition,
                    tint = accent,
                    size = 18.dp,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${day.maxTempC}°",
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            color = ShieldColors.TextPrimary,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = "/ ${day.minTempC}°",
                        style = TextStyle(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Normal,
                            fontFeatureSettings = "tnum",
                            color = ShieldColors.TextMuted,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdatePill(
    state: UpdateUiState,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: (ReleaseInfo) -> Unit,
) {
    val pillData: Pair<String, ReleaseInfo>? = when (state) {
        is UpdateUiState.Available -> "Atnaujinti · ${state.release.tagName}" to state.release
        is UpdateUiState.Downloading -> {
            val label = if (state.progressPercent >= 0) {
                "Siunčiama ${state.progressPercent}%…"
            } else {
                "Siunčiama…"
            }
            label to state.release
        }

        is UpdateUiState.NeedsInstallPermission -> "Leisti diegimą" to state.release
        is UpdateUiState.Installing -> "Diegiama…" to state.release
        is UpdateUiState.Error -> state.release?.let { "Atnaujinti · ${it.tagName}" to it }
        else -> null
    }

    if (pillData == null) return
    val (label, release) = pillData

    var isFocused by remember { mutableStateOf(false) }
    val accent = LocalAccentColor.current
    val accentBright = accent.accentBright()
    val accentGlow = accent.accentGlow()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "updatePillScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) accent.accentFocusedGlass() else accent.accentDarkPillBg(alpha = 0.68f),
        label = "updatePillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) accent else accent.copy(alpha = 0.78f),
        label = "updatePillBorder",
    )

    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 16.dp else 9.dp,
                shape = pillShape,
                ambientColor = accentGlow,
                spotColor = accentGlow,
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.9.dp else 1.2.dp,
                color = borderColor,
                shape = pillShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { focused ->
                    isFocused = focused
                    if (focused) onFocused()
                },
                onClick = { onClick(release) },
            )
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentBright,
        )
    }
}

@Composable
private fun SoundMuteIconButton(
    isMuted: Boolean,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    FrostedCircularIconButton(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        Crossfade(
            targetState = isMuted,
            animationSpec = tween(180),
            label = "bgSoundMuteCrossfade",
        ) { muted ->
            SoundToggleIcon(
                isMuted = muted,
                tint = when {
                    isFocused -> ShieldColors.TextPrimary
                    !muted -> ShieldColors.TextPrimary.copy(alpha = 0.88f)
                    else -> ShieldColors.TextSecondary.copy(alpha = 0.72f)
                },
                size = 18.dp,
            )
        }
    }
}

@Composable
private fun UsbStorageIconButton(
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    FrostedCircularIconButton(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        UsbStorageIcon(
            tint = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
            size = 18.dp,
        )
    }
}

@Composable
private fun BluetoothIconButton(
    status: BluetoothStatus,
    isAudioConnected: Boolean,
    audioBatteryPercent: Int?,
    textShadow: Shadow,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val showAudioIcon = isAudioConnected || status == BluetoothStatus.AUDIO_CONNECTED
    val statusDotColor: Color? = when {
        showAudioIcon -> Color(0xFF38BDF8)
        status == BluetoothStatus.CONNECTED -> ShieldColors.OnlineGreen
        else -> null
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FrostedCircularIconButton(
            focusModifier = focusModifier,
            onFocused = onFocused,
            onClick = onClick,
        ) { isFocused ->
            Box(contentAlignment = Alignment.Center) {
                Crossfade(
                    targetState = showAudioIcon,
                    animationSpec = tween(220),
                    label = "btHeadphonesCrossfade",
                ) { audioConnected ->
                    if (audioConnected) {
                        HeadphonesStatusIcon(
                            tint = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
                            size = 18.dp,
                        )
                    } else {
                        BluetoothStatusIcon(
                            tint = when {
                                isFocused -> ShieldColors.TextPrimary
                                status == BluetoothStatus.OFF -> ShieldColors.TextMuted
                                else -> ShieldColors.TextSecondary
                            },
                            size = 18.dp,
                        )
                    }
                }
                if (statusDotColor != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 3.dp, y = 3.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xE60B0D12))
                            .padding(1.dp)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showAudioIcon && audioBatteryPercent != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
        ) {
            val pct = audioBatteryPercent ?: return@AnimatedVisibility
            Text(
                text = "$pct%",
                style = TextStyle(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    color = ShieldColors.TextSecondary,
                    shadow = textShadow,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NetworkIconButton(
    status: NetworkStatus,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val dotColor = if (status == NetworkStatus.OFFLINE) {
        ShieldColors.OfflineRed
    } else {
        ShieldColors.OnlineGreen
    }

    FrostedCircularIconButton(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        Box(contentAlignment = Alignment.Center) {
            NetworkStatusIcon(
                status = status,
                tint = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
                size = 18.dp,
            )
            // Small connected/offline indicator dot tucked cleanly on bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xE60B0D12))
                    .padding(1.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun SettingsIconButton(
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val accent = LocalAccentColor.current
    FrostedCircularIconButton(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Nustatymai",
            tint = if (isFocused) accent else ShieldColors.TextSecondary,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun FrostedCircularIconButton(
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    content: @Composable (isFocused: Boolean) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val accent = LocalAccentColor.current
    val accentGlow = accent.accentGlow()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iconBtnScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) accent.accentFocusedGlass() else ShieldColors.PillGlass,
        label = "iconBtnBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) accent else ShieldColors.GlassBorder,
        label = "iconBtnBorder",
    )

    Box(
        modifier = Modifier
            .size(40.dp)
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 14.dp else 3.dp,
                shape = CircleShape,
                ambientColor = if (isFocused) accentGlow else Color.Black,
                spotColor = if (isFocused) accentGlow else Color.Black,
            )
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = CircleShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { focused ->
                    isFocused = focused
                    if (focused) onFocused()
                },
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content(isFocused)
    }
}

private val AMBIENT_PIXEL_SHIFT_OFFSETS: List<Pair<Int, Int>> = listOf(
    0 to 0,
    5 to 0,
    5 to 4,
    0 to 5,
    -5 to 4,
    -5 to 0,
    -4 to -4,
    4 to -4,
)
