package com.msls1441.agyclibox.ui.container

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.ui.components.ContainerSetupForm
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class NewContainerRequest(
    val name: String,
    val profile: InstallProfile,
    val selectedAgents: List<String>,
    val mirror: MirrorSource,
    val customMirrorUrl: String,
    val startSetupNow: Boolean,
    val offlineSpec: OfflinePackageSpec?,
)

/**
 * Dedicated full-screen HyperOS Miuix page for creating a new PRoot Ubuntu 24.04 container
 * with 2-tier profile selection, multi-Agent toggles, rootfs cache preview, and offline import.
 */
@Composable
fun CreateContainerScreen(
    defaultMirror: MirrorSource,
    defaultCustomMirrorUrl: String,
    defaultProfile: InstallProfile,
    cachedRootfs: ContainerManager.RootfsCacheInfo?,
    existingContainerCount: Int,
    onClose: () -> Unit,
    onSubmit: (NewContainerRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = true) { onClose() }

    val context = LocalContext.current
    val nameState = rememberTextFieldState("Ubuntu ${existingContainerCount + 1}")
    val customMirrorState = rememberTextFieldState(defaultCustomMirrorUrl)
    var selectedProfile by remember { mutableStateOf(defaultProfile) }
    var selectedAgents by remember { mutableStateOf<List<String>>(AgentRegistry.defaultSelection()) }
    var selectedMirror by remember { mutableStateOf(defaultMirror) }
    var useOfflinePackage by remember { mutableStateOf(false) }
    var selectedOfflineSpec by remember { mutableStateOf<OfflinePackageSpec?>(null) }
    var startSetupNow by remember { mutableStateOf(true) }

    val offlinePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            var displayName = "offline-rootfs.tar.gz"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeBytes = c.getLong(sizeIdx)
                }
            }
            selectedOfflineSpec = OfflinePackageSpec(
                sourceUriOrPath = uri.toString(),
                sourceType = OfflinePackageSourceType.SAF_URI,
                displayName = displayName,
                sizeBytes = sizeBytes,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SmallTopAppBar(
                title = "新建容器",
                subtitle = "Ubuntu 24.04 LTS arm64",
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = MiuixIcons.Back,
                            contentDescription = "返回",
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        containerColor = MiuixTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ContainerSetupForm(
                    nameState = nameState,
                    customMirrorState = customMirrorState,
                    selectedProfile = selectedProfile,
                    onSelectProfile = { selectedProfile = it },
                    selectedAgents = selectedAgents,
                    onSelectedAgentsChange = { selectedAgents = it },
                    selectedMirror = selectedMirror,
                    onSelectMirror = { selectedMirror = it },
                    cachedRootfs = cachedRootfs,
                    enabled = true,
                    showOfflineOption = true,
                    useOfflinePackage = useOfflinePackage,
                    onUseOfflineChange = { useOfflinePackage = it },
                    selectedOfflineSpec = selectedOfflineSpec,
                    onPickOfflinePackage = {
                        offlinePicker.launch(
                            arrayOf(
                                "application/gzip",
                                "application/x-gzip",
                                "application/x-xz",
                                "application/x-tar",
                                "application/zip",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                )

                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        checked = startSetupNow,
                        onCheckedChange = { startSetupNow = it },
                        title = "创建后立即部署安装",
                        summary = if (cachedRootfs != null && !useOfflinePackage) {
                            "直接复用本地缓存快速解压并配置所选环境"
                        } else {
                            "创建容器配置后立即开始下载并初始化"
                        },
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MiuixTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
                ) {
                    val agentSummary = if (selectedAgents.isEmpty()) {
                        "纯净容器"
                    } else {
                        selectedAgents.mapNotNull { AgentRegistry.findById(it)?.shortName }.joinToString(" + ")
                    }
                    Button(
                        onClick = {
                            if (useOfflinePackage && startSetupNow && selectedOfflineSpec == null) {
                                Toast.makeText(context, "请先选择本地离线组件包文件", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSubmit(
                                NewContainerRequest(
                                    name = nameState.text.toString().trim().ifEmpty { "Ubuntu 24.04" },
                                    profile = selectedProfile,
                                    selectedAgents = selectedAgents,
                                    mirror = selectedMirror,
                                    customMirrorUrl = customMirrorState.text.toString().trim(),
                                    startSetupNow = startSetupNow,
                                    offlineSpec = if (useOfflinePackage) selectedOfflineSpec else null,
                                ),
                            )
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (startSetupNow) {
                                "创建并部署（${selectedProfile.shortLabel} · $agentSummary）"
                            } else {
                                "仅创建容器配置"
                            },
                            style = MiuixTheme.textStyles.button,
                        )
                    }
                }
            }
        }
    }
}
