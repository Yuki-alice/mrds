package com.app.mrds.core

import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.ContentBlock
import kotlinx.coroutines.runBlocking
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** Prepare only the local archive and the public article identity. Android resolves its own stream. */
class AndroidPlaybackFixtureTest {
    @Test
    fun prepareNewsArchive() = runBlocking {
        val root = Files.createDirectories(Path.of(System.getProperty("mrds.androidFixture")))
        val article = SiteDirectory(FileOriginCache(root.resolve("last-origin"))).use { it.article("8316") }
        val post = article.post
        require("火箭" in post.title)
        val video = post.blocks.filterIsInstance<ContentBlock.Video>().single()
        val id = requireNotNull(video.id).also { require(it.matches(Regex("[a-zA-Z0-9_-]+"))) }
        val source = video.sources.first { it.quality == "h264" && it.type == "hls" }
        val store = MediaStore(newsMediaOrigins.map(::URI).toSet())
        val vod = store.playlist(URI(source.url)) as HlsPlaylist.Vod
        val folder = Files.createTempDirectory(root, "news-")
        val index = store.video(source, folder.resolve("offline"))
        assertEquals(vod.localIndex(), Files.readString(index))
        Files.writeString(folder.resolve("article"), "https://${article.host}/archives/8316/\n$id")
        Files.writeString(root.resolve("prepared"), folder.fileName.toString())
    }
}
