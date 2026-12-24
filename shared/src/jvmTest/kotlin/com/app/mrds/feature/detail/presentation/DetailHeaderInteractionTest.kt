package com.app.mrds.feature.detail.presentation

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostLink
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DetailHeaderInteractionTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun authorAndTagsDispatchCallbacksInRegularAndFocusLayouts() = runBlocking {
        val detail = PostDetail(
            id = "1",
            title = "测试标题",
            author = "作者甲",
            authorId = "author-42",
            publishedAt = null,
            publishedLabel = "今天",
            categories = listOf(Category("life", "生活")),
            tags = listOf(PostLink("日本旅行", "https://mrds.com/tag/%E6%97%A5%E6%9C%AC%E6%97%85%E8%A1%8C/")),
            blocks = emptyList(),
            filteredNodes = 0,
        )

        for (focus in listOf(false, true)) {
            var clickedAuthor: Pair<String, String>? = null
            var clickedTag: Pair<String, String>? = null
            withContext(Dispatchers.Main) {
                val scene = ImageComposeScene(720, 420, coroutineContext = Dispatchers.Main) {
                    AppTheme(dynamicColor = false) {
                        DetailHeader(
                            detail = detail,
                            onCategory = { _, _ -> },
                            onTag = { slug, label -> clickedTag = slug to label },
                            onAuthor = { id, name -> clickedAuthor = id to name },
                            isFocus = focus,
                            isCompact = false,
                        )
                    }
                }
                try {
                    var root: SemanticsNode? = null
                    for (frameIndex in 0 until 6) {
                        scene.render((frameIndex + 1) * 100_000_000L).close()
                        val candidate = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
                        if (candidate != null && SemanticsQuery.findByText(candidate, "作者甲") != null) {
                            root = candidate
                        }
                        if (root != null) break
                        delay(30)
                    }
                    val currentRoot = root ?: error("Missing semantics root (focus=$focus)")
                    val authorNode = SemanticsQuery.findByText(currentRoot, "作者甲") ?: error("Author text missing")
                    assertTrue(SemanticsQuery.click(authorNode), "Author click not dispatched")
                    assertEquals("author-42" to "作者甲", clickedAuthor)

                    val tagNode = SemanticsQuery.findByText(currentRoot, "日本旅行") ?: error("Tag text missing")
                    assertTrue(SemanticsQuery.click(tagNode), "Tag chip click not dispatched")
                    assertEquals("日本旅行" to "日本旅行", clickedTag)
                } finally {
                    scene.close()
                }
            }
        }
    }
}
