package com.app.mrds.verification

import com.app.mrds.core.domain.ContentRepository
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.AnchorRestoreMode
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.ArchiveIndexPage
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.Category
import com.app.mrds.core.model.CommentList
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.PostPage
import com.app.mrds.core.model.PostSummary
import com.app.mrds.core.model.PreferredVideoQuality
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoResumeMode
import com.app.mrds.core.network.PublicPages
import com.app.mrds.core.parser.DetailParser
import com.app.mrds.core.parser.ListParser
import com.app.mrds.data.content.toDomain
import com.app.mrds.feature.detail.presentation.DetailUiAction
import com.app.mrds.feature.detail.presentation.DetailUiEffect
import com.app.mrds.feature.detail.presentation.DetailViewModel
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer

private const val POST_ID_EXPECTED = "900001"
private const val EXPECTED_TITLE = "P0 双视频与长图离线主链路"
private const val EXPECTED_AUTHOR = "测试作者"

/** ContentRepository adapter that hits the local controllable HTTP server via real PublicPages. */
internal class P0ScenarioContentRepository(
    private val serverOrigin: String,
) : ContentRepository {
    override suspend fun getHomePage(page: Int, forceRefresh: Boolean) =
        PublicPages(listOf(serverOrigin), allowTestLoopback = true).use { pages ->
            pages.get("/", { "post-card" in it }, parse = ListParser::parse).toDomain()
        }

    override suspend fun getPostDetail(postId: String, forceRefresh: Boolean): PostDetail =
        PublicPages(listOf(serverOrigin), allowTestLoopback = true).use { pages ->
            pages.get(
                "/archives/$postId/",
                { "post-card" in it },
                parse = DetailParser::parse,
            ).toDomain()
        }

    override suspend fun getCategories(): List<Category> = error("Not used in P0 scenario")
    override suspend fun getCategoryPage(slug: String, page: Int, forceRefresh: Boolean): PostPage =
        error("Not used in P0 scenario")

    override suspend fun searchPosts(query: String, page: Int, forceRefresh: Boolean): PostPage =
        error("Not used in P0 scenario")

    override suspend fun getTagPage(slug: String, page: Int, forceRefresh: Boolean): PostPage =
        error("Not used in P0 scenario")

    override suspend fun getAuthorPage(authorId: String, page: Int, forceRefresh: Boolean): PostPage =
        error("Not used in P0 scenario")

    override suspend fun getArchiveIndexPage(page: Int, forceRefresh: Boolean): ArchiveIndexPage =
        error("Not used in P0 scenario")

    override suspend fun getPostComments(postId: String, forceRefresh: Boolean): CommentList =
        error("Not used in P0 scenario")

    override fun getIndexedPostStream(postId: String): Flow<PostSummary?> = flowOf(null)

    fun close() = Unit
}

internal fun createP0ContentRepository(deps: P0ScenarioDeps): P0ScenarioContentRepository =
    P0ScenarioContentRepository(deps.serverOrigin)

@Suppress("UNUSED_PARAMETER")
internal fun createP0DetailViewModel(
    deps: P0ScenarioDeps,
    phase: String,
    contentRepository: ContentRepository,
): DetailViewModel = DetailViewModel(
    contentRepository = contentRepository,
    libraryRepository = deps.libraryRepository,
    downloadRepository = deps.downloadRepository,
    preferencesRepository = deps.preferencesRepository,
    clock = Clock.System,
    postId = deps.postId,
    initialTitle = EXPECTED_TITLE,
    initialCoverUrl = null,
    openCommentsInitially = false,
    archiveFileSystem = deps.archiveFileSystem,
    localPlaybackUriResolver = deps.localPlaybackUriResolver,
)

internal class P0ScenarioContext(
    val deps: P0ScenarioDeps,
    val phase: String,
    val vm: DetailViewModel,
    val playerProvider: () -> MediampPlayer?,
    val effects: () -> List<DetailUiEffect>,
) {
    val steps = mutableListOf<P0StepResult>()
    val metrics = linkedMapOf<String, String>()
    var parsedDetail: PostDetail? = null
    var targetAnchorBlockId: String? = null

    var onProgress: (List<P0StepResult>) -> Unit = {}
}

private suspend fun pollUntil(timeoutMs: Long = 20_000L, condition: suspend () -> Boolean): Boolean =
    withTimeoutOrNull(timeoutMs) {
        while (!condition()) {
            delay(150)
        }
        true
    } ?: false

private suspend fun P0ScenarioContext.step(name: String, block: suspend () -> String) {
    try {
        val detail = block()
        steps += P0StepResult(name = name, passed = true, detail = detail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        steps += P0StepResult(
            name = name,
            passed = false,
            detail = "${e::class.simpleName}: ${e.message ?: "no message"}",
        )
    }
    onProgress(steps.toList())
}

private suspend fun P0ScenarioContext.awaitPlayerPositionAdvancing(
    minAdvanceMs: Long = 1L,
    timeoutMs: Long = 25_000L,
): Long {
    var advancedPos = 0L
    val ok = pollUntil(timeoutMs) {
        val player = playerProvider() ?: return@pollUntil false
        val first = player.currentPositionMillis.value
        delay(700)
        val second = player.currentPositionMillis.value
        val ready = player.state.value.mediaStatus == MediaStatus.Ready
        if (ready && second - first >= minAdvanceMs && second > 0L) {
            advancedPos = second
            true
        } else {
            false
        }
    }
    check(ok) {
        val player = playerProvider()
        "Player position did not advance (state=${player?.state?.value}, pos=${player?.currentPositionMillis?.value})"
    }
    return advancedPos
}

internal suspend fun runP0ScenarioPhase(
    context: P0ScenarioContext,
    onProgress: (List<P0StepResult>) -> Unit,
): List<P0StepResult> {
    context.onProgress = onProgress
    when (context.phase) {
        "online" -> runOnlinePhase(context)
        "resume" -> runResumePhase(context)
        "offline" -> runOfflinePhase(context)
        else -> context.step("unknown_phase") { error("Unsupported P0 phase ${context.phase}") }
    }
    val report = context.steps
    onProgress(report.toList())
    return report
}

private suspend fun runOnlinePhase(context: P0ScenarioContext) {
    with(context) {
        step("parse_list_and_detail") {
            val page = PublicPages(listOf(deps.serverOrigin), allowTestLoopback = true).use { pages ->
                pages.get("/", { "post-card" in it }, parse = ListParser::parse).toDomain()
            }
            check(page.items.any { it.id == POST_ID_EXPECTED || it.id == deps.postId }) {
                "List page does not contain post $POST_ID_EXPECTED: ${page.items.map { it.id }}"
            }
            val detail = PublicPages(listOf(deps.serverOrigin), allowTestLoopback = true).use { pages ->
                pages.get(
                    "/archives/${deps.postId}/",
                    { "post-card" in it },
                    parse = DetailParser::parse,
                ).toDomain()
            }
            check(detail.title == EXPECTED_TITLE) { "title=${detail.title}" }
            check(detail.author == EXPECTED_AUTHOR) { "author=${detail.author}" }
            check(detail.categories.any { it.slug == "travel" } || detail.categories.any { it.name == "旅行" }) {
                "categories=${detail.categories}"
            }
            check(detail.tags.any { it.text.contains("P0验证") }) { "tags=${detail.tags}" }
            val images = detail.blocks.filterIsInstance<PostBlock.Image>()
            check(images.size == 3) { "expected 3 images, got ${images.size}: ${images.map { it.url }}" }
            val imageSuffixes = setOf("/cover.jpg", "/img-long.jpg", "/img-b.jpg")
            check(images.all { img -> imageSuffixes.any { suffix -> img.url.contains(suffix) } }) {
                "image urls=${images.map { it.url }}"
            }
            val videos = detail.blocks.filterIsInstance<PostBlock.Video>()
            check(videos.size == 2) { "expected 2 videos, got ${videos.size}" }
            check(videos[0].mediaId != videos[1].mediaId) { "videos share mediaId ${videos[0].mediaId}" }
            check(videos[0].sources.any { it.format == VideoFormat.HLS && it.url.contains("/media/hls/index.m3u8") }) {
                "videos[0] sources=${videos[0].sources}"
            }
            check(videos[1].sources.any { it.format == VideoFormat.MP4 && it.url.contains("/media/video-b.mp4") }) {
                "videos[1] sources=${videos[1].sources}"
            }
            parsedDetail = detail
            "listItems=${page.items.size} images=${images.size} v1=${videos[0].mediaId} v2=${videos[1].mediaId}"
        }

        step("init_preferences") {
            deps.preferencesRepository.updatePreferences {
                it.copy(
                    videoResumeMode = VideoResumeMode.ASK_WITH_RESTART_HINT,
                    anchorRestoreMode = AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY,
                    preferredVideoQuality = PreferredVideoQuality.H264,
                )
            }
            val prefs = deps.preferencesRepository.getPreferences()
            check(prefs.videoResumeMode == VideoResumeMode.ASK_WITH_RESTART_HINT)
            check(prefs.anchorRestoreMode == AnchorRestoreMode.AUTO_OFFLINE_AND_HISTORY)
            "videoResumeMode=${prefs.videoResumeMode} anchorRestoreMode=${prefs.anchorRestoreMode}"
        }

        step("detail_loaded") {
            val loaded = pollUntil(25_000L) {
                val s = vm.state.value
                s.detail != null && !s.isLoading
            }
            check(loaded) { "detail did not finish loading: state=${vm.state.value.blockingErrorMessage}" }
            check(vm.state.value.blockingErrorMessage == null) {
                "blockingError=${vm.state.value.blockingErrorMessage}"
            }
            "detailLoaded id=${vm.state.value.detail?.id}"
        }

        step("play_video1_and_anchor") {
            val detail = checkNotNull(parsedDetail ?: vm.state.value.detail) { "detail missing" }
            val videos = detail.blocks.filterIsInstance<PostBlock.Video>()
            val v1 = videos[0]
            val anchorBlock = detail.blocks
                .filterIsInstance<PostBlock.Text>()
                .getOrElse(1) { detail.blocks.getOrElse(1) { detail.blocks.first() } }
            targetAnchorBlockId = anchorBlock.blockId

            vm.onAction(DetailUiAction.ClickVideo(v1.mediaId, vm.selectVideoSourceUrl(v1)))
            check(
                pollUntil(20_000L) {
                    vm.state.value.activeVideo?.mediaId == v1.mediaId && playerProvider() != null
                },
            ) { "activeVideo not set or player null after ClickVideo(v1)" }
            check(pollUntil(15_000L) { (playerProvider()?.currentPositionMillis?.value ?: 0L) > 0L }) {
                "player position never became positive for v1"
            }
            val pos1 = awaitPlayerPositionAdvancing()
            vm.onAction(DetailUiAction.SaveVideoCheckpoint(v1.mediaId, pos1, true))
            vm.onAction(DetailUiAction.SaveReadingAnchor(anchorBlock.blockId, 0.4f))

            check(
                pollUntil(10_000L) {
                    libraryRepositoryHasV1Checkpoint(context, v1.mediaId)
                },
            ) { "v1 checkpoint not persisted" }
            check(
                pollUntil(10_000L) {
                    deps.libraryRepository.getReadingAnchor(deps.postId)?.blockId == anchorBlock.blockId
                },
            ) { "reading anchor not persisted" }
            val saved = checkNotNull(deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v1.mediaId))
            metrics["v1CheckpointMs"] = saved.positionMs.toString()
            metrics["anchorBlockId"] = anchorBlock.blockId
            "pos1Advanced=$pos1 savedV1=${saved.positionMs} anchor=${anchorBlock.blockId}"
        }

        step("switch_video2_isolated_checkpoint") {
            val detail = checkNotNull(parsedDetail ?: vm.state.value.detail) { "detail missing" }
            val videos = detail.blocks.filterIsInstance<PostBlock.Video>()
            val v1 = videos[0]
            val v2 = videos[1]

            // Move the real player past 3s so Room checkpoints reflect v1's actual position rather than an artificial pin.
            playerProvider()?.seekTo(3_000L)
            check(
                pollUntil(10_000L) {
                    val p = playerProvider()?.currentPositionMillis?.value ?: 0L
                    p >= 2_800L
                },
            ) { "v1 player did not reach >=2.8s after seek" }
            delay(300)
            val v1RealPos = playerProvider()?.currentPositionMillis?.value ?: 3_000L
            vm.onAction(DetailUiAction.SaveVideoCheckpoint(v1.mediaId, v1RealPos, true))
            delay(400)
            val v1Before = checkNotNull(deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v1.mediaId))

            vm.onAction(DetailUiAction.ClickVideo(v2.mediaId, vm.selectVideoSourceUrl(v2)))
            check(pollUntil(15_000L) { vm.state.value.activeVideo?.mediaId == v2.mediaId }) {
                "activeVideo did not switch to v2"
            }
            // Handle resume prompt if a checkpoint for v2 already exists.
            if (vm.state.value.resumePrompt != null) {
                vm.onAction(DetailUiAction.ConfirmResumeVideo)
            }
            check(pollUntil(20_000L) { vm.state.value.activeVideo?.uri != null }) { "v2 session missing" }

            delay(600)
            val posA = playerProvider()?.currentPositionMillis?.value ?: 0L
            delay(700)
            val posB = playerProvider()?.currentPositionMillis?.value ?: 0L
            if (posB <= posA) awaitPlayerPositionAdvancing()

            // Let v2 reach a non-trivial position (> 2500ms when media duration permits) for later resume.
            pollUntil(20_000L) { (playerProvider()?.currentPositionMillis?.value ?: 0L) >= 2_500L }
            val pos2 = playerProvider()?.currentPositionMillis?.value ?: 0L
            vm.onAction(DetailUiAction.SaveVideoCheckpoint(v2.mediaId, pos2, false))
            check(
                pollUntil(10_000L) {
                    deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v2.mediaId)
                        ?.let { it.positionMs >= pos2 - 500L } == true
                },
            ) { "v2 checkpoint not persisted near pos2=$pos2" }

            val v2Saved = checkNotNull(deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v2.mediaId))
            val v1After = checkNotNull(deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v1.mediaId))
            check(abs(v1After.positionMs - v1Before.positionMs) < 1_500L) {
                "v1 checkpoint polluted by v2: before=${v1Before.positionMs} after=${v1After.positionMs} v2=$pos2"
            }
            metrics["v1ExpectedMs"] = v1After.positionMs.toString()
            metrics["v2ExpectedMs"] = v2Saved.positionMs.toString()
            "v1Before=${v1Before.positionMs} v1After=${v1After.positionMs} v2Pos=$posB v2Saved=${v2Saved.positionMs}"
        }

        step("enqueue_and_pause_full_post") {
            val detail = checkNotNull(parsedDetail ?: vm.state.value.detail) { "detail missing" }
            // Online video playback ran unthrottled; turn on server throttling right before testing download pause.
            io.ktor.client.HttpClient().use { controlClient ->
                controlClient.get("${deps.serverOrigin}/__control?throttleKbps=120").bodyAsText()
            }
            val parent = deps.downloadRepository.enqueueFullPost(detail)
            val started = pollUntil(25_000L) {
                val tasks = deps.downloadRepository.getTasksStream().first()
                tasks.sumOf { it.bytesDownloaded } > 0L &&
                    tasks.any { it.state == DownloadState.RUNNING || it.bytesDownloaded > 0L }
            }
            check(started) { "downloads did not start making progress" }
            deps.downloadRepository.pauseTask(parent.taskId)
            withTimeout(30_000) { deps.awaitDownloadsIdle() }
            delay(500)
            val tasks = deps.downloadRepository.getTasksStream().first()
            val parentAfter = tasks.firstOrNull { it.taskId == parent.taskId }
                ?: tasks.firstOrNull { it.kind == DownloadKind.POST }
            val pausedCount = tasks.count { it.state == DownloadState.PAUSED }
            val totalBytes = tasks.sumOf { it.bytesDownloaded }
            check(pausedCount > 0) { "No PAUSED tasks after pauseTask: ${tasks.map { it.state }}" }
            check(parentAfter == null || parentAfter.state != DownloadState.COMPLETED) {
                "Parent task completed before pause"
            }
            check(totalBytes > 0L) { "bytesDownloaded is zero after pause" }
            metrics["pausedTaskCount"] = pausedCount.toString()
            metrics["pausedBytesDownloaded"] = totalBytes.toString()
            metrics["parentTaskId"] = parent.taskId
            "paused=$pausedCount totalBytes=$totalBytes states=${tasks.map { it.state }.toSet()}"
        }
    }
}

private suspend fun libraryRepositoryHasV1Checkpoint(context: P0ScenarioContext, mediaId: String): Boolean {
    val cp = context.deps.libraryRepository.getPlaybackCheckpoint(context.deps.postId, mediaId)
    return cp != null && cp.positionMs > 0L
}

private suspend fun runResumePhase(context: P0ScenarioContext) {
    with(context) {
        step("resume_paused_and_complete_downloads") {
            val initialTasks = deps.downloadRepository.getTasksStream().first()
            check(initialTasks.isNotEmpty()) { "No persisted tasks found after process restart" }
            val persistedPaused = initialTasks.count { it.state == DownloadState.PAUSED }
            metrics["resumedPersistedPausedCount"] = persistedPaused.toString()

            val parent = initialTasks.firstOrNull { it.kind == DownloadKind.POST && it.postId == deps.postId }
                ?: initialTasks.firstOrNull { it.kind == DownloadKind.POST }
            if (parent != null) {
                deps.downloadRepository.resumeTask(parent.taskId)
            } else {
                initialTasks
                    .filter { it.state == DownloadState.PAUSED || it.state == DownloadState.FAILED }
                    .forEach { deps.downloadRepository.resumeTask(it.taskId) }
            }
            withTimeout(90_000) { deps.awaitDownloadsIdle() }
            delay(500)

            val tasks = deps.downloadRepository.getTasksStream().first()
            val leaves = tasks.filter { it.kind != DownloadKind.POST }
            val parentTasks = tasks.filter { it.kind == DownloadKind.POST }
            val badLeaves = leaves.filter { it.state != DownloadState.COMPLETED }
            val badParents = parentTasks.filter { it.state != DownloadState.COMPLETED }
            check(badLeaves.isEmpty() && badParents.isEmpty()) {
                "Non-completed tasks after resume: " +
                    (badLeaves + badParents).joinToString { "${it.kind}:${it.state}:${it.failureReason}" }
            }
            "tasks=${tasks.size} allCompleted=true (persistedPaused=$persistedPaused)"
        }

        step("verify_offline_archive_and_tamper_repair") {
            val report1 = deps.downloadRepository.reconcileArchives()
            assertArchiveComplete(report1, context, "initial reconcile")
            val offline = checkNotNull(deps.downloadRepository.loadOfflinePost(deps.postId)) {
                "loadOfflinePost returned null"
            }
            val assets = offline.assets.values
            val images = assets.filter { it.kind == ArchiveAssetKind.IMAGE }
            val hls = assets.firstOrNull { it.kind == ArchiveAssetKind.VIDEO_HLS }
            val mp4 = assets.firstOrNull { it.kind == ArchiveAssetKind.VIDEO_MP4 }
            check(images.size >= 3) { "expected >=3 archived images, got ${images.size}" }
            check(hls != null) { "HLS asset missing in archive" }
            check(mp4 != null) { "MP4 asset missing in archive" }
            for (asset in assets) {
                check(deps.archiveFileSystem.exists(asset.relativePath)) {
                    "asset file missing on disk: ${asset.relativePath}"
                }
                check((deps.archiveFileSystem.fileSize(asset.relativePath) ?: 0L) > 0L) {
                    "asset file size 0: ${asset.relativePath}"
                }
            }
            metrics["reconciledCompleteCount"] = report1.completeCount.toString()

            // Tamper with the first HLS segment declared in VideoArchiveManifest.
            val manifestRel = checkNotNull(hls.manifestPath) { "HLS manifestPath null" }
            val manifestJson = checkNotNull(deps.archiveFileSystem.readText(manifestRel)) {
                "Cannot read HLS manifest $manifestRel"
            }
            val videoManifest = VideoArchiveManifest.decodeFromJson(manifestJson)
            val firstSegment = videoManifest.segments.first()
            val parentDir = hls.relativePath.substringBeforeLast('/', "")
            val segRel = if (parentDir.isEmpty()) firstSegment.path else "$parentDir/${firstSegment.path}"
            check(deps.archiveFileSystem.exists(segRel)) { "segment missing before tamper: $segRel" }

            deps.archiveFileSystem.writeBytesAtomic(segRel, byteArrayOf(0x47, 0x00, 0x00, 0x00))
            val tamperedReport = deps.downloadRepository.reconcileArchives()
            val archiveAfterTamper = deps.downloadRepository.getArchiveStream(deps.postId).first()
            val tamperReportedIncomplete = deps.postId in tamperedReport.needsRepairPostIds ||
                deps.postId in tamperedReport.partialPostIds
            check(tamperReportedIncomplete && archiveAfterTamper?.integrity != ArchiveIntegrity.COMPLETE) {
                "Tampered HLS segment was not detected by reconcileArchives: report=$tamperedReport integrity=${archiveAfterTamper?.integrity}"
            }

            // Repair via repository and wait for completion.
            deps.downloadRepository.repairAsset(deps.postId, hls.mediaId)
            withTimeout(120_000) { deps.awaitDownloadsIdle() }
            val report2 = deps.downloadRepository.reconcileArchives()
            assertArchiveComplete(report2, context, "after repair")
            val repairedSize = deps.archiveFileSystem.fileSize(segRel) ?: 0L
            check(repairedSize == firstSegment.bytes) {
                "Repaired segment size $repairedSize != expected ${firstSegment.bytes}"
            }
            metrics["hlsMediaId"] = hls.mediaId
            metrics["repairedAssetBytes"] = repairedSize.toString()
            "assets=${assets.size} tamperDetected=${archiveAfterTamper?.integrity} repairedSegBytes=$repairedSize"
        }
    }
}

private suspend fun assertArchiveComplete(
    report: com.app.mrds.core.model.ReconciliationReport,
    context: P0ScenarioContext,
    stage: String,
) {
    check(
        context.deps.postId !in report.needsRepairPostIds &&
            context.deps.postId !in report.partialPostIds &&
            context.deps.postId !in report.missingPostIds,
    ) { "$stage: archive not complete: report=$report" }
    val archive = context.deps.downloadRepository.getArchiveStream(context.deps.postId).first()
    check(archive?.integrity == ArchiveIntegrity.COMPLETE) {
        "$stage: archive.integrity=${archive?.integrity} expected COMPLETE"
    }
}

private suspend fun runOfflinePhase(context: P0ScenarioContext) {
    with(context) {
        step("offline_fallback_detail_and_images") {
            val loaded = pollUntil(25_000L) {
                val s = vm.state.value
                s.detail != null && !s.isLoading
            }
            check(loaded) { "offline detail did not load within 25s: error=${vm.state.value.blockingErrorMessage}" }
            val state = vm.state.value
            val detail = checkNotNull(state.detail) { "offline detail is null" }
            check(state.blockingErrorMessage == null) { "blockingError=${state.blockingErrorMessage}" }
            check(state.localImagePaths.size >= 3) {
                "expected >=3 localImagePaths, got ${state.localImagePaths.size}: ${state.localImagePaths}"
            }
            val images = detail.blocks.filterIsInstance<PostBlock.Image>()
            for (img in images) {
                val asset = state.offlineAssets[img.mediaId]
                check(asset != null) { "offline asset missing for image ${img.mediaId}" }
                check(deps.archiveFileSystem.exists(asset.relativePath)) {
                    "local image file missing: ${asset.relativePath}"
                }
                check((deps.archiveFileSystem.fileSize(asset.relativePath) ?: 0L) > 0L) {
                    "local image file empty: ${asset.relativePath}"
                }
            }
            metrics["offlineLocalImageCount"] = state.localImagePaths.size.toString()
            "localImages=${state.localImagePaths.size} title=${detail.title} offlineAssets=${state.offlineAssets.size}"
        }

        step("auto_restore_reading_anchor") {
            val anchor = deps.libraryRepository.getReadingAnchor(deps.postId)
            check(anchor != null) { "persisted reading anchor is null" }
            val matched = pollUntil(15_000L) {
                effects().any { it is DetailUiEffect.ScrollToBlock && it.blockId == anchor.blockId }
            }
            val bannerDismissed = vm.state.value.anchorBannerDismissed
            check(matched || bannerDismissed) {
                "No ScrollToBlock effect for anchor blockId=${anchor.blockId}; effects=${effects()}"
            }
            metrics["restoredAnchorBlockId"] = anchor.blockId
            "anchorBlockId=${anchor.blockId} scrollEffect=$matched bannerDismissed=$bannerDismissed"
        }

        step("offline_play_video2_mp4_resume") {
            val detail = checkNotNull(vm.state.value.detail) { "detail null" }
            val videos = detail.blocks.filterIsInstance<PostBlock.Video>()
            check(videos.size == 2) { "expected 2 videos in offline detail, got ${videos.size}" }
            val v2 = videos[1]
            val savedBefore = deps.libraryRepository.getPlaybackCheckpoint(deps.postId, v2.mediaId)?.positionMs ?: 0L

            vm.onAction(DetailUiAction.ClickVideo(v2.mediaId, vm.selectVideoSourceUrl(v2)))
            check(
                pollUntil(15_000L) {
                    vm.state.value.resumePrompt?.mediaId == v2.mediaId ||
                        vm.state.value.activeVideo?.mediaId == v2.mediaId
                },
            ) { "v2 click produced neither resumePrompt nor activeVideo" }
            val prompt = vm.state.value.resumePrompt
            if (prompt != null) {
                check(abs(prompt.savedPositionMs - savedBefore) < 3_000L) {
                    "resumePrompt position ${prompt.savedPositionMs} far from saved $savedBefore"
                }
                metrics["offlineResumePromptMp4Ms"] = prompt.savedPositionMs.toString()
                vm.onAction(DetailUiAction.ConfirmResumeVideo)
            }
            check(
                pollUntil(15_000L) {
                    val s = vm.state.value
                    s.activeVideo?.mediaId == v2.mediaId && s.activeVideo.uri.startsWith("file:")
                },
            ) { "v2 activeVideo uri is not local file: uri=${vm.state.value.activeVideo?.uri}" }
            check(
                pollUntil(30_000L) { playerProvider() != null },
            ) { "player not available for offline MP4" }

            val posAdvanced = awaitPlayerPositionAdvancing(timeoutMs = 25_000L)
            check(savedBefore < 2_000L || posAdvanced > 500L) {
                "Offline MP4 resume position unexpectedly near 0: pos=$posAdvanced savedBefore=$savedBefore"
            }
            vm.onAction(DetailUiAction.SaveVideoCheckpoint(v2.mediaId, posAdvanced, true))
            metrics["offlineMp4PosMs"] = posAdvanced.toString()
            "uri=${vm.state.value.activeVideo?.uri} savedBefore=$savedBefore posAdvanced=$posAdvanced"
        }

        step("download_center_search_and_viewer_open") {
            val detail = checkNotNull(vm.state.value.detail) { "detail null for viewer check" }
            val v1 = detail.blocks.filterIsInstance<PostBlock.Video>().first()
            val hits = deps.downloadRepository.searchArchivesStream(
                deps.postId,
                com.app.mrds.core.model.ArchiveTypeFilter.POST,
            ).first()
            check(hits.any { it.postId == deps.postId }) { "FTS local archive search returned $hits" }

            val viewer = com.app.mrds.feature.detail.presentation.DownloadedMediaViewerViewModel(
                downloadRepository = deps.downloadRepository,
                archiveFileSystem = deps.archiveFileSystem,
                libraryRepository = deps.libraryRepository,
                preferencesRepository = deps.preferencesRepository,
                postId = deps.postId,
                mediaId = v1.mediaId,
                isVideo = true,
                localPlaybackUriResolver = deps.localPlaybackUriResolver,
            )
            check(
                pollUntil(15_000L) {
                    val st = viewer.state.value
                    !st.isLoading
                },
            ) { "DownloadedMediaViewerViewModel did not finish loading" }
            val vs = viewer.state.value
            check(vs.errorMessage == null) { "viewer error=${vs.errorMessage}" }
            check(vs.videos.size == 2) { "expected 2 local videos in viewer, got ${vs.videos.size}" }
            val v1Entry = vs.videos.firstOrNull { it.mediaId == v1.mediaId }
            val v1Uri = v1Entry?.playbackUri
            check(
                v1Uri != null && (
                    v1Uri.startsWith("file:") || v1Uri.startsWith("http://127.0.0.1:")
                ) && !v1Uri.startsWith(deps.serverOrigin),
            ) { "viewer local HLS playbackUri unexpected: $v1Uri" }
            metrics["viewerLocalHlsUri"] = v1Uri
            "ftsHits=${hits.size} viewerVideos=${vs.videos.size} hlsPlaybackUri=${v1Uri.take(64)}"
        }

        step("offline_play_video1_hls") {
            val detail = checkNotNull(vm.state.value.detail) { "detail null" }
            val videos = detail.blocks.filterIsInstance<PostBlock.Video>()
            val v1 = videos[0]
            vm.onAction(DetailUiAction.ClickVideo(v1.mediaId, vm.selectVideoSourceUrl(v1)))
            check(
                pollUntil(15_000L) {
                    vm.state.value.resumePrompt?.mediaId == v1.mediaId ||
                        vm.state.value.activeVideo?.mediaId == v1.mediaId
                },
            ) { "v1 click produced neither resumePrompt nor activeVideo" }
            if (vm.state.value.resumePrompt != null) {
                vm.onAction(DetailUiAction.ConfirmResumeVideo)
            }
            check(
                pollUntil(15_000L) {
                    val s = vm.state.value
                    s.activeVideo?.mediaId == v1.mediaId &&
                        (
                            (s.activeVideo.uri.startsWith("file:") && s.activeVideo.uri.contains("index.m3u8")) ||
                                (s.activeVideo.uri.startsWith("http://127.0.0.1:") &&
                                    !s.activeVideo.uri.startsWith(deps.serverOrigin) &&
                                    s.activeVideo.uri.endsWith("index.m3u8"))
                        )
                },
            ) { "v1 activeVideo uri is not local HLS: uri=${vm.state.value.activeVideo?.uri}" }

            val posHls = awaitPlayerPositionAdvancing(timeoutMs = 30_000L)
            val duration = playerProvider()?.mediaProperties?.value?.durationMillis ?: 0L
            vm.onAction(DetailUiAction.SaveVideoCheckpoint(v1.mediaId, posHls, true))
            metrics["offlineHlsPosMs"] = posHls.toString()
            "uri=${vm.state.value.activeVideo?.uri} posHls=$posHls durationMs=$duration"
        }
    }
}
