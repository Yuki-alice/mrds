package com.app.mrds.data.content

import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.VideoSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ContentIdentityTest {
    private val imageA = ContentBlock.Image("https://pic.example/a.jpg?signature=old", "图 A")
    private val imageB = ContentBlock.Image("https://pic.example/b.jpg", "图 B")
    private val video = ContentBlock.Video(
        id = null,
        sources = listOf(VideoSource("h264", "hls", "https://hls.example/v.m3u8?token=old")),
    )

    @Test
    fun insertionsAndSigningChangesDoNotMoveExistingContentIds() {
        val before = listOf<ContentBlock>(
            ContentBlock.Text("开场", "p"),
            imageA,
            video,
            imageB,
        ).toDomainBlocks()
        val after = listOf<ContentBlock>(
            ContentBlock.Text("新插入的开场", "p"),
            ContentBlock.Text("开场", "p"),
            imageA.copy(url = "https://pic.example/a.jpg?signature=new"),
            video.copy(sources = listOf(VideoSource("h264", "hls", "https://hls.example/v.m3u8?token=new"))),
            imageB,
        ).toDomainBlocks()

        assertEquals(before[1].blockId, after[2].blockId)
        assertEquals(before[2].blockId, after[3].blockId)
        assertEquals(before[3].blockId, after[4].blockId)
        assertEquals((before[1] as com.app.mrds.core.model.PostBlock.Image).mediaId, (after[2] as com.app.mrds.core.model.PostBlock.Image).mediaId)
        assertEquals((before[2] as com.app.mrds.core.model.PostBlock.Video).mediaId, (after[3] as com.app.mrds.core.model.PostBlock.Video).mediaId)
    }

    @Test
    fun reorderedMediaKeepsItsOwnIdentity() {
        val original = listOf<ContentBlock>(imageA, imageB, video).toDomainBlocks()
        val reordered = listOf<ContentBlock>(imageB, imageA, video).toDomainBlocks()

        val originalImageIds = original.filterIsInstance<com.app.mrds.core.model.PostBlock.Image>().map { it.mediaId }.toSet()
        val reorderedImageIds = reordered.filterIsInstance<com.app.mrds.core.model.PostBlock.Image>().map { it.mediaId }.toSet()
        assertEquals(originalImageIds, reorderedImageIds)
        assertEquals(
            (original[2] as com.app.mrds.core.model.PostBlock.Video).mediaId,
            (reordered[2] as com.app.mrds.core.model.PostBlock.Video).mediaId,
        )
    }

    @Test
    fun sourceVideoIdIsPreferredButDuplicateSourceIdsGetDistinctIds() {
        val one = listOf<ContentBlock>(
            ContentBlock.Video("source-1", listOf(VideoSource("h264", "mp4", "https://cdn.example/one.mp4"))),
        ).toDomainBlocks().single() as com.app.mrds.core.model.PostBlock.Video
        val duplicate = listOf<ContentBlock>(
            ContentBlock.Video("source-1", listOf(VideoSource("h264", "mp4", "https://cdn.example/one.mp4"))),
            ContentBlock.Video("source-1", listOf(VideoSource("h264", "mp4", "https://cdn.example/two.mp4"))),
        ).toDomainBlocks().map { it as com.app.mrds.core.model.PostBlock.Video }

        assertEquals("source-1", one.mediaId)
        assertNotEquals(duplicate[0].mediaId, duplicate[1].mediaId)
        assertTrue(duplicate.all { it.mediaId != "source-1" })
    }
}
