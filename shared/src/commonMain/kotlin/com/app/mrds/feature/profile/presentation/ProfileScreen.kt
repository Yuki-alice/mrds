package com.app.mrds.feature.profile.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.AppPreferences
import com.app.mrds.core.model.LibraryPost
import com.app.mrds.core.model.ThemeMode
import com.app.mrds.core.mvi.CollectEffect
import com.app.mrds.core.time.localZoneOffsetMillis
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.feature.profile.presentation.model.ProfileShelf
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** 宽屏侧栏目录的最小内容宽度：再窄就退回手机的单栏逐级进入。 */
internal val ProfileSideDirectoryMinContentWidth = 900

internal fun profileDirectoryWidthDp(contentWidthDp: Int): Int = if (contentWidthDp < 1060) 340 else 395

@Composable
internal fun ProfileRoute(
    onOpenFavorites: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPost: (postId: String, title: String, coverUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenDownloads: (() -> Unit)? = null,
    viewModel: ProfileViewModel = koinViewModel(),
    imageLoader: ArticleImageLoader = koinInject(),
    downloadRepository: DownloadRepository = koinInject(),
    preferencesRepository: PreferencesRepository = koinInject(),
    windowLayout: WindowLayout? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val archives by remember(downloadRepository) { downloadRepository.getArchivesStream() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val preferences by remember(preferencesRepository) { preferencesRepository.getPreferencesStream() }
        .collectAsStateWithLifecycle(initialValue = AppPreferences())
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()
    val effectiveDark = when (preferences.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    CollectEffect(viewModel.effect) { effect ->
        when (effect) {
            ProfileUiEffect.NavigateToFavorites -> onOpenFavorites()
            ProfileUiEffect.NavigateToWatchLater -> onOpenWatchLater()
            ProfileUiEffect.NavigateToHistory -> onOpenHistory()
            ProfileUiEffect.NavigateToSettings -> onOpenSettings()
            ProfileUiEffect.NavigateToDownloads -> onOpenDownloads?.invoke()
            is ProfileUiEffect.NavigateToDetail -> onOpenPost(effect.postId, effect.title, effect.coverUrl)
        }
    }

    ProfileScreen(
        state = state,
        downloadCount = archives.size,
        isDarkTheme = effectiveDark,
        imageLoader = imageLoader,
        onAction = viewModel::onAction,
        onToggleTheme = {
            scope.launch {
                preferencesRepository.updatePreferences { prefs ->
                    prefs.copy(
                        themeMode = if (effectiveDark) ThemeMode.LIGHT else ThemeMode.DARK,
                    )
                }
            }
        },
        modifier = modifier,
        windowLayout = windowLayout,
    )
}

@Composable
internal fun ProfileScreen(
    state: ProfileUiState,
    downloadCount: Int,
    imageLoader: ArticleImageLoader,
    onAction: (ProfileUiAction) -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    windowLayout: WindowLayout? = null,
) {
    val layout = windowLayout ?: rememberWindowLayout()
    val wide = layout.contentWidthDp >= ProfileSideDirectoryMinContentWidth
    if (wide) {
        ProfileWideScreen(
            state = state,
            downloadCount = downloadCount,
            imageLoader = imageLoader,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onAction = onAction,
            contentWidthDp = layout.contentWidthDp,
            modifier = modifier,
        )
    } else {
        ProfileCompactScreen(
            state = state,
            downloadCount = downloadCount,
            imageLoader = imageLoader,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onAction = onAction,
            modifier = modifier,
        )
    }
}

// ---------------------------------------------------------------------------
// 宽屏：左 395dp 目录 + 右就地内容
// ---------------------------------------------------------------------------

@Composable
private fun ProfileWideScreen(
    state: ProfileUiState,
    downloadCount: Int,
    imageLoader: ArticleImageLoader,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onAction: (ProfileUiAction) -> Unit,
    contentWidthDp: Int,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ProfileDirectory(
            state = state,
            downloadCount = downloadCount,
            imageLoader = imageLoader,
            wide = true,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onAction = onAction,
            modifier = Modifier.width(profileDirectoryWidthDp(contentWidthDp).dp).fillMaxHeight(),
        )
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ProfileShelfPane(
            state = state,
            shelf = state.selectedShelf,
            imageLoader = imageLoader,
            onAction = onAction,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun ProfileDirectory(
    state: ProfileUiState,
    downloadCount: Int,
    imageLoader: ArticleImageLoader,
    wide: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onAction: (ProfileUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (wide) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(88.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "我的",
                    Modifier.weight(1f),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ThemeToggleButton(isDarkTheme, onToggleTheme)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                OwnerBlock()
                DirectoryDivider()
                ProfileDirectoryRow(
                    icon = AppIcons.Bookmark,
                    title = ProfileShelf.FAVORITES.label,
                    count = state.favorites.size,
                    selected = state.selectedShelf == ProfileShelf.FAVORITES,
                    trailingChevron = false,
                ) { onAction(ProfileUiAction.SelectShelf(ProfileShelf.FAVORITES)) }
                ProfileDirectoryRow(
                    icon = AppIcons.Schedule,
                    title = ProfileShelf.WATCH_LATER.label,
                    count = state.watchLater.size,
                    selected = state.selectedShelf == ProfileShelf.WATCH_LATER,
                    trailingChevron = false,
                ) { onAction(ProfileUiAction.SelectShelf(ProfileShelf.WATCH_LATER)) }
                ProfileDirectoryRow(
                    icon = AppIcons.History,
                    title = ProfileShelf.HISTORY.label,
                    count = state.history.size,
                    selected = state.selectedShelf == ProfileShelf.HISTORY,
                    trailingChevron = false,
                ) { onAction(ProfileUiAction.SelectShelf(ProfileShelf.HISTORY)) }
                DirectoryDivider()
                Spacer(Modifier.height(8.dp))
                ProfileDirectoryRow(
                    icon = AppIcons.Download,
                    title = "下载中心",
                    count = downloadCount,
                ) { onAction(ProfileUiAction.OpenDownloads) }
                ProfileDirectoryRow(
                    icon = AppIcons.Settings,
                    title = "设置",
                ) { onAction(ProfileUiAction.OpenSettings) }
                Spacer(Modifier.height(24.dp))
            }
        } else {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(66.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "我的",
                    Modifier.weight(1f),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                ThemeToggleButton(isDarkTheme, onToggleTheme)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                OwnerBlock()
                ContinueReadingSection(state, imageLoader, onAction)
                DirectoryDivider()
                ProfileDirectoryRow(
                    icon = AppIcons.Bookmark,
                    title = ProfileShelf.FAVORITES.label,
                    count = state.favorites.size,
                ) { onAction(ProfileUiAction.OpenFavorites) }
                ProfileDirectoryRow(
                    icon = AppIcons.Schedule,
                    title = ProfileShelf.WATCH_LATER.label,
                    count = state.watchLater.size,
                ) { onAction(ProfileUiAction.OpenWatchLater) }
                ProfileDirectoryRow(
                    icon = AppIcons.History,
                    title = ProfileShelf.HISTORY.label,
                    count = state.history.size,
                ) { onAction(ProfileUiAction.OpenHistory) }
                DirectoryDivider()
                Spacer(Modifier.height(8.dp))
                ProfileDirectoryRow(
                    icon = AppIcons.Download,
                    title = "下载中心",
                    count = downloadCount,
                ) { onAction(ProfileUiAction.OpenDownloads) }
                ProfileDirectoryRow(
                    icon = AppIcons.Settings,
                    title = "设置",
                ) { onAction(ProfileUiAction.OpenSettings) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ThemeToggleButton(isDarkTheme: Boolean, onToggleTheme: () -> Unit) {
    IconButton(onClick = onToggleTheme) {
        AppIcon(
            if (isDarkTheme) AppIcons.Sunny else AppIcons.Appearance,
            contentDescription = if (isDarkTheme) "切换到浅色主题" else "切换到深色主题",
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun OwnerBlock() {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(
            Modifier.size(70.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                AppIcons.Person,
                filled = true,
                contentDescription = null,
                modifier = Modifier.size(42.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column {
            Text("本地用户", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("内容保存在此设备", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DirectoryDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
}

@Composable
private fun ProfileDirectoryRow(
    icon: AppIcons,
    title: String,
    count: Int? = null,
    selected: Boolean = false,
    trailingChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 65.dp)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(19.dp),
    ) {
        AppIcon(
            icon,
            contentDescription = null,
            filled = selected,
            modifier = Modifier.size(24.dp),
            tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        )
        Text(
            title,
            Modifier.weight(1f),
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
        )
        if (count != null) {
            Text(
                count.toString(),
                fontSize = 14.sp,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
        }
        if (trailingChevron) {
            AppIcon(AppIcons.ChevronRight, contentDescription = null, modifier = Modifier.size(20.dp), tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContinueReadingSection(
    state: ProfileUiState,
    imageLoader: ArticleImageLoader,
    onAction: (ProfileUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(8.dp))
    HorizontalDivider(color = colors.outlineVariant)
    Row(
        Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("继续阅读", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onAction(ProfileUiAction.OpenHistory) }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("全部", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.primary)
            AppIcon(AppIcons.ChevronRight, null, Modifier.size(18.dp), colors.primary)
        }
    }
    if (state.history.isEmpty()) {
        Text(
            "还没有阅读记录",
            Modifier.padding(vertical = 20.dp),
            fontSize = 15.sp,
            color = colors.onSurfaceVariant,
        )
    } else {
        state.history.take(3).forEachIndexed { index, post ->
            LibraryPostRow(
                post = post,
                imageLoader = imageLoader,
                timeMillis = post.lastOpenedAt?.toEpochMilliseconds(),
                wide = false,
                onClick = { onAction(ProfileUiAction.OpenPost(post)) },
            )
            if (index < state.history.take(3).lastIndex) {
                HorizontalDivider(color = colors.outlineVariant)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 右侧内容：我的收藏 / 稍后看 / 浏览历史（宽屏就地）
// ---------------------------------------------------------------------------

@Composable
private fun ProfileShelfPane(
    state: ProfileUiState,
    shelf: ProfileShelf,
    imageLoader: ArticleImageLoader,
    onAction: (ProfileUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = when (shelf) {
        ProfileShelf.FAVORITES -> state.favorites
        ProfileShelf.WATCH_LATER -> state.watchLater
        ProfileShelf.HISTORY -> state.history
    }
    var searching by rememberSaveable(shelf) { mutableStateOf(false) }
    var query by rememberSaveable(shelf) { mutableStateOf("") }
    val filtered = items.filter { post -> libraryFilterMatches(post, query) }

    BoxWithConstraints(modifier) {
        // Measure the right pane itself: narrow split panes must not force the wide row's 189dp cover.
        val rowWide = maxWidth >= 560.dp
        val sidePad = if (rowWide) 44.dp else 24.dp
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(88.dp).padding(horizontal = sidePad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    shelf.label,
                    Modifier.weight(1f),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    AppIcon(
                        AppIcons.Search,
                        contentDescription = if (searching) "关闭搜索" else "搜索",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = sidePad), color = MaterialTheme.colorScheme.outlineVariant)
            if (searching) {
                LibrarySearchField(
                    value = query,
                    onValueChange = { query = it },
                    label = "搜索${shelf.label}",
                    modifier = Modifier.padding(horizontal = sidePad, vertical = 8.dp),
                )
            }
            if (items.isNotEmpty() && filtered.isEmpty()) {
                EmptyState(
                    title = "没有找到匹配内容",
                    subtitle = "换个关键词或清除当前筛选",
                    icon = AppIcons.Search,
                    actionLabel = "清除搜索",
                    onAction = { query = "" },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (filtered.isEmpty()) {
                EmptyState(
                    title = when (shelf) {
                        ProfileShelf.FAVORITES -> "还没有收藏的帖子"
                        ProfileShelf.WATCH_LATER -> "稍后看列表为空"
                        ProfileShelf.HISTORY -> "暂无浏览记录"
                    },
                    subtitle = when (shelf) {
                        ProfileShelf.FAVORITES -> "阅读帖子时点击「收藏」即可加入这里"
                        ProfileShelf.WATCH_LATER -> "想待会再细读的帖子可以先加入「稍后看」"
                        ProfileShelf.HISTORY -> "阅读过的帖子会保存在本地历史中"
                    },
                    icon = when (shelf) {
                        ProfileShelf.FAVORITES -> AppIcons.Bookmark
                        ProfileShelf.WATCH_LATER -> AppIcons.Schedule
                        ProfileShelf.HISTORY -> AppIcons.History
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (shelf == ProfileShelf.HISTORY) {
                val grouped = groupHistoryByDay(filtered, Clock.System.now().toEpochMilliseconds())
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = sidePad)) {
                    grouped.forEach { (label, groupItems) ->
                        item(key = "head-$label") {
                            Text(
                                label,
                                modifier = Modifier.padding(top = 26.dp, bottom = 8.dp),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        items(groupItems, key = { it.postId }) { post ->
                            LibraryPostRow(
                                post = post,
                                imageLoader = imageLoader,
                                timeMillis = post.lastOpenedAt?.toEpochMilliseconds(),
                                wide = rowWide,
                                onClick = { onAction(ProfileUiAction.OpenPost(post)) },
                            )
                        }
                    }
                    item { Spacer(Modifier.height(32.dp)) }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = sidePad)) {
                    items(filtered, key = { it.postId }) { post ->
                        LibraryPostRow(
                            post = post,
                            imageLoader = imageLoader,
                            timeMillis = when (shelf) {
                                ProfileShelf.FAVORITES -> post.favoriteAt?.toEpochMilliseconds()
                                else -> post.watchLaterAt?.toEpochMilliseconds()
                            },
                            wide = rowWide,
                            onClick = { onAction(ProfileUiAction.OpenPost(post)) },
                        )
                    }
                    item { Spacer(Modifier.height(32.dp)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 手机：一屏到底的「我的」
// ---------------------------------------------------------------------------

@Composable
private fun ProfileCompactScreen(
    state: ProfileUiState,
    downloadCount: Int,
    imageLoader: ArticleImageLoader,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onAction: (ProfileUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ProfileDirectory(
            state = state,
            downloadCount = downloadCount,
            imageLoader = imageLoader,
            wide = false,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onAction = onAction,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun LibrarySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Previews/headless scenes may not expose an active focus owner.
        }
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().focusRequester(focusRequester),
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        placeholder = { Text(label, fontSize = 15.sp) },
        leadingIcon = { AppIcon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    AppIcon(AppIcons.Close, contentDescription = "清除搜索", modifier = Modifier.size(20.dp))
                }
            }
        } else {
            null
        },
    )
}

internal fun libraryFilterMatches(post: LibraryPost, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return post.title.contains(q, ignoreCase = true) ||
        post.author.orEmpty().contains(q, ignoreCase = true) ||
        post.categories.any { it.contains(q, ignoreCase = true) }
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

private fun floorDivLong(a: Long, b: Long): Long {
    val q = a / b
    return if (a % b != 0L && (a < 0L) != (b < 0L)) q - 1L else q
}

/** Converts days since 1970-01-01 to (year, month, day) using proleptic Gregorian arithmetic. */
internal fun epochDayToCivil(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719468L
    val era = floorDivLong(z, 146097L)
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = doy - (153L * mp + 2L) / 5L + 1L
    val m = if (mp < 10L) mp + 3L else mp - 9L
    val year = y + (if (m <= 2L) 1L else 0L)
    return Triple(year.toInt(), m.toInt(), d.toInt())
}

/** Groups history by local calendar day labels (today / yesterday / day-before / M月d日) using local UTC offset. */
internal fun groupHistoryByDay(
    items: List<LibraryPost>,
    nowMillis: Long,
    offsetMillis: Int = localZoneOffsetMillis(nowMillis),
): List<Pair<String, List<LibraryPost>>> {
    val offset = offsetMillis.toLong()
    val today = floorDivLong(nowMillis + offset, DAY_MILLIS)
    val grouped = LinkedHashMap<String, MutableList<LibraryPost>>()
    items.forEach { post ->
        val time = post.lastOpenedAt?.toEpochMilliseconds() ?: return@forEach
        val day = floorDivLong(time + offset, DAY_MILLIS)
        val (_, month, dayOfMonth) = epochDayToCivil(day)
        val label = when (today - day) {
            0L -> "今天"
            1L -> "昨天"
            2L -> "前天"
            else -> "${month}月${dayOfMonth}日"
        }
        grouped.getOrPut(label) { mutableListOf() }.add(post)
    }
    return grouped.map { it.key to it.value }
}
