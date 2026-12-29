package com.shieldlauncher.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shieldlauncher.tv.data.NetworkStatus
import com.shieldlauncher.tv.data.WeatherCondition
import com.shieldlauncher.tv.ui.theme.ShieldColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WeatherConditionIcon(
    condition: WeatherCondition,
    tint: Color = ShieldColors.AmberBright,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (condition) {
            WeatherCondition.CLEAR_DAY -> {
                val center = Offset(w * 0.5f, h * 0.5f)
                val r = w * 0.22f
                drawCircle(color = tint, radius = r, center = center, style = stroke)
                for (i in 0 until 8) {
                    val angle = i * (PI / 4.0)
                    val start = Offset(
                        center.x + (r * 1.45f * cos(angle)).toFloat(),
                        center.y + (r * 1.45f * sin(angle)).toFloat(),
                    )
                    val end = Offset(
                        center.x + (r * 1.95f * cos(angle)).toFloat(),
                        center.y + (r * 1.95f * sin(angle)).toFloat(),
                    )
                    drawLine(color = tint, start = start, end = end, strokeWidth = w * 0.09f, cap = StrokeCap.Round)
                }
            }

            WeatherCondition.CLEAR_NIGHT -> {
                val path = Path().apply {
                    moveTo(w * 0.62f, h * 0.16f)
                    cubicTo(w * 0.34f, h * 0.22f, w * 0.28f, h * 0.62f, w * 0.54f, h * 0.78f)
                    cubicTo(w * 0.68f, h * 0.86f, w * 0.82f, h * 0.78f, w * 0.84f, h * 0.68f)
                    cubicTo(w * 0.66f, h * 0.72f, w * 0.52f, h * 0.56f, w * 0.56f, h * 0.36f)
                    cubicTo(w * 0.57f, h * 0.28f, w * 0.60f, h * 0.21f, w * 0.62f, h * 0.16f)
                    close()
                }
                drawPath(path = path, color = tint, style = stroke)
            }

            WeatherCondition.PARTLY_CLOUDY -> {
                drawCircle(
                    color = tint,
                    radius = w * 0.16f,
                    center = Offset(w * 0.34f, h * 0.34f),
                    style = stroke,
                )
                drawCloudShape(
                    w = w,
                    h = h,
                    topOffset = 0.22f,
                    color = ShieldColors.TextPrimary,
                    stroke = stroke,
                )
            }

            WeatherCondition.CLOUDY -> {
                drawCloudShape(
                    w = w,
                    h = h,
                    topOffset = 0.16f,
                    color = ShieldColors.TextPrimary,
                    stroke = stroke,
                )
            }

            WeatherCondition.FOG -> {
                val sw = w * 0.09f
                drawLine(ShieldColors.TextSecondary, Offset(w * 0.18f, h * 0.34f), Offset(w * 0.82f, h * 0.34f), sw, StrokeCap.Round)
                drawLine(ShieldColors.TextSecondary, Offset(w * 0.12f, h * 0.54f), Offset(w * 0.76f, h * 0.54f), sw, StrokeCap.Round)
                drawLine(ShieldColors.TextSecondary, Offset(w * 0.24f, h * 0.74f), Offset(w * 0.88f, h * 0.74f), sw, StrokeCap.Round)
            }

            WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> {
                drawCloudShape(
                    w = w,
                    h = h,
                    topOffset = 0.06f,
                    color = ShieldColors.TextPrimary,
                    stroke = stroke,
                )
                val sw = w * 0.09f
                val dropColor = Color(0xFF93C5FD)
                drawLine(dropColor, Offset(w * 0.34f, h * 0.74f), Offset(w * 0.28f, h * 0.90f), sw, StrokeCap.Round)
                drawLine(dropColor, Offset(w * 0.54f, h * 0.74f), Offset(w * 0.48f, h * 0.90f), sw, StrokeCap.Round)
                drawLine(dropColor, Offset(w * 0.72f, h * 0.74f), Offset(w * 0.66f, h * 0.90f), sw, StrokeCap.Round)
            }

            WeatherCondition.SNOW -> {
                drawCloudShape(
                    w = w,
                    h = h,
                    topOffset = 0.06f,
                    color = ShieldColors.TextPrimary,
                    stroke = stroke,
                )
                val r = w * 0.055f
                drawCircle(Color.White, r, Offset(w * 0.32f, h * 0.82f))
                drawCircle(Color.White, r, Offset(w * 0.52f, h * 0.86f))
                drawCircle(Color.White, r, Offset(w * 0.72f, h * 0.82f))
            }

            WeatherCondition.THUNDERSTORM -> {
                drawCloudShape(
                    w = w,
                    h = h,
                    topOffset = 0.04f,
                    color = ShieldColors.TextPrimary,
                    stroke = stroke,
                )
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.62f)
                    lineTo(w * 0.42f, h * 0.78f)
                    lineTo(w * 0.54f, h * 0.78f)
                    lineTo(w * 0.46f, h * 0.94f)
                }
                drawPath(path = bolt, color = ShieldColors.AmberPrimary, style = stroke)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCloudShape(
    w: Float,
    h: Float,
    topOffset: Float,
    color: Color,
    stroke: Stroke,
) {
    val y0 = h * topOffset
    val path = Path().apply {
        moveTo(w * 0.26f, y0 + h * 0.56f)
        lineTo(w * 0.74f, y0 + h * 0.56f)
        cubicTo(w * 0.88f, y0 + h * 0.56f, w * 0.90f, y0 + h * 0.34f, w * 0.74f, y0 + h * 0.32f)
        cubicTo(w * 0.72f, y0 + h * 0.14f, w * 0.44f, y0 + h * 0.12f, w * 0.38f, y0 + h * 0.28f)
        cubicTo(w * 0.20f, y0 + h * 0.26f, w * 0.14f, y0 + h * 0.56f, w * 0.26f, y0 + h * 0.56f)
        close()
    }
    drawPath(path = path, color = color, style = stroke)
}

@Composable
fun NetworkStatusIcon(
    status: NetworkStatus,
    tint: Color,
    size: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)

        when (status) {
            NetworkStatus.ETHERNET -> {
                // Minimalist Ethernet jack icon
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.16f, h * 0.22f),
                    size = Size(w * 0.68f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.36f, h * 0.22f), Offset(w * 0.36f, h * 0.44f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.50f, h * 0.44f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.22f), Offset(w * 0.64f, h * 0.44f), sw, StrokeCap.Round)
            }

            NetworkStatus.WIFI, NetworkStatus.CONNECTED, NetworkStatus.OFFLINE -> {
                drawArc(
                    color = tint,
                    startAngle = 225f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * 0.06f, h * 0.16f),
                    size = Size(w * 0.88f, h * 0.88f),
                    style = stroke,
                )
                drawArc(
                    color = tint,
                    startAngle = 225f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * 0.24f, h * 0.38f),
                    size = Size(w * 0.52f, h * 0.52f),
                    style = stroke,
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.08f,
                    center = Offset(w * 0.50f, h * 0.78f),
                )
                if (status == NetworkStatus.OFFLINE) {
                    drawLine(
                        color = ShieldColors.OfflineRed,
                        start = Offset(w * 0.18f, h * 0.82f),
                        end = Offset(w * 0.82f, h * 0.18f),
                        strokeWidth = sw * 1.1f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
fun BluetoothStatusIcon(
    tint: Color,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val path = Path().apply {
            // Classic minimalist Bluetooth rune
            moveTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.72f, h * 0.70f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.72f, h * 0.30f)
            lineTo(w * 0.28f, h * 0.70f)
        }
        drawPath(path = path, color = tint, style = stroke)
    }
}

@Composable
fun HeadphonesStatusIcon(
    tint: Color,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Minimalist headband arc
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            style = stroke,
        )
        // Left earcup
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.50f),
            size = Size(w * 0.18f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke,
        )
        // Right earcup
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.68f, h * 0.50f),
            size = Size(w * 0.18f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke,
        )
    }
}

@Composable
fun LowBatteryStatusIcon(
    tint: Color,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Battery terminal cap on top
        drawLine(
            color = tint,
            start = Offset(w * 0.40f, h * 0.13f),
            end = Offset(w * 0.60f, h * 0.13f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
        // Battery body outline
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.25f, h * 0.22f),
            size = Size(w * 0.50f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = stroke,
        )
        // Single low-battery bar at bottom
        drawLine(
            color = tint,
            start = Offset(w * 0.37f, h * 0.74f),
            end = Offset(w * 0.63f, h * 0.74f),
            strokeWidth = sw * 1.15f,
            cap = StrokeCap.Round,
        )
        // Subtle exclamation alert inside upper body
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.36f),
            end = Offset(w * 0.50f, h * 0.54f),
            strokeWidth = sw * 0.95f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun UsbStorageIcon(
    tint: Color,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Central vertical USB stem
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.18f),
            end = Offset(w * 0.50f, h * 0.78f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
        // Top arrowhead
        val arrow = Path().apply {
            moveTo(w * 0.38f, h * 0.28f)
            lineTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.62f, h * 0.28f)
        }
        drawPath(path = arrow, color = tint, style = stroke)

        // Bottom base node
        drawCircle(
            color = tint,
            radius = w * 0.10f,
            center = Offset(w * 0.50f, h * 0.82f),
        )

        // Left branch to circle node
        val leftBranch = Path().apply {
            moveTo(w * 0.50f, h * 0.64f)
            lineTo(w * 0.24f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.38f)
        }
        drawPath(path = leftBranch, color = tint, style = stroke)
        drawCircle(
            color = tint,
            radius = w * 0.075f,
            center = Offset(w * 0.24f, h * 0.34f),
        )

        // Right branch to square node
        val rightBranch = Path().apply {
            moveTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.76f, h * 0.44f)
            lineTo(w * 0.76f, h * 0.34f)
        }
        drawPath(path = rightBranch, color = tint, style = stroke)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.69f, h * 0.24f),
            size = Size(w * 0.14f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
        )
    }
}

@Composable
fun SoundToggleIcon(
    isMuted: Boolean,
    tint: Color,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Minimalist speaker cone
        val speaker = Path().apply {
            moveTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.32f, h * 0.38f)
            lineTo(w * 0.52f, h * 0.20f)
            lineTo(w * 0.52f, h * 0.80f)
            lineTo(w * 0.32f, h * 0.62f)
            lineTo(w * 0.14f, h * 0.62f)
            close()
        }
        drawPath(path = speaker, color = tint, style = stroke)

        if (isMuted) {
            drawLine(
                color = tint,
                start = Offset(w * 0.66f, h * 0.38f),
                end = Offset(w * 0.88f, h * 0.62f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.88f, h * 0.38f),
                end = Offset(w * 0.66f, h * 0.62f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        } else {
            drawArc(
                color = tint,
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.32f),
                size = Size(w * 0.28f, h * 0.36f),
                style = stroke,
            )
            drawArc(
                color = tint,
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.18f),
                size = Size(w * 0.44f, h * 0.64f),
                style = stroke,
            )
        }
    }
}
