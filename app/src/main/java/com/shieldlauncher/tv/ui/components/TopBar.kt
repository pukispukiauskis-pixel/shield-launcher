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
import androidx.compose.ui.graphics.Color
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

@Composable
fun TopBar(
    weather: WeatherInfo?,
    networkStatus: NetworkStatus,
    updateState: UpdateUiState,
    settingsFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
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

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        // Left: Lithuanian dynamic greeting, large thin clock, date, and Pasvalys weather
        Column {
            Text(
                text = greeting,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
                color = ShieldColors.AmberBright.copy(alpha = 0.92f),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formattedClock,
                    style = TextStyle(
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraLight,
                        letterSpacing = (-1.0).sp,
                        fontFeatureSettings = "tnum",
                        color = ShieldColors.TextPrimary,
                    ),
                )
                Spacer(modifier = Modifier.width(18.dp))
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        text = formattedDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = ShieldColors.TextSecondary,
                    )
                    if (weather != null) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WeatherConditionIcon(
                                condition = weather.condition,
                                size = 15.dp,
                            )
                            val tempText = if (weather.temperatureCelsius > 0) {
                                "+${weather.temperatureCelsius}°C"
                            } else {
                                "${weather.temperatureCelsius}°C"
                            }
                            Text(
                                text = "${weather.city} · $tempText",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                color = ShieldColors.TextMuted,
                            )
                        }
                    }
                }
            }
        }

        // Right: Frosted dark-glass pill buttons
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdatePill(
                state = updateState,
                focusModifier = downModifier,
                onClick = onUpdateBadgeClick,
            )
            NetworkStatusPill(
                status = networkStatus,
                focusModifier = downModifier,
                onClick = onNetworkClick,
            )
            SettingsPill(
                focusModifier = Modifier
                    .focusRequester(settingsFocusRequester)
                    .then(downModifier),
                onClick = onSettingsClick,
            )
        }
    }
}

@Composable
private fun UpdatePill(
    state: UpdateUiState,
    focusModifier: Modifier,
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
        targetValue = if (isFocused) Color(0xCC3B2A12) else Color(0x9E261B0D),
        label = "updatePillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) ShieldColors.AmberBright else ShieldColors.AmberPrimary.copy(alpha = 0.8f),
        label = "updatePillBorder",
    )

    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 16.dp else 10.dp,
                shape = pillShape,
                ambientColor = ShieldColors.AmberGlow,
                spotColor = ShieldColors.AmberGlow,
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.8.dp else 1.2.dp,
                color = borderColor,
                shape = pillShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { isFocused = it },
                onClick = { onClick(release) },
            )
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(ShieldColors.AmberPrimary),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ShieldColors.AmberBright,
        )
    }
}

@Composable
private fun NetworkStatusPill(
    status: NetworkStatus,
    focusModifier: Modifier,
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
        onClick = onClick,
    ) { isFocused ->
        NetworkStatusIcon(
            status = status,
            tint = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
            size = 15.dp,
        )
        Text(
            text = label,
            fontSize = 12.sp,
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
    onClick: () -> Unit,
) {
    FrostedGlassPill(
        focusModifier = focusModifier,
        onClick = onClick,
    ) { isFocused ->
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Nustatymai",
            tint = if (isFocused) ShieldColors.AmberBright else ShieldColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "Nustatymai",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (isFocused) ShieldColors.TextPrimary else ShieldColors.TextSecondary,
        )
    }
}

@Composable
private fun FrostedGlassPill(
    focusModifier: Modifier,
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
        targetValue = if (isFocused) ShieldColors.AmberBorder else ShieldColors.GlassBorder,
        label = "pillBorder",
    )

    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .scale(scale)
            .shadow(
                elevation = if (isFocused) 12.dp else 2.dp,
                shape = pillShape,
                ambientColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
                spotColor = if (isFocused) ShieldColors.AmberGlow else Color.Black,
            )
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.6.dp else 1.dp,
                color = borderColor,
                shape = pillShape,
            )
            .then(focusModifier)
            .tvFocusableAction(
                onFocusChange = { isFocused = it },
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        content(isFocused)
    }
}
