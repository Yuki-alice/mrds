package com.app.mrds.core

import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import kotlinx.coroutines.runBlocking
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Opt-in, anonymous public HTML only. */
class LiveWebsiteTest {
    @Test
    fun followPublishedDomains() = runBlocking {
        val cache = Files.createTempFile("site-", ".txt")
        try {
            SiteDirectory(FileOriginCache(cache), refreshAfterMs = 0L).use { site ->
                suspend fun request(): String {
                    val article = site.article("8316")
                    val post = article.post
                    assertTrue(post.id == "8316" && "火箭" in post.title && post.blocks.isNotEmpty())
                    val host = "https://" + article.host
                    val good = site.status().filter { it.failures == 0 && it.lastSuccessMs != null }
                    println("published=${site.lines.size} backup=${site.lines.count { it.backup }} healthy=${good.size} selected=$host")
                    assertTrue(site.lines.any { it.origin == host })
                    assertTrue(good.any { it.origin == host })
                    assertEquals(host, Files.readString(cache))
                    return host
                }
                val first = request()
                val second = request()
                val retired = site.lines.none { it.origin == first }
                println("retired=$retired switched=${first != second}")
                if (retired) assertTrue(first != second)
            }
        } finally {
            Files.deleteIfExists(cache)
        }
    }

    @Test
    fun publicPageContracts() = runBlocking {
        val cache = Files.createTempFile("contracts-", ".txt")
        try {
            checkContracts(cache)
        } finally {
            Files.deleteIfExists(cache)
        }
    }

    private suspend fun checkContracts(cache: Path) {
        SiteDirectory(FileOriginCache(cache)).use { pages ->
            val home = pages.get("/") { html, url ->
                val categories = PageParsers.parseCategories(html)
                val posts = ListParser.parse(html, url)
                println("categories=" + categories.size + " posts=" + posts.items.size)
                assertTrue(categories.isNotEmpty() && posts.items.isNotEmpty())
                posts
            }
            val origins = pages.get("/ybml.html", PageParsers::publishedOrigins)
            println("publishedCandidates=" + origins.size)
            assertTrue(origins.isNotEmpty())
            for ((kind, path) in listOf("category" to "/category/mrds/", "search" to "/search/音乐/")) {
                val result = pages.get(URI(path).toASCIIString(), ListParser::parse)
                println(kind + " posts=" + result.items.size)
                assertTrue(result.items.isNotEmpty(), "No entries in $kind sample")
            }
            val id = home.items.first { it.title.isNotBlank() }.id
            val post = pages.article(id).post
            println(
                "blocks=" + post.blocks.size + " excluded=" + post.filteredNodes +
                    " images=" + post.blocks.count { it is ContentBlock.Image } +
                    " videos=" + post.blocks.count { it is ContentBlock.Video } +
                    " missing=" + post.blocks.count { it is ContentBlock.Missing },
            )
            assertTrue(post.id == id && post.blocks.isNotEmpty())
        }
    }
}
