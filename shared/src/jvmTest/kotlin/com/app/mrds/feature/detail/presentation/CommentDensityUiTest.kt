package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import com.app.mrds.core.SemanticsQuery
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommentDensityUiTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun rootPreviewShowsBadgesAndTotalRepliesAndExpandsToAllSix() = runBlocking {
        val grandchild = comment("g1", "孙层", "更深回复")
        val childA = comment("r1-a", "子层甲", "回复内容", children = listOf(grandchild))
        val childB = comment("r1-b", "子层乙", "另一条回复")
        val roots = listOf(
            comment("r0", "用户A", "第一条官方短评", isOfficial = true),
            comment("r1", "用户B", "第二条神评短评", isGod = true, children = listOf(childA, childB)),
            comment("r2", "用户C", "第三条短评"),
            comment("r3", "用户D", "第四条短评"),
            comment("r4", "用户E", "第五条短评"),
            comment("r5", "用户F", "第六条短评"),
        )
        val comments = CommentList(count = 600, topLevel = 6, items = roots)

        withContext(Dispatchers.Main) {
            val scene = ImageComposeScene(438, 900, coroutineContext = Dispatchers.Main) {
                AppTheme(dynamicColor = false) {
                    CommentsPane(
                        listState = rememberLazyListState(),
                        comments = comments,
                        isLoading = false,
                        postAuthor = "楼主本人",
                        isCompact = false,
                        onClose = {},
                    )
                }
            }
            try {
                val initialRoot = renderUntil(scene) { root ->
                    SemanticsQuery.findByText(root, "用户C") != null
                }
                assertNotNull(SemanticsQuery.findByText(initialRoot, "用户A"))
                assertNotNull(SemanticsQuery.findByText(initialRoot, "用户B"))
                assertNull(SemanticsQuery.findByText(initialRoot, "用户D"))
                assertNotNull(SemanticsQuery.findByText(initialRoot, "官方"))
                assertNotNull(SemanticsQuery.findByText(initialRoot, "神评"))
                // 2 条直接回复 + 1 条嵌套孙回复 = 3 条后代回复。
                assertNotNull(SemanticsQuery.findByText(initialRoot, "3 条回复"))
                assertNotNull(SemanticsQuery.findByText(initialRoot, "600"))

                val expandNode = SemanticsQuery.findByText(initialRoot, "展开全部 6 条讨论")
                    ?: error("Missing expand roots button")
                assertTrue(SemanticsQuery.click(expandNode), "Expand button click should dispatch")

                val expandedRoot = renderUntil(scene) { root ->
                    SemanticsQuery.findByText(root, "用户F") != null &&
                        SemanticsQuery.findByText(root, "收起讨论") != null
                }
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "用户D"))
                assertNotNull(SemanticsQuery.findByText(expandedRoot, "用户E"))
                assertNull(SemanticsQuery.findByText(expandedRoot, "展开全部 6 条讨论"))
            } finally {
                scene.close()
            }
        }
    }

    private suspend fun renderUntil(
        scene: ImageComposeScene,
        predicate: (SemanticsNode) -> Boolean,
    ): SemanticsNode {
        var lastRoot: SemanticsNode? = null
        repeat(20) { frameIndex ->
            scene.render((frameIndex + 1) * 100_000_000L).close()
            val root = scene.semanticsOwners.firstOrNull()?.rootSemanticsNode
            if (root != null) {
                lastRoot = root
                if (predicate(root)) return root
            }
            delay(25)
        }
        error("Timed out waiting for semantics content; last texts=${lastRoot?.let { SemanticsQuery.texts(it) }}")
    }

    private fun comment(
        id: String,
        author: String,
        text: String,
        isOfficial: Boolean = false,
        isGod: Boolean = false,
        children: List<PostComment> = emptyList(),
    ) = PostComment(
        id = id,
        parentId = "",
        text = text,
        createdAt = null,
        createdLabel = "2 分钟前",
        author = author,
        avatarUrl = null,
        isTop = false,
        isSystem = false,
        isOfficial = isOfficial,
        isGod = isGod,
        children = children,
    )
}
