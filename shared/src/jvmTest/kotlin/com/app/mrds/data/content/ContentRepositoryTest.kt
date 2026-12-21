package com.app.mrds.data.content

import androidx.room3.Room
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.network.HostValidator
import com.app.mrds.core.network.SiteDirectory
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ContentRepositoryTest {
    @Test
    fun fetchesHomeCategoriesDetailAndIndexesInRoom(): Unit = runBlocking {
        val dir = createTempDirectory("mrds-content-test").toFile()
        val db = createAppDatabase(Room.databaseBuilder<AppDatabase>(dir.resolve("content.db").absolutePath))
        var failDetail = false

        val mockClient = HttpClient(
            MockEngine { request ->
                val url = request.url.toString()
                when {
                    url == "https://seed.example/ybml.html" -> respond(
                        content = """
                            <html><body><div class="post-content">
                              <p>每日大赛永久地址: https://mrds.com</p>
                              <p>每日大赛最新网址: https://line1.example</p>
                            </div></body></html>
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "text/html"),
                    )
                    url == "https://line1.example" || url == "https://line1.example/" -> {
                        if ("line1.example/ybml.html" in url) {
                            respond("", HttpStatusCode.NotFound)
                        } else {
                            respond(
                                content = """
                                    <html><body>
                                      <a data-line="1" data-group="primary" data-base="https://line1.example" href="https://line1.example">Line 1</a>
                                      <nav><a href="https://line1.example/category/news/">新闻</a></nav>
                                      <article>
                                        <div class="post-card">
                                          <meta itemprop="url mainEntityOfPage" content="https://line1.example/archives/8316/" />
                                          <div class="post-card-title">测试标题</div>
                                          <div class="post-card-info">
                                            <span itemprop="author">编辑</span>
                                            <span itemprop="datePublished" content="2026-12-13T10:00:00Z"></span>
                                            <span>新闻</span>
                                          </div>
                                          <img src="https://pic.tukqxb.cn/cover.jpg" />
                                        </div>
                                      </article>
                                    </body></html>
                                """.trimIndent(),
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "text/html"),
                            )
                        }
                    }
                    url == "https://line1.example/archives/8316/" -> {
                        if (failDetail) throw IOException("simulated transport failure")
                        respond(
                            content = """
                                <html>
                                <head><meta itemprop="datePublished" content="2026-12-13T10:00:00Z" /></head>
                                <body>
                                  <h1 class="post-title">详情文章标题</h1>
                                  <div class="post-meta">
                                    <a href="https://line1.example/author/42/">作者42</a>
                                    <a href="https://line1.example/category/news/">新闻</a>
                                  </div>
                                  <article class="post-content" itemprop="articleBody">
                                    <p>正文第一段</p>
                                    <img src="https://pic.tukqxb.cn/img1.jpg" alt="图1" />
                                    <div class="dplayer" data-video_id="vid8316" data-config='{"video":{"url":"https://hls.ohjzmm.cn/8316/index.m3u8","type":"hls"}}'></div>
                                    <div class="tags"><a href="https://line1.example/tag/live/">现场</a></div>
                                  </article>
                                </body></html>
                            """.trimIndent(),
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/html"),
                        )
                    }
                    url == "https://line1.example/comment/8316.json" -> respond(
                        content = """[{"coid":"1","parent":"0","text":"沙发","date":"2026-12-13 10:05:00","author":"读者","is_top":"0","is_system":"0","is_official":"0","is_god":"0","children":[]}]""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            },
        ) {
            expectSuccess = true
            followRedirects = false
        }

        val directory = SiteDirectory(
            hostValidator = HostValidator { true },
            httpClient = mockClient,
            seedOrigin = "https://seed.example",
        )
        val fixedClock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)
        }
        val repo = DefaultContentRepository(directory, db.postIndex(), fixedClock)

        try {
            val home = repo.getHomePage()
            assertEquals(1, home.items.size)
            assertEquals("8316", home.items.single().id)
            assertEquals(Instant.parse("2026-12-13T10:00:00Z"), home.items.single().publishedAt)

            val categories = repo.getCategories()
            assertEquals("news", categories.single().slug)

            val detail = repo.getPostDetail("8316")
            assertEquals("详情文章标题", detail.title)
            assertEquals("作者42", detail.author)
            assertEquals(3, detail.blocks.size)
            val imageBlock = detail.blocks.filterIsInstance<PostBlock.Image>().single()
            assertTrue(imageBlock.mediaId.startsWith("img-"))
            assertEquals(imageBlock.blockId, detail.blocks[1].blockId)
            val videoBlock = detail.blocks.filterIsInstance<PostBlock.Video>().single()
            assertEquals("vid8316", videoBlock.mediaId)
            assertEquals(VideoFormat.HLS, videoBlock.sources.single().format)
            assertEquals(VideoQuality.H264, videoBlock.sources.single().quality)

            val indexed = repo.getIndexedPostStream("8316").first()
            assertNotNull(indexed)
            assertEquals("详情文章标题", indexed.title)

            val comments = repo.getPostComments("8316")
            assertEquals(1, comments.count)
            assertEquals("沙发", comments.items.single().text)

            failDetail = true
            assertEquals(detail, repo.getPostDetail("8316"))
            assertFailsWith<Throwable> {
                repo.getPostDetail("8316", forceRefresh = true)
            }
        } finally {
            repo.close()
            directory.close()
            mockClient.close()
            db.close()
            dir.deleteRecursively()
        }
    }
}
