package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.ui.theme.AgySemanticColors
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Shared container configuration form used by both the Create Container page and Onboarding Step 5:
 * - Rootfs local cache status banner
 * - Container name
 * - 2-tier base install mode (极简安装 / 普通安装)
 * - Extensible AI Agent multi-select (不安装 / Agy / Codex / Claude Code / ...)
 * - APT mirror source & optional offline package selector
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContainerSetupForm(
    nameState: TextFieldState,
    customMirrorState: TextFieldState,
    selectedProfile: InstallProfile,
    onSelectProfile: (InstallProfile) -> Unit,
    selectedAgents: List<String>,
    onSelectedAgentsChange: (List<String>) -> Unit,
    selectedMirror: MirrorSource,
    onSelectMirror: (MirrorSource) -> Unit,
    cachedRootfs: ContainerManager.RootfsCacheInfo?,
    enabled: Boolean,
    showOfflineOption: Boolean = true,
    useOfflinePackage: Boolean = false,
    onUseOfflineChange: (Boolean) -> Unit = {},
    selectedOfflineSpec: OfflinePackageSpec? = null,
    onPickOfflinePackage: () -> Unit = {},
) {
    val runningColor = AgySemanticColors.runningColor()
    val accentColor = AgySemanticColors.accentColor()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Rootfs Local Cache Status Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = if (cachedRootfs != null) {
                        runningColor.copy(alpha = 0.35f)
                    } else {
                        MiuixTheme.colorScheme.outline.copy(alpha = 0.2f)
                    },
                    shape = RoundedCornerShape(16.dp),
                ),
            insideMargin = PaddingValues(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (cachedRootfs != null) {
                            "已缓存 Ubuntu 24.04 本体 (${formatBytes(cachedRootfs.sizeBytes)})"
                        } else {
                            "首次部署将自动缓存 Ubuntu 24.04 本体"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (cachedRootfs != null) runningColor else MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (cachedRootfs != null) {
                            "来源：${cachedRootfs.sourceLabel} · 新建容器直接复用本地缓存，免重复下载"
                        } else {
                            "约 30 MB，首次下载后永久保存在本地缓存目录，后续新建容器直接秒级解压"
                        },
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 16.sp,
                    )
                }
                StatusPill(
                    text = if (cachedRootfs != null) "免下载" else "自动缓存",
                    color = if (cachedRootfs != null) runningColor else accentColor,
                )
            }
        }

        // 2. Container Name
        Card(
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(14.dp),
        ) {
            Text(
                text = "容器名称",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TextField(
                state = nameState,
                label = "例如：Ubuntu 开发环境 / Codex 工作区",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 3. Install Mode (2 Tiers: 极简安装 / 普通安装)
        SmallTitle(
            text = "基础环境方案",
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            InstallProfile.entries.forEach { profile ->
                val isSelected = selectedProfile == profile
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.5.dp else 0.dp,
                            color = if (isSelected) MiuixTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                        ),
                    insideMargin = PaddingValues(14.dp),
                    onClick = if (enabled) {
                        { onSelectProfile(profile) }
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = profile.displayName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            text = if (isSelected) "已选择" else if (profile == InstallProfile.MINIMAL) "最快" else "推荐开发",
                            color = if (isSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = profile.subtitle,
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        lineHeight = 17.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.defaultPackages.take(8).forEach { pkg ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MiuixTheme.colorScheme.surface)
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = pkg,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (profile.defaultPackages.size > 8) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "+${profile.defaultPackages.size - 8} 项",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. AI Agents Multi-Select (with 1-tap "不安装（纯净容器）")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "预装 AI Agent（可多选或跳过）",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            val noneSelected = selectedAgents.isEmpty()
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (noneSelected) {
                            MiuixTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MiuixTheme.colorScheme.surfaceContainer
                        },
                    )
                    .clickable(enabled = enabled) { onSelectedAgentsChange(emptyList()) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (noneSelected) "✓ 不安装（纯净）" else "不安装",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (noneSelected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            AgentRegistry.ALL.forEachIndexed { idx, spec ->
                val checked = spec.id in selectedAgents
                val tint = Color(spec.accentColorArgb)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = enabled) {
                            val next = if (checked) {
                                selectedAgents - spec.id
                            } else {
                                AgentRegistry.normalizeIds(selectedAgents + spec.id)
                            }
                            onSelectedAgentsChange(next)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AgentIconBadge(spec = spec, sizeDp = 36.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = spec.displayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            StatusPill(text = spec.command, color = tint)
                        }
                        Text(
                            text = spec.subtitle,
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            lineHeight = 15.sp,
                        )
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = { isOn ->
                            if (!enabled) return@Switch
                            val next = if (isOn) {
                                AgentRegistry.normalizeIds(selectedAgents + spec.id)
                            } else {
                                selectedAgents - spec.id
                            }
                            onSelectedAgentsChange(next)
                        },
                        enabled = enabled,
                    )
                }
                if (idx < AgentRegistry.ALL.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                }
            }
        }

        // 5. Mirror Source & Optional Offline Package
        SmallTitle(
            text = "镜像源与安装来源",
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            val mirrors = MirrorSource.entries
            WindowDropdownPreference(
                items = mirrors.map { it.displayName },
                selectedIndex = mirrors.indexOf(selectedMirror).coerceAtLeast(0),
                title = "APT 与 Rootfs 镜像源",
                summary = selectedMirror.resolveAptBaseUrl(customMirrorState.text.toString()),
                enabled = enabled,
                onSelectedIndexChange = { onSelectMirror(mirrors[it]) },
            )
            if (selectedMirror == MirrorSource.CUSTOM) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    TextField(
                        state = customMirrorState,
                        label = "输入自定义 Ubuntu Ports 镜像 URL",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (showOfflineOption) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SwitchPreference(
                    checked = useOfflinePackage,
                    onCheckedChange = onUseOfflineChange,
                    title = "使用本地离线包导入",
                    summary = "无网络或镜像受限时可导入 .tar.gz / .tar.xz / .zip 组件包",
                    enabled = enabled,
                )
                if (useOfflinePackage) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "选择离线组件包 (SAF)",
                        summary = selectedOfflineSpec?.let {
                            "${it.displayName} (${formatBytes(it.sizeBytes)})"
                        } ?: "点击选择 Ubuntu arm64 rootfs 或离线包",
                        enabled = enabled,
                        onClick = onPickOfflinePackage,
                    )
                }
            }
        }
    }
}
