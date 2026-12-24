package com.app.mrds.feature.download

import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.feature.download.presentation.DownloadSort
import com.app.mrds.feature.download.presentation.DownloadedMediaFilter
import com.app.mrds.feature.download.presentation.filterDownloadedArchives
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class OfflineArchiveFilterTest {
    private val archives = listOf(
        archive("a", title = "镰仓海岸散步", author = "林屿", tags = listOf("铁路", "旅行"), size = 30L, epoch = 30L, full = true),
        archive("b", title = "城市夜景", author = "Chen", tags = listOf("摄影"), size = 90L, epoch = 10L, full = false, videos = 1),
        archive("c", title = "森林声音", author = "阿澈", tags = listOf("自然", "海岸"), size = 60L, epoch = 20L, full = false, images = 9),
    )

    @Test
    fun filtersByTrimmedQueryAcrossTitleAuthorAndTagsIgnoreCase() {
        assertEquals(
            listOf("a"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.RECENT, "  镰仓  ").map { it.postId },
        )
        assertEquals(
            listOf("b"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.RECENT, "chen").map { it.postId },
        )
        assertEquals(
            listOf("a", "c"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.RECENT, "海岸").map { it.postId },
        )
    }

    @Test
    fun combinesMediaFilterWithQueryAndRestoresWhenQueryCleared() {
        assertEquals(
            listOf("b"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.VIDEO, DownloadSort.RECENT, "").map { it.postId },
        )
        assertEquals(
            emptyList(),
            filterDownloadedArchives(archives, DownloadedMediaFilter.IMAGE, DownloadSort.RECENT, "Chen").map { it.postId },
        )
        assertEquals(
            listOf("a", "c", "b"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.RECENT, "").map { it.postId },
        )
    }

    @Test
    fun appliesSortToFilteredResults() {
        assertEquals(
            listOf("c", "a"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.SIZE, "海").map { it.postId },
        )
        assertEquals(
            listOf("c", "a"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.TITLE, "海").map { it.postId },
        )
        assertEquals(
            listOf("a", "c"),
            filterDownloadedArchives(archives, DownloadedMediaFilter.ALL, DownloadSort.RECENT, "海").map { it.postId },
        )
    }

    private fun archive(
        id: String,
        title: String,
        author: String?,
        tags: List<String>,
        size: Long,
        epoch: Long,
        full: Boolean,
        videos: Int = 0,
        images: Int = 0,
    ) = OfflineArchive(
        postId = id,
        schemaVersion = 1,
        manifestPath = "$id/post.json",
        integrity = ArchiveIntegrity.COMPLETE,
        totalBytes = size,
        imageCount = images,
        videoCount = videos,
        title = title,
        author = author,
        tags = tags,
        bodyText = "",
        archivedAt = Instant.fromEpochSeconds(epoch),
        updatedAt = Instant.fromEpochSeconds(epoch),
        isFullPost = full,
    )
}
