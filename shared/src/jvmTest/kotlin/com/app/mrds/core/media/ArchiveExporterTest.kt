package com.app.mrds.core.media

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ArchiveExporterTest {
    @Test
    fun exportsImageAndVideoWithExactSha256AndPreservesSourceOnFailure(): Unit = runBlocking {
        val dir = Files.createTempDirectory("filekit-export-").toFile()
        try {
            val srcImage = File(dir, "sample.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3, 4))
            }
            val dstImage = File(dir, "exported-sample.jpg")
            val imageResult = ArchiveExporter.exportFile(PlatformFile(srcImage), PlatformFile(dstImage))
            assertEquals(srcImage.length(), imageResult.bytes)
            assertTrue(ArchiveExporter.verifyExport(PlatformFile(srcImage), PlatformFile(dstImage)))
            assertContentEquals(srcImage.readBytes(), dstImage.readBytes())

            val srcVideo = File(dir, "video.mp4").apply {
                writeBytes(byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(1024) { it.toByte() })
            }
            val dstVideo = File(dir, "exported-video.mp4")
            val videoResult = ArchiveExporter.exportFile(PlatformFile(srcVideo), PlatformFile(dstVideo))
            assertEquals(srcVideo.length(), videoResult.bytes)
            assertTrue(ArchiveExporter.verifyExport(PlatformFile(srcVideo), PlatformFile(dstVideo)))

            // Destination pointing to an existing directory must fail without modifying source.
            val badDest = File(dir, "occupied-dir").apply { mkdirs() }
            val beforeHash = srcVideo.readBytes()
            assertFailsWith<Exception> {
                ArchiveExporter.exportFile(PlatformFile(srcVideo), PlatformFile(badDest))
            }
            assertContentEquals(beforeHash, srcVideo.readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
