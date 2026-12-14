package com.app.mrds.data.download

import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.EngineDownloadResult
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.VideoArchiveFile
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.PlaybackCheckpoint
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.ReadingAnchor
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import com.app.mrds.data.library.DefaultLibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class DownloadCoordinatorTest {
    private class FakeMediaDownloadEngine(
        private val fileSystem: ArchiveFileSystem,
    ) : MediaDownloadEngine {
        val calls = CopyOnWriteArrayList<String>()
        val failingMediaIds = mutableSetOf<String>()

        override suspend fun downloadAsset(
            request: EngineDownloadRequest,
            onProgress: suspend (bytesDownloaded: Long, totalBytes: Long?) -> Unit,
        ): EngineDownloadResult {
            calls.add("${request.postId}:${request.mediaId}")
            if (request.mediaId in failingMediaIds) {
                throw IOException("Simulated failure for ${request.mediaId}")
            }
            return when (request.kind) {
                ArchiveAssetKind.IMAGE -> {
                    val data = "IMG-${request.postId}-${request.mediaId}".encodeToByteArray()
                    fileSystem.writeBytesAtomic(request.targetRelativePath, data)
                    val sha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath))
                    val size = data.size.toLong()
                    onProgress(size / 2, size)
                    onProgress(size, size)
                    EngineDownloadResult(request.targetRelativePath, null, size, sha)
                }

                ArchiveAssetKind.VIDEO_MP4 -> {
                    val data = ByteArray(256) { it.toByte() }
                    fileSystem.writeBytesAtomic(request.targetRelativePath, data)
                    val sha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath))
                    onProgress(256L, 256L)
                    EngineDownloadResult(request.targetRelativePath, null, 256L, sha)
                }

                ArchiveAssetKind.VIDEO_HLS -> {
                    val videoDir = ArchiveRelativePaths.parentOf(request.targetRelativePath)
                    val playlistText = "#EXTM3U\n#EXTINF:2.0,\n0.ts\n#EXT-X-ENDLIST\n"
                    val segBytes = ByteArray(188) { idx -> if (idx == 0) 0x47 else 0x01 }
                    fileSystem.writeTextAtomic(request.targetRelativePath, playlistText)
                    val segRel = "$videoDir/0.ts"
                    fileSystem.writeBytesAtomic(segRel, segBytes)
                    val playlistSha = requireNotNull(fileSystem.sha256Hex(request.targetRelativePath))
                    val segSha = requireNotNull(fileSystem.sha256Hex(segRel))
                    val manifestRel = requireNotNull(request.targetManifestRelativePath)
                    val manifest = VideoArchiveManifest(
                        postId = request.postId,
                        mediaId = request.mediaId,
                        downloadId = request.taskId,
                        playlist = VideoArchiveFile("index.m3u8", playlistText.encodeToByteArray().size.toLong(), playlistSha),
                        segments = listOf(VideoArchiveFile("0.ts", segBytes.size.toLong(), segSha)),
                        totalBytes = segBytes.size.toLong(),
                    )
                    fileSystem.writeTextAtomic(manifestRel, manifest.encodeToJson())
                    val total = manifest.playlist.bytes + manifest.totalBytes
                    onProgress(total, total)
                    EngineDownloadResult(
                        relativePath = request.targetRelativePath,
                        manifestPath = manifestRel,
                        bytes = total,
                        sha256 = playlistSha,
                    )
                }
            }
        }

        override suspend fun pause(taskId: String) = Unit

        override suspend fun cancel(taskId: String) = Unit

        override suspend fun verifyVideoArchive(relativeDir: String): Boolean {
            val manifestText = fileSystem.readText("$relativeDir/manifest.json") ?: return false
            val manifest = runCatching { VideoArchiveManifest.decodeFromJson(manifestText) }.getOrNull() ?: return false
            return manifest.segments.all { seg ->
                val p = "$relativeDir/${seg.path}"
                fileSystem.fileSize(p) == seg.bytes && fileSystem.sha256Hex(p) == seg.sha256
            }
        }
    }

    private val fullPost = PostDetail(
        id = "8316",
        title = "离线深度测试文章",
        author = "Tester",
        authorId = "7",
        publishedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
        publishedLabel = "2023-11-14",
        categories = emptyList(),
        tags = listOf(PostLink("现场专题", "https://mrds.com/tag/live/")),
        blocks = listOf(
            PostBlock.Text("block-0", "离线全文检索核心段落", "p"),
            PostBlock.Image("block-1", "img-0", "https://pic.tukqxb.cn/0.jpg", "首图说明"),
            PostBlock.Video(
                blockId = "block-2",
                mediaId = "vid-0",
                sources = listOf(VideoSource(VideoQuality.H264, VideoFormat.HLS, "https://hls.ohjzmm.cn/v/index.m3u8")),
            ),
        ),
        filteredNodes = 0,
    )

    private val imageOnlyPost = PostDetail(
        id = "46368",
        title = "长图归档测试",
        author = "Artist",
        authorId = "8",
        publishedAt = null,
        publishedLabel = null,
        categories = emptyList(),
        tags = listOf(PostLink("漫画", "https://mrds.com/tag/comic/")),
        blocks = listOf(
            PostBlock.Text("block-0", "高分辨率条漫", "p"),
            PostBlock.Image("block-1", "img-0", "https://pic.tukqxb.cn/tall.jpg", "条漫"),
        ),
        filteredNodes = 0,
    )

    @Test
    fun fullPostDeduplicationPartialRepairReconciliationSearchAndLibraryIndependence(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-dl-coord").toFile()
        val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(dir.resolve("dl.db").absolutePath))
        val fs = JvmArchiveFileSystem(dir.toPath().resolve("archives"))
        val engine = FakeMediaDownloadEngine(fs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fixedClock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(2_000_000L)
        }
        val coordinator = DownloadCoordinator(db.downloads(), db.offlineArchives(), engine, fs, scope, fixedClock)
        val repo = DefaultDownloadRepository(coordinator)
        val libraryRepo = DefaultLibraryRepository(db.library(), db.playback(), fixedClock)

        try {
            // Save user library entries for 8316 first to prove deleteArchive never deletes them.
            val summary = PostSummary("8316", "/archives/8316/", fullPost.title, fullPost.author, null, null, listOf(), null, false)
            libraryRepo.setFavorite(summary, true)
            libraryRepo.recordHistory(summary)
            libraryRepo.saveReadingAnchor(ReadingAnchor("8316", "block-2", 0.5f, fixedClock.now()))
            libraryRepo.savePlaybackCheckpoint(PlaybackCheckpoint("8316", "vid-0", 9_000L, false))

            // 1) Simulate partial failure on image during full post save.
            engine.failingMediaIds.add("img-0")
            repo.enqueueFullPost(fullPost)
            coordinator.awaitIdle()

            val video = repo.getPostTasksStream("8316").first().single { it.mediaId == "vid-0" }
            assertEquals(DownloadState.COMPLETED, video.state, video.failureReason)
            val partialArchive = repo.getArchiveStream("8316").first()
            assertNotNull(partialArchive)
            assertEquals(ArchiveIntegrity.PARTIAL, partialArchive.integrity)
            val parentTaskFailed = repo.getPostTasksStream("8316").first().first { it.taskId == "post:8316" }
            assertEquals(DownloadState.FAILED, parentTaskFailed.state)

            // 2) Single-item repair fixes only img-0 without re-downloading vid-0.
            engine.failingMediaIds.clear()
            engine.calls.clear()
            val repaired = repo.repairAsset("8316", "img-0")
            assertEquals(ArchiveIntegrity.COMPLETE, repaired.integrity)
            assertEquals(listOf("8316:img-0"), engine.calls)

            // 3) Repeat enqueueFullPost is deduplicated (no extra engine calls).
            engine.calls.clear()
            repo.enqueueFullPost(fullPost)
            coordinator.awaitIdle()
            assertEquals(emptyList(), engine.calls)

            // Also archive image-only post 46368 for offline search filter checks.
            repo.enqueueFullPost(imageOnlyPost)
            coordinator.awaitIdle()

            // 4) Load offline post completely offline from post.json.
            val offline8316 = repo.loadOfflinePost("8316")
            assertNotNull(offline8316)
            assertEquals(2, offline8316.assets.size)

            // 4b) Flat Videos & Images streams aggregate full-post media AND standalone media.
            val fullVideos = repo.getDownloadedVideosStream().first()
            assertTrue(fullVideos.any { it.postId == "8316" && it.mediaId == "vid-0" && it.belongsToFullPost })
            val fullImages = repo.getDownloadedImagesStream().first()
            assertTrue(fullImages.any { it.postId == "8316" && it.mediaId == "img-0" && it.belongsToFullPost })
            assertTrue(fullImages.any { it.postId == "46368" && it.mediaId == "img-0" })

            // 4c) Standalone image download appears in Images stream without creating a full-post entry.
            val standalonePost = PostDetail(
                id = "7700",
                title = "单图下载测试",
                author = "Author",
                authorId = "1",
                publishedAt = null,
                publishedLabel = null,
                categories = emptyList(),
                tags = emptyList(),
                blocks = listOf(PostBlock.Image("b0", "solo-img", "https://pic.tukqxb.cn/solo.png", "Solo")),
                filteredNodes = 0,
            )
            repo.enqueueImage(standalonePost, "solo-img")
            coordinator.awaitIdle()
            assertEquals(emptyList(), repo.searchArchivesStream("单图下载测试", ArchiveTypeFilter.POST).first())
            val soloImgs = repo.getDownloadedImagesStream("单图下载测试").first()
            assertEquals(1, soloImgs.size)
            assertFalse(soloImgs.single().belongsToFullPost)
            repo.deleteMediaAsset("7700", "solo-img")
            assertEquals(emptyList(), repo.getDownloadedImagesStream("单图下载测试").first())
            repo.pauseAll()
            repo.resumeAll()

            // 5) Offline FTS4 search by keyword + filter (zero network).
            assertEquals(listOf("8316"), repo.searchArchivesStream("离线", ArchiveTypeFilter.VIDEO).first().map { it.postId })
            assertEquals(emptyList(), repo.searchArchivesStream("离线", ArchiveTypeFilter.IMAGE).first()
                .filter { it.postId == "46368" })
            assertEquals(listOf("46368"), repo.searchArchivesStream("条漫", ArchiveTypeFilter.IMAGE).first().map { it.postId })
            assertEquals(setOf("8316", "46368"), repo.searchArchivesStream("", ArchiveTypeFilter.ALL).first().map { it.postId }.toSet())

            // 6) Corrupt a segment inside 8316/videos/vid-0/0.ts -> reconcile detects NEEDS_REPAIR -> single-item repair restores COMPLETE.
            fs.writeBytesAtomic("8316/videos/vid-0/0.ts", "CORRUPTED".encodeToByteArray())
            val reportCorrupt = repo.reconcileArchives()
            assertEquals(listOf("8316"), reportCorrupt.needsRepairPostIds)
            assertEquals(1, reportCorrupt.completeCount)

            engine.calls.clear()
            val restored = repo.repairAsset("8316", "vid-0")
            assertEquals(ArchiveIntegrity.COMPLETE, restored.integrity)
            assertEquals(listOf("8316:vid-0"), engine.calls)

            // 7) Deleting 46368/post.json triggers MISSING on reconcile.
            fs.deleteRecursively("46368/post.json")
            val reportMissing = repo.reconcileArchives()
            assertEquals(listOf("46368"), reportMissing.missingPostIds)

            // 8) Deleting archive 8316 clears archive + download tasks + files, while keeping Favorites/History/Anchor/Playback intact.
            repo.deleteArchive("8316")
            assertEquals(emptyList(), repo.getPostTasksStream("8316").first())
            assertFalse(fs.exists("8316/post.json"))
            val lib = libraryRepo.getLibraryPostStream("8316").first()
            assertNotNull(lib)
            assertTrue(lib.isFavorite && lib.hasHistory)
            assertNotNull(libraryRepo.getReadingAnchor("8316"))
            assertNotNull(libraryRepo.getPlaybackCheckpoint("8316", "vid-0"))
        } finally {
            coordinator.close()
            db.close()
            dir.deleteRecursively()
        }
    }
}
