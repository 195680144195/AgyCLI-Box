package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Keyboard
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.SmallWindow
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class ContainerLauncherMode(
    val title: String,
    val subtitle: String,
    val openActionLabel: String,
) {
    GUI(
        title = "选择容器打开 GUI",
        subtitle = "当前无运行中的 WebUI 会话，点击任意容器即可启动图形界面",
        openActionLabel = "打开 GUI",
    ),
    CLI(
        title = "选择容器打开终端",
        subtitle = "当前无运行中的终端会话，点击任意容器即可打开 CLI 终端",
        openActionLabel = "打开终端",
    ),
}

/**
 * Pure Miuix HyperOS 4 full-pane container launcher displayed on both Terminal (CLI) and
 * WebUI (GUI) tabs whenever all active sessions are closed.
 */
@Composable
fun EmptySessionContainerLauncher(
    mode: ContainerLauncherMode,
    containers: List<ContainerConfig>,
    activeContainerId: String?,
    isContainerInstalled: (ContainerConfig) -> Boolean,
    onSelectInstalled: (ContainerConfig) -> Unit,
    onSelectUninstalled: (ContainerConfig) -> Unit,
    onNavigateToContainers: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val heroSymbol = when (mode) {
        ContainerLauncherMode.GUI -> MiuixIcons.Symbol.SmallWindow
        ContainerLauncherMode.CLI -> MiuixIcons.Symbol.Keyboard
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "launcher_header") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = rememberSymbolPainter(heroSymbol),
                        contentDescription = mode.title,
                        tint = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = mode.title,
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                    )
                    Text(
                        text = mode.subtitle,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (containers.isEmpty()) {
            item(key = "launcher_empty") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "暂无容器",
                        summary = "请先前往「容器」页面创建并初始化一个 Ubuntu 24.04 容器。",
                    )
                    Button(
                        onClick = onNavigateToContainers,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    ) {
                        Text(text = "前往容器管理", style = MiuixTheme.textStyles.button)
                    }
                }
            }
        } else {
            item(key = "launcher_list_title") {
                SmallTitle(
                    text = "可用容器 (${containers.size})",
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            item(key = "launcher_list_card") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    containers.forEachIndexed { index, container ->
                        val installed = isContainerInstalled(container)
                        val isCurrent = container.id == activeContainerId
                        val cachedAgents = container.effectiveCachedAgents()
                        val installedAgentSpecs = AgentRegistry.ALL.filter { it.id in cachedAgents }
                        val missingAgyForGui = mode == ContainerLauncherMode.GUI &&
                            installed &&
                            container.agentsScanned &&
                            AgentRegistry.ID_AGY !in cachedAgents

                        val titleText = buildString {
                            append("${index + 1}. ${container.name}")
                            if (isCurrent) append(" · 默认")
                        }
                        val summaryText = buildString {
                            append("${container.distroName} · ${container.installProfile.displayName}")
                            if (installed && installedAgentSpecs.isNotEmpty()) {
                                append("\n已装 Agent：${installedAgentSpecs.joinToString(" / ") { it.shortName }}")
                            }
                        }
                        val (actionLabel, actionColor) = when {
                            !installed -> "去安装" to MiuixTheme.colorScheme.error
                            missingAgyForGui -> "未装 agy" to MiuixTheme.colorScheme.error
                            else -> mode.openActionLabel to MiuixTheme.colorScheme.primary
                        }

                        ArrowPreference(
                            title = titleText,
                            summary = summaryText,
                            startAction = {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Layers),
                                    contentDescription = null,
                                    tint = if (installed) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantActions
                                    },
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .size(22.dp),
                                )
                            },
                            endActions = {
                                Text(
                                    text = actionLabel,
                                    style = MiuixTheme.textStyles.body2,
                                    color = actionColor,
                                )
                            },
                            onClick = {
                                if (installed) {
                                    onSelectInstalled(container)
                                } else {
                                    onSelectUninstalled(container)
                                }
                            },
                        )
                    }
                }
            }

            item(key = "launcher_footer") {
                Spacer(modifier = Modifier.height(2.dp))
                TextButton(
                    text = "管理或新建容器",
                    onClick = onNavigateToContainers,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
