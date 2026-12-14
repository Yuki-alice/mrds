package com.app.mrds.core

import com.app.mrds.core.media.InsufficientStorageException
import com.app.mrds.core.media.MediaExpiredException
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.parser.VideoSource
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResumableDownloadTest {
    private fun fakeTs(seed: Byte, packets: Int = 4): ByteArray =
        ByteArray(packets * 188) { if (it % 188 == 0) 0x47 else ((it + seed.toInt()) and 0x7F).toByte() }

    private fun fakeMp4(size: Int, tag: Byte): ByteArray {
        val bytes = ByteArray(size) { ((it * 31 + tag.toInt()) and 0xFF).toByte() }
        bytes[0] = 0; bytes[1] = 0; bytes[2] = 0; bytes[3] = 24
        bytes[4] = 'f'.code.toByte(); bytes[5] = 't'.code.toByte(); bytes[6] = 'y'.code.toByte(); bytes[7] = 'p'.code.toByte()
        return bytes
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun hlsResumesCompletedSegmentsAndRecoversFromExpired403Url() {
        val dir = Files.createTempDirectory("resumable-hls-")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val segments = (0..3).map { fakeTs(it.toByte()) }
            val requests = CopyOnWriteArrayList<String>()
            var failSeg2With500 = true
            var expireV1AtSeg3 = false

            server.createContext("/") { ex ->
                ex.use {
                    val uri = ex.requestURI.toString()
                    requests += uri
                    val query = ex.requestURI.rawQuery.orEmpty()
                    val path = ex.requestURI.path
                    when {
                        path == "/index.m3u8" -> {
                            val token = if ("token=v2" in query) "token=v2" else "token=v1"
                            val body = buildString {
                                appendLine("#EXTM3U")
                                appendLine("#EXT-X-VERSION:3")
                                appendLine("#EXT-X-TARGETDURATION:2")
                                repeat(4) { i ->
                                    appendLine("#EXTINF:1.0,")
                                    appendLine("/seg$i.ts?$token")
                                }
                                appendLine("#EXT-X-ENDLIST")
                            }.encodeToByteArray()
                            ex.sendResponseHeaders(200, body.size.toLong())
                            ex.responseBody.write(body)
                        }
                        path.startsWith("/seg") -> {
                            val idx = path.removePrefix("/seg").removeSuffix(".ts").toInt()
                            if (idx == 2 && failSeg2With500) {
                                ex.sendResponseHeaders(500, -1)
                                return@use
                            }
                            if (idx == 3 && expireV1AtSeg3 && "token=v1" in query) {
                                ex.sendResponseHeaders(403, -1)
                                return@use
                            }
                            val body = segments[idx]
                            ex.sendResponseHeaders(200, body.size.toLong())
                            ex.responseBody.write(body)
                        }
                        else -> ex.sendResponseHeaders(404, -1)
                    }
                }
            }
            server.start()
            val origin = URI("http://127.0.0.1:${server.address.port}")
            val store = MediaStore(setOf(origin))
            val target = dir.resolve("hls-archive")
            val sourceV1 = VideoSource("h264", "hls", origin.resolve("/index.m3u8?token=v1").toString())
            val sourceV2 = VideoSource("h264", "hls", origin.resolve("/index.m3u8?token=v2").toString())

            // Interrupt at seg2.
            assertFailsWith<IOException> {
                store.downloadResumable("dl-hls", "8316", "v1", sourceV1, target, minFreeBytes = 1024L)
            }
            assertFalse(Files.exists(target))
            requests.clear()

            // Resume with seg3 returning 403 on token=v1 -> refreshSource provides token=v2.
            failSeg2With500 = false
            expireV1AtSeg3 = true
            val result = store.downloadResumable(
                downloadId = "dl-hls",
                postId = "8316",
                mediaId = "v1",
                source = sourceV1,
                target = target,
                minFreeBytes = 1024L,
                refreshSource = { sourceV2 },
            )
            assertTrue(result.resumed)
            assertEquals(2, result.segmentsSkipped)
            assertEquals(1, result.refreshedUrlCount)
            assertFalse(requests.any { "/seg0.ts" in it || "/seg1.ts" in it })
            val manifest = VideoArchiveManifest.decodeFromJson(Files.readString(target.resolve("manifest.json")))
            manifest.validateStructure()
            assertEquals(4, manifest.segments.size)
            repeat(4) { i ->
                assertEquals(sha256(segments[i]), manifest.segments[i].sha256)
            }
        } finally {
            server.stop(0)
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun mp4ResumesViaRangeAndRestartsSafelyWhenEtagChangesAndEnforcesDiskSpace() {
        val dir = Files.createTempDirectory("resumable-mp4-")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val mp4V1 = fakeMp4(64 * 1024, 1)
            val mp4V2 = fakeMp4(48 * 1024, 2)
            var currentBytes = mp4V1
            var currentEtag = "\"v1\""
            var abortAtHalf = true
            var expireV1 = false
            val seenRanges = CopyOnWriteArrayList<String>()

            server.createContext("/video.mp4") { ex ->
                ex.use {
                    val query = ex.requestURI.rawQuery.orEmpty()
                    if (expireV1 && "token=v1" in query) {
                        ex.sendResponseHeaders(403, -1)
                        return@use
                    }
                    val range = ex.requestHeaders.getFirst("Range")
                    val ifRange = ex.requestHeaders.getFirst("If-Range")
                    if (range != null) seenRanges += range
                    if (range != null && (ifRange == null || ifRange == currentEtag)) {
                        val start = range.removePrefix("bytes=").substringBefore("-").toInt()
                        val slice = currentBytes.copyOfRange(start, currentBytes.size)
                        ex.responseHeaders.add("ETag", currentEtag)
                        ex.responseHeaders.add("Content-Range", "bytes $start-${currentBytes.size - 1}/${currentBytes.size}")
                        ex.sendResponseHeaders(206, slice.size.toLong())
                        ex.responseBody.write(slice)
                    } else if (abortAtHalf) {
                        ex.responseHeaders.add("ETag", currentEtag)
                        ex.sendResponseHeaders(200, currentBytes.size.toLong())
                        ex.responseBody.write(currentBytes, 0, currentBytes.size / 2)
                    } else {
                        ex.responseHeaders.add("ETag", currentEtag)
                        ex.sendResponseHeaders(200, currentBytes.size.toLong())
                        ex.responseBody.write(currentBytes)
                    }
                }
            }
            server.start()
            val origin = URI("http://127.0.0.1:${server.address.port}")
            val store = MediaStore(setOf(origin))
            val srcV1 = VideoSource("h264", "mp4", origin.resolve("/video.mp4?token=v1").toString())
            val srcV2 = VideoSource("h264", "mp4", origin.resolve("/video.mp4?token=v2").toString())

            // Case 1: Insufficient disk space rejected before any transfer.
            assertFailsWith<InsufficientStorageException> {
                store.downloadResumable("dl-disk", "8316", "m0", srcV1, dir.resolve("never"), minFreeBytes = Long.MAX_VALUE)
            }
            assertFalse(Files.exists(dir.resolve("never")))

            // Case 2: MP4 aborted at 50%, v1 expires -> refreshSource -> 206 Range resume.
            val target1 = dir.resolve("mp4-ok")
            assertFailsWith<IOException> {
                store.downloadResumable("dl-mp4-1", "8316", "m1", srcV1, target1, minFreeBytes = 1024L)
            }
            abortAtHalf = false
            expireV1 = true
            val res1 = store.downloadResumable(
                "dl-mp4-1", "8316", "m1", srcV1, target1, minFreeBytes = 1024L, refreshSource = { srcV2 },
            )
            assertTrue(res1.resumed)
            assertEquals(1, res1.refreshedUrlCount)
            assertEquals((mp4V1.size / 2).toLong(), res1.bytesTransferred)
            assertEquals(listOf("bytes=${mp4V1.size / 2}-"), seenRanges.toList())
            assertContentEquals(mp4V1, Files.readAllBytes(res1.entryFile))

            // Case 3: ETag changes while partial file exists -> If-Range mismatches -> full 200 restart.
            val target2 = dir.resolve("mp4-restarted")
            abortAtHalf = true
            expireV1 = false
            assertFailsWith<IOException> {
                store.downloadResumable("dl-mp4-2", "8316", "m2", srcV1, target2, minFreeBytes = 1024L)
            }
            abortAtHalf = false
            currentBytes = mp4V2
            currentEtag = "\"v2\""
            val res2 = store.downloadResumable("dl-mp4-2", "8316", "m2", srcV1, target2, minFreeBytes = 1024L)
            assertFalse(res2.resumed)
            assertEquals(mp4V2.size.toLong(), res2.bytesTransferred)
            assertContentEquals(mp4V2, Files.readAllBytes(res2.entryFile))
        } finally {
            server.stop(0)
            dir.toFile().deleteRecursively()
        }
    }
}
