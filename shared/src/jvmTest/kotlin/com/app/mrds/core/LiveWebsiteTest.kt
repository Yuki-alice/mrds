package com.app.mrds.core

import androidx.room3.Room
import com.app.mrds.core.database.MrdsDatabase
import com.app.mrds.core.database.createMrdsDatabase
import com.app.mrds.core.network.FileOriginCache
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import com.app.mrds.data.content.DefaultContentRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

/** Opt-in, anonymous public HTML only. */
class LiveWebsiteTest {
    @Test
    fun feedTiming(): Unit = runBlocking {
        val dir = Files.createTempDirectory("feed-timing")
        val db = createMrdsDatabase(Room.databaseBuilder<MrdsDatabase>(dir.resolve("index.db").toString()))
        try {
            SiteDirectory(FileOriginCache(dir.resolve("origin"))).use { site ->
                val repo = DefaultContentRepository(site, db.postIndex())
                repo.use {
                    withTimeout(60_000) {
                        suspend fun home() = coroutineScope {
                            val categories = async { repo.getCategories() }
                            check(repo.getHomePage().items.isNotEmpty() && categories.await().isNotEmpty())
                        }
                        suspend fun category() = check(repo.getCategoryPage("mrds").items.isNotEmpty())
                        println("coldMs=" + measureTime { home() }.inWholeMilliseconds)
                        println("coldMetrics=" + site.meter.metricsStream.value)
                        println("categoryMs=" + measureTime { category() }.inWholeMilliseconds)
                        val before = site.meter.metricsStream.value.requests
                        println("repeatHomeMs=" + measureTime { home() }.inWholeMilliseconds)
                        println("repeatCategoryMs=" + measureTime { category() }.inWholeMilliseconds)
                        assertEquals(before, site.meter.metricsStream.value.requests)
                        println("metrics=" + site.meter.metricsStream.value)
                    }
                }
            }
            SiteDirectory(FileOriginCache(dir.resolve("origin"))).use { restarted ->
                DefaultContentRepository(restarted, db.postIndex()).use { repo ->
                    val elapsed = measureTime { check(repo.getHomePage().items.isNotEmpty()) }
                    println("restartMs=" + elapsed.inWholeMilliseconds)
                    println("restartMetrics=" + restarted.meter.metricsStream.value)
                }
            }
        } finally {
            db.close()
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun followPublishedDomains() = runBlocking {
        val cache = Files.createTempFile("site-", ".txt")
        try {
            SiteDirectory(FileOriginCache(cache)).use { site ->
                suspend fun request(): String {
                    site.refresh()
                    val article = site.article("8316")
                    val post = article.post
                    assertTrue(post.id == "8316" && "火箭" in post.title && post.blocks.isNotEmpty())
                    val host = "https://" + article.host
                    val good = site.status().filter { it.failures == 0 && it.lastSuccessMs != null }
                    println("published=${site.lines.size} backup=${site.lines.count { it.backup }} healthy=${good.size}")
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
