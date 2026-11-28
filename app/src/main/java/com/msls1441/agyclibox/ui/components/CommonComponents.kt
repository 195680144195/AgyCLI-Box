package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.model.ContainerState
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ContainerStateBadge(
    state: ContainerState,
    modifier: Modifier = Modifier,
) {
    val (label, dotColor) = when (state) {
        ContainerState.RUNNING -> "运行中" to AgySemanticColors.runningColor()
        ContainerState.STOPPED -> "已停止" to MiuixTheme.colorScheme.onSurfaceVariantSummary
        ContainerState.INSTALLING -> "安装中" to AgySemanticColors.accentColor()
        ContainerState.REPAIRING -> "修复中" to AgySemanticColors.warningColor()
        ContainerState.NOT_INSTALLED -> "未安装" to MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.7f)
        ContainerState.ERROR -> "异常" to AgySemanticColors.errorColor()
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(dotColor.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = dotColor,
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Lightweight HyperOS-style inline section action pill (no chunky button chrome).
 */
@Composable
fun HyperOsInlineAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Balanced 2-button single-line dialog footer (`44.dp` capsule buttons, no text wrapping).
 */
@Composable
fun DialogActionFooter(
    negativeText: String,
    positiveText: String,
    onNegative: () -> Unit,
    onPositive: () -> Unit,
    modifier: Modifier = Modifier,
    positiveEnabled: Boolean = true,
    negativeEnabled: Boolean = true,
    destructivePositive: Boolean = false,
) {
    val positiveColors = if (destructivePositive) {
        ButtonDefaults.buttonColors(
            color = AgySemanticColors.errorColor(),
            contentColor = Color.White,
        )
    } else {
        ButtonDefaults.buttonColorsPrimary()
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onNegative,
            enabled = negativeEnabled,
            colors = ButtonDefaults.buttonColors(),
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
        ) {
            Text(
                text = negativeText,
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Button(
            onClick = onPositive,
            enabled = positiveEnabled,
            colors = positiveColors,
            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
        ) {
            Text(
                text = positiveText,
                style = MiuixTheme.textStyles.button,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return if (idx == 0) "${bytes} B" else String.format("%.1f %s", value, units[idx])
}
