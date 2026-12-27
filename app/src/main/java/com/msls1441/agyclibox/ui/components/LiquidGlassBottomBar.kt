package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Keyboard
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.SmallWindow
import top.yukonga.miuix.kmp.symbol.toImageVector

enum class MainTab(val label: String) {
    GUI("GUI"),
    TERMINAL("终端"),
    CONTAINERS("容器"),
    SETTINGS("设置"),
}

/**
 * Retained exclusively for the preserved [EmptySessionContainerLauncher] used by GUI & Terminal tabs.
 */
val GuiTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GuiTabIcon",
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
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(3.5f, 9f)
            lineTo(20.5f, 9f)
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(9.2f, 9f)
            lineTo(9.2f, 19.5f)
        }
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
 * Retained exclusively for the preserved [EmptySessionContainerLauncher] used by GUI & Terminal tabs.
 */
val TerminalTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TerminalTabIcon",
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
 * Pure Miuix HyperOS 4 [GlassNavigationBar] for the four top-level tabs (GUI / 终端 / 容器 / 设置).
 * Uses strictly Miuix default styling, icons from [MiuixIcons.Symbol], and Miuix's built-in
 * opaque fallback when [backdrop] is `null` or RuntimeShader is unavailable.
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
                icon = MiuixIcons.Symbol.SmallWindow.toImageVector(),
                label = MainTab.GUI.label,
                contentDescription = MainTab.GUI.label,
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.Keyboard.toImageVector(),
                label = MainTab.TERMINAL.label,
                contentDescription = MainTab.TERMINAL.label,
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.Layers.toImageVector(),
                label = MainTab.CONTAINERS.label,
                contentDescription = MainTab.CONTAINERS.label,
            ),
            GlassNavigationItem(
                icon = MiuixIcons.Symbol.Settings.toImageVector(),
                label = MainTab.SETTINGS.label,
                contentDescription = MainTab.SETTINGS.label,
            ),
        )
    }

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
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}
