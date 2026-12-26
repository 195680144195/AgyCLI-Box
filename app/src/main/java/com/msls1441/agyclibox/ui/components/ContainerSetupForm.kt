package com.msls1441.agyclibox.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSpec
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Pure Miuix HyperOS 4 shared container configuration form used by both the Create Container page
 * and Onboarding Step 5.
 */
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
    backdrop: Backdrop?,
    showOfflineOption: Boolean = true,
    useOfflinePackage: Boolean = false,
    onUseOfflineChange: (Boolean) -> Unit = {},
    selectedOfflineSpec: OfflinePackageSpec? = null,
    onPickOfflinePackage: () -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Rootfs Local Cache Status
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = if (cachedRootfs != null) {
                    "已缓存 Ubuntu 24.04 本体 (${formatBytes(cachedRootfs.sizeBytes)})"
                } else {
                    "首次部署将自动缓存 Ubuntu 24.04 本体"
                },
                summary = if (cachedRootfs != null) {
                    "来源：${cachedRootfs.sourceLabel} · 新建容器直接复用本地缓存，免重复下载"
                } else {
                    "约 30 MB，首次下载后永久保存在本地缓存目录，后续新建容器直接秒级解压"
                },
                endActions = {
                    Text(
                        text = if (cachedRootfs != null) "免下载" else "自动缓存",
                        style = MiuixTheme.textStyles.body2,
                        color = if (cachedRootfs != null) {
                            MiuixTheme.colorScheme.primary
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantActions
                        },
                    )
                },
            )
        }

        // 2. Container Name
        SmallTitle(text = "容器名称")
        TextField(
            state = nameState,
            label = "例如：Ubuntu 开发环境 / Codex 工作区",
            useLabelAsPlaceholder = true,
            lineLimits = TextFieldLineLimits.SingleLine,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )

        // 3. Install Mode (2 Tiers: 极简安装 / 普通安装)
        SmallTitle(text = "基础环境方案")
        Card(modifier = Modifier.fillMaxWidth()) {
            InstallProfile.entries.forEachIndexed { idx, profile ->
                if (idx > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                val pkgPreview = profile.defaultPackages.take(8).joinToString(", ") +
                    if (profile.defaultPackages.size > 8) " 等 ${profile.defaultPackages.size} 项" else ""
                RadioButtonPreference(
                    title = profile.displayName,
                    summary = "${profile.subtitle}\n预装：$pkgPreview",
                    selected = selectedProfile == profile,
                    enabled = enabled,
                    onClick = { onSelectProfile(profile) },
                )
            }
        }

        // 4. AI Agents Multi-Select
        SmallTitle(text = "预装 AI Agent（可多选或跳过）")
        Card(modifier = Modifier.fillMaxWidth()) {
            CheckboxPreference(
                title = "纯净容器（不安装 AI Agent）",
                summary = "仅部署基础 Ubuntu 24.04 容器环境，后续可按需补装",
                checked = selectedAgents.isEmpty(),
                enabled = enabled,
                onCheckedChange = { pure ->
                    if (pure) {
                        onSelectedAgentsChange(emptyList())
                    } else if (selectedAgents.isEmpty()) {
                        onSelectedAgentsChange(AgentRegistry.defaultSelection())
                    }
                },
            )
            AgentRegistry.ALL.forEach { spec ->
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                val checked = spec.id in selectedAgents
                CheckboxPreference(
                    title = "${spec.displayName} (${spec.command})",
                    summary = spec.subtitle,
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = { isOn ->
                        val next = if (isOn) {
                            AgentRegistry.normalizeIds(selectedAgents + spec.id)
                        } else {
                            selectedAgents - spec.id
                        }
                        onSelectedAgentsChange(next)
                    },
                )
            }
        }

        // 5. Mirror Source & Optional Offline Package
        SmallTitle(text = "镜像源与安装来源")
        Card(modifier = Modifier.fillMaxWidth()) {
            val mirrors = MirrorSource.entries
            GlassDropdownPreference(
                items = mirrors.map { it.displayName },
                selectedIndex = mirrors.indexOf(selectedMirror).coerceAtLeast(0),
                title = "APT 与 Rootfs 镜像源",
                summary = selectedMirror.resolveAptBaseUrl(customMirrorState.text.toString()),
                backdrop = backdrop,
                enabled = enabled,
                onSelectedIndexChange = { onSelectMirror(mirrors[it]) },
            )
            if (selectedMirror == MirrorSource.CUSTOM) {
                TextField(
                    state = customMirrorState,
                    label = "输入自定义 Ubuntu Ports 镜像 URL",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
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
