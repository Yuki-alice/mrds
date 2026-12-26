package com.app.mrds.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.model.NetworkTransport
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.VideoResumeMode
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.ui.adaptive.PaneBackHandler
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.component.CollectAppErrors
import com.app.mrds.core.ui.component.formatBytes
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.core.ui.theme.ReadingSerif
import com.app.mrds.core.ui.theme.platformSupportsDynamicColor
import com.app.mrds.core.ui.theme.readerBody
import com.app.mrds.feature.settings.navigation.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** 宽屏设置目录的最小内容宽度（含 82dp 导航轨之后的部分）。 */
internal val SettingsSideDirectoryMinContentWidth = 900

private val SettingsSection.designLabel: String
    get() = when (this) {
        SettingsSection.APPEARANCE -> "外观"
        SettingsSection.READING -> "浏览与阅读"
        SettingsSection.PLAYBACK -> "视频播放"
        SettingsSection.NETWORK -> "网络"
        SettingsSection.DOWNLOAD -> "下载设置"
        SettingsSection.STORAGE -> "存储与缓存"
        SettingsSection.ABOUT -> "关于 MRDS"
    }

private val SettingsSection.designHint: String
    get() = when (this) {
        SettingsSection.APPEARANCE -> "主题、配色与首页布局"
        SettingsSection.READING -> "字号、行宽与阅读进度"
        SettingsSection.PLAYBACK -> "续播方式与视频编码"
        SettingsSection.NETWORK -> "连接状态与站点线路"
        SettingsSection.DOWNLOAD -> "下载方式、并发任务"
        SettingsSection.STORAGE -> "离线文件与图片缓存"
        SettingsSection.ABOUT -> "版本与开源许可"
    }

private val SettingsSection.designIcon: AppIcons
    get() = when (this) {
        SettingsSection.APPEARANCE -> AppIcons.Appearance
        SettingsSection.READING -> AppIcons.Pages
        SettingsSection.PLAYBACK -> AppIcons.PlayArrow
        SettingsSection.NETWORK -> AppIcons.Wifi
        SettingsSection.DOWNLOAD -> AppIcons.Download
        SettingsSection.STORAGE -> AppIcons.Storage
        SettingsSection.ABOUT -> AppIcons.Description
    }

@Composable
internal fun SettingsRoute(
    windowLayout: WindowLayout,
    initialSection: SettingsSection,
    onBack: () -> Unit,
    onOpenDownloads: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(parameters = { parametersOf(initialSection) }),
    archiveFileSystem: ArchiveFileSystem = koinInject(),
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

    val availableStorageBytes by produceState<Long?>(initialValue = null, archiveFileSystem) {
        value = withContext(Dispatchers.IO) {
            runCatching { archiveFileSystem.availableStorageBytes() }.getOrNull()
        }
    }

    SettingsScreen(
        state = state,
        windowLayout = windowLayout,
        snackbarHostState = snackbarHostState,
        availableStorageBytes = availableStorageBytes,
        onOpenDownloads = onOpenDownloads,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    windowLayout: WindowLayout,
    snackbarHostState: SnackbarHostState,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier = Modifier,
    availableStorageBytes: Long? = null,
    onOpenDownloads: (() -> Unit)? = null,
) {
    val wide = windowLayout.contentWidthDp >= SettingsSideDirectoryMinContentWidth
    PaneBackHandler(!wide && state.showingDetailOnCompact) {
        onAction(SettingsUiAction.BackFromCompactDetail)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    SettingsDirectory(
                        state = state,
                        compact = false,
                        onAction = onAction,
                        modifier = Modifier.width(395.dp).fillMaxHeight(),
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsDetailPane(
                        state = state,
                        section = state.selectedSection,
                        availableStorageBytes = availableStorageBytes,
                        compact = false,
                        onAction = onAction,
                        onOpenDownloads = onOpenDownloads,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else if (state.showingDetailOnCompact) {
                SettingsDetailPane(
                    state = state,
                    section = state.selectedSection,
                    availableStorageBytes = availableStorageBytes,
                    compact = true,
                    onAction = onAction,
                    onOpenDownloads = onOpenDownloads,
                    onBack = { onAction(SettingsUiAction.BackFromCompactDetail) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                SettingsDirectory(
                    state = state,
                    compact = true,
                    onAction = onAction,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 左目录
// ---------------------------------------------------------------------------

@Composable
private fun SettingsDirectory(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    Column(modifier) {
        SettingsTopBar(
            title = "设置",
            compact = compact,
            onBack = { onAction(SettingsUiAction.NavigateBack) },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = if (compact) 20.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SettingsSection.entries.forEach { section ->
                SettingsDirectoryRow(
                    section = section,
                    selected = !compact && state.selectedSection == section,
                    compact = compact,
                    onClick = {
                        onAction(SettingsUiAction.SelectSection(section, openDetailOnCompact = true))
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsTopBar(
    title: String,
    compact: Boolean,
    onBack: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .height(if (compact) 66.dp else 88.dp)
            .padding(horizontal = if (compact) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                AppIcon(
                    AppIcons.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            Spacer(Modifier.width(48.dp))
        }
        Text(
            title,
            fontSize = if (compact) 22.sp else 23.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsDirectoryRow(
    section: SettingsSection,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .heightIn(min = if (compact) 52.dp else 54.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(19.dp),
    ) {
        AppIcon(
            section.designIcon,
            contentDescription = null,
            filled = selected,
            modifier = Modifier.size(24.dp),
            tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                section.designLabel,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            )
            Text(section.designHint, fontSize = 14.sp, color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
        AppIcon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------
// 右正文
// ---------------------------------------------------------------------------

@Composable
private fun SettingsDetailPane(
    state: SettingsUiState,
    section: SettingsSection,
    availableStorageBytes: Long?,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDownloads: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(section) { scroll.scrollTo(0) }
    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        if (compact) {
            SettingsTopBar(title = section.designLabel, compact = true, onBack = onBack)
        } else {
            Row(
                Modifier.fillMaxWidth().height(88.dp).padding(horizontal = 76.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    section.designLabel,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            HorizontalDivider(Modifier.padding(horizontal = 76.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = if (compact) 20.dp else 76.dp),
        ) {
            SettingsSectionContent(
                section = section,
                state = state,
                availableStorageBytes = availableStorageBytes,
                compact = compact,
                onAction = onAction,
                onOpenDownloads = onOpenDownloads,
            )
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SettingsSectionContent(
    section: SettingsSection,
    state: SettingsUiState,
    availableStorageBytes: Long?,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
    onOpenDownloads: (() -> Unit)? = null,
) {
    when (section) {
        SettingsSection.APPEARANCE -> AppearanceContent(state, compact, onAction)
        SettingsSection.READING -> ReadingContent(state, compact, onAction)
        SettingsSection.PLAYBACK -> PlaybackContent(state, compact, onAction)
        SettingsSection.NETWORK -> NetworkContent(state, compact, onAction)
        SettingsSection.DOWNLOAD -> DownloadContent(state, compact, onAction)
        SettingsSection.STORAGE -> StorageContent(state, availableStorageBytes, compact, onAction, onOpenDownloads)
        SettingsSection.ABOUT -> AboutContent(compact)
    }
}

@Composable
private fun SettingSubhead(text: String, compact: Boolean) {
    Text(
        text,
        modifier = Modifier.padding(top = if (compact) 16.dp else 20.dp, bottom = if (compact) 8.dp else 10.dp),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
}

// ---------------------------------------------------------------------------
// 外观
// ---------------------------------------------------------------------------

@Composable
private fun AppearanceContent(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    val prefs = state.preferences
    SettingSubhead("主题模式", compact)
    ThemePicker(
        selected = prefs.themeMode,
        dynamicColor = prefs.dynamicColor,
        amoledBlack = prefs.amoledBlack,
        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(themeMode = mode) }) },
        accent = prefs.accent,
        paletteStyle = prefs.paletteStyle,
        compact = compact,
    )
    SettingSubhead("调色板", compact)
    PaletteStylePicker(
        selected = prefs.paletteStyle,
        accent = prefs.accent,
        onSelect = { style -> onAction(SettingsUiAction.UpdatePrefs { it.copy(paletteStyle = style, dynamicColor = false) }) },
        compact = compact,
    )
    SettingSubhead("主题色", compact)
    ThemeAccentPicker(
        selected = prefs.accent,
        paletteStyle = prefs.paletteStyle,
        onSelect = { accent -> onAction(SettingsUiAction.UpdatePrefs { it.copy(accent = accent, dynamicColor = false) }) },
        compact = compact,
    )
    SettingSubhead("首页", compact)
    SettingOptionRow(
        label = "默认布局",
        options = listOf(FeedCardMode.LARGE to "网格", FeedCardMode.COMPACT to "列表"),
        selected = prefs.feedCardMode,
        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(feedCardMode = mode) }) },
        compact = compact,
    )
    SettingDivider()
    SettingLinkRow(
        title = "浏览与阅读",
        subtitle = "字号、行宽和长图缩放",
        onClick = { onAction(SettingsUiAction.SelectSection(SettingsSection.READING, openDetailOnCompact = true)) },
    )
    SettingDivider()
    SettingSubhead("更多外观", compact)
    SettingSwitchRow(
        title = "跟随系统配色",
        subtitle = if (platformSupportsDynamicColor) {
            "Android 12 及以上可使用壁纸配色"
        } else {
            "仅 Android 12 及以上支持壁纸动态配色"
        },
        checked = prefs.dynamicColor && platformSupportsDynamicColor,
        onCheckedChange = { checked -> onAction(SettingsUiAction.UpdatePrefs { it.copy(dynamicColor = checked) }) },
        enabled = platformSupportsDynamicColor,
    )
    SettingDivider()
    SettingSwitchRow(
        title = "纯黑背景",
        subtitle = "深色模式下使用纯黑色，适合 OLED 屏幕",
        checked = prefs.amoledBlack,
        onCheckedChange = { checked -> onAction(SettingsUiAction.UpdatePrefs { it.copy(amoledBlack = checked) }) },
    )
    SettingDivider()
    SettingSwitchRow(
        title = "封面取色",
        subtitle = "从文章封面提取柔和主色点缀阅读工具栏",
        checked = prefs.detailCoverDynamicColor,
        onCheckedChange = { checked -> onAction(SettingsUiAction.UpdatePrefs { it.copy(detailCoverDynamicColor = checked) }) },
    )
    SettingDivider()
    SettingSwitchRow(
        title = "悬浮导航栏",
        subtitle = "窄屏下将底部导航悬浮在内容上方",
        checked = prefs.floatingNavBar,
        onCheckedChange = { checked -> onAction(SettingsUiAction.UpdatePrefs { it.copy(floatingNavBar = checked) }) },
    )
    SettingDivider()
}

// ---------------------------------------------------------------------------
// 浏览与阅读
// ---------------------------------------------------------------------------

@Composable
private fun ReadingContent(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    val prefs = state.preferences
    SettingSubhead("阅读预览", compact)
    ReadingPreview(prefs.bodyTextSizeSp, compact)
    SettingOptionRow(
        label = "正文字号",
        options = listOf(14 to "小", 16 to "标准", 18 to "大号", 20 to "特大"),
        selected = prefs.bodyTextSizeSp,
        onSelect = { size -> onAction(SettingsUiAction.UpdatePrefs { it.copy(bodyTextSizeSp = size) }) },
        compact = compact,
    )
    SettingDivider()
    SettingOptionRow(
        label = "宽屏正文最大行宽",
        options = listOf(600 to "600 dp", 640 to "640 dp", 680 to "680 dp", 720 to "720 dp"),
        selected = prefs.maxLineWidthDp,
        onSelect = { width -> onAction(SettingsUiAction.UpdatePrefs { it.copy(maxLineWidthDp = width) }) },
        compact = compact,
    )
    SettingDivider()
    SettingOptionRow(
        label = "阅读进度恢复",
        options = listOf(
            AnchorRestoreMode.BANNER to "轻提示恢复",
            AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY to "自动恢复",
        ),
        selected = prefs.anchorRestoreMode,
        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(anchorRestoreMode = mode) }) },
        compact = compact,
    )
    SettingDivider()
    SettingOptionRow(
        label = "长图双击放大",
        options = listOf(2.0f to "2.0×", 2.5f to "2.5×", 3.5f to "3.5×"),
        selected = prefs.tallImageDoubleTapScale,
        onSelect = { scale -> onAction(SettingsUiAction.UpdatePrefs { it.copy(tallImageDoubleTapScale = scale) }) },
        compact = compact,
    )
    SettingDivider()
}

@Composable
private fun ReadingPreview(bodyTextSizeSp: Int, compact: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 20.dp else 24.dp)) {
            Text(
                "阅读，从一段舒服的字号开始",
                fontFamily = ReadingSerif,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "这一段文字用来预览正文字号与行宽的效果。调整后，文章正文会按同样的字号与行距排版。",
                style = MaterialTheme.typography.bodyLarge.readerBody(bodyTextSizeSp, compact),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 视频播放
// ---------------------------------------------------------------------------

@Composable
private fun PlaybackContent(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    val prefs = state.preferences
    SettingSubhead("播放", compact)
    SettingOptionRow(
        label = "续播方式",
        options = listOf(
            VideoResumeMode.ASK_WITH_RESTART_HINT to "每次询问",
            VideoResumeMode.AUTO_WITH_RESTART_HINT to "自动续播",
            VideoResumeMode.ALWAYS_RESTART to "从头播放",
        ),
        selected = prefs.videoResumeMode,
        onSelect = { mode -> onAction(SettingsUiAction.UpdatePrefs { it.copy(videoResumeMode = mode) }) },
        compact = compact,
    )
    SettingDivider()
    SettingOptionRow(
        label = "偏好视频编码",
        options = listOf(
            PreferredVideoQuality.H264 to "H.264 优先",
            PreferredVideoQuality.H265 to "H.265 优先",
        ),
        selected = prefs.preferredVideoQuality,
        onSelect = { quality -> onAction(SettingsUiAction.UpdatePrefs { it.copy(preferredVideoQuality = quality) }) },
        compact = compact,
    )
    SettingDivider()
}

// ---------------------------------------------------------------------------
// 网络
// ---------------------------------------------------------------------------

@Composable
private fun NetworkContent(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    val status = state.networkStatus
    val transportLabel = when (status.transport) {
        NetworkTransport.WIFI -> "Wi-Fi 已连接"
        NetworkTransport.CELLULAR -> "移动网络已连接"
        NetworkTransport.OTHER -> "网络已连接"
        NetworkTransport.OFFLINE -> "离线"
    }
    var showAdvancedMetrics by rememberSaveable { mutableStateOf(false) }
    SettingSubhead("网络状态", compact)
    SettingValueRow("连接状态", transportLabel)
    TextButton(
        onClick = { showAdvancedMetrics = !showAdvancedMetrics },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        AppIcon(
            symbol = if (showAdvancedMetrics) AppIcons.ArrowUp else AppIcons.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.size(6.dp))
        Text(if (showAdvancedMetrics) "收起高级诊断" else "高级网络诊断")
    }
    if (showAdvancedMetrics) {
        SettingValueRow("请求数", state.metrics.requests.toString())
        SettingValueRow("缓存命中", "${state.metrics.hits}（过期 ${state.metrics.staleHits}）")
        SettingValueRow("请求合并", state.metrics.joined.toString())
        state.metrics.discoveryMs?.let { SettingValueRow("上次选线用时", "$it ms") }
        state.metrics.lastPageMs?.let { SettingValueRow("最近页面", "$it ms") }
        if (state.metrics.retries > 0) SettingValueRow("换线重试", "${state.metrics.retries} 次")
        state.metrics.lastFailure?.let { SettingValueRow("最近错误", it.networkErrorLabel()) }
    }

    SettingSubhead("站点线路", compact)
    if (state.routes.isEmpty()) {
        Text(
            "暂无线路记录，点击下方刷新检测",
            modifier = Modifier.padding(vertical = 8.dp),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        state.routes.forEach { route ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(route.hostLabel, Modifier.weight(1f), fontSize = 15.sp)
                Text(
                    buildString {
                        append(
                            when {
                                route.active -> "当前"
                                route.healthy -> "可用"
                                else -> route.error?.networkErrorLabel() ?: "未测速"
                            },
                        )
                        route.latencyMs?.let { append(" · ${it}ms") }
                    },
                    fontSize = 13.sp,
                    color = if (route.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Button(onClick = { onAction(SettingsUiAction.RefreshRoutes) }, enabled = !state.isRefreshingRoutes) {
        Text(if (state.isRefreshingRoutes) "正在刷新…" else "刷新可用线路")
    }
}

@Composable
private fun SettingValueRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), fontSize = 15.sp)
        Text(value, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 带箭头的设置行：点开跳转到对应的功能页（例如「已下载内容」→ 下载中心）。 */
@Composable
internal fun SettingLinkRow(label: String, value: String, onClick: () -> Unit) {
    SettingLinkRowContent(title = label, subtitle = null, value = value, icon = null, onClick = onClick)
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

// ---------------------------------------------------------------------------
// 下载设置
// ---------------------------------------------------------------------------

@Composable
private fun DownloadContent(
    state: SettingsUiState,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    val prefs = state.preferences
    SettingSubhead("下载偏好", compact)
    SettingSwitchRow(
        title = "允许使用移动网络",
        subtitle = "关闭时仅在 Wi-Fi 下下载",
        checked = !prefs.wifiOnlyDownloads,
        onCheckedChange = { allowed ->
            onAction(SettingsUiAction.UpdatePrefs { it.copy(wifiOnlyDownloads = !allowed) })
        },
    )
    SettingDivider()
    SettingOptionRow(
        label = "同时下载",
        options = listOf(1 to "1 个", 2 to "2 个", 3 to "3 个"),
        selected = prefs.maxParallelDownloads,
        onSelect = { count -> onAction(SettingsUiAction.UpdatePrefs { it.copy(maxParallelDownloads = count) }) },
        compact = compact,
    )
    SettingDivider()
    SettingOptionRow(
        label = "最低剩余空间（MB）",
        options = listOf(128 to "128", 256 to "256", 512 to "512", 1024 to "1024"),
        selected = prefs.minFreeStorageMb,
        onSelect = { mb -> onAction(SettingsUiAction.UpdatePrefs { it.copy(minFreeStorageMb = mb) }) },
        compact = compact,
    )
    SettingDivider()
    SettingSwitchRow(
        title = "启动时自动校验归档完整性",
        subtitle = "检查已保存的文件是否完整",
        checked = prefs.autoReconcileOnStart,
        onCheckedChange = { checked -> onAction(SettingsUiAction.UpdatePrefs { it.copy(autoReconcileOnStart = checked) }) },
    )
    SettingDivider()
    SettingSubhead("本地文件", compact)
    SettingLinkRow(
        icon = AppIcons.Storage,
        title = "管理存储",
        subtitle = "${formatBytes(state.archiveBytes)} 已下载",
        onClick = { onAction(SettingsUiAction.SelectSection(SettingsSection.STORAGE, openDetailOnCompact = true)) },
    )
    SettingDivider()
}

// ---------------------------------------------------------------------------
// 存储与缓存
// ---------------------------------------------------------------------------

@Composable
private fun StorageContent(
    state: SettingsUiState,
    availableStorageBytes: Long?,
    compact: Boolean,
    onAction: (SettingsUiAction) -> Unit,
    onOpenDownloads: (() -> Unit)? = null,
) {
    SettingSubhead("本机空间", compact)
    Text(
        text = availableStorageBytes?.let { formatBytes(it) } ?: "—",
        fontSize = 34.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
    Text("可用空间", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
    SettingDivider()

    SettingSubhead("存储明细", compact)
    if (onOpenDownloads != null) {
        SettingLinkRow(
            label = "已下载内容",
            value = "${state.archiveCount} 项 · ${formatBytes(state.archiveBytes)}",
            onClick = onOpenDownloads,
        )
    } else {
        SettingValueRow("已下载内容", "${state.archiveCount} 项 · ${formatBytes(state.archiveBytes)}")
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("图片缓存", fontSize = 15.sp)
            Text(
                "只清除图片临时缓存，不会删除已下载内容 · ${formatBytes(state.imageCacheBytes)}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { onAction(SettingsUiAction.ClearImageCache) }) { Text("清理") }
    }
    SettingDivider()
    SettingValueRow(
        "归档完整性校验",
        if (state.isReconciling) "校验中…" else "检查已保存文件是否完整",
    )
    Spacer(Modifier.height(8.dp))
    Button(onClick = { onAction(SettingsUiAction.ReconcileArchives) }, enabled = !state.isReconciling) {
        Text(if (state.isReconciling) "校验中…" else "校验归档完整性")
    }
}

// ---------------------------------------------------------------------------
// 关于
// ---------------------------------------------------------------------------

@Composable
private fun AboutContent(compact: Boolean) {
    var dialog by remember { mutableStateOf<String?>(null) }
    Spacer(Modifier.height(if (compact) 16.dp else 24.dp))
    Text(
        "MRDS",
        fontSize = 48.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
    Text("阅读与收藏", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingSubhead("关于", compact)
    SettingLinkRow(
        icon = AppIcons.Description,
        title = "开源许可",
        subtitle = "Material Symbols Rounded、开源组件",
        onClick = { dialog = "license" },
    )
    SettingDivider()
    SettingLinkRow(
        icon = AppIcons.Person,
        title = "本地数据说明",
        subtitle = "",
        onClick = { dialog = "privacy" },
    )
    SettingDivider()

    if (dialog != null) {
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (dialog == "license") "开源许可" else "本地数据说明") },
            text = {
                Text(
                    if (dialog == "license") {
                        "Material Symbols Rounded · Google\nApache License 2.0 · 字形子集及编码调整\n\nKtor · Room 3 · Navigation 3 · Material 3 Expressive · Coil 3 · Media3"
                    } else {
                        "浏览历史、收藏、稍后看、下载内容与设置都保存在本机数据库；不会上传到服务器。"
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("关闭") }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// 通用行
// ---------------------------------------------------------------------------

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(8.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { next -> if (enabled) onCheckedChange(next) },
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.6f),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.7f),
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

internal fun shouldStackSettingChoiceLabel(compact: Boolean, availableWidthDp: Dp): Boolean =
    compact || availableWidthDp < 520.dp

@Composable
private fun <T> SettingOptionRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    compact: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelStyle = MaterialTheme.typography.bodyLarge
        val labelColor = MaterialTheme.colorScheme.onSurface
        if (shouldStackSettingChoiceLabel(compact, maxWidth)) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text(
                    label,
                    fontSize = labelStyle.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                )
                Spacer(Modifier.height(10.dp))
                SettingChoiceGroup(
                    options = options,
                    selected = selected,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    label,
                    Modifier.weight(1f),
                    fontSize = labelStyle.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                )
                SettingChoiceGroup(
                    options = options,
                    selected = selected,
                    onSelect = onSelect,
                )
            }
        }
    }
}

@Composable
internal fun <T> SettingChoiceGroup(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {},
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
internal fun SettingLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: AppIcons? = null,
) {
    SettingLinkRowContent(
        title = title,
        subtitle = subtitle.ifBlank { null },
        value = null,
        icon = icon,
        onClick = onClick,
    )
}

@Composable
private fun SettingLinkRowContent(
    title: String,
    subtitle: String?,
    value: String?,
    icon: AppIcons?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick, role = Role.Button)
            .heightIn(min = 56.dp)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(19.dp),
    ) {
        if (icon != null) {
            AppIcon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (value != null) {
            Text(value, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AppIcon(
            AppIcons.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
