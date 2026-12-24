package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.PostComment
import com.app.mrds.core.ui.adaptive.PaneBackHandler
import com.app.mrds.core.ui.component.EmptyState
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import com.app.mrds.feature.detail.presentation.model.CommentBadge
import com.app.mrds.feature.detail.presentation.model.commentBadgeLabel
import com.app.mrds.feature.detail.presentation.model.commentBadges
import com.app.mrds.feature.detail.presentation.model.countDescendantReplies
import com.app.mrds.feature.detail.presentation.model.previewRootComments

/**
 * 无头像高密度评论区（DESIGN_SPEC §1）：
 * - 宽屏右侧 438dp 面板；header「评论 N」+「最热/最新」排序 + close；
 * - 昵称 + 徽标 + 同行右侧时间、紧凑正文、递归总回复数入口；
 * - 根评论默认预览前 3 条并可展开/收起；回复按 path 栈逐级进入并保留每层滚动位置；
 * - 只有读取能力：无后端的发布输入框、点赞、回复动作全部隐藏。
 */
@Composable
internal fun CommentsPane(
    listState: LazyListState,
    comments: CommentList?,
    isLoading: Boolean,
    postAuthor: String?,
    isCompact: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var path by remember(comments) { mutableStateOf(emptyList<String>()) }
    var newest by remember { mutableStateOf(false) }
    var expandedRoots by rememberSaveable(comments) { mutableStateOf(false) }
    val levelStates = remember { mutableMapOf<String, LazyListState>() }
    val rootItems = comments?.items.orEmpty()
    val current = if (path.isEmpty()) null else findComment(rootItems, path.last())
    val baseItems = if (path.isEmpty()) rootItems else current?.children.orEmpty()
    val ordered = remember(baseItems, newest) {
        if (newest) baseItems.sortedByDescending { it.createdAt } else baseItems
    }
    val visibleItems = if (path.isEmpty()) {
        previewRootComments(ordered, expandedRoots, limit = 3)
    } else {
        ordered
    }
    val stateKey = path.joinToString("/")
    val activeState = if (path.isEmpty()) listState else remember(stateKey) {
        levelStates.getOrPut(stateKey) { LazyListState() }
    }
    PaneBackHandler(enabled = path.isNotEmpty() || !isCompact) {
        if (path.isNotEmpty()) path = path.dropLast(1) else onClose()
    }

    Column(modifier) {
        CommentsHeader(
            isReply = path.isNotEmpty(),
            count = if (path.isEmpty()) comments?.count ?: rootItems.size else baseItems.size,
            newest = newest,
            isCompact = isCompact,
            onBack = { if (path.isNotEmpty()) path = path.dropLast(1) },
            onToggleSort = { newest = !newest },
            onClose = onClose,
        )
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

        when {
            isLoading && rootItems.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            comments == null || (path.isEmpty() && rootItems.isEmpty()) -> EmptyState(
                title = "暂无评论",
                icon = AppIcons.ChatBubble,
            )
            path.isNotEmpty() && current == null -> EmptyState(
                title = "这条评论已不存在",
                icon = AppIcons.ChatBubble,
            )
            ordered.isEmpty() -> EmptyState(title = "还没有回复", icon = AppIcons.ChatBubble)
            else -> Column(modifier = Modifier.fillMaxSize()) {
                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                }
                LazyColumn(
                    state = activeState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    if (path.isNotEmpty() && current != null) {
                        item(key = "original-${current.id}", contentType = "original") {
                            OriginalComment(
                                comment = current,
                                postAuthor = postAuthor,
                            )
                        }
                    }
                    itemsIndexed(
                        items = visibleItems,
                        key = { _, c -> "c-${c.id}" },
                        contentType = { _, _ -> "comment" },
                    ) { index, comment ->
                        CommentRow(
                            comment = comment,
                            postAuthor = postAuthor,
                            showDivider = index < visibleItems.lastIndex,
                            onOpenReplies = { path = path + comment.id },
                        )
                    }
                    if (path.isEmpty() && ordered.size > 3) {
                        item(key = "__expand_roots__", contentType = "footer") {
                            FilledTonalButton(
                                onClick = { expandedRoots = !expandedRoots },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp, vertical = 8.dp)
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = if (expandedRoots) {
                                        "收起讨论"
                                    } else {
                                        "展开全部 ${ordered.size} 条讨论"
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentsHeader(
    isReply: Boolean,
    count: Int,
    newest: Boolean,
    isCompact: Boolean,
    onBack: () -> Unit,
    onToggleSort: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isCompact) 58.dp else 70.dp)
            .padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isReply) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                AppIcon(AppIcons.ArrowBack, contentDescription = "返回上一级", modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = if (isReply) "回复" else "评论",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = onToggleSort,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { selected = newest },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            AppIcon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = if (newest) "最新" else "最热", style = MaterialTheme.typography.labelLarge)
        }
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            AppIcon(AppIcons.Close, contentDescription = "关闭评论", modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun OriginalComment(
    comment: PostComment,
    postAuthor: String?,
) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        CommentRow(
            comment = comment,
            postAuthor = postAuthor,
            showDivider = true,
            onOpenReplies = null,
        )
    }
}

@Composable
private fun CommentRow(
    comment: PostComment,
    postAuthor: String?,
    showDivider: Boolean,
    onOpenReplies: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val badges = commentBadges(comment, postAuthor)
    val totalReplies = countDescendantReplies(comment)
    val time = comment.createdLabel?.takeIf { it.isNotBlank() }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = comment.author?.takeIf { it.isNotBlank() } ?: "匿名",
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (badges.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        CommentBadgeRow(badges = badges)
                    }
                }
                if (time != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = time,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
                color = colors.onSurface,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            if (onOpenReplies != null && totalReplies > 0) {
                TextButton(
                    onClick = onOpenReplies,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(text = "$totalReplies 条回复", style = MaterialTheme.typography.labelLarge)
                    AppIcon(
                        symbol = AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
        }
    }
}

@Composable
private fun CommentBadgeRow(badges: List<CommentBadge>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            val (container, content) = badgeColors(badge)
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = container,
                contentColor = content,
            ) {
                Text(
                    text = commentBadgeLabel(badge),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun badgeColors(badge: CommentBadge): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when (badge) {
        CommentBadge.AUTHOR, CommentBadge.OFFICIAL -> colors.primaryContainer to colors.onPrimaryContainer
        CommentBadge.TOP -> colors.secondaryContainer to colors.onSecondaryContainer
        CommentBadge.GOD -> colors.tertiaryContainer to colors.onTertiaryContainer
        CommentBadge.SYSTEM -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
}

private fun findComment(nodes: List<PostComment>, id: String): PostComment? {
    for (node in nodes) {
        if (node.id == id) return node
        findComment(node.children, id)?.let { return it }
    }
    return null
}
