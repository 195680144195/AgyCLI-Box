package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.glass.glass
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.drawGlassMask
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixIndication

/**
 * Native Miuix HyperOS 4 Liquid Glass capsule session tab with crisp white text and an embedded
 * close (`×`) button so each tab's close affordance is unmistakably attached to that tab.
 */
@Composable
fun LiquidGlassSessionTabPill(
    label: String,
    selected: Boolean,
    backdrop: Backdrop?,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 36.dp,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val shape = GlassTabRowDefaults.shape(height)
    val material = GlassTabRowDefaults.material()
    val stroke = GlassTabRowDefaults.stroke()
    val effectiveBackdrop = backdrop?.takeIf { isRuntimeShaderSupported() }

    val selectedTint = MiuixTheme.colorScheme.primary.copy(alpha = if (effectiveBackdrop != null) 0.78f else 0.96f)
    val unselectedTint = if (isDark) {
        Color(0xFF262A33).copy(alpha = if (effectiveBackdrop != null) 0.42f else 0.88f)
    } else {
        Color(0xFF343A46).copy(alpha = if (effectiveBackdrop != null) 0.68f else 0.86f)
    }
    val containerColor = if (selected) selectedTint else unselectedTint
    val textColor = if (selected) Color.White else Color.White.copy(alpha = 0.88f)
    val closeIconTint = if (selected) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.76f)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .then(
                if (effectiveBackdrop != null) {
                    Modifier
                        .glass(
                            backdrop = effectiveBackdrop,
                            shape = shape,
                            style = GlassDefaults.Style,
                            alpha = 1f,
                            tint = containerColor,
                            material = material,
                            stroke = stroke,
                            enabled = true,
                            shading = false,
                        )
                } else {
                    Modifier
                        .then(
                            if (isRuntimeShaderSupported()) {
                                Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            } else {
                                Modifier
                            },
                        )
                        .background(containerColor)
                        .drawWithContent {
                            drawContent()
                            drawEdgeStroke(shape, stroke, 1f)
                            drawGlassMask(shape)
                        }
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = remember { MiuixIndication() },
                onClick = onSelect,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(start = 13.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 156.dp),
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = "关闭 $label",
                    tint = closeIconTint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
