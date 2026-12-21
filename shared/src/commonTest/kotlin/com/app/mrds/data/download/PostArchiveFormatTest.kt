package com.app.mrds.data.download

import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class PostArchiveFormatTest {
    private val validHash = "a".repeat(64)

    @Test
    fun roundTripPostManifestAndRejectTraversalPaths() {
        val post = PostDetail(
            id = "8316",
            title = "离线归档测试",
            author = "Tester",
            authorId = "12",
            publishedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
            publishedLabel = "2023-11-14T22:13:20Z",
            categories = listOf(Category("tech", "技术")),
            tags = listOf(PostLink("归档", "https://mrds.com/tag/archive/")),
            blocks = listOf(
                PostBlock.Text("block-0", "正文第一段", "p"),
                PostBlock.Image("block-1", "img-0", "https://pic.tukqxb.cn/a.png", "配图"),
                PostBlock.Video(
                    blockId = "block-2",
                    mediaId = "vid-0",
                    sources = listOf(VideoSource(VideoQuality.H264, VideoFormat.HLS, "https://hls.ohjzmm.cn/v/index.m3u8")),
                ),
            ),
            filteredNodes = 2,
        )

        val dto = post.toManifestDto(
            assets = listOf(
                ArchiveAssetDto(
                    mediaId = "img-0",
                    kind = ArchiveAssetKind.IMAGE.name,
                    sourceUrl = "https://pic.tukqxb.cn/a.png",
                    relativePath = "8316/images/img-0.img",
                    manifestPath = null,
                    bytes = 128L,
                    sha256 = validHash,
                ),
            ),
            archivedAtEpochMillis = 1_700_000_100_000L,
        )

        val json = dto.encodeToJson()
        val decoded = PostArchiveManifestDto.decodeFromJson(json)
        val domain = decoded.toDomain()

        assertEquals("8316", domain.post.id)
        assertEquals("离线归档测试", domain.post.title)
        assertEquals(3, domain.post.blocks.size)
        assertNotNull(domain.assets["img-0"])

        assertFailsWith<IllegalArgumentException> {
            ArchiveRelativePaths.validate("../secret.txt")
        }
        assertFailsWith<IllegalArgumentException> {
            ArchiveRelativePaths.validate("/etc/passwd")
        }
        assertFailsWith<IllegalArgumentException> {
            dto.copy(
                assets = listOf(
                    dto.assets.single().copy(relativePath = "9999/images/img-0.img"),
                ),
            ).validateStructure()
        }
        assertFailsWith<IllegalArgumentException> {
            dto.copy(schemaVersion = 3).validateStructure()
        }
    }

    @Test
    fun tokenizerProducesCjkUnigramsBigramsAndSafeFtsQueries() {
        val tokens = ArchiveSearchTokenizer.buildSearchTokens(
            postId = "8316",
            title = "现场直击测试",
            tags = listOf("深度专题"),
            bodyText = "Video playback offline ready",
        )
        assertTrue("8316" in tokens)
        assertTrue("直击" in tokens)
        assertTrue("专" in tokens)
        assertTrue("offline" in tokens)

        assertEquals("\"场\"", ArchiveSearchTokenizer.toFtsQuery("场"))
        assertEquals("\"直击\"", ArchiveSearchTokenizer.toFtsQuery("直击"))
        assertEquals("\"现场\" \"场直\" \"直击\"", ArchiveSearchTokenizer.toFtsQuery("现场直击"))
        assertEquals("\"8316\" \"offline\"", ArchiveSearchTokenizer.toFtsQuery("8316 (offline)*"))
        assertNull(ArchiveSearchTokenizer.toFtsQuery("   "))
    }
}
