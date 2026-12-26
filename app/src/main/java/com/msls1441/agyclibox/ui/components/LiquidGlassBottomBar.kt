package com.msls1441.agyclibox.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class MainTab(val label: String) {
    GUI("GUI"),
    TERMINAL("终端"),
    CONTAINERS("容器"),
    SETTINGS("设置"),
}

/**
 * Crisp 24dp vector icon for the GUI tab (rounded app window with header strip and sidebar split).
 */
val GuiTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GuiTabIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Outer rounded frame
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5.5f, 4f)
            lineTo(18.5f, 4f)
            quadTo(21f, 4f, 21f, 6.5f)
            lineTo(21f, 17.5f)
            quadTo(21f, 20f, 18.5f, 20f)
            lineTo(5.5f, 20f)
            quadTo(3f, 20f, 3f, 17.5f)
            lineTo(3f, 6.5f)
            quadTo(3f, 4f, 5.5f, 4f)
            close()
        }
        // Top window header divider
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(3.5f, 9f)
            lineTo(20.5f, 9f)
        }
        // Sidebar panel divider
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(9.2f, 9f)
            lineTo(9.2f, 19.5f)
        }
        // Content accent lines inside main GUI pane
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(12.2f, 13f)
            lineTo(17.6f, 13f)
            moveTo(12.2f, 16.2f)
            lineTo(15.8f, 16.2f)
        }
    }.build()
}

/**
 * Crisp 24dp vector icon for the Terminal tab (`>_` prompt inside rounded frame).
 */
val TerminalTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TerminalTabIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Outer rounded frame
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(5.5f, 4f)
            lineTo(18.5f, 4f)
            quadTo(21f, 4f, 21f, 6.5f)
            lineTo(21f, 17.5f)
            quadTo(21f, 20f, 18.5f, 20f)
            lineTo(5.5f, 20f)
            quadTo(3f, 20f, 3f, 17.5f)
            lineTo(3f, 6.5f)
            quadTo(3f, 4f, 5.5f, 4f)
            close()
        }
        // `>` chevron
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(7.5f, 9.5f)
            lineTo(10.8f, 12.2f)
            lineTo(7.5f, 14.9f)
        }
        // `_` cursor
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(12.5f, 15f)
            lineTo(16.5f, 15f)
        }
    }.build()
}

/**
 * Floating capsule Liquid Glass bottom navigation bar (GUI / 终端 / 容器 / 设置).
 *
 * - API 33+ (`isRuntimeShaderSupported()`): uses Miuix [GlassNavigationBar] with live [Backdrop]
 *   sampling, refraction, rim stroke, and spring capsule indicator.
 * - API 26–32 (or when backdrop blur is disabled): falls back to a frosted translucent glass
 *   capsule with highlight rim border (plus RenderEffect frosted sheen on API 31–32) and spring
 *   capsule indicator, or solid Miuix capsule when Liquid Glass is toggled off.
 * - Automatically hides smoothly when the IME soft keyboard is open on the GUI or Terminal tab.
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    backdrop: Backdrop?,
    liquidGlassEnabled: Boolean,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val navItems = remember {
        listOf(
            GlassNavigationItem(
                icon = GuiTabIcon,
                label = MainTab.GUI.label,
                contentDescription = MainTab.GUI.label,
            ),
            GlassNavigationItem(
                icon = TerminalTabIcon,
                label = MainTab.TERMINAL.label,
                contentDescription = MainTab.TERMINAL.label,
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Layers,
                label = MainTab.CONTAINERS.label,
                contentDescription = MainTab.CONTAINERS.label,
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Settings,
                label = MainTab.SETTINGS.label,
                contentDescription = MainTab.SETTINGS.label,
            ),
        )
    }

    val capsuleWidth = (navItems.size * 84 + 24).dp
    val useNativeMiuixGlass = !liquidGlassEnabled || (backdrop != null && isRuntimeShaderSupported())

    if (useNativeMiuixGlass) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            GlassNavigationBar(
                items = navItems,
                selectedIndex = selectedTab.ordinal,
                onSelect = { idx ->
                    MainTab.entries.getOrNull(idx)?.let(onSelectTab)
                },
                backdrop = if (liquidGlassEnabled) backdrop else null,
                visible = visible,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .widthIn(max = capsuleWidth),
                selectedColor = MiuixTheme.colorScheme.primary,
                unselectedColor = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.78f),
            )
        }
    } else {
        FrostedFallbackGlassNavigationBar(
            items = navItems,
            selectedIndex = selectedTab.ordinal,
            onSelect = { idx ->
                MainTab.entries.getOrNull(idx)?.let(onSelectTab)
            },
            visible = visible,
            capsuleWidth = capsuleWidth,
            modifier = modifier,
        )
    }
}

@Composable
private fun FrostedFallbackGlassNavigationBar(
    items: List<GlassNavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    visible: Boolean,
    capsuleWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val horizontalInsets = WindowInsets.displayCutout
        .union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Horizontal)

    val capsuleFill = if (isDark) {
        Color(0xCC22252E)
    } else {
        Color(0xD8F8FAFF)
    }
    val borderBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
        } else {
            listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.08f))
        },
    )
    val indicatorColor = if (isDark) {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        MiuixTheme.colorScheme.primary.copy(alpha = 0.13f)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .windowInsetsPadding(horizontalInsets)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = 14.dp)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .widthIn(max = capsuleWidth)
                    .fillMaxWidth()
                    .height(GlassNavigationBarDefaults.Height + 6.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.16f),
                        spotColor = Color.Black.copy(alpha = 0.22f),
                    )
                    .clip(CircleShape),
            ) {
                val barWidth = maxWidth
                val paddingH = 6.dp
                val slotWidth = ((barWidth - paddingH * 2) / items.size).coerceAtLeast(0.dp)
                val indicatorOffset by animateDpAsState(
                    targetValue = paddingH + slotWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "fallbackGlassIndicatorOffset",
                )

                // Frosted translucent backdrop layer (with RenderEffect blur on API 31-32)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                renderEffect = RenderEffect.createBlurEffect(
                                    18f,
                                    18f,
                                    Shader.TileMode.CLAMP,
                                ).asComposeRenderEffect()
                            }
                        }
                        .background(capsuleFill),
                )

                // Crisp rim highlight border
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .border(width = 1.dp, brush = borderBrush, shape = CircleShape),
                )

                // Spring-animated selection capsule
                Box(
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(indicatorColor),
                )

                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(horizontal = paddingH),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { idx, item ->
                        val isSelected = idx == selectedIndex
                        val scale by animateFloatAsState(
                            targetValue = if (isSelected) 1.0f else 0.95f,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "fallbackGlassItemScale",
                        )
                        val tint = if (isSelected) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .semantics {
                                    role = Role.Tab
                                    selected = isSelected
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(idx) },
                                )
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.contentDescription,
                                tint = tint,
                                modifier = Modifier.size(22.dp),
                            )
                            item.label?.let { text ->
                                Text(
                                    text = text,
                                    color = tint,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
