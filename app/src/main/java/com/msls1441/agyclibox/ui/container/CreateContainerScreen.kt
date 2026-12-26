package com.msls1441.agyclibox.ui.container

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.msls1441.agyclibox.engine.ContainerManager
import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.InstallProfile
import com.msls1441.agyclibox.model.MirrorSource
import com.msls1441.agyclibox.model.OfflinePackageSourceType
import com.msls1441.agyclibox.model.OfflinePackageSpec
import com.msls1441.agyclibox.ui.components.ContainerSetupForm
import com.msls1441.agyclibox.ui.theme.rememberGlassBackdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.VerticalScrollBar
import top.yukonga.miuix.kmp.basic.rememberScrollBarAdapter
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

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
 * Pure Miuix HyperOS 4 page for creating a new PRoot Ubuntu 24.04 container.
 */
@OptIn(ExperimentalScrollBarApi::class)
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

    val contentBackdrop = rememberGlassBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()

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
            GlassTopAppBar(
                title = "新建容器",
                subtitle = "Ubuntu 24.04 LTS arm64",
                isContentScrolled = listState.canScrollBackward,
                backdrop = contentBackdrop,
                progressiveBlur = contentBackdrop != null,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onClose) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                            contentDescription = "返回",
                            modifier = Modifier.size(28.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = maxOf(innerPadding.calculateBottomPadding(), navBottom) + 24.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (contentBackdrop != null) Modifier.layerBackdrop(contentBackdrop) else Modifier),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                overscrollEffect = null,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "setup_form") {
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
                        backdrop = contentBackdrop,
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
                }

                item(key = "start_setup_now") {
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
                }

                item(key = "submit_button") {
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

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            VerticalScrollBar(
                adapter = rememberScrollBarAdapter(listState),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(),
                trackPadding = contentPadding,
                topAppBarScrollBehavior = scrollBehavior,
            )
        }
    }
}
