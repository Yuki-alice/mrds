package com.app.mrds.feature.settings.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.NetworkTransport
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.model.VideoResumeMode
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.MrdsWindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.formatBytes
import com.app.mrds.core.ui.icon.MrdsIcons
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import com.app.mrds.feature.settings.navigation.SettingsSection
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun SettingsRoute(
    windowLayout: MrdsWindowLayout,
    initialSection: SettingsSection,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(parameters = { parametersOf(initialSection) }),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectAppErrors(errors = viewModel.errors, snackbarHostState = snackbarHostState)

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            SettingsUiEffect.Back -> onBack()
            is SettingsUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
        }
    }

    SettingsScreen(
        state = state,
        supportsTwoPane = windowLayout.supportsTwoPaneDetail,
        snackbarHostState = snackbarHostState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    supportsTwoPane: Boolean,
    snackbarHostState: SnackbarHostState,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sectionScroll = rememberScrollState()
    val detailScroll = SettingsSection.entries.associateWith { rememberScrollState() }
    val topBarTitle = if (!supportsTwoPane && state.showingDetailOnCompact) {
        state.selectedSection.label
    } else {
        "设置"
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (!supportsTwoPane && state.showingDetailOnCompact) {
                                onAction(SettingsUiAction.BackFromCompactDetail)
                            } else {
                                onAction(SettingsUiAction.NavigateBack)
                            }
                        },
                    ) {
                        Icon(MrdsIcons.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text(topBarTitle) },
            )
        },
    ) { innerPadding ->
        if (supportsTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                SettingsSectionList(
                    scrollState = sectionScroll,
                    selected = state.selectedSection,
                    highlightSelection = true,
                    onSelect = { onAction(SettingsUiAction.SelectSection(it, openDetailOnCompact = true)) },
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
                HorizontalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(0.5.dp),
                    color = MrdsThemeExtras.semantic.hairlineDivider,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    SettingsSectionDetail(
                        scrollState = detailScroll.getValue(state.selectedSection),
                        section = state.selectedSection,
                        state = state,
                        onAction = onAction,
                    )
                }
            }
        } else if (state.showingDetailOnCompact) {
            SettingsSectionDetail(
                scrollState = detailScroll.getValue(state.selectedSection),
                section = state.selectedSection,
                state = state,
                onAction = onAction,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
        } else {
            SettingsSectionList(
                scrollState = sectionScroll,
                selected = state.selectedSection,
                highlightSelection = false,
                onSelect = { onAction(SettingsUiAction.SelectSection(it, openDetailOnCompact = true)) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SettingsSectionList(
    scrollState: ScrollState,
    selected: SettingsSection,
    highlightSelection: Boolean,
    onSelect: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingsSection.entries.forEach { section ->
            val isSelected = highlightSelection && section == selected
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                ListItem(
                    modifier = Modifier.clickable { onSelect(section) },
                    colors = ListItemDefaults.colors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ),
                    headlineContent = { Text(section.label) },
                    trailingContent = {
                        if (!highlightSelection) {
                            Icon(MrdsIcons.ChevronRight, contentDescription = null)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionDetail(
    scrollState: ScrollState,
    section: SettingsSection,
    state: SettingsUiState,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (section) {
            SettingsSection.APPEARANCE -> {
                SettingsGroupCard("主题与色彩") {
                    ChipOptionRow(
                        label = "主题模式",
                        options = listOf(
                            ThemeMode.SYSTEM to "跟随系统",
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "深色",
                        ),
                        selected = prefs.themeMode,
                        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(themeMode = mode) }) },
                    )
                    SwitchSettingRow(
                        title = "AMOLED 纯黑深色背景",
                        subtitle = "深色模式下将主背景与阅读底色切换为 #000000",
                        checked = prefs.amoledBlack,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(amoledBlack = checked) })
                        },
                    )
                    SwitchSettingRow(
                        title = "系统动态取色（Material You）",
                        subtitle = "Android 12+ 自动从壁纸提取强调色，阅读区保持中性灰白",
                        checked = prefs.dynamicColor,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(dynamicColor = checked) })
                        },
                    )
                    SwitchSettingRow(
                        title = "详情页封面动态取色",
                        subtitle = "按帖子封面主题为工具栏与交互组件生成柔和点缀色",
                        checked = prefs.detailCoverDynamicColor,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(detailCoverDynamicColor = checked) })
                        },
                    )
                }
                SettingsGroupCard("导航与首页卡片") {
                    SwitchSettingRow(
                        title = "MD3 Expressive 悬浮胶囊底栏",
                        subtitle = "窄屏首页等主层级显示居中悬浮胶囊导航栏",
                        checked = prefs.floatingNavBar,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(floatingNavBar = checked) })
                        },
                    )
                    ChipOptionRow(
                        label = "默认信息流形态",
                        options = listOf(
                            FeedCardMode.COMPACT to "紧凑列表",
                            FeedCardMode.LARGE to "大图卡片",
                        ),
                        selected = prefs.feedCardMode,
                        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(feedCardMode = mode) }) },
                    )
                }
            }
            SettingsSection.READING -> {
                SettingsGroupCard("阅读排版") {
                    ChipOptionRow(
                        label = "正文字号",
                        options = listOf(14 to "小 14sp", 16 to "默认 16sp", 18 to "大 18sp", 20 to "特大 20sp"),
                        selected = prefs.bodyTextSizeSp,
                        onSelect = { size -> onAction(SettingsUiAction.UpdatePrefs { it.copy(bodyTextSizeSp = size) }) },
                    )
                    ChipOptionRow(
                        label = "宽屏正文最大行宽",
                        options = listOf(640 to "640dp", 720 to "720dp", 840 to "840dp"),
                        selected = prefs.maxLineWidthDp,
                        onSelect = { w -> onAction(SettingsUiAction.UpdatePrefs { it.copy(maxLineWidthDp = w) }) },
                    )
                    ChipOptionRow(
                        label = "阅读进度恢复",
                        options = listOf(
                            AnchorRestoreMode.BANNER to "轻提示手动恢复",
                            AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY to "自动滚动到上次位置",
                        ),
                        selected = prefs.anchorRestoreMode,
                        onSelect = { m -> onAction(SettingsUiAction.UpdatePrefs { it.copy(anchorRestoreMode = m) }) },
                    )
                    ChipOptionRow(
                        label = "长图双击放大倍率",
                        options = listOf(2.0f to "2.0x", 2.5f to "2.5x", 3.5f to "3.5x"),
                        selected = prefs.tallImageDoubleTapScale,
                        onSelect = { s ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(tallImageDoubleTapScale = s) })
                        },
                    )
                }
            }
            SettingsSection.PLAYBACK -> {
                SettingsGroupCard("视频播放") {
                    ChipOptionRow(
                        label = "续播交互方式",
                        options = listOf(
                            VideoResumeMode.ASK_WITH_RESTART_HINT to "先询问再播（默认）",
                            VideoResumeMode.AUTO_WITH_RESTART_HINT to "直接续播 + 从头轻提示",
                            VideoResumeMode.ALWAYS_RESTART to "每次从头播放",
                        ),
                        selected = prefs.videoResumeMode,
                        onSelect = { m -> onAction(SettingsUiAction.UpdatePrefs { it.copy(videoResumeMode = m) }) },
                    )
                    ChipOptionRow(
                        label = "偏好视频编码",
                        options = listOf(
                            PreferredVideoQuality.H264 to "H.264 兼容性优先",
                            PreferredVideoQuality.H265 to "H.265 清晰/省流优先",
                        ),
                        selected = prefs.preferredVideoQuality,
                        onSelect = { q -> onAction(SettingsUiAction.UpdatePrefs { it.copy(preferredVideoQuality = q) }) },
                    )
                }
            }
            SettingsSection.NETWORK -> {
                SettingsGroupCard("当前网络与线路健康度") {
                    val transportLabel = when (state.networkStatus.transport) {
                        NetworkTransport.WIFI -> "Wi-Fi 已连接"
                        NetworkTransport.CELLULAR -> "移动网络已连接"
                        NetworkTransport.OTHER -> "网络已连接"
                        NetworkTransport.OFFLINE -> "离线"
                    }
                    Text(
                        text = "连接状态：$transportLabel",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    with(state.metrics) {
                        Text(
                            text = "请求 $requests · 缓存 $hits（过期 $staleHits）· 合并 $joined",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        discoveryMs?.let { Text("上次选线用时 $it ms", style = MaterialTheme.typography.bodySmall) }
                        lastPageMs?.let { Text("最近页面 $it ms · 换线重试 $retries 次", style = MaterialTheme.typography.bodySmall) }
                        lastFailure?.let { Text("最近错误 ${it.networkErrorLabel()}", style = MaterialTheme.typography.bodySmall) }
                    }
                    if (state.routes.isEmpty()) {
                        Text(
                            text = "暂无线路记录，点击下方刷新检测",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.routes.forEach { route ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(route.hostLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = buildString {
                                        append(when {
                                            route.active -> "当前"
                                            route.healthy -> "可用"
                                            else -> route.error?.networkErrorLabel() ?: "未测速"
                                        })
                                        route.latencyMs?.let { append(" · ${it}ms") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { onAction(SettingsUiAction.RefreshRoutes) },
                        enabled = !state.isRefreshingRoutes,
                    ) {
                        Text(if (state.isRefreshingRoutes) "正在刷新…" else "刷新可用线路")
                    }
                }
            }
            SettingsSection.DOWNLOAD -> {
                SettingsGroupCard("下载策略") {
                    SwitchSettingRow(
                        title = "仅 Wi-Fi 下载",
                        subtitle = "处于移动数据网络时自动暂停自动/新队列网络下载",
                        checked = prefs.wifiOnlyDownloads,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(wifiOnlyDownloads = checked) })
                        },
                    )
                    ChipOptionRow(
                        label = "最大并行任务数",
                        options = listOf(1 to "1 个", 2 to "2 个", 3 to "3 个"),
                        selected = prefs.maxParallelDownloads,
                        onSelect = { count ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(maxParallelDownloads = count) })
                        },
                    )
                    SwitchSettingRow(
                        title = "启动时自动校验归档完整性",
                        subtitle = "检测离线目录与 manifest 状态一致",
                        checked = prefs.autoReconcileOnStart,
                        onCheckedChange = { checked ->
                            onAction(SettingsUiAction.UpdatePrefs { it.copy(autoReconcileOnStart = checked) })
                        },
                    )
                }
            }
            SettingsSection.STORAGE -> {
                SettingsGroupCard("本地归档与缓存占用") {
                    Text(
                        text = "离线归档：${state.archiveCount} 项 · ${formatBytes(state.archiveBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "图片临时磁盘缓存：${formatBytes(state.imageCacheBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onAction(SettingsUiAction.ReconcileArchives) },
                            enabled = !state.isReconciling,
                        ) {
                            Text(if (state.isReconciling) "校验中…" else "校验归档完整性")
                        }
                        OutlinedButton(
                            onClick = { onAction(SettingsUiAction.ClearImageCache) },
                        ) {
                            Text("清理图片缓存")
                        }
                    }
                }
            }
            SettingsSection.ABOUT -> {
                SettingsGroupCard("关于 MRDS") {
                    Text("版本：0.1.0 (Compose Multiplatform)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "支持在线浏览、加密图片按需解码、原生离线归档（AES-256-GCM 媒体库）、断点续传及断网离线浏览。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "核心引擎：Ktor · Room 3 · Navigation 3 · Material 3 Expressive · Coil 3 · Media3",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipOptionRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(text) },
                )
            }
        }
    }
}

private fun String.networkErrorLabel(): String = when (this) {
    "NETWORK_UNAVAILABLE" -> "连接失败"
    "TIMEOUT" -> "请求超时"
    "INVALID_CONTENT" -> "内容校验失败"
    "SERVER_UNAVAILABLE" -> "站点不可用"
    "NOT_FOUND" -> "页面已失效"
    "UNKNOWN" -> "未知错误"
    else -> this
}
