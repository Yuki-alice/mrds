package com.app.mrds.core.media

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArticleArchiveVerifierTest {
    private fun fakeTsBytes(packets: Int, seed: Byte): ByteArray {
        val data = ByteArray(packets * 188) { ((it + seed.toInt()) and 0x7F).toByte() }
        for (i in 0 until packets) {
            data[i * 188] = 0x47
        }
        return data
    }

    private fun buildValidArchive(dir: File): VideoArchiveManifest {
        val seg0 = fakeTsBytes(3, 1)
        val seg1 = fakeTsBytes(4, 2)
        val playlistText = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:5\n#EXTINF:5.0,\n0.ts\n#EXTINF:5.0,\n1.ts\n#EXT-X-ENDLIST\n"
        val playlistBytes = playlistText.encodeToByteArray()

        File(dir, "0.ts").writeBytes(seg0)
        File(dir, "1.ts").writeBytes(seg1)
        File(dir, "index.m3u8").writeBytes(playlistBytes)

        val manifest = VideoArchiveManifest(
            postId = "8316",
            mediaId = "vid-1",
            downloadId = "8316:vid-1",
            playlist = VideoArchiveFile("index.m3u8", playlistBytes.size.toLong(), ArticleArchiveVerifier.sha256Hex(playlistBytes)),
            segments = listOf(
                VideoArchiveFile("0.ts", seg0.size.toLong(), ArticleArchiveVerifier.sha256Hex(seg0)),
                VideoArchiveFile("1.ts", seg1.size.toLong(), ArticleArchiveVerifier.sha256Hex(seg1)),
            ),
            totalBytes = (seg0.size + seg1.size).toLong(),
        )
        File(dir, ArticleArchiveVerifier.MANIFEST_NAME).writeText(manifest.encodeToJson())
        return manifest
    }

    @Test
    fun verifiesValidArchive() {
        val dir = Files.createTempDirectory("archive-valid-").toFile()
        try {
            val expected = buildValidArchive(dir)
            val result = ArticleArchiveVerifier.verify(dir)
            assertTrue(result.valid)
            assertEquals(expected, result.manifest)
            assertTrue(result.missingFiles.isEmpty())
            assertTrue(result.corruptedFiles.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun detectsCorruptedSegment() {
        val dir = Files.createTempDirectory("archive-corrupt-").toFile()
        try {
            buildValidArchive(dir)
            val seg0 = File(dir, "0.ts")
            val bytes = seg0.readBytes()
            bytes[10] = (bytes[10].toInt() xor 0xFF).toByte()
            seg0.writeBytes(bytes)

            val result = ArticleArchiveVerifier.verify(dir)
            assertFalse(result.valid)
            assertTrue("0.ts" in result.corruptedFiles)
            assertTrue(result.missingFiles.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun detectsMissingSegment() {
        val dir = Files.createTempDirectory("archive-missing-").toFile()
        try {
            buildValidArchive(dir)
            assertTrue(File(dir, "1.ts").delete())

            val result = ArticleArchiveVerifier.verify(dir)
            assertFalse(result.valid)
            assertTrue("1.ts" in result.missingFiles)
            assertTrue(result.corruptedFiles.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun rejectsRemoteUriOrKeyTagInPlaylistEvenIfHashMatches() {
        val dir = Files.createTempDirectory("archive-playlist-").toFile()
        try {
            val manifest = buildValidArchive(dir)
            val badPlaylist = "#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"https://cdn.example.com/k\"\n0.ts\n1.ts\n#EXT-X-ENDLIST\n"
            val bytes = badPlaylist.encodeToByteArray()
            File(dir, "index.m3u8").writeBytes(bytes)
            val updated = manifest.copy(
                playlist = VideoArchiveFile("index.m3u8", bytes.size.toLong(), ArticleArchiveVerifier.sha256Hex(bytes)),
            )
            File(dir, ArticleArchiveVerifier.MANIFEST_NAME).writeText(updated.encodeToJson())

            val result = ArticleArchiveVerifier.verify(dir)
            assertFalse(result.valid)
            assertTrue("index.m3u8" in result.corruptedFiles)
        } finally {
            dir.deleteRecursively()
        }
    }
}
