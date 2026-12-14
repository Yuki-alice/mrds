package com.app.mrds.core.domain

import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import kotlinx.coroutines.flow.Flow

interface ContentRepository {
    suspend fun getHomePage(page: Int = 1, forceRefresh: Boolean = false): PostPage

    suspend fun getCategories(): List<Category>

    suspend fun getCategoryPage(slug: String, page: Int = 1, forceRefresh: Boolean = false): PostPage

    suspend fun searchPosts(query: String, page: Int = 1, forceRefresh: Boolean = false): PostPage

    suspend fun getTagPage(slug: String, page: Int = 1, forceRefresh: Boolean = false): PostPage

    suspend fun getAuthorPage(authorId: String, page: Int = 1, forceRefresh: Boolean = false): PostPage

    suspend fun getArchiveIndexPage(page: Int = 1, forceRefresh: Boolean = false): ArchiveIndexPage

    suspend fun getPostDetail(postId: String, forceRefresh: Boolean = false): PostDetail

    suspend fun getPostComments(postId: String, forceRefresh: Boolean = false): CommentList

    fun getIndexedPostStream(postId: String): Flow<PostSummary?>
}
