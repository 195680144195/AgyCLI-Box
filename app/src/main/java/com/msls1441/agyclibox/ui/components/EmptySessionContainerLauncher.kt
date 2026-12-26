package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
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
 * Unified HyperOS-styled full-pane container launcher displayed on both Terminal (CLI) and
 * WebUI (GUI) tabs whenever all active sessions are closed.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val accent = AgySemanticColors.accentColor()
    val runningColor = AgySemanticColors.runningColor()
    val warningColor = AgySemanticColors.warningColor()
    val heroIcon = when (mode) {
        ContainerLauncherMode.GUI -> GuiTabIcon
        ContainerLauncherMode.CLI -> TerminalTabIcon
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "launcher_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = heroIcon,
                        contentDescription = mode.title,
                        tint = accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = mode.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = mode.subtitle,
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        if (containers.isEmpty()) {
            item(key = "launcher_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surfaceContainer,
                    ),
                    insideMargin = PaddingValues(20.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "暂无容器",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "请先前往「容器」页面创建并初始化一个 Ubuntu 24.04 容器。",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Button(
                            onClick = onNavigateToContainers,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = "前往容器管理", style = MiuixTheme.textStyles.button)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = containers,
                key = { _, item -> item.id },
            ) { index, container ->
                val installed = isContainerInstalled(container)
                val isCurrent = container.id == activeContainerId
                val cachedAgents = container.effectiveCachedAgents()
                val installedAgentSpecs = AgentRegistry.ALL.filter { it.id in cachedAgents }
                val missingAgyForGui = mode == ContainerLauncherMode.GUI &&
                    installed &&
                    container.agentsScanned &&
                    AgentRegistry.ID_AGY !in cachedAgents

                val borderColor = when {
                    isCurrent && installed -> MiuixTheme.colorScheme.primary.copy(alpha = 0.55f)
                    installed -> MiuixTheme.colorScheme.outline.copy(alpha = 0.22f)
                    else -> warningColor.copy(alpha = 0.30f)
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MiuixTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(if (isCurrent && installed) 1.2.dp else 0.75.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (installed) {
                                onSelectInstalled(container)
                            } else {
                                onSelectUninstalled(container)
                            }
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (installed) runningColor else warningColor),
                                )
                                Text(
                                    text = "${index + 1}. ${container.name}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isCurrent) {
                                    StatusPill(
                                        text = "默认",
                                        color = MiuixTheme.colorScheme.primary,
                                    )
                                }
                            }

                            val (pillText, pillColor) = when {
                                !installed -> "去安装" to warningColor
                                missingAgyForGui -> "未装 agy" to warningColor
                                else -> mode.openActionLabel to MiuixTheme.colorScheme.primary
                            }
                            StatusPill(text = pillText, color = pillColor)
                        }

                        Text(
                            text = "${container.distroName} · ${container.installProfile.displayName}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        if (installed && installedAgentSpecs.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                installedAgentSpecs.forEach { spec ->
                                    AgentStatusChip(spec = spec)
                                }
                            }
                        }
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
