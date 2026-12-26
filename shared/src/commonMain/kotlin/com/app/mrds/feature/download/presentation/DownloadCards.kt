package com.app.mrds.feature.download.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.ui.component.formatBytes
import com.app.mrds.core.ui.icon.AppIcon
import com.app.mrds.core.ui.icon.AppIcons
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import okio.Path
import okio.Path.Companion.toPath

internal data class QueueSummary(
    val activeTransfers: Int,
    val paused: Int,
    val failed: Int,
    val cancelled: Int,
)

/** Breaks top-level tasks down by actionable status so transfer, pause and failure counts are never mixed. */
internal fun summarizeDownloadTasks(tasks: List<DownloadTask>): QueueSummary {
    var active = 0
    var paused = 0
    var failed = 0
    var cancelled = 0
    tasks.forEach { task ->
        when (task.state) {
            DownloadState.QUEUED, DownloadState.RUNNING -> active++
            DownloadState.PAUSED -> paused++
            DownloadState.FAILED -> failed++
            DownloadState.CANCELLED -> cancelled++
            DownloadState.COMPLETED -> Unit
        }
    }
    return QueueSummary(active, paused, failed, cancelled)
}

// ---------------------------------------------------------------------------
// Shared little pieces
// ---------------------------------------------------------------------------

/** 归档内图片文件的本地缩略图（Coil 读本地绝对路径）。 */
@Composable
internal fun ArchiveThumbnail(relative: String, files: ArchiveFileSystem, loader: ArticleImageLoader) {
    key(relative) {
        val local by produceState<Path?>(null, files) {
            value = try {
                files.resolveAbsolutePath(relative).toPath()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // Keep the media icon if the archived file cannot be opened.
            }
        }
        local?.let { path ->
            AsyncImage(
                model = path,
                imageLoader = loader.coil,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 7dp 圆角的小封面。没有封面路径（或载入失败）时留一个浅色底和类型图标。 */
@Composable
internal fun DownloadArtwork(
    path: String?,
    thumbnail: @Composable (String) -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 7.dp,
    placeholder: AppIcons = AppIcons.Image,
) {
    Box(
        modifier.clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(placeholder, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
        if (path != null) thumbnail(path)
    }
}

/** 4/6dp 高的细进度条（.meter in the design）。 */
@Composable
internal fun DownloadMeter(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val bar = RoundedCornerShape(5.dp)
    Box(
        modifier.fillMaxWidth().height(height).clip(bar).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(height).clip(bar)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

internal fun DownloadTask.isVideoKind(): Boolean =
    kind == DownloadKind.VIDEO_HLS || kind == DownloadKind.VIDEO_MP4

internal fun DownloadTask.typeLabel(): String = when {
    kind == DownloadKind.POST -> "整帖"
    kind == DownloadKind.IMAGE -> "图片"
    else -> "视频"
}

internal fun DownloadTask.stateLabel(): String = when (state) {
    DownloadState.RUNNING -> "下载中"
    DownloadState.QUEUED -> "等待中"
    DownloadState.PAUSED -> "已暂停"
    DownloadState.FAILED -> "下载失败"
    DownloadState.CANCELLED -> "已取消"
    DownloadState.COMPLETED -> "已完成"
}

internal fun DownloadTask.progressFraction(): Float {
    val total = totalBytes?.takeIf { it > 0L } ?: return 0f
    return (bytesDownloaded.toFloat() / total).coerceIn(0f, 1f)
}

/** 设计稿里「151 / 236 MB」的写法：同单位时前一个省略单位。 */
internal fun amountLabel(done: Long, total: Long?): String {
    if (total == null || total <= 0L) return formatBytes(done)
    val totalText = formatBytes(total)
    val doneText = formatBytes(done)
    val totalUnit = totalText.substringAfterLast(' ', "")
    val doneUnit = doneText.substringAfterLast(' ', "")
    return if (totalUnit == doneUnit && totalUnit.isNotEmpty()) {
        "${doneText.substringBeforeLast(' ')} / $totalText"
    } else {
        "$doneText / $totalText"
    }
}

internal fun ArchiveIntegrity.displayLabel(): String? = when (this) {
    ArchiveIntegrity.COMPLETE -> null
    ArchiveIntegrity.PARTIAL -> "部分下载"
    ArchiveIntegrity.MISSING -> "文件缺失"
    ArchiveIntegrity.NEEDS_REPAIR -> "需要修复"
}

/** 列表用「今天 / 昨天 / N 天前」。 */
internal fun archivedDayLabel(archivedAt: Instant, now: Instant = Clock.System.now()): String {
    val days = (now - archivedAt).inWholeDays
    return when {
        days < 1 -> "今天"
        days < 2 -> "昨天"
        days < 7 -> "${days} 天前"
        else -> "${days} 天前"
    }
}

/** 详情元信息用「N 分钟前 / N 小时前 / N 天前」。 */
internal fun archivedRelativeLabel(archivedAt: Instant, now: Instant = Clock.System.now()): String {
    val diff = now - archivedAt
    return when {
        diff.inWholeMinutes < 1 -> "刚刚"
        diff.inWholeMinutes < 60 -> "${diff.inWholeMinutes} 分钟前"
        diff.inWholeHours < 24 -> "${diff.inWholeHours} 小时前"
        diff.inWholeDays < 7 -> "${diff.inWholeDays} 天前"
        else -> "${diff.inWholeDays} 天前"
    }
}

// ---------------------------------------------------------------------------
// 已下载列表的 fileRow
// ---------------------------------------------------------------------------

@Composable
internal fun DownloadedFileRow(
    post: OfflineArchive,
    compact: Boolean,
    selected: Boolean,
    coverPath: String?,
    thumbnail: @Composable (String) -> Unit,
    onClick: () -> Unit,
    onOpenPost: () -> Unit,
    onRequestDelete: () -> Unit,
    onReconcile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val warning = post.integrity.displayLabel()
    val meta = buildString {
        append(post.downloadedItemType().label)
        append(" · ")
        append(formatBytes(post.totalBytes))
        append(" · ")
        append(archivedDayLabel(post.archivedAt))
    }
    val padH = if (compact) 20.dp else 30.dp
    val padV = if (compact) 16.dp else 18.dp

    Box(
        Modifier.fillMaxWidth()
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        ) {
            if (compact) {
                DownloadArtwork(
                    coverPath, thumbnail,
                    Modifier.width(96.dp).height(74.dp),
                    placeholder = when (post.downloadedItemType()) {
                        DownloadedItemType.VIDEO -> AppIcons.VideoLibrary
                        DownloadedItemType.IMAGE -> AppIcons.Image
                        DownloadedItemType.POST -> AppIcons.Description
                    },
                )
            } else {
                DownloadArtwork(
                    coverPath, thumbnail,
                    Modifier.width(125.dp).aspectRatio(1.48f),
                    placeholder = when (post.downloadedItemType()) {
                        DownloadedItemType.VIDEO -> AppIcons.VideoLibrary
                        DownloadedItemType.IMAGE -> AppIcons.Image
                        DownloadedItemType.POST -> AppIcons.Description
                    },
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    post.title,
                    fontSize = if (compact) 16.sp else 17.sp,
                    lineHeight = if (compact) 23.sp else 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (compact) 6.dp else 9.dp))
                Text(
                    meta,
                    fontSize = if (compact) 12.sp else 13.sp,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (warning != null) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AppIcon(AppIcons.ErrorOutline, null, Modifier.size(14.dp))
                            Text(warning, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(if (compact) 36.dp else 40.dp)) {
                    AppIcon(AppIcons.MoreVert, contentDescription = "管理下载", tint = colors.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("打开原文") }, onClick = { menu = false; onOpenPost() })
                    DropdownMenuItem(text = { Text("校验完整性") }, onClick = { menu = false; onReconcile() })
                    DropdownMenuItem(
                        text = { Text("删除本地内容", color = colors.error) },
                        onClick = { menu = false; onRequestDelete() },
                    )
                }
            }
        }
        if (selected) {
            Box(Modifier.matchParentSize()) {
                Box(Modifier.align(Alignment.CenterStart).width(4.dp).fillMaxHeight().background(colors.primary))
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

// ---------------------------------------------------------------------------
// 下载中任务 row
// ---------------------------------------------------------------------------

@Composable
internal fun DownloadTaskRow(
    task: DownloadTask,
    compact: Boolean,
    selected: Boolean,
    coverPath: String?,
    thumbnail: @Composable (String) -> Unit,
    onClick: () -> Unit,
    onAction: (DownloadUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val progress = task.progressFraction()
    val percent = (progress * 100).toInt()
    val meta = if (task.totalBytes != null && task.totalBytes > 0L) {
        "${task.stateLabel()} · $percent%　${amountLabel(task.bytesDownloaded, task.totalBytes)}"
    } else {
        "${task.stateLabel()} · ${formatBytes(task.bytesDownloaded)}"
    }
    val isFailure = task.state == DownloadState.FAILED
    val isRetryState = isFailure || task.state == DownloadState.CANCELLED
    val toggle: Pair<AppIcons, DownloadUiAction>? = when (task.state) {
        DownloadState.RUNNING, DownloadState.QUEUED -> AppIcons.Pause to DownloadUiAction.PauseTask(task.taskId)
        DownloadState.PAUSED -> AppIcons.PlayArrow to DownloadUiAction.ResumeTask(task.taskId)
        else -> null
    }
    val toggleLabel = when (task.state) {
        DownloadState.PAUSED -> "继续"
        else -> "暂停"
    }

    val padH = if (compact) 20.dp else 30.dp
    val padV = if (compact) 16.dp else 18.dp

    Box(
        Modifier.fillMaxWidth()
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp),
        ) {
            if (compact) {
                DownloadArtwork(
                    coverPath, thumbnail, Modifier.width(96.dp).height(74.dp),
                    placeholder = if (task.isVideoKind()) AppIcons.VideoLibrary else AppIcons.Description,
                )
            } else {
                DownloadArtwork(
                    coverPath, thumbnail, Modifier.width(125.dp).aspectRatio(1.48f),
                    placeholder = if (task.isVideoKind()) AppIcons.VideoLibrary else AppIcons.Description,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    task.title,
                    fontSize = if (compact) 16.sp else 17.sp,
                    lineHeight = if (compact) 23.sp else 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        isFailure -> colors.error
                        selected -> colors.onSecondaryContainer
                        else -> colors.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(if (compact) 6.dp else 9.dp))
                Text(
                    meta,
                    fontSize = if (compact) 12.sp else 13.sp,
                    color = when {
                        isFailure -> colors.error
                        selected -> colors.onSecondaryContainer
                        else -> colors.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isFailure) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(AppIcons.ErrorOutline, null, Modifier.size(15.dp), tint = colors.error)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            task.failureReason?.takeIf { it.isNotBlank() } ?: "下载中断，请检查网络后重试",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    DownloadMeter(progress, height = 4.dp)
                }
            }
            if (isRetryState) {
                TextButton(
                    onClick = { onAction(DownloadUiAction.RetryTask(task.taskId)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("重试", color = if (selected) colors.onSecondaryContainer else colors.primary, fontSize = 14.sp)
                }
            } else if (toggle != null) {
                IconButton(
                    onClick = { onAction(toggle.second) },
                    modifier = Modifier.size(if (compact) 44.dp else 48.dp),
                ) {
                    AppIcon(toggle.first, contentDescription = toggleLabel, tint = colors.onSurface)
                }
            }
        }
        if (selected) {
            Box(Modifier.matchParentSize()) {
                Box(Modifier.align(Alignment.CenterStart).width(4.dp).fillMaxHeight().background(colors.primary))
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

// ---------------------------------------------------------------------------
// 右侧 / 下一级的「离线内容」
// ---------------------------------------------------------------------------

@Composable
internal fun OfflineDetailPane(
    post: OfflineArchive,
    compact: Boolean,
    thumbnail: @Composable (String) -> Unit,
    coverPath: String?,
    firstImageMediaId: String?,
    firstVideoMediaId: String?,
    onBack: (() -> Unit)?,
    onAction: (DownloadUiAction) -> Unit,
    onRequestDelete: () -> Unit,
    onReconcile: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = post.downloadedItemType()
    val repairMediaId = when (type) {
        DownloadedItemType.IMAGE -> firstImageMediaId
        DownloadedItemType.VIDEO -> firstVideoMediaId
        DownloadedItemType.POST -> null
    }
    val padH = if (compact) 20.dp else 44.dp
    Column(Modifier.fillMaxSize()) {
        DetailTopBar(
            title = "离线内容",
            compact = compact,
            onBack = onBack,
            onOpenPost = { onAction(DownloadUiAction.OpenPost(post.postId, post.title)) },
            onReconcile = onReconcile,
            onDelete = onRequestDelete,
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = padH),
        ) {
            Spacer(Modifier.height(if (compact) 10.dp else 27.dp))
            if (coverPath != null) {
                DownloadArtwork(
                    coverPath, thumbnail,
                    Modifier.fillMaxWidth().aspectRatio(if (compact) 1.58f else 2.1f),
                    radius = 8.dp,
                    placeholder = when (type) {
                        DownloadedItemType.VIDEO -> AppIcons.VideoLibrary
                        DownloadedItemType.IMAGE -> AppIcons.Image
                        DownloadedItemType.POST -> AppIcons.Description
                    },
                )
                Spacer(Modifier.height(if (compact) 18.dp else 23.dp))
            }
            Text(
                post.title,
                color = colors.onSurface,
                fontSize = if (compact) 23.sp else 25.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = if (compact) 32.sp else 34.sp,
            )
            Spacer(Modifier.height(8.dp))
            DetailMetaLine(post, compact)
            if (post.bodyText.isNotBlank()) {
                Spacer(Modifier.height(if (compact) 14.dp else 18.dp))
                Text(
                    post.bodyText,
                    color = colors.onSurfaceVariant,
                    fontSize = if (compact) 15.sp else 16.sp,
                    lineHeight = if (compact) 26.sp else 29.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(if (compact) 18.dp else 22.dp))
            when {
                type == DownloadedItemType.POST ->
                    PrimaryPillButton("离线阅读", AppIcons.Book) {
                        onAction(DownloadUiAction.OpenPost(post.postId, post.title))
                    }
                type == DownloadedItemType.IMAGE && firstImageMediaId != null ->
                    PrimaryPillButton("浏览图片", AppIcons.PhotoLibrary) {
                        onAction(DownloadUiAction.OpenMedia(post.postId, firstImageMediaId, false))
                    }
                type == DownloadedItemType.VIDEO && firstVideoMediaId != null ->
                    PrimaryPillButton("播放视频", AppIcons.PlayArrow) {
                        onAction(DownloadUiAction.OpenMedia(post.postId, firstVideoMediaId, true))
                    }
                else -> PrimaryPillButton("校验本地文件", AppIcons.Refresh, onReconcile)
            }
            if (repairMediaId != null) {
                TextButton(
                    onClick = { onAction(DownloadUiAction.RepairMedia(post.postId, repairMediaId)) },
                ) { Text("修复此媒体") }
            }
            Spacer(Modifier.height(if (compact) 20.dp else 24.dp))
            HorizontalDivider(color = colors.outlineVariant)
            Spacer(Modifier.height(if (compact) 16.dp else 20.dp))
            Text(
                "已保存至本机　·　${formatBytes(post.totalBytes)}",
                color = colors.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            val warning = post.integrity.displayLabel()
            if (warning != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(warning, color = colors.error, fontSize = 13.sp)
                    TextButton(onClick = onReconcile) { Text("重新校验") }
                }
            }
            if (post.videoCount > 0 && firstVideoMediaId != null) {
                DetailMediaRow(
                    icon = AppIcons.Videocam,
                    title = "查看视频",
                    subtitle = "${post.videoCount} 个视频",
                    trailing = AppIcons.PlayArrow,
                    onClick = { onAction(DownloadUiAction.OpenMedia(post.postId, firstVideoMediaId, true)) },
                )
            }
            if (post.imageCount > 0 && firstImageMediaId != null) {
                DetailMediaRow(
                    icon = AppIcons.PhotoLibrary,
                    title = "查看图片",
                    subtitle = "${post.imageCount} 张图片",
                    trailing = AppIcons.ChevronRight,
                    onClick = { onAction(DownloadUiAction.OpenMedia(post.postId, firstImageMediaId, false)) },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DetailMetaLine(post: OfflineArchive, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fontSize = if (compact) 14.sp else 15.sp
    val category = post.tags.firstOrNull()?.takeIf { it.isNotBlank() }
    val author = post.author?.takeIf { it.isNotBlank() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (category != null) {
            Text(category, color = colors.primary, fontSize = fontSize, fontWeight = FontWeight.SemiBold)
            Text("  ·  ", color = colors.onSurfaceVariant, fontSize = fontSize)
        }
        if (author != null) {
            Text(author, color = colors.onSurfaceVariant, fontSize = fontSize)
            Text("  ·  ", color = colors.onSurfaceVariant, fontSize = fontSize)
        }
        Text(archivedRelativeLabel(post.archivedAt), color = colors.onSurfaceVariant, fontSize = fontSize)
    }
}

@Composable
private fun DetailMediaRow(
    icon: AppIcons,
    title: String,
    subtitle: String,
    trailing: AppIcons,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, null, Modifier.size(24.dp), tint = colors.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = colors.onSurfaceVariant, fontSize = 14.sp)
        }
        AppIcon(trailing, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------
// 右侧 / 下一级的「任务详情」
// ---------------------------------------------------------------------------

@Composable
internal fun TaskDetailPane(
    task: DownloadTask,
    compact: Boolean,
    thumbnail: @Composable (String) -> Unit,
    coverPath: String?,
    onBack: (() -> Unit)?,
    onAction: (DownloadUiAction) -> Unit,
    onRequestRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val progress = task.progressFraction()
    val percent = (progress * 100).toInt()
    val padH = if (compact) 20.dp else 44.dp
    val primary: Triple<String, AppIcons, DownloadUiAction>? = when (task.state) {
        DownloadState.RUNNING, DownloadState.QUEUED ->
            Triple("暂停下载", AppIcons.Pause, DownloadUiAction.PauseTask(task.taskId))
        DownloadState.PAUSED -> Triple("继续下载", AppIcons.PlayArrow, DownloadUiAction.ResumeTask(task.taskId))
        DownloadState.FAILED -> Triple("重试下载", AppIcons.Refresh, DownloadUiAction.RetryTask(task.taskId))
        DownloadState.CANCELLED -> Triple("重新下载", AppIcons.Refresh, DownloadUiAction.RetryTask(task.taskId))
        DownloadState.COMPLETED -> null
    }
    Column(Modifier.fillMaxSize()) {
        DetailTopBar(
            title = "任务详情",
            compact = compact,
            onBack = onBack,
            onOpenPost = null,
            onReconcile = null,
            onDelete = null,
            onRemoveTask = onRequestRemove,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = padH)) {
            Spacer(Modifier.height(if (compact) 10.dp else 27.dp))
            if (coverPath != null) {
                DownloadArtwork(
                    coverPath, thumbnail,
                    Modifier.fillMaxWidth().aspectRatio(if (compact) 1.58f else 2.1f),
                    radius = 8.dp,
                    placeholder = if (task.isVideoKind()) AppIcons.VideoLibrary else AppIcons.Description,
                )
                Spacer(Modifier.height(if (compact) 18.dp else 23.dp))
            }
            Text(
                task.title,
                color = colors.onSurface,
                fontSize = if (compact) 23.sp else 25.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = if (compact) 32.sp else 34.sp,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "${task.typeLabel()}　·　${amountLabel(task.bytesDownloaded, task.totalBytes)}　·　$percent%",
                color = colors.onSurfaceVariant,
                fontSize = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            DownloadMeter(progress, height = 6.dp)
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (primary != null) {
                    PrimaryPillButton(
                        text = primary.first,
                        icon = primary.second,
                        onClick = { onAction(primary.third) },
                    )
                }
                Spacer(Modifier.width(20.dp))
                if (task.state == DownloadState.RUNNING || task.state == DownloadState.QUEUED || task.state == DownloadState.PAUSED) {
                    TextButton(onClick = { onAction(DownloadUiAction.CancelTask(task.taskId)) }) {
                        Text("取消任务", color = colors.onSurfaceVariant, fontSize = 14.sp)
                    }
                }
            }
            if (task.state == DownloadState.FAILED && !task.failureReason.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(task.failureReason, color = colors.error, fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Detail top bar / primary pill
// ---------------------------------------------------------------------------

@Composable
private fun DetailTopBar(
    title: String,
    compact: Boolean,
    onBack: (() -> Unit)?,
    onOpenPost: (() -> Unit)?,
    onReconcile: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    onRemoveTask: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding()
                .height(if (compact) 66.dp else 88.dp)
                .padding(start = if (compact) 4.dp else 44.dp, end = if (compact) 4.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact && onBack != null) {
                IconButton(onClick = onBack) {
                    AppIcon(AppIcons.ArrowBack, contentDescription = "返回", tint = colors.onSurface)
                }
            }
            Text(
                title,
                Modifier.weight(1f),
                color = colors.onSurface,
                fontSize = if (compact) 22.sp else 23.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    AppIcon(AppIcons.MoreVert, contentDescription = "管理下载", tint = colors.onSurface)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (onOpenPost != null) {
                        DropdownMenuItem(text = { Text("打开原文") }, onClick = { menu = false; onOpenPost() })
                    }
                    if (onReconcile != null) {
                        DropdownMenuItem(text = { Text("校验完整性") }, onClick = { menu = false; onReconcile() })
                    }
                    if (onRemoveTask != null) {
                        DropdownMenuItem(text = { Text("移除任务", color = colors.error) }, onClick = { menu = false; onRemoveTask() })
                    }
                    if (onDelete != null) {
                        DropdownMenuItem(text = { Text("删除本地内容", color = colors.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

@Composable
internal fun PrimaryPillButton(text: String, icon: AppIcons, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 23.dp),
        modifier = Modifier.height(46.dp),
    ) {
        AppIcon(icon, null, Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
