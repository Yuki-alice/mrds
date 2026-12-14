package com.app.mrds

import androidx.room3.Room
import coil3.PlatformContext
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.PlaybackDao
import com.app.mrds.core.database.PlaybackProgress
import com.app.mrds.core.database.PostIndexDao
import com.app.mrds.core.database.PostIndexEntry
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.NetworkDiagnosticsRepository
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.data.download.DownloadCoordinator
import com.app.mrds.di.DATABASE_NAME
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.appModule
import com.app.mrds.di.jvmPlatformModule
import com.app.mrds.feature.settings.navigation.SettingsSection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication
import org.koin.test.verify.verify
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock

class AppModuleTest {
    @Test
    fun verifiesGraphAndPersistsAcrossSessions() {
        val directory = createTempDirectory("mrds-db-test").toFile()
        val databasePath = directory.resolve(DATABASE_NAME).absolutePath
        val graph = appModule(
            databaseBuilder = DatabaseBuilder { Room.databaseBuilder<MrdsDatabase>(databasePath) },
            context = PlatformContext.INSTANCE,
            platformModule = jvmPlatformModule(directory.toPath()),
        )
        val post = PostIndexEntry(
            postId = "sample-post",
            title = "本地索引样本",
            author = null,
            category = null,
            indexedAtEpochMillis = 0,
        )

        try {
            graph.verify(
                extraTypes = listOf(
                    PlatformContext::class,
                    CoroutineScope::class,
                    Clock::class,
                    SettingsSection::class,
                    com.app.mrds.feature.feed.navigation.TopicKind::class,
                    Boolean::class,
                ),
            )
            val firstSession = koinApplication { modules(graph) }
            try {
                runBlocking {
                    firstSession.koin.get<PostIndexDao>().upsert(post)
                    val dao = firstSession.koin.get<PlaybackDao>()
                    dao.save(PlaybackProgress(post.postId, "a", 1_000, true))
                    dao.save(PlaybackProgress(post.postId, "b", 6_000, false))
                    dao.save(PlaybackProgress("other", "a", 3_000, false))
                    dao.save(PlaybackProgress(post.postId, "a", 4_000, true))

                    val lib = firstSession.koin.get<LibraryRepository>()
                    lib.toggleFavorite(
                        PostSummary("9001", "/archives/9001/", "跨会话收藏", "Author", null, null, listOf(), null, false),
                    )
                    lib.saveReadingAnchor(ReadingAnchor("9001", "block-1", 0.25f, Clock.System.now()))

                    val dl = firstSession.koin.get<DownloadRepository>()
                    dl.enqueueFullPost(
                        PostDetail(
                            id = "9001",
                            title = "纯文本归档",
                            author = "Author",
                            authorId = "1",
                            publishedAt = null,
                            publishedLabel = null,
                            categories = emptyList(),
                            tags = emptyList(),
                            blocks = listOf(PostBlock.Text("block-0", "纯文本离线可读", "p")),
                            filteredNodes = 0,
                        ),
                    )
                    firstSession.koin.get<DownloadCoordinator>().awaitIdle()
                    assertNotNull(firstSession.koin.get<ContentRepository>())
                }
            } finally {
                firstSession.close()
            }

            val reopenedSession = koinApplication { modules(graph) }
            try {
                val storedPost = runBlocking { reopenedSession.koin.get<PostIndexDao>().find(post.postId) }
                assertEquals(post, storedPost)
                runBlocking {
                    val dao = reopenedSession.koin.get<PlaybackDao>()
                    assertEquals(PlaybackProgress(post.postId, "a", 4_000, true), dao.find(post.postId, "a"))
                    dao.clear(post.postId, "a")
                    assertEquals(null, dao.find(post.postId, "a"))
                    assertEquals(PlaybackProgress(post.postId, "b", 6_000, false), dao.find(post.postId, "b"))
                    assertEquals(PlaybackProgress("other", "a", 3_000, false), dao.find("other", "a"))

                    val lib = reopenedSession.koin.get<LibraryRepository>()
                    assertTrue(lib.getFavoritesStream().first().any { it.postId == "9001" })
                    assertEquals("block-1", lib.getReadingAnchor("9001")?.blockId)

                    val dl = reopenedSession.koin.get<DownloadRepository>()
                    assertNotNull(dl.loadOfflinePost("9001"))

                    val prefs = reopenedSession.koin.get<PreferencesRepository>()
                    assertNotNull(prefs.getPreferences())
                    assertNotNull(reopenedSession.koin.get<NetworkDiagnosticsRepository>())
                }
            } finally {
                reopenedSession.close()
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}
