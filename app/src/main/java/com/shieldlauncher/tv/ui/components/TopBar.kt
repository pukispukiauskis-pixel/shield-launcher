package com.shieldlauncher.tv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.shieldlauncher.tv.data.LithuanianTimeHelper
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.WeatherInfo
import com.shieldlauncher.tv.ui.theme.ShieldColors
import com.shieldlauncher.tv.update.ReleaseInfo
import com.shieldlauncher.tv.update.UpdateUiState
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Minimalist 4K OLED Top Bar:
 * - TOP-LEFT: Clean 3-line stack:
 *     Line 1: Dynamic Lithuanian time-based greeting
 *     Line 2: Large bold crisp white digital clock
 *     Line 3: Lithuanian date + "• Pasvalys +X°C" with small weather icon
 * - TOP-RIGHT: Compact frosted-glass pill buttons for Update, Network, and Settings
 *   with glowing warm orange focus border.
 */
@Composable
fun TopBar(
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    updateState: UpdateUiState,
    settingsFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onTopBarFocused: () -> Unit,
    onUpdateBadgeClick: (ReleaseInfo) -> Unit,
    onNetworkClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val remainder = 1000L - (nowMillis % 1000L)
            delay(remainder.coerceAtLeast(250L))
        }
    }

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

    val downModifier = if (downFocusRequester != null) {
        Modifier.focusProperties { down = downFocusRequester }
    } else {
        Modifier
    }

    val textShadow = remember {
        Shadow(
            color = Color(0xA6000000),
            offset = Offset(0f, 2f),
            blurRadius = 10f,
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        // TOP-LEFT: Clean single-layer 3-line stack
        Column {
            // Line 1: Dynamic Lithuanian greeting
            Text(
                text = greeting,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.4.sp,
                    color = ShieldColors.AmberBright.copy(alpha = 0.94f),
                    shadow = textShadow,
                ),
            )

            // Line 2: Large bold white digital clock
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

            // Line 3: Date + "• Pasvalys +X°C" + small weather icon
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
                    WeatherConditionIcon(
                        condition = weather.condition,
                        size = 14.dp,
                    )
                    val tempText = if (weather.temperatureCelsius > 0) {
                        "+${weather.temperatureCelsius}°C"
                    } else {
                        "${weather.temperatureCelsius}°C"
                    }
                    Text(
                        text = "${weather.city} $tempText",
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = ShieldColors.TextSecondary,
                            shadow = textShadow,
                        ),
                    )
                }
            }
        }

        // TOP-RIGHT: Compact frosted-glass pill buttons
        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdatePill(
                state = updateState,
                focusModifier = downModifier,
                onFocused = onTopBarFocused,
                onClick = onUpdateBadgeClick,
            )
            NetworkStatusPill(
                status = networkStatus,
                focusModifier = downModifier,
                onFocused = onTopBarFocused,
                onClick = onNetworkClick,
            )
            SettingsPill(
                focusModifier = Modifier
                    .focusRequester(settingsFocusRequester)
                    .then(downModifier),
                onFocused = onTopBarFocused,
                onClick = onSettingsClick,
            )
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
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "updatePillScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) Color(0xD63F220A) else Color(0xA629190A),
        label = "updatePillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.FocusOrange else ShieldColors.AmberPrimary.copy(alpha = 0.85f),
        label = "updatePillBorder",
    )

    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 16.dp else 9.dp,
                shape = pillShape,
                ambientColor = ShieldColors.AmberGlow,
                spotColor = ShieldColors.AmberGlow,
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
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(ShieldColors.FocusOrange),
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = ShieldColors.AmberBright,
        )
    }
}

@Composable
private fun NetworkStatusPill(
    status: NetworkStatus,
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val label = when (status) {
        NetworkStatus.ETHERNET -> "Laidinis"
        NetworkStatus.WIFI -> "Wi-Fi"
        NetworkStatus.CONNECTED -> "Tinklas"
        NetworkStatus.OFFLINE -> "Nėra ryšio"
    }
    val dotColor = if (status == NetworkStatus.OFFLINE) {
        ShieldColors.OfflineRed
    } else {
        ShieldColors.OnlineGreen
    }

    FrostedGlassPill(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        NetworkStatusIcon(
            status = status,
            tint = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
            size = 14.dp,
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.9f)),
        )
    }
}

@Composable
private fun SettingsPill(
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    FrostedGlassPill(
        focusModifier = focusModifier,
        onFocused = onFocused,
        onClick = onClick,
    ) { isFocused ->
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Nustatymai",
            tint = if (isFocused) ShieldColors.FocusOrange else ShieldColors.TextSecondary,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = "Nustatymai",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
        )
    }
}

@Composable
private fun FrostedGlassPill(
    focusModifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    content: @Composable (isFocused: Boolean) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pillScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.PillGlassFocused else ShieldColors.PillGlass,
        label = "pillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.FocusOrange else ShieldColors.GlassBorder,
        label = "pillBorder",
    )

    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 14.dp else 2.dp,
                shape = pillShape,
                ambientColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
                spotColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = borderColor,
                shape = pillShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { focused ->
                    isFocused = focused
                    if (focused) onFocused()
                },
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content(isFocused)
    }
}
