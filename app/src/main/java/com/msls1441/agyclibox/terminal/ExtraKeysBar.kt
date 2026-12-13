package com.msls1441.agyclibox.terminal

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * HyperOS-styled compact terminal extra-keys bar with:
 * - Expandable 2x8 common symbol/shortcut rows toggled by [ExtraKeyId.EXPAND].
 * - Primary 2x9 inverted-T navigation, sticky CTRL/ALT/SHIFT, PgUp/PgDn,
 *   Touch-Scroll Lock (滚动), URL picker, Paste, and Enter (回车) button.
 */
@Composable
fun ExtraKeysBar(
    ctrlSticky: Boolean,
    altSticky: Boolean,
    shiftSticky: Boolean,
    touchScrollMode: TouchScrollMode,
    isExpanded: Boolean,
    detectedUrlCount: Int,
    vibrateOnKey: Boolean,
    onKeyPress: (ExtraKeyId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val triggerKey: (ExtraKeyId) -> Unit = { keyId ->
        if (vibrateOnKey) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
        onKeyPress(keyId)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        border = BorderStroke(
            width = 0.5.dp,
            color = MiuixTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    ExtraKeysRow(
                        keys = TerminalKeySequences.EXTRA_KEYS_EXPAND_ROW_1,
                        ctrlSticky = ctrlSticky,
                        altSticky = altSticky,
                        shiftSticky = shiftSticky,
                        touchScrollMode = touchScrollMode,
                        isExpanded = isExpanded,
                        detectedUrlCount = detectedUrlCount,
                        onKeyPress = triggerKey,
                    )
                    ExtraKeysRow(
                        keys = TerminalKeySequences.EXTRA_KEYS_EXPAND_ROW_2,
                        ctrlSticky = ctrlSticky,
                        altSticky = altSticky,
                        shiftSticky = shiftSticky,
                        touchScrollMode = touchScrollMode,
                        isExpanded = isExpanded,
                        detectedUrlCount = detectedUrlCount,
                        onKeyPress = triggerKey,
                    )
                }
            }

            ExtraKeysRow(
                keys = TerminalKeySequences.EXTRA_KEYS_ROW_1,
                ctrlSticky = ctrlSticky,
                altSticky = altSticky,
                shiftSticky = shiftSticky,
                touchScrollMode = touchScrollMode,
                isExpanded = isExpanded,
                detectedUrlCount = detectedUrlCount,
                onKeyPress = triggerKey,
            )
            ExtraKeysRow(
                keys = TerminalKeySequences.EXTRA_KEYS_ROW_2,
                ctrlSticky = ctrlSticky,
                altSticky = altSticky,
                shiftSticky = shiftSticky,
                touchScrollMode = touchScrollMode,
                isExpanded = isExpanded,
                detectedUrlCount = detectedUrlCount,
                onKeyPress = triggerKey,
            )
        }
    }
}

@Composable
private fun ExtraKeysRow(
    keys: List<ExtraKeyId>,
    ctrlSticky: Boolean,
    altSticky: Boolean,
    shiftSticky: Boolean,
    touchScrollMode: TouchScrollMode,
    isExpanded: Boolean,
    detectedUrlCount: Int,
    onKeyPress: (ExtraKeyId) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { keyId ->
            val isActive = when (keyId) {
                ExtraKeyId.CTRL -> ctrlSticky
                ExtraKeyId.ALT -> altSticky
                ExtraKeyId.SHIFT -> shiftSticky
                ExtraKeyId.SCROLL_LOCK -> touchScrollMode == TouchScrollMode.WHEEL_LOCK
                ExtraKeyId.EXPAND -> isExpanded
                else -> false
            }
            val isAccentAction = keyId == ExtraKeyId.ENTER || keyId == ExtraKeyId.AGY_QUICK
            val hasUrlBadge = keyId == ExtraKeyId.URLS && detectedUrlCount > 0

            ExtraKeyButton(
                keyId = keyId,
                isActive = isActive,
                isAccentAction = isAccentAction,
                isExpanded = isExpanded,
                badgeCount = if (hasUrlBadge) detectedUrlCount else 0,
                onClick = { onKeyPress(keyId) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ExtraKeyButton(
    keyId: ExtraKeyId,
    isActive: Boolean,
    isAccentAction: Boolean,
    isExpanded: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = AgySemanticColors.accentColor()
    val running = AgySemanticColors.runningColor()

    val targetBg = when {
        isActive -> accent
        isAccentAction -> running.copy(alpha = 0.18f)
        badgeCount > 0 -> accent.copy(alpha = 0.16f)
        else -> MiuixTheme.colorScheme.surface.copy(alpha = 0.92f)
    }
    val bgColor by animateColorAsState(targetValue = targetBg, label = "keyBg")

    val textColor = when {
        isActive -> Color.White
        isAccentAction -> running
        badgeCount > 0 -> accent
        else -> MiuixTheme.colorScheme.onSurface
    }

    val label = when {
        keyId == ExtraKeyId.SCROLL_LOCK && isActive -> "锁滑"
        keyId == ExtraKeyId.EXPAND -> if (isExpanded) "收起" else "展开"
        badgeCount > 0 -> "URL·$badgeCount"
        else -> keyId.label
    }

    val compactLabel = keyId == ExtraKeyId.SHIFT ||
        keyId == ExtraKeyId.CTRL ||
        keyId == ExtraKeyId.PGUP ||
        keyId == ExtraKeyId.PGDN ||
        keyId == ExtraKeyId.EXPAND ||
        keyId == ExtraKeyId.ENTER ||
        keyId == ExtraKeyId.SCROLL_LOCK ||
        badgeCount > 0

    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = if (compactLabel) 10.sp else 12.sp,
            fontWeight = if (isActive || isAccentAction) FontWeight.SemiBold else FontWeight.Medium,
            fontFamily = if (keyId == ExtraKeyId.AGY_QUICK || keyId == ExtraKeyId.SLASH || keyId == ExtraKeyId.MINUS) {
                FontFamily.Monospace
            } else {
                FontFamily.Default
            },
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
