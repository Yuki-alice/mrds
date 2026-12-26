package com.app.mrds.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.FeedCardMode
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.DetailSplitMode
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.feature.detail.navigation.DetailNavSerializers
import com.app.mrds.feature.detail.navigation.DownloadedMediaRoute
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.detail.presentation.DetailRoute
import com.app.mrds.feature.detail.presentation.DownloadedMediaViewerRoute
import com.app.mrds.feature.download.navigation.DownloadNavSerializers
import com.app.mrds.feature.download.navigation.DownloadRoute as DownloadDestRoute
import com.app.mrds.feature.download.presentation.DownloadRoute
import com.app.mrds.feature.feed.navigation.FeedNavSerializers
import com.app.mrds.feature.feed.navigation.FeedRoute as FeedDestRoute
import com.app.mrds.feature.feed.navigation.TopicKind
import com.app.mrds.feature.feed.navigation.TopicListRoute
import com.app.mrds.feature.feed.presentation.FeedRoute
import com.app.mrds.feature.profile.navigation.FavoritesRoute
import com.app.mrds.feature.profile.navigation.HistoryRoute
import com.app.mrds.feature.profile.navigation.ProfileNavSerializers
import com.app.mrds.feature.profile.navigation.ProfileRoute as ProfileDestRoute
import com.app.mrds.feature.profile.navigation.WatchLaterRoute
import com.app.mrds.feature.profile.presentation.FavoritesRoute as FavoritesScreenRoute
import com.app.mrds.feature.profile.presentation.HistoryRoute as HistoryScreenRoute
import com.app.mrds.feature.profile.presentation.ProfileRoute
import com.app.mrds.feature.profile.presentation.WatchLaterRoute as WatchLaterScreenRoute
import com.app.mrds.feature.search.navigation.SearchNavSerializers
import com.app.mrds.feature.search.navigation.SearchRoute
import com.app.mrds.feature.search.presentation.SearchRoute as SearchScreenRoute
import com.app.mrds.feature.search.presentation.TopicListRoute as TopicListScreenRoute
import com.app.mrds.feature.settings.navigation.SettingsNavSerializers
import com.app.mrds.feature.settings.navigation.SettingsRoute
import com.app.mrds.feature.settings.navigation.SettingsSection
import com.app.mrds.feature.settings.presentation.SettingsRoute as SettingsScreenRoute
import kotlinx.serialization.modules.SerializersModule
import okio.ByteString.Companion.encodeUtf8
import org.koin.compose.koinInject

internal val AppNavSerializers = SerializersModule {
    include(FeedNavSerializers)
    include(SearchNavSerializers)
    include(DetailNavSerializers)
    include(DownloadNavSerializers)
    include(ProfileNavSerializers)
    include(SettingsNavSerializers)
}

private val NavSavedStateConfig = SavedStateConfiguration {
    serializersModule = AppNavSerializers
}

/** App-wide shortcut intents dispatched from the root navigation focus chain. */
internal enum class GlobalShortcutAction {
    OpenSearch,
    SelectFeed,
    SelectDownload,
    SelectProfile,
    NavigateBack,
}

/**
 * App-wide shortcuts bound to `Modifier.onPreviewKeyEvent` on the root navigation container.
 * Only modifier combinations are consumed so plain letters, Enter, Space and arrows remain
 * available to focused text fields and controls. Escape is intentionally NOT mapped here:
 * per desktop keyboard guidance Escape dismisses temporary UI, never general page Back.
 * Alt+Left maps to browser/desktop back within the active back stack.
 *
 * CMP 1.13 desktop does not expose a common `onProvideKeyboardShortcuts` modifier in `ui`,
 * so system keyboard-shortcut-helper entries are not published from commonMain.
 */
internal fun globalShortcutAction(
    key: Key,
    ctrl: Boolean,
    meta: Boolean,
    alt: Boolean,
    shift: Boolean,
): GlobalShortcutAction? {
    val command = (ctrl || meta) && !alt
    return when {
        command && !shift && (key == Key.K || key == Key.F) -> GlobalShortcutAction.OpenSearch
        command && !shift && key == Key.One -> GlobalShortcutAction.SelectFeed
        command && !shift && key == Key.Two -> GlobalShortcutAction.SelectDownload
        command && !shift && key == Key.Three -> GlobalShortcutAction.SelectProfile
        alt && !ctrl && !meta && key == Key.DirectionLeft -> GlobalShortcutAction.NavigateBack
        else -> null
    }
}

@Composable
internal fun AppNavigation(
    floatingNavBar: Boolean = false,
    feedCardMode: FeedCardMode = FeedCardMode.COMPACT,
    downloadRepository: DownloadRepository = koinInject(),
) {
    val windowLayout = rememberWindowLayout()
    val feedBackStack = rememberNavBackStack(NavSavedStateConfig, FeedDestRoute)
    val downloadBackStack = rememberNavBackStack(NavSavedStateConfig, DownloadDestRoute)
    val profileBackStack = rememberNavBackStack(NavSavedStateConfig, ProfileDestRoute)

    var selectedTab by rememberSaveable { mutableStateOf(TopDestination.FEED) }
    var detailImmersiveFullscreen by rememberSaveable { mutableStateOf(false) }
    // 宽屏分栏阅读打开评论时：收起左侧列表（不是整页沉浸），正文让位给 438dp 讨论栏，导航轨仍保留。
    var detailCommentsOpen by rememberSaveable { mutableStateOf(false) }
    val commentsBackBridge = remember { CommentsBackBridge() }
    var downloadDetailOpen by rememberSaveable { mutableStateOf(false) }

    val tasks by remember(downloadRepository) { downloadRepository.getTasksStream() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeDownloadCount = remember(tasks) {
        // Badge surfaces transfers in flight only; paused and failed tasks are visible in Download Center.
        tasks.count { task ->
            task.parentTaskId == null &&
                (task.state == DownloadState.QUEUED || task.state == DownloadState.RUNNING)
        }
    }

    val stacks = mapOf(
        TopDestination.FEED to feedBackStack,
        TopDestination.DOWNLOAD to downloadBackStack,
        TopDestination.PROFILE to profileBackStack,
    )
    val activeBackStack = stacks.getValue(selectedTab)
    val top = activeBackStack.last()
    val splitMode = windowLayout.splitFor(feedCardMode)
    // 根为首页的文章链与首页组成分栏；搜索、话题或下载来源的详情返回各自原结果页。
    val split = shouldShowFeedDetailSplit(
        tab = selectedTab,
        backStack = activeBackStack,
        splitMode = splitMode,
        immersiveFullscreen = detailImmersiveFullscreen,
        commentsOpen = detailCommentsOpen,
    )
    val decorated = stacks.mapValues { (tab, stack) ->
        val provider = appEntryProvider(
            backStack = stack,
            windowLayout = windowLayout,
            split = split && tab == TopDestination.FEED,
            onOpenSearch = { stack.add(SearchRoute()) },
            onOpenDetail = { postId, title, coverUrl ->
                val route = PostDetailRoute(postId, title, coverUrl)
                detailCommentsOpen = false
                openSelectedDetail(stack, route, splitPreview = split && tab == TopDestination.FEED)
            },
            onOpenLinkedDetail = { postId ->
                if (pushLinkedDetail(stack, PostDetailRoute(postId, "", null))) {
                    detailCommentsOpen = false
                }
            },
            onOpenDownloads = {
                detailImmersiveFullscreen = false
                detailCommentsOpen = false
                selectedTab = TopDestination.DOWNLOAD
            },
            onOpenFavorites = { profileBackStack.add(FavoritesRoute) },
            onOpenWatchLater = { profileBackStack.add(WatchLaterRoute) },
            onOpenHistory = { profileBackStack.add(HistoryRoute) },
            onOpenSettings = { profileBackStack.add(SettingsRoute()) },
            onOpenDownloadsFromSettings = {
                detailImmersiveFullscreen = false
                selectedTab = TopDestination.DOWNLOAD
            },
            onOpenTopic = { kind, slug, title ->
                detailImmersiveFullscreen = false
                detailCommentsOpen = false
                stack.add(TopicListRoute(kind, slug, title))
            },
            onFullscreenChanged = { detailImmersiveFullscreen = it },
            onRegisterCommentsBackHandler = { commentsBackBridge.callbacks = it },
            onCommentsOpenChanged = { detailCommentsOpen = it },
            onOpenDownloadSettings = {
                detailImmersiveFullscreen = false
                selectedTab = TopDestination.PROFILE
                profileBackStack.add(SettingsRoute(initialSection = SettingsSection.DOWNLOAD))
            },
            onOpenStorage = {
                detailImmersiveFullscreen = false
                selectedTab = TopDestination.PROFILE
                profileBackStack.add(SettingsRoute(initialSection = SettingsSection.STORAGE))
            },
            onDownloadDetailChanged = { downloadDetailOpen = it },
        )
        rememberTabEntries(tab, stack, provider)
    }
    val entries = decorated.getValue(selectedTab)
    val strategies = remember(split, splitMode, entries.last().contentKey) {
        if (split) {
            listOf(
                FeedDetailStrategy(
                    detailKey = entries.last().contentKey,
                    mode = splitMode,
                ),
            )
        } else {
            emptyList()
        }
    }

    fun selectTopDestination(destination: TopDestination) {
        detailImmersiveFullscreen = false
        detailCommentsOpen = false
        if (destination != TopDestination.DOWNLOAD) downloadDetailOpen = false
        if (selectedTab == destination) {
            while (activeBackStack.size > 1) popSafely(activeBackStack)
        } else {
            selectedTab = destination
        }
    }

    /** Unified transient/back priority shared by Alt+Left and NavDisplay back. */
    fun requestDetailBack(): Boolean {
        val commentsCallbacks = commentsBackBridge.callbacks
        val commentsOpen = commentsCallbacks?.isCommentsOpen?.invoke() == true
        return when (resolveDetailBackStep(commentsOpen, detailImmersiveFullscreen, activeBackStack.size)) {
            DetailBackStep.CLOSE_COMMENTS -> {
                commentsCallbacks?.closeComments?.invoke()
                true
            }
            DetailBackStep.EXIT_IMMERSIVE -> {
                detailImmersiveFullscreen = false
                detailCommentsOpen = false
                true
            }
            DetailBackStep.POP_BACK_STACK -> {
                detailCommentsOpen = false
                popSafely(activeBackStack)
                true
            }
            DetailBackStep.IGNORE -> false
        }
    }

    AdaptiveNavShell(
        layout = windowLayout,
        currentDestination = selectedTab,
        // 宽屏的导航轨在所有非沉浸页都保留（含嵌入的二级页）；手机只有根目的地显示底部导航。
        showPrimaryNavigation = !detailImmersiveFullscreen && top !is DownloadedMediaRoute &&
            !(windowLayout.isCompactWidth && selectedTab == TopDestination.DOWNLOAD && downloadDetailOpen) &&
            (windowLayout.showNavigationRail || activeBackStack.size == 1),
        floatingNavBar = floatingNavBar,
        downloadBadgeCount = activeDownloadCount,
        onSelectDestination = ::selectTopDestination,
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Escape only dismisses temporary UI; never general page Back.
                    if (event.key == Key.Escape && !event.isCtrlPressed && !event.isMetaPressed && !event.isAltPressed && !event.isShiftPressed) {
                        val commentsCallbacks = commentsBackBridge.callbacks
                        if (commentsCallbacks != null && commentsCallbacks.isCommentsOpen()) {
                            commentsCallbacks.closeComments()
                            return@onPreviewKeyEvent true
                        }
                        return@onPreviewKeyEvent false
                    }
                    when (
                        globalShortcutAction(
                            key = event.key,
                            ctrl = event.isCtrlPressed,
                            meta = event.isMetaPressed,
                            alt = event.isAltPressed,
                            shift = event.isShiftPressed,
                        )
                    ) {
                        null -> false
                        GlobalShortcutAction.OpenSearch -> {
                            if (activeBackStack.lastOrNull() !is SearchRoute) {
                                detailImmersiveFullscreen = false
                                activeBackStack.add(SearchRoute())
                            }
                            true
                        }
                        GlobalShortcutAction.SelectFeed -> {
                            selectTopDestination(TopDestination.FEED)
                            true
                        }
                        GlobalShortcutAction.SelectDownload -> {
                            selectTopDestination(TopDestination.DOWNLOAD)
                            true
                        }
                        GlobalShortcutAction.SelectProfile -> {
                            selectTopDestination(TopDestination.PROFILE)
                            true
                        }
                        GlobalShortcutAction.NavigateBack -> requestDetailBack()
                    }
                },
        ) {
            NavDisplay(
                modifier = Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
                entries = entries,
                sceneStrategies = strategies,
                onBack = { requestDetailBack() },
            )
        }
    }
}

private class CommentsBackBridge {
    var callbacks: DetailCommentsBackCallbacks? = null
}

/** Owned above all responsive chrome branches. Only removing an actual key clears its store. */
@Composable
internal fun rememberTabEntries(
    tab: TopDestination,
    stack: List<NavKey>,
    provider: (NavKey) -> NavEntry<NavKey>,
): List<NavEntry<NavKey>> {
    val latestProvider by rememberUpdatedState(provider)
    val entries = remember(tab, stack.toList()) {
        stack.mapIndexed { index, key ->
            val identity = when (key) {
                is PostDetailRoute -> "detail-" + key.postId
                else -> key.toString().encodeUtf8().sha256().hex()
            }
            NavEntry<NavKey>(key, contentKey = "$tab/$index/$identity") {
                latestProvider(it).Content()
            }
        }
    }
    return rememberDecoratedNavEntries(
        entries = entries,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
    )
}

internal class FeedDetailStrategy(
    private val detailKey: Any,
    private val mode: DetailSplitMode = DetailSplitMode.DUO,
) : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? {
        if (entries.size < 2 || entries.last().contentKey != detailKey) return null
        val feed = entries.first()
        val detail = entries.last()
        val previous = entries.dropLast(1)
        return object : Scene<NavKey> {
            override val key = detailKey
            override val entries = listOf(feed, detail)
            override val previousEntries = previous
            override val content: @Composable () -> Unit = {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(mode.paneWidthDp.dp).fillMaxHeight()) { feed.Content() }
                    Box(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) { detail.Content() }
                }
            }
        }
    }
}

private fun appEntryProvider(
    split: Boolean,
    backStack: NavBackStack<NavKey>,
    windowLayout: WindowLayout,
    onOpenSearch: () -> Unit,
    onOpenDetail: (postId: String, title: String, coverUrl: String?) -> Unit,
    onOpenLinkedDetail: (postId: String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDownloadsFromSettings: () -> Unit = {},
    onOpenFavorites: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onRegisterCommentsBackHandler: (DetailCommentsBackCallbacks?) -> Unit = {},
    onCommentsOpenChanged: (Boolean) -> Unit = {},
    onOpenDownloadSettings: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
    onDownloadDetailChanged: (Boolean) -> Unit = {},
): (NavKey) -> NavEntry<NavKey> = entryProvider {
    entry<FeedDestRoute> {
        FeedRoute(
            windowLayout = windowLayout,
            hasSideDetailOpen = split,
            selectedPostId = if (split) (backStack.lastOrNull() as? PostDetailRoute)?.postId else null,
            onNavigateToSearch = onOpenSearch,
            onNavigateToDetail = onOpenDetail,
            onNavigateToDownloads = onOpenDownloads,
        )
    }
    entry<TopicListRoute> { key ->
        TopicListScreenRoute(
            kind = key.kind,
            slug = key.slug,
            title = key.title,
            onBack = { popSafely(backStack) },
            onOpenPost = onOpenDetail,
            onOpenSearch = onOpenSearch,
        )
    }
    entry<SearchRoute> { key ->
        SearchScreenRoute(
            initialQuery = key.initialQuery,
            onBack = { popSafely(backStack) },
            onOpenPost = onOpenDetail,
        )
    }
    entry<PostDetailRoute> { key ->
        DetailRoute(
            postId = key.postId,
            initialTitle = key.initialTitle,
            initialCoverUrl = key.initialCoverUrl,
            openCommentsInitially = key.openComments,
            windowLayout = windowLayout,
            onBack = {
                onFullscreenChanged(false)
                popSafely(backStack)
            },
            onFullscreenChanged = onFullscreenChanged,
            onRegisterCommentsBackHandler = onRegisterCommentsBackHandler,
            onCommentsOpenChanged = onCommentsOpenChanged,
            onOpenTopic = onOpenTopic,
            onOpenPost = onOpenLinkedDetail,
        )
    }
    entry<DownloadDestRoute> {
        DownloadRoute(
            windowLayout = windowLayout,
            onOpenPost = { postId, title -> onOpenDetail(postId, title, null) },
            onOpenMedia = { postId, mediaId, isVideo ->
                backStack.add(DownloadedMediaRoute(postId, mediaId, isVideo))
            },
            onOpenDownloadSettings = onOpenDownloadSettings,
            onOpenStorage = onOpenStorage,
            onDetailVisibilityChanged = onDownloadDetailChanged,
        )
    }
    entry<DownloadedMediaRoute> { key ->
        DownloadedMediaViewerRoute(
            postId = key.postId,
            mediaId = key.mediaId,
            isVideo = key.isVideo,
            onBack = { popSafely(backStack) },
        )
    }
    entry<ProfileDestRoute> {
        ProfileRoute(
            windowLayout = windowLayout,
            onOpenFavorites = onOpenFavorites,
            onOpenWatchLater = onOpenWatchLater,
            onOpenHistory = onOpenHistory,
            onOpenSettings = onOpenSettings,
            onOpenPost = onOpenDetail,
            onOpenDownloads = onOpenDownloads,
        )
    }
    entry<FavoritesRoute> {
        FavoritesScreenRoute(
            onBack = { popSafely(backStack) },
            onOpenPost = onOpenDetail,
        )
    }
    entry<WatchLaterRoute> {
        WatchLaterScreenRoute(
            onBack = { popSafely(backStack) },
            onOpenPost = onOpenDetail,
        )
    }
    entry<HistoryRoute> {
        HistoryScreenRoute(
            onBack = { popSafely(backStack) },
            onOpenPost = onOpenDetail,
        )
    }
    entry<SettingsRoute> { key ->
        SettingsScreenRoute(
            windowLayout = windowLayout,
            initialSection = key.initialSection,
            onBack = { popSafely(backStack) },
            onOpenDownloads = onOpenDownloadsFromSettings,
        )
    }
}

private fun popSafely(backStack: NavBackStack<NavKey>) {
    if (backStack.size > 1) {
        backStack.removeAt(backStack.lastIndex)
    }
}
