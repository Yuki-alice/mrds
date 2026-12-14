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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

internal class DefaultContentRepository(
    private val siteDirectory: SiteDirectory,
    private val postIndexDao: PostIndexDao,
    private val clock: Clock = Clock.System,
) : ContentRepository {

    override suspend fun getHomePage(page: Int): PostPage {
        require(page >= 1) { "page must be >= 1" }
        val path = if (page == 1) "/" else "/page/$page/"
        return siteDirectory.get(path) { html, url ->
            ListParser.parse(html, url).toDomain()
        }
    }

    override suspend fun getCategories(): List<Category> =
        siteDirectory.get("/") { html, _ ->
            PageParsers.parseCategories(html).map { it.toDomain() }
        }

    override suspend fun getCategoryPage(slug: String, page: Int): PostPage {
        require(slug.isNotBlank()) { "slug must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = slug.trim().encodeURLPathPart()
        val path = if (page == 1) "/category/$encoded/" else "/category/$encoded/$page/"
        return siteDirectory.get(path) { html, url ->
            ListParser.parse(html, url).toDomain()
        }
    }

    override suspend fun searchPosts(query: String, page: Int): PostPage {
        require(query.isNotBlank()) { "query must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = query.trim().encodeURLPathPart()
        val path = if (page == 1) "/search/$encoded/" else "/search/$encoded/$page/"
        return siteDirectory.get(path) { html, url ->
            ListParser.parse(html, url).toDomain()
        }
    }

    override suspend fun getTagPage(slug: String, page: Int): PostPage {
        require(slug.isNotBlank()) { "slug must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = slug.trim().encodeURLPathPart()
        val path = if (page == 1) "/tag/$encoded/" else "/tag/$encoded/$page/"
        return siteDirectory.get(path) { html, url ->
            ListParser.parse(html, url).toDomain()
        }
    }

    override suspend fun getAuthorPage(authorId: String, page: Int): PostPage {
        require(authorId.isNotBlank()) { "authorId must not be blank" }
        require(page >= 1) { "page must be >= 1" }
        val encoded = authorId.trim().encodeURLPathPart()
        val path = if (page == 1) "/author/$encoded/" else "/author/$encoded/$page/"
        return siteDirectory.get(path) { html, url ->
            ListParser.parse(html, url).toDomain()
        }
    }

    override suspend fun getArchiveIndexPage(page: Int): ArchiveIndexPage {
        require(page >= 1) { "page must be >= 1" }
        val path = if (page == 1) "/archives.html" else "/archives/page/$page/"
        return siteDirectory.get(path) { html, url ->
            PageParsers.parseArchives(html, url).toDomain()
        }
    }

    override suspend fun getPostDetail(postId: String): PostDetail {
        val article = siteDirectory.article(postId.trim())
        val detail = article.post.toDomain()
        postIndexDao.upsert(detail.toIndexEntry(clock.now()))
        return detail
    }

    override suspend fun getPostComments(postId: String): CommentList {
        val cleanId = postId.trim()
        require(POST_ID_REGEX.matches(cleanId)) { "Invalid postId: $postId" }
        return siteDirectory.get("/comment/$cleanId.json") { json, _ ->
            CommentsParser.parse(json).toDomain()
        }
    }

    override fun getIndexedPostStream(postId: String): Flow<PostSummary?> =
        postIndexDao.observeById(postId).map { it?.toDomain() }

    private companion object {
        val POST_ID_REGEX = Regex("""[0-9]+""")
    }
}
