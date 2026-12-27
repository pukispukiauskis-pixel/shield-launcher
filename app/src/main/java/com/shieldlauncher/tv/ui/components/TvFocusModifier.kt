package com.shieldlauncher.tv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent

/**
 * D-pad friendly modifier supporting:
 * - Short-press OK/Enter -> [onClick]
 * - Long-press OK/Enter or Menu key -> [onLongClick]
 * - Optional interactive Reorder Mode ([isReordering] = true):
 *   Left/Right (and Up/Down if provided) swap positions, OK confirms, Back cancels.
 */
fun Modifier.tvFocusableAction(
    onFocusChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isReordering: Boolean = false,
    onReorderMove: ((delta: Int) -> Unit)? = null,
    onReorderConfirm: (() -> Unit)? = null,
    onReorderCancel: (() -> Unit)? = null,
): Modifier = composed {
    var longPressHandled by remember { mutableStateOf(false) }

    this
        .onFocusChanged { onFocusChange(it.isFocused) }
        .onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            val isConfirmKey = native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                native.keyCode == KeyEvent.KEYCODE_ENTER ||
                native.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

            if (isReordering) {
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            onReorderMove?.invoke(-1)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            onReorderMove?.invoke(1)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            onReorderMove?.invoke(-5)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (native.action == KeyEvent.ACTION_DOWN) {
                            onReorderMove?.invoke(5)
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_BACK -> {
                        if (native.action == KeyEvent.ACTION_UP) {
                            onReorderCancel?.invoke()
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    -> {
                        if (native.action == KeyEvent.ACTION_UP) {
                            onReorderConfirm?.invoke()
                        }
                        return@onPreviewKeyEvent true
                    }
                }
                return@onPreviewKeyEvent true
            }

            if (native.keyCode == KeyEvent.KEYCODE_MENU &&
                native.action == KeyEvent.ACTION_DOWN &&
                onLongClick != null
            ) {
                onLongClick()
                return@onPreviewKeyEvent true
            }

            if (isConfirmKey) {
                when (native.action) {
                    KeyEvent.ACTION_DOWN -> {
                        if (native.repeatCount == 0) {
                            longPressHandled = false
                        } else if (native.repeatCount >= 2 && !longPressHandled && onLongClick != null) {
                            longPressHandled = true
                            onLongClick()
                        }
                        return@onPreviewKeyEvent true
                    }

                    KeyEvent.ACTION_UP -> {
                        val wasLongPress = longPressHandled
                        longPressHandled = false
                        if (!wasLongPress) {
                            onClick()
                        }
                        return@onPreviewKeyEvent true
                    }
                }
            }
            false
        }
        .focusable()
        .clickable(
            interactionSource = null,
            indication = null,
            onClick = {
                if (isReordering) {
                    onReorderConfirm?.invoke()
                } else {
                    onClick()
                }
            },
        )
}
