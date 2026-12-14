package com.app.mrds.core

import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.media.VideoArchiveFile
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.ContentBlock
import kotlinx.coroutines.runBlocking
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Prepares the article pointer and an independent JVM reference SHA-256 manifest for post 8316.
 * No video files are pushed to the Android device; Android downloads the video itself via Media3.
 */
class AndroidDownloadFixtureTest {
    private fun sha256(path: Path): String =
        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)).joinToString("") { "%02x".format(it) }

    @Test
    fun prepareReferenceManifest() = runBlocking {
        val root = Files.createDirectories(Path.of(System.getProperty("mrds.androidDownloadFixture")))
        val article = SiteDirectory(FileOriginCache(root.resolve("last-origin"))).use { it.article("8316") }
        val post = article.post
        require("火箭" in post.title)
        val video = post.blocks.filterIsInstance<ContentBlock.Video>().single()
        val id = requireNotNull(video.id).also { require(it.matches(Regex("[a-zA-Z0-9_-]+"))) }
        val source = video.sources.first { it.quality == "h264" && it.type == "hls" }
        val store = MediaStore(newsMediaOrigins.map(::URI).toSet())
        val vod = store.playlist(URI(source.url)) as HlsPlaylist.Vod
        val folder = Files.createTempDirectory(root, "ref-")
        val offlineDir = folder.resolve("offline")
        val index = store.video(source, offlineDir)
        assertEquals(vod.localIndex(), Files.readString(index))

        val segmentEntries = vod.segments.indices.map { i ->
            val segPath = offlineDir.resolve("$i.ts")
            VideoArchiveFile(
                path = "$i.ts",
                bytes = Files.size(segPath),
                sha256 = sha256(segPath),
            )
        }
        val manifest = VideoArchiveManifest(
            postId = "8316",
            mediaId = id,
            downloadId = "8316:$id",
            playlist = VideoArchiveFile(
                path = "index.m3u8",
                bytes = Files.size(index),
                sha256 = sha256(index),
            ),
            segments = segmentEntries,
            totalBytes = segmentEntries.sumOf { it.bytes },
        ).also { it.validateStructure() }

        Files.writeString(folder.resolve("reference.json"), manifest.encodeToJson())
        Files.writeString(folder.resolve("article"), "https://${article.host}/archives/8316/\n$id")
        Files.writeString(root.resolve("prepared"), folder.fileName.toString())
    }
}
