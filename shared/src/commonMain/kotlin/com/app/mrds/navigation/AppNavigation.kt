package com.app.mrds.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.ui.adaptive.MrdsAdaptiveNavShell
import com.app.mrds.core.ui.adaptive.MrdsTopDestination
import com.app.mrds.core.ui.adaptive.MrdsWindowLayout
import com.app.mrds.core.ui.adaptive.rememberMrdsWindowLayout
import com.app.mrds.core.ui.theme.MrdsThemeExtras
import com.app.mrds.feature.detail.navigation.DetailNavSerializers
import com.app.mrds.feature.detail.navigation.PostDetailRoute
import com.app.mrds.feature.detail.presentation.DetailRoute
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
import com.app.mrds.feature.settings.presentation.SettingsRoute as SettingsScreenRoute
import kotlinx.serialization.modules.SerializersModule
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

@Composable
internal fun AppNavigation(
    floatingNavBar: Boolean = false,
    downloadRepository: DownloadRepository = koinInject(),
) {
    val windowLayout = rememberMrdsWindowLayout()
    val feedBackStack = rememberNavBackStack(NavSavedStateConfig, FeedDestRoute)
    val downloadBackStack = rememberNavBackStack(NavSavedStateConfig, DownloadDestRoute)
    val profileBackStack = rememberNavBackStack(NavSavedStateConfig, ProfileDestRoute)

    var selectedTab by rememberSaveable { mutableStateOf(MrdsTopDestination.FEED) }
    var detailImmersiveFullscreen by remember { mutableStateOf(false) }

    val tasks by downloadRepository.getTasksStream().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeDownloadCount = remember(tasks) {
        tasks.count { task ->
            task.parentTaskId == null &&
                (task.state == DownloadState.QUEUED || task.state == DownloadState.RUNNING || task.state == DownloadState.PAUSED)
        }
    }

    val activeBackStack = when (selectedTab) {
        MrdsTopDestination.FEED -> feedBackStack
        MrdsTopDestination.DOWNLOAD -> downloadBackStack
        MrdsTopDestination.PROFILE -> profileBackStack
    }
    val activeTopKey = activeBackStack.lastOrNull()

    // On Expanded+ widths on the Feed tab, an open PostDetailRoute sits in a two-pane List-Detail split
    // alongside the Feed list unless toggled into fullscreen immersive mode.
    val wideSplitDetailRoute = remember(selectedTab, activeTopKey, windowLayout, detailImmersiveFullscreen) {
        if (selectedTab == MrdsTopDestination.FEED &&
            windowLayout.supportsTwoPaneDetail &&
            !detailImmersiveFullscreen &&
            activeTopKey is PostDetailRoute
        ) {
            activeTopKey
        } else {
            null
        }
    }

    val isTopRoot = activeTopKey == FeedDestRoute ||
        activeTopKey == DownloadDestRoute ||
        activeTopKey == ProfileDestRoute
    val showPrimaryNavigation = !detailImmersiveFullscreen && (isTopRoot || wideSplitDetailRoute != null)

    MrdsAdaptiveNavShell(
        layout = windowLayout,
        currentDestination = selectedTab,
        showPrimaryNavigation = showPrimaryNavigation,
        floatingNavBar = floatingNavBar,
        downloadBadgeCount = activeDownloadCount,
        onSelectDestination = { destination ->
            detailImmersiveFullscreen = false
            if (selectedTab == destination) {
                while (activeBackStack.size > 1) {
                    activeBackStack.removeAt(activeBackStack.lastIndex)
                }
            } else {
                selectedTab = destination
            }
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = contentPadding.calculateBottomPadding()),
        ) {
            if (wideSplitDetailRoute != null) {
                WideFeedDetailSplit(
                    windowLayout = windowLayout,
                    detailRoute = wideSplitDetailRoute,
                    onOpenSearch = { feedBackStack.add(SearchRoute()) },
                    onOpenDetail = { postId, title, coverUrl ->
                        replaceOrPushDetail(feedBackStack, PostDetailRoute(postId, title, coverUrl))
                    },
                    onOpenDownloads = { selectedTab = MrdsTopDestination.DOWNLOAD },
                    onCloseDetail = {
                        detailImmersiveFullscreen = false
                        popSafely(feedBackStack)
                    },
                    onFullscreenChanged = { detailImmersiveFullscreen = it },
                    onOpenTopic = { kind, slug, title ->
                        detailImmersiveFullscreen = false
                        feedBackStack.add(TopicListRoute(kind, slug, title))
                    },
                )
            } else {
                StackNavDisplay(
                    backStack = activeBackStack,
                    windowLayout = windowLayout,
                    onOpenSearch = { activeBackStack.add(SearchRoute()) },
                    onOpenDetail = { postId, title, coverUrl ->
                        activeBackStack.add(PostDetailRoute(postId, title, coverUrl))
                    },
                    onOpenDownloads = {
                        detailImmersiveFullscreen = false
                        selectedTab = MrdsTopDestination.DOWNLOAD
                    },
                    onOpenFavorites = { profileBackStack.add(FavoritesRoute) },
                    onOpenWatchLater = { profileBackStack.add(WatchLaterRoute) },
                    onOpenHistory = { profileBackStack.add(HistoryRoute) },
                    onOpenSettings = { profileBackStack.add(SettingsRoute()) },
                    onOpenTopic = { kind, slug, title ->
                        detailImmersiveFullscreen = false
                        activeBackStack.add(TopicListRoute(kind, slug, title))
                    },
                    onFullscreenChanged = { detailImmersiveFullscreen = it },
                )
            }
        }
    }
}

@Composable
private fun WideFeedDetailSplit(
    windowLayout: MrdsWindowLayout,
    detailRoute: PostDetailRoute,
    onOpenSearch: () -> Unit,
    onOpenDetail: (postId: String, title: String, coverUrl: String?) -> Unit,
    onOpenDownloads: () -> Unit,
    onCloseDetail: () -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        FeedRoute(
            windowLayout = windowLayout,
            hasSideDetailOpen = true,
            onNavigateToSearch = onOpenSearch,
            onNavigateToDetail = onOpenDetail,
            onNavigateToDownloads = onOpenDownloads,
            modifier = Modifier
                .width(380.dp)
                .fillMaxHeight(),
        )
        HorizontalDivider(
            modifier = Modifier
                .fillMaxHeight()
                .width(0.5.dp),
            color = MrdsThemeExtras.semantic.hairlineDivider,
        )
        DetailRoute(
            postId = detailRoute.postId,
            initialTitle = detailRoute.initialTitle,
            initialCoverUrl = detailRoute.initialCoverUrl,
            openCommentsInitially = detailRoute.openComments,
            windowLayout = windowLayout,
            onBack = onCloseDetail,
            onFullscreenChanged = onFullscreenChanged,
            onOpenTopic = onOpenTopic,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun StackNavDisplay(
    backStack: NavBackStack<NavKey>,
    windowLayout: MrdsWindowLayout,
    onOpenSearch: () -> Unit,
    onOpenDetail: (postId: String, title: String, coverUrl: String?) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTopic: (TopicKind, slug: String, title: String) -> Unit,
    onFullscreenChanged: (Boolean) -> Unit,
) {
    NavDisplay(
        backStack = backStack,
        onBack = {
            onFullscreenChanged(false)
            popSafely(backStack)
        },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<FeedDestRoute> {
                FeedRoute(
                    windowLayout = windowLayout,
                    hasSideDetailOpen = false,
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
        },
    )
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
