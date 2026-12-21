package com.app.mrds.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.app.mrds.core.ui.adaptive.AdaptiveNavShell
import com.app.mrds.core.ui.adaptive.TopDestination
import com.app.mrds.core.ui.adaptive.WindowLayout
import com.app.mrds.core.ui.adaptive.rememberWindowLayout
import com.app.mrds.core.ui.theme.ThemeExtras
import com.app.mrds.feature.detail.navigation.DetailNavSerializers
import com.app.mrds.feature.detail.navigation.DownloadedMediaRoute
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.detail.presentation.DetailRoute
import com.app.mrds.feature.detail.presentation.DownloadedMediaViewerRoute
import com.app.mrds.feature.download.navigation.DownloadNavSerializers
import com.app.mrds.feature.download.presentation.DownloadRoute
import com.app.mrds.feature.feed.navigation.FeedNavSerializers
import com.app.mrds.feature.feed.navigation.TopicKind
import com.app.mrds.feature.feed.navigation.TopicListRoute
import com.app.mrds.feature.feed.presentation.FeedRoute
import com.app.mrds.feature.profile.navigation.FavoritesRoute
import com.app.mrds.feature.profile.navigation.HistoryRoute
import com.app.mrds.feature.profile.navigation.ProfileNavSerializers
import com.app.mrds.feature.profile.navigation.WatchLaterRoute
import com.app.mrds.feature.profile.presentation.ProfileRoute
import com.app.mrds.feature.search.navigation.SearchNavSerializers
import com.app.mrds.feature.search.navigation.SearchRoute
import com.app.mrds.feature.settings.navigation.SettingsNavSerializers
import com.app.mrds.feature.settings.navigation.SettingsRoute
import kotlinx.serialization.modules.SerializersModule
import okio.ByteString.Companion.encodeUtf8
import org.koin.compose.koinInject
import com.app.mrds.feature.download.navigation.DownloadRoute as DownloadDestRoute
import com.app.mrds.feature.feed.navigation.FeedRoute as FeedDestRoute
import com.app.mrds.feature.profile.navigation.ProfileRoute as ProfileDestRoute
import com.app.mrds.feature.profile.presentation.FavoritesRoute as FavoritesScreenRoute
import com.app.mrds.feature.profile.presentation.HistoryRoute as HistoryScreenRoute
import com.app.mrds.feature.profile.presentation.WatchLaterRoute as WatchLaterScreenRoute
import com.app.mrds.feature.search.presentation.SearchRoute as SearchScreenRoute
import com.app.mrds.feature.search.presentation.TopicListRoute as TopicListScreenRoute
import com.app.mrds.feature.settings.presentation.SettingsRoute as SettingsScreenRoute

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

@Composable
internal fun AppNavigation(
    floatingNavBar: Boolean = false,
    downloadRepository: DownloadRepository = koinInject(),
) {
    val windowLayout = rememberWindowLayout()
    val feedBackStack = rememberNavBackStack(NavSavedStateConfig, FeedDestRoute)
    val downloadBackStack = rememberNavBackStack(NavSavedStateConfig, DownloadDestRoute)
    val profileBackStack = rememberNavBackStack(NavSavedStateConfig, ProfileDestRoute)

    var selectedTab by rememberSaveable { mutableStateOf(TopDestination.FEED) }
    var detailImmersiveFullscreen by rememberSaveable { mutableStateOf(false) }

    val tasks by remember(downloadRepository) { downloadRepository.getTasksStream() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeDownloadCount = remember(tasks) {
        tasks.count { task ->
            task.parentTaskId == null &&
                (task.state == DownloadState.QUEUED || task.state == DownloadState.RUNNING || task.state == DownloadState.PAUSED)
        }
    }

    val stacks = mapOf(
        TopDestination.FEED to feedBackStack,
        TopDestination.DOWNLOAD to downloadBackStack,
        TopDestination.PROFILE to profileBackStack,
    )
    val activeBackStack = stacks.getValue(selectedTab)
    val top = activeBackStack.last()
    val split = selectedTab == TopDestination.FEED && windowLayout.supportsTwoPaneDetail &&
        top is PostDetailRoute && !detailImmersiveFullscreen
    val decorated = stacks.mapValues { (tab, stack) ->
        val provider = appEntryProvider(
            backStack = stack,
            windowLayout = windowLayout,
            split = split && tab == TopDestination.FEED,
            onOpenSearch = { stack.add(SearchRoute()) },
            onOpenDetail = { postId, title, coverUrl ->
                val route = PostDetailRoute(postId, title, coverUrl)
                if (split && tab == TopDestination.FEED) replaceOrPushDetail(stack, route)
                else stack.add(route)
            },
            onOpenDownloads = {
                detailImmersiveFullscreen = false
                selectedTab = TopDestination.DOWNLOAD
            },
            onOpenFavorites = { profileBackStack.add(FavoritesRoute) },
            onOpenWatchLater = { profileBackStack.add(WatchLaterRoute) },
            onOpenHistory = { profileBackStack.add(HistoryRoute) },
            onOpenSettings = { profileBackStack.add(SettingsRoute()) },
            onOpenTopic = { kind, slug, title ->
                detailImmersiveFullscreen = false
                stack.add(TopicListRoute(kind, slug, title))
            },
            onFullscreenChanged = { detailImmersiveFullscreen = it },
        )
        rememberTabEntries(tab, stack, provider)
    }
    val entries = decorated.getValue(selectedTab)
    val strategies = remember(split, entries.last().contentKey) {
        if (split) listOf(FeedDetailStrategy(entries.last().contentKey)) else emptyList()
    }

    AdaptiveNavShell(
        layout = windowLayout,
        currentDestination = selectedTab,
        showPrimaryNavigation = !detailImmersiveFullscreen && (activeBackStack.size == 1 || split),
        floatingNavBar = floatingNavBar,
        downloadBadgeCount = activeDownloadCount,
        onSelectDestination = { destination ->
            detailImmersiveFullscreen = false
            if (selectedTab == destination) {
                while (activeBackStack.size > 1) popSafely(activeBackStack)
            } else {
                selectedTab = destination
            }
        },
    ) { contentPadding ->
        NavDisplay(
            modifier = Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding()),
            entries = entries,
            sceneStrategies = strategies,
            onBack = {
                detailImmersiveFullscreen = false
                popSafely(activeBackStack)
            },
        )
    }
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

internal class FeedDetailStrategy(private val detailKey: Any) : SceneStrategy<NavKey> {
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
                    Box(Modifier.width(380.dp).fillMaxHeight()) { feed.Content() }
                    VerticalDivider(color = ThemeExtras.semantic.hairlineDivider, thickness = 0.5.dp)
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
    onOpenDownloads: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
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
            onOpenTopic = onOpenTopic,
        )
    }
    entry<DownloadDestRoute> {
        DownloadRoute(
            onOpenPost = { postId, title -> onOpenDetail(postId, title, null) },
            onOpenMedia = { postId, mediaId, isVideo ->
                backStack.add(DownloadedMediaRoute(postId, mediaId, isVideo))
            },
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
            onOpenFavorites = onOpenFavorites,
            onOpenWatchLater = onOpenWatchLater,
            onOpenHistory = onOpenHistory,
            onOpenSettings = onOpenSettings,
            onOpenPost = onOpenDetail,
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
        )
    }
}

private fun popSafely(backStack: NavBackStack<NavKey>) {
    if (backStack.size > 1) {
        backStack.removeAt(backStack.lastIndex)
    }
}

private fun replaceOrPushDetail(
    backStack: NavBackStack<NavKey>,
    route: PostDetailRoute,
) {
    val top = backStack.lastOrNull()
    if (top is PostDetailRoute) {
        backStack[backStack.lastIndex] = route
    } else {
        backStack.add(route)
    }
}
