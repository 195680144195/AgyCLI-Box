package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.AgentSpec
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Antigravity CLI (`agy`) icon: crisp 4-point orbital star.
 */
val AgyAgentIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AgyAgentIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
        ) {
            moveTo(12f, 2.5f)
            quadTo(12.6f, 10.6f, 21.5f, 12f)
            quadTo(12.6f, 13.4f, 12f, 21.5f)
            quadTo(11.4f, 13.4f, 2.5f, 12f)
            quadTo(11.4f, 10.6f, 12f, 2.5f)
            close()
        }
    }.build()
}

/**
 * OpenAI Codex (`codex`) icon: hexagonal code frame with `<>` symbol.
 */
val CodexAgentIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "CodexAgentIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Hexagon outline
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 2.8f)
            lineTo(19.8f, 7.3f)
            lineTo(19.8f, 16.7f)
            lineTo(12f, 21.2f)
            lineTo(4.2f, 16.7f)
            lineTo(4.2f, 7.3f)
            close()
        }
        // Left `<`
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(10.2f, 9.2f)
            lineTo(7.4f, 12f)
            lineTo(10.2f, 14.8f)
        }
        // Right `>`
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(13.8f, 9.2f)
            lineTo(16.6f, 12f)
            lineTo(13.8f, 14.8f)
        }
    }.build()
}

/**
 * Claude Code (`claude`) icon: crisp 8-ray sunburst asterisk spark.
 */
val ClaudeAgentIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ClaudeAgentIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        val rays = listOf(
            Pair(12f to 3f, 12f to 21f),
            Pair(3f to 12f, 21f to 12f),
            Pair(5.6f to 5.6f, 18.4f to 18.4f),
            Pair(18.4f to 5.6f, 5.6f to 18.4f),
        )
        rays.forEach { (start, end) ->
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(start.first, start.second)
                lineTo(end.first, end.second)
            }
        }
    }.build()
}

/**
 * Fallback icon for future registered CLI agents.
 */
val GenericAgentIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GenericAgentIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3.5f)
            lineTo(20f, 8f)
            lineTo(20f, 16f)
            lineTo(12f, 20.5f)
            lineTo(4f, 16f)
            lineTo(4f, 8f)
            close()
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(12f, 12f)
            lineTo(12f, 20.5f)
            moveTo(12f, 12f)
            lineTo(20f, 8f)
            moveTo(12f, 12f)
            lineTo(4f, 8f)
        }
    }.build()
}

fun agentIconFor(agentId: String): ImageVector = when (agentId.lowercase()) {
    AgentRegistry.ID_AGY -> AgyAgentIcon
    AgentRegistry.ID_CODEX -> CodexAgentIcon
    AgentRegistry.ID_CLAUDE -> ClaudeAgentIcon
    else -> GenericAgentIcon
}

fun agentColorFor(agentId: String): Color {
    val spec = AgentRegistry.findById(agentId)
    return if (spec != null) Color(spec.accentColorArgb) else Color(0xFF6366F1)
}

@Composable
fun AgentIconBadge(
    spec: AgentSpec,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 36.dp,
) {
    val tint = Color(spec.accentColorArgb)
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = agentIconFor(spec.id),
            contentDescription = spec.displayName,
            tint = tint,
            modifier = Modifier.size(sizeDp * 0.54f),
        )
    }
}

@Composable
fun AgentStatusChip(
    spec: AgentSpec,
    modifier: Modifier = Modifier,
    suffix: String = "",
    onClick: (() -> Unit)? = null,
) {
    val tint = Color(spec.accentColorArgb)
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val readableTextTint = if (isDark) {
        tint
    } else {
        when (spec.id) {
            AgentRegistry.ID_CODEX -> Color(0xFF047857)
            AgentRegistry.ID_CLAUDE -> Color(0xFFB44C2F)
            else -> tint
        }
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .border(0.75.dp, tint.copy(alpha = 0.35f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = agentIconFor(spec.id),
            contentDescription = null,
            tint = readableTextTint,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = if (suffix.isNotEmpty()) "${spec.shortName} $suffix" else spec.shortName,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = readableTextTint,
            maxLines = 1,
        )
    }
}
