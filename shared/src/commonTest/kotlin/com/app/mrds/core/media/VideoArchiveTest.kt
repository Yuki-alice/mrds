package com.app.mrds.core.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VideoArchiveTest {
    private val validHashA = "a".repeat(64)
    private val validHashB = "b".repeat(64)
    private val validHashC = "c".repeat(64)

    private fun validManifest() = VideoArchiveManifest(
        postId = "8316",
        mediaId = "vid-1",
        downloadId = "8316:vid-1",
        playlist = VideoArchiveFile("index.m3u8", 128L, validHashA),
        segments = listOf(
            VideoArchiveFile("0.ts", 1880L, validHashB),
            VideoArchiveFile("1.ts", 3760L, validHashC),
        ),
        totalBytes = 5640L,
    )

    @Test
    fun roundTripsValidManifest() {
        val original = validManifest()
        original.validateStructure()
        val encoded = original.encodeToJson()
        val decoded = VideoArchiveManifest.decodeFromJson(encoded)
        decoded.validateStructure()
        assertEquals(original, decoded)
    }

    @Test
    fun rejectsInvalidSchemaVersion() {
        val bad = validManifest().copy(schemaVersion = 2)
        assertFailsWith<IllegalArgumentException> { bad.validateStructure() }
    }

    @Test
    fun rejectsPathTraversalAndNestedPaths() {
        val traversal = validManifest().copy(
            segments = listOf(VideoArchiveFile("../0.ts", 1880L, validHashB)),
            totalBytes = 1880L,
        )
        assertFailsWith<IllegalArgumentException> { traversal.validateStructure() }

        val nested = validManifest().copy(
            segments = listOf(VideoArchiveFile("sub/0.ts", 1880L, validHashB)),
            totalBytes = 1880L,
        )
        assertFailsWith<IllegalArgumentException> { nested.validateStructure() }
    }

    @Test
    fun rejectsDuplicateSegmentsInvalidHashAndMismatchedTotalBytes() {
        val dup = validManifest().copy(
            segments = listOf(
                VideoArchiveFile("0.ts", 1880L, validHashB),
                VideoArchiveFile("0.ts", 3760L, validHashC),
            ),
        )
        assertFailsWith<IllegalArgumentException> { dup.validateStructure() }

        val badHash = validManifest().copy(
            playlist = VideoArchiveFile("index.m3u8", 128L, "not-a-sha256"),
        )
        assertFailsWith<IllegalArgumentException> { badHash.validateStructure() }

        val badTotal = validManifest().copy(totalBytes = 9999L)
        assertFailsWith<IllegalArgumentException> { badTotal.validateStructure() }

        val empty = validManifest().copy(segments = emptyList(), totalBytes = 0L)
        assertFailsWith<IllegalArgumentException> { empty.validateStructure() }
    }
}
