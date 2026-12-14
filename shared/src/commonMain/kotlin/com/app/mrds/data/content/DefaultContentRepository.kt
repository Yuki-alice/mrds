package com.app.mrds.data.content

import com.app.mrds.core.database.PostIndexDao
import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.network.SiteDirectory
import com.app.mrds.core.parser.CommentsParser
import com.app.mrds.core.parser.ListParser
import com.app.mrds.core.parser.PageParsers
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

internal class DefaultContentRepository(
    private val siteDirectory: SiteDirectory,
    private val postIndexDao: PostIndexDao,
    private val clock: Clock = Clock.System,
) : ContentRepository, AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private class Home(val posts: PostPage, val categories: List<Category>)
    private val home = ContentCache<Home>(scope, siteDirectory.meter, 1, 60_000, 240_000)
    private val lists = ContentCache<PostPage>(scope, siteDirectory.meter, 24, 90_000, 210_000)
    private val archives = ContentCache<ArchiveIndexPage>(scope, siteDirectory.meter, 4, 120_000, 180_000)
    private val details = ContentCache<PostDetail>(scope, siteDirectory.meter, 8, 120_000, 0)
    private val comments = ContentCache<CommentList>(scope, siteDirectory.meter, 6, 30_000, 60_000)

    override fun close() = scope.cancel()

    private suspend fun home(force: Boolean = false) = home.get("/", force) {
        siteDirectory.get("/") { html, url ->
            Home(ListParser.parse(html, url).toDomain(), PageParsers.parseCategories(html).map { it.toDomain() })
        }
    }

    override suspend fun getHomePage(page: Int, forceRefresh: Boolean): PostPage {
        require(page >= 1) { "page must be >= 1" }
        if (page == 1) return home(forceRefresh).posts
        val path = "/page/$page/"
        return listPage(path, forceRefresh)
    }

    override suspend fun getCategories(): List<Category> = home().categories

    private suspend fun listPage(path: String, force: Boolean) = lists.get(path, force) {
        siteDirectory.get(path) { html, url -> ListParser.parse(html, url).toDomain() }
    }

    override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage {
        require(slug.isNotBlank()) { "slug must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = slug.trim().encodeURLPathPart()
        val path = if (page == 1) "/category/$encoded/" else "/category/$encoded/$page/"
        return listPage(path, forceRefresh)
    }

    override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage {
        require(query.isNotBlank()) { "query must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = query.trim().encodeURLPathPart()
        val path = if (page == 1) "/search/$encoded/" else "/search/$encoded/$page/"
        return listPage(path, forceRefresh)
    }

    override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage {
        require(slug.isNotBlank()) { "slug must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = slug.trim().encodeURLPathPart()
        val path = if (page == 1) "/tag/$encoded/" else "/tag/$encoded/$page/"
        return listPage(path, forceRefresh)
    }

    override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage {
        require(authorId.isNotBlank()) { "authorId must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = authorId.trim().encodeURLPathPart()
        val path = if (page == 1) "/author/$encoded/" else "/author/$encoded/$page/"
        return listPage(path, forceRefresh)
    }

    override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage {
        require(page >= 1) { "page must be >= 1" }
        val path = if (page == 1) "/archives.html" else "/archives/page/$page/"
        return archives.get(path, forceRefresh) {
            siteDirectory.get(path) { html, url -> PageParsers.parseArchives(html, url).toDomain() }
        }
    }

    override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail {
        val id = postId.trim()
        return details.get(id, forceRefresh) {
            val detail = siteDirectory.article(id).post.toDomain()
            postIndexDao.upsert(detail.toIndexEntry(clock.now()))
            detail
        }
    }

    override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList {
        val cleanId = postId.trim()
        require(POST_ID_REGEX.matches(cleanId)) { "Invalid postId: $postId" }
        return comments.get(cleanId, forceRefresh) {
            siteDirectory.get("/comment/$cleanId.json") { json, _ -> CommentsParser.parse(json).toDomain() }
        }
    }

    override fun getIndexedPostStream(postId: String): Flow<PostSummary?> =
        postIndexDao.observeById(postId).map { it?.toDomain() }

    private companion object {
        val POST_ID_REGEX = Regex("""[0-9]+""")
    }
}
