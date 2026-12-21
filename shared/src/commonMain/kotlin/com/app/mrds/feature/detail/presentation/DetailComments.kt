package com.app.mrds.feature.detail.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/**
 * 评论区（MRDS Complete §C / wide-comments / replies）：
 * - 宽屏右侧 438dp 面板；header「评论 N」+「最热」+ close X；
 * - 条目：圆形首字头像（柔和底色轮换）、昵称、正文 15.5sp、时间 + 「N 条回复 >」，细线分隔；
 * - 回复二级展开（path 栈），逐层返回保留每层滚动位置；
 * - 只有读取能力：无后端的发布输入框、点赞、回复动作全部隐藏（详见交付报告）。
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
    val levelStates = remember { mutableMapOf<String, LazyListState>() }
    val rootItems = comments?.items.orEmpty()
    val current = if (path.isEmpty()) null else findComment(rootItems, path.last())
    val baseItems = if (path.isEmpty()) rootItems else current?.children.orEmpty()
    val ordered = remember(baseItems, newest) {
        if (newest) baseItems.sortedByDescending { it.createdAt } else baseItems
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
            isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
            else -> LazyColumn(
                state = activeState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (path.isNotEmpty() && current != null) {
                    item(key = "original-${current.id}", contentType = "original") {
                        OriginalComment(
                            comment = current,
                            postAuthor = postAuthor,
                            isCompact = isCompact,
                        )
                    }
                }
                itemsIndexed(
                    items = ordered,
                    key = { _, c -> "c-${c.id}" },
                    contentType = { _, _ -> "comment" },
                ) { index, comment ->
                    CommentRow(
                        comment = comment,
                        postAuthor = postAuthor,
                        paletteIndex = index,
                        isCompact = isCompact,
                        showDivider = index < ordered.lastIndex,
                        onOpenReplies = { path = path + comment.id },
                    )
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
            .padding(start = 24.dp, end = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isReply) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
                AppIcon(AppIcons.ArrowBack, contentDescription = "返回上一级", modifier = Modifier.size(24.dp))
            }
        }
        Text(
            text = if (isReply) "回复" else "评论",
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = count.toString(),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleSort)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            AppIcon(AppIcons.Sort, contentDescription = null, modifier = Modifier.size(19.dp), tint = colors.onSurface)
            Text(
                text = if (newest) "最新" else "最热",
                fontSize = 14.sp,
                color = colors.onSurface,
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.size(42.dp)) {
            AppIcon(AppIcons.Close, contentDescription = "关闭评论", modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun OriginalComment(
    comment: PostComment,
    postAuthor: String?,
    isCompact: Boolean,
) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        CommentRow(
            comment = comment,
            postAuthor = postAuthor,
            paletteIndex = 0,
            isCompact = isCompact,
            showDivider = false,
            onOpenReplies = null,
        )
    }
}

@Composable
private fun CommentRow(
    comment: PostComment,
    postAuthor: String?,
    paletteIndex: Int,
    isCompact: Boolean,
    showDivider: Boolean,
    onOpenReplies: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isCompact) 20.dp else 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (isCompact) 16.dp else 22.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            CommentAvatar(name = comment.author, paletteIndex = paletteIndex, isCompact = isCompact)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.author?.takeIf { it.isNotBlank() } ?: "匿名",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val isAuthor = postAuthor != null && comment.author == postAuthor
                    if (isAuthor) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(4.dp), color = colors.primaryContainer) {
                            Text(
                                text = "作者",
                                fontSize = 11.sp,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (comment.isTop) {
                        Spacer(Modifier.width(8.dp))
                        Text(text = "置顶", fontSize = 11.sp, color = colors.primary)
                    }
                }
                Text(
                    text = comment.text,
                    fontSize = if (isCompact) 15.sp else 15.5.sp,
                    lineHeight = ((if (isCompact) 15f else 15.5f) * 1.75f).sp,
                    color = colors.onSurface,
                    modifier = Modifier.padding(top = if (isCompact) 4.dp else 6.dp),
                )
                Row(
                    modifier = Modifier.padding(top = if (isCompact) 8.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(17.dp),
                ) {
                    val time = comment.createdLabel?.takeIf { it.isNotBlank() }
                    if (time != null) {
                        Text(text = time, fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    if (onOpenReplies != null && comment.children.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = onOpenReplies),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${comment.children.size} 条回复",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primary,
                            )
                            AppIcon(
                                AppIcons.ChevronRight,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant)
        }
    }
}

@Composable
private fun CommentAvatar(name: String?, paletteIndex: Int, isCompact: Boolean) {
    val size = if (isCompact) 34.dp else 37.dp
    val palette = avatarPalette()
    val colors = palette[paletteIndex % palette.size]
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(colors.first),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name?.trim()?.firstOrNull()?.toString() ?: "匿",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.second,
        )
    }
}

private fun avatarPalette(): List<Pair<Color, Color>> = listOf(
    Color(0xFFB8EFDD) to Color(0xFF054B3D),
    Color(0xFFF6E2CD) to Color(0xFF7E512A),
    Color(0xFFDCE6FF) to Color(0xFF45577F),
    Color(0xFFF3DBE4) to Color(0xFF784757),
    Color(0xFFE6EAC9) to Color(0xFF596328),
)

private fun findComment(nodes: List<PostComment>, id: String): PostComment? {
    for (node in nodes) {
        if (node.id == id) return node
        findComment(node.children, id)?.let { return it }
    }
    return null
}
