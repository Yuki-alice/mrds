package com.app.mrds.data.download

import com.app.mrds.core.database.DownloadDao
import com.app.mrds.core.database.DownloadTaskEntity
import com.app.mrds.core.database.OfflineArchiveDao
import com.app.mrds.core.database.OfflineArchiveEntity
import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.EngineDownloadRequest
import com.app.mrds.core.domain.MediaDownloadEngine
import com.app.mrds.core.media.VideoArchiveManifest
import com.app.mrds.core.model.ArchiveAssetKind
import com.app.mrds.core.model.ArchiveIntegrity
import com.app.mrds.core.model.ArchiveTypeFilter
import com.app.mrds.core.model.DownloadKind
import com.app.mrds.core.model.DownloadState
import com.app.mrds.core.model.DownloadTask
import com.app.mrds.core.model.DownloadedMediaItem
import com.app.mrds.core.model.OfflineArchive
import com.app.mrds.core.model.OfflinePostContent
import com.app.mrds.core.model.PostBlock
import com.app.mrds.core.model.PostDetail
import com.app.mrds.core.model.ReconciliationReport
import com.app.mrds.core.model.VideoFormat
import com.app.mrds.core.model.VideoQuality
import com.app.mrds.core.model.VideoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Clock
import kotlin.time.Instant

internal class DownloadCoordinator(
    private val downloadDao: DownloadDao,
    private val offlineArchiveDao: OfflineArchiveDao,
    private val engine: MediaDownloadEngine,
    private val fileSystem: ArchiveFileSystem,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    maxConcurrentDownloads: Int = 2,
) {
    private val coordinatorMutex = Mutex()
    private val manifestMutex = Mutex()
    private val activeJobs = HashMap<String, Job>()
    private val concurrencySemaphore = Semaphore(maxConcurrentDownloads.coerceIn(1, 3))

    fun observeTasks(): Flow<List<DownloadTask>> =
        downloadDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observePostTasks(postId: String): Flow<List<DownloadTask>> =
        downloadDao.observeByPost(postId).map { list -> list.map { it.toDomain() } }

    fun observeArchives(): Flow<List<OfflineArchive>> =
        offlineArchiveDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeArchive(postId: String): Flow<OfflineArchive?> =
        offlineArchiveDao.observeByPostId(postId).map { it?.toDomain() }

    fun searchArchives(query: String, filter: ArchiveTypeFilter): Flow<List<OfflineArchive>> {
        val source = if (query.isBlank()) {
            offlineArchiveDao.observeAll()
        } else {
            val ftsQuery = ArchiveSearchTokenizer.toFtsQuery(query) ?: return flowOf(emptyList())
            offlineArchiveDao.searchByFts(ftsQuery)
        }
        return source.map { rows ->
            rows.asSequence()
                .map { it.toDomain() }
                .filter { archive ->
                    when (filter) {
                        ArchiveTypeFilter.ALL -> true
                        ArchiveTypeFilter.POST -> archive.isFullPost
                        ArchiveTypeFilter.VIDEO -> archive.videoCount > 0
                        ArchiveTypeFilter.IMAGE -> archive.imageCount > 0
                    }
                }
                .toList()
        }
    }

    fun observeDownloadedMedia(query: String, wantVideos: Boolean): Flow<List<DownloadedMediaItem>> {
        val source = if (query.isBlank()) {
            offlineArchiveDao.observeAll()
        } else {
            val ftsQuery = ArchiveSearchTokenizer.toFtsQuery(query) ?: return flowOf(emptyList())
            offlineArchiveDao.searchByFts(ftsQuery)
        }
        return source.map { rows ->
            val result = mutableListOf<DownloadedMediaItem>()
            for (row in rows) {
                val hasTarget = if (wantVideos) row.videoCount > 0 else row.imageCount > 0
                if (!hasTarget) continue
                val text = fileSystem.readText(row.manifestPath) ?: continue
                val manifest = runCatching { PostArchiveManifestDto.decodeFromJson(text) }.getOrNull() ?: continue
                val archivedAt = Instant.fromEpochMilliseconds(manifest.archivedAtEpochMillis)
                for (asset in manifest.assets) {
                    val kind = ArchiveAssetKind.valueOf(asset.kind)
                    val matches = if (wantVideos) kind != ArchiveAssetKind.IMAGE else kind == ArchiveAssetKind.IMAGE
                    if (matches) {
                        result.add(
                            DownloadedMediaItem(
                                postId = row.postId,
                                postTitle = row.title,
                                mediaId = asset.mediaId,
                                kind = kind,
                                relativePath = asset.relativePath,
                                manifestPath = asset.manifestPath,
                                bytes = asset.bytes,
                                archivedAt = archivedAt,
                                belongsToFullPost = row.isFullPost,
                            ),
                        )
                    }
                }
            }
            result
        }
    }

    suspend fun enqueueImage(post: PostDetail, mediaId: String): DownloadTask {
        val block = post.blocks.filterIsInstance<PostBlock.Image>().firstOrNull { it.mediaId == mediaId }
            ?: throw IllegalArgumentException("Image block $mediaId not found in post ${post.id}")
        return enqueueSingleAsset(
            post = post,
            spec = MediaSpec(
                mediaId = block.mediaId,
                downloadKind = DownloadKind.IMAGE,
                assetKind = ArchiveAssetKind.IMAGE,
                sourceUrl = block.url,
                relativePath = imageRelativePath(post.id, block.mediaId),
                manifestPath = null,
            ),
        )
    }

    suspend fun enqueueVideo(post: PostDetail, mediaId: String): DownloadTask {
        val block = post.blocks.filterIsInstance<PostBlock.Video>().firstOrNull { it.mediaId == mediaId }
            ?: throw IllegalArgumentException("Video block $mediaId not found in post ${post.id}")
        val selected = selectBestVideoSource(block.sources)
            ?: throw IllegalArgumentException("Video block $mediaId has no downloadable source")
        return enqueueSingleAsset(
            post = post,
            spec = videoSpec(post.id, block.mediaId, selected),
        )
    }

    private suspend fun enqueueSingleAsset(post: PostDetail, spec: MediaSpec): DownloadTask =
        coordinatorMutex.withLock {
            val cleanPostId = ArchiveRelativePaths.validateSingleSegment(post.id)
            val taskId = assetTaskId(cleanPostId, spec.mediaId)
            val existing = downloadDao.findById(taskId)
            if (existing != null && activeJobs[taskId]?.isActive == true) {
                return@withLock existing.toDomain()
            }
            if (existing != null && existing.state == DownloadState.COMPLETED.name && fileSystem.exists(spec.relativePath)) {
                return@withLock existing.toDomain()
            }
            ensureManifestMetadata(post)
            val existingArchive = offlineArchiveDao.findByPostId(cleanPostId)
            refreshOfflineArchiveIndex(cleanPostId, overrideFullPost = existingArchive?.isFullPost ?: false)
            val now = clock.now().toEpochMilliseconds()
            val entity = DownloadTaskEntity(
                taskId = taskId,
                parentTaskId = existing?.parentTaskId,
                postId = cleanPostId,
                mediaId = spec.mediaId,
                kind = spec.downloadKind.name,
                title = "${post.title} · ${spec.mediaId}",
                sourceUrl = spec.sourceUrl,
                relativePath = spec.relativePath,
                state = DownloadState.QUEUED.name,
                bytesDownloaded = 0L,
                totalBytes = null,
                stopReason = 0,
                failureReason = null,
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                updatedAtEpochMillis = now,
            )
            downloadDao.upsert(entity)
            launchLeafLocked(post, spec, entity)
            entity.toDomain()
        }

    suspend fun enqueueFullPost(post: PostDetail): DownloadTask = coordinatorMutex.withLock {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(post.id)
        val parentTaskId = postTaskId(cleanPostId)
        val specs = collectDownloadSpecs(cleanPostId, post)
        val existingParent = downloadDao.findById(parentTaskId)
        val existingArchive = offlineArchiveDao.findByPostId(cleanPostId)
        val activeChildren = specs.any { activeJobs[assetTaskId(cleanPostId, it.mediaId)]?.isActive == true }
        if (existingParent != null &&
            (activeChildren || (existingParent.state == DownloadState.COMPLETED.name && existingArchive?.isFullPost == true && existingArchive.integrityStatus == ArchiveIntegrity.COMPLETE.name))
        ) {
            return@withLock existingParent.toDomain()
        }

        val manifestPath = postManifestPath(cleanPostId)
        ensureManifestMetadata(post)
        refreshOfflineArchiveIndex(cleanPostId, overrideFullPost = true)
        val now = clock.now().toEpochMilliseconds()

        if (specs.isEmpty()) {
            val completedParent = DownloadTaskEntity(
                taskId = parentTaskId,
                parentTaskId = null,
                postId = cleanPostId,
                mediaId = null,
                kind = DownloadKind.POST.name,
                title = post.title,
                sourceUrl = null,
                relativePath = manifestPath,
                state = DownloadState.COMPLETED.name,
                bytesDownloaded = 0L,
                totalBytes = 0L,
                stopReason = 0,
                failureReason = null,
                createdAtEpochMillis = existingParent?.createdAtEpochMillis ?: now,
                updatedAtEpochMillis = now,
            )
            downloadDao.upsert(completedParent)
            refreshOfflineArchiveIndex(cleanPostId)
            return@withLock completedParent.toDomain()
        }

        val childEntities = ArrayList<DownloadTaskEntity>(specs.size)
        val specsToLaunch = ArrayList<Pair<MediaSpec, DownloadTaskEntity>>()
        for (spec in specs) {
            val childId = assetTaskId(cleanPostId, spec.mediaId)
            val prev = downloadDao.findById(childId)
            val alreadyCompleted = prev?.state == DownloadState.COMPLETED.name && fileSystem.exists(spec.relativePath)
            val isRunning = activeJobs[childId]?.isActive == true
            val entity = if (alreadyCompleted || isRunning) {
                prev!!.copy(parentTaskId = parentTaskId, updatedAtEpochMillis = now)
            } else {
                DownloadTaskEntity(
                    taskId = childId,
                    parentTaskId = parentTaskId,
                    postId = cleanPostId,
                    mediaId = spec.mediaId,
                    kind = spec.downloadKind.name,
                    title = "${post.title} · ${spec.mediaId}",
                    sourceUrl = spec.sourceUrl,
                    relativePath = spec.relativePath,
                    state = DownloadState.QUEUED.name,
                    bytesDownloaded = 0L,
                    totalBytes = null,
                    stopReason = 0,
                    failureReason = null,
                    createdAtEpochMillis = prev?.createdAtEpochMillis ?: now,
                    updatedAtEpochMillis = now,
                )
            }
            childEntities.add(entity)
            if (!alreadyCompleted && !isRunning) {
                specsToLaunch.add(spec to entity)
            }
        }

        val parentEntity = DownloadTaskEntity(
            taskId = parentTaskId,
            parentTaskId = null,
            postId = cleanPostId,
            mediaId = null,
            kind = DownloadKind.POST.name,
            title = post.title,
            sourceUrl = null,
            relativePath = manifestPath,
            state = DownloadState.QUEUED.name,
            bytesDownloaded = childEntities.sumOf { it.bytesDownloaded },
            totalBytes = null,
            stopReason = 0,
            failureReason = null,
            createdAtEpochMillis = existingParent?.createdAtEpochMillis ?: now,
            updatedAtEpochMillis = now,
        )
        downloadDao.upsert(parentEntity)
        downloadDao.upsertAll(childEntities)

        for ((spec, childEntity) in specsToLaunch) {
            launchLeafLocked(post, spec, childEntity)
        }
        recomputeParentTaskState(parentTaskId)
        downloadDao.findById(parentTaskId)?.toDomain() ?: parentEntity.toDomain()
    }

    suspend fun pauseTask(taskId: String) {
        val jobsToCancel = mutableListOf<String>()
        val targetEntities = coordinatorMutex.withLock {
            val task = downloadDao.findById(taskId) ?: return@withLock emptyList()
            val leaves = if (task.kind == DownloadKind.POST.name) {
                downloadDao.findByParent(task.taskId)
            } else {
                listOf(task)
            }
            val now = clock.now().toEpochMilliseconds()
            for (leaf in leaves) {
                if (leaf.state == DownloadState.QUEUED.name || leaf.state == DownloadState.RUNNING.name) {
                    activeJobs.remove(leaf.taskId)?.cancel()
                    jobsToCancel.add(leaf.taskId)
                    downloadDao.updateState(leaf.taskId, DownloadState.PAUSED.name, STOP_REASON_USER_PAUSED, null, now)
                }
            }
            if (task.kind == DownloadKind.POST.name) {
                recomputeParentTaskState(task.taskId)
            } else {
                task.parentTaskId?.let { recomputeParentTaskState(it) }
            }
            leaves
        }
        for (leaf in targetEntities) {
            if (leaf.taskId in jobsToCancel || leaf.kind != DownloadKind.IMAGE.name) {
                engine.pause(leaf.taskId)
            }
        }
    }

    suspend fun resumeTask(taskId: String) {
        resumeOrRetry(taskId)
    }

    suspend fun retryTask(taskId: String) {
        resumeOrRetry(taskId)
    }

    private suspend fun resumeOrRetry(taskId: String) = coordinatorMutex.withLock {
        val task = downloadDao.findById(taskId) ?: return@withLock
        val postId = ArchiveRelativePaths.validateSingleSegment(task.postId)
        val postContent = loadOfflinePost(postId)
            ?: throw IllegalStateException("Cannot resume task $taskId without stored post manifest")
        val leaves = if (task.kind == DownloadKind.POST.name) {
            downloadDao.findByParent(task.taskId)
        } else {
            listOf(task)
        }
        val now = clock.now().toEpochMilliseconds()
        for (leaf in leaves) {
            if (leaf.state == DownloadState.COMPLETED.name) continue
            if (activeJobs[leaf.taskId]?.isActive == true) continue
            val mediaId = leaf.mediaId ?: continue
            val spec = resolveSpecFromPost(postContent.post, mediaId, leaf.sourceUrl) ?: continue
            val reset = leaf.copy(
                state = DownloadState.QUEUED.name,
                stopReason = 0,
                failureReason = null,
                updatedAtEpochMillis = now,
            )
            downloadDao.upsert(reset)
            launchLeafLocked(postContent.post, spec, reset)
        }
        if (task.kind == DownloadKind.POST.name) {
            recomputeParentTaskState(task.taskId)
        } else {
            task.parentTaskId?.let { recomputeParentTaskState(it) }
        }
    }

    suspend fun cancelTask(taskId: String) {
        val leaves = coordinatorMutex.withLock {
            val task = downloadDao.findById(taskId) ?: return@withLock emptyList()
            val targetLeaves = if (task.kind == DownloadKind.POST.name) {
                downloadDao.findByParent(task.taskId)
            } else {
                listOf(task)
            }
            val now = clock.now().toEpochMilliseconds()
            for (leaf in targetLeaves) {
                activeJobs.remove(leaf.taskId)?.cancel()
                downloadDao.updateState(leaf.taskId, DownloadState.CANCELLED.name, 0, null, now)
            }
            if (task.kind == DownloadKind.POST.name) {
                downloadDao.updateState(task.taskId, DownloadState.CANCELLED.name, 0, null, now)
            } else {
                task.parentTaskId?.let { recomputeParentTaskState(it) }
            }
            targetLeaves
        }
        for (leaf in leaves) {
            engine.cancel(leaf.taskId)
        }
    }

    suspend fun removeTask(taskId: String) {
        val task = downloadDao.findById(taskId) ?: return
        if (task.kind == DownloadKind.POST.name) {
            for (child in downloadDao.findByParent(task.taskId)) {
                activeJobs.remove(child.taskId)?.cancel()
                downloadDao.deleteById(child.taskId)
            }
        } else {
            activeJobs.remove(taskId)?.cancel()
        }
        downloadDao.deleteById(taskId)
    }

    suspend fun pauseAll() {
        val targets = downloadDao.listAll().filter {
            it.kind != DownloadKind.POST.name &&
                (it.state == DownloadState.RUNNING.name || it.state == DownloadState.QUEUED.name)
        }
        for (task in targets) {
            pauseTask(task.taskId)
        }
    }

    suspend fun resumeAll() {
        val targets = downloadDao.listAll().filter {
            it.kind != DownloadKind.POST.name &&
                (it.state == DownloadState.PAUSED.name || it.state == DownloadState.FAILED.name)
        }
        for (task in targets) {
            runCatching { resumeTask(task.taskId) }
        }
    }

    suspend fun deleteArchive(postId: String) {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        val leafIds = coordinatorMutex.withLock {
            val tasks = downloadDao.findByPost(cleanPostId)
            for (task in tasks) {
                activeJobs.remove(task.taskId)?.cancel()
            }
            downloadDao.deleteByPost(cleanPostId)
            offlineArchiveDao.deleteByPostId(cleanPostId)
            tasks.filter { it.kind != DownloadKind.POST.name }.map { it.taskId }
        }
        for (leafId in leafIds) {
            engine.cancel(leafId)
        }
        fileSystem.deleteRecursively(cleanPostId)
    }

    suspend fun deleteMediaAsset(postId: String, mediaId: String) {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        val cleanMediaId = ArchiveRelativePaths.validateSingleSegment(mediaId)
        val taskId = assetTaskId(cleanPostId, cleanMediaId)
        coordinatorMutex.withLock {
            activeJobs.remove(taskId)?.cancel()
            downloadDao.deleteById(taskId)
        }
        engine.cancel(taskId)

        var shouldDeleteWholePost = false
        var targetToDelete: String? = null
        manifestMutex.withLock {
            val manifestPath = postManifestPath(cleanPostId)
            val jsonText = fileSystem.readText(manifestPath) ?: return@withLock
            val dto = runCatching { PostArchiveManifestDto.decodeFromJson(jsonText) }.getOrNull() ?: return@withLock
            val removed = dto.assets.firstOrNull { it.mediaId == cleanMediaId }
            val remaining = dto.assets.filterNot { it.mediaId == cleanMediaId }
            targetToDelete = when (removed?.kind) {
                ArchiveAssetKind.VIDEO_HLS.name, ArchiveAssetKind.VIDEO_MP4.name ->
                    ArchiveRelativePaths.parentOf(removed.relativePath)
                else -> removed?.relativePath
            }
            val existingArchive = offlineArchiveDao.findByPostId(cleanPostId)
            if (remaining.isEmpty() && existingArchive?.isFullPost == false) {
                shouldDeleteWholePost = true
            } else {
                val updated = dto.copy(assets = remaining).validateStructure()
                fileSystem.writeTextAtomic(manifestPath, updated.encodeToJson())
            }
        }
        if (shouldDeleteWholePost) {
            deleteArchive(cleanPostId)
        } else {
            targetToDelete?.let { fileSystem.deleteRecursively(it) }
            refreshOfflineArchiveIndex(cleanPostId)
        }
    }

    suspend fun loadOfflinePost(postId: String): OfflinePostContent? {
        val cleanPostId = runCatching { ArchiveRelativePaths.validateSingleSegment(postId) }.getOrNull() ?: return null
        val text = fileSystem.readText(postManifestPath(cleanPostId)) ?: return null
        return runCatching { PostArchiveManifestDto.decodeFromJson(text).toDomain() }.getOrNull()
    }

    suspend fun reconcileArchives(): ReconciliationReport {
        val archives = offlineArchiveDao.listAll()
        var completeCount = 0
        val partialIds = mutableListOf<String>()
        val needsRepairIds = mutableListOf<String>()
        val missingIds = mutableListOf<String>()
        val now = clock.now().toEpochMilliseconds()

        for (archive in archives) {
            val integrity = verifyArchiveIntegrity(archive.postId, archive.isFullPost)
            offlineArchiveDao.updateIntegrity(archive.postId, integrity.name, now)
            when (integrity) {
                ArchiveIntegrity.COMPLETE -> completeCount++
                ArchiveIntegrity.PARTIAL -> partialIds.add(archive.postId)
                ArchiveIntegrity.NEEDS_REPAIR -> needsRepairIds.add(archive.postId)
                ArchiveIntegrity.MISSING -> missingIds.add(archive.postId)
            }
        }
        return ReconciliationReport(
            checkedCount = archives.size,
            completeCount = completeCount,
            partialPostIds = partialIds,
            needsRepairPostIds = needsRepairIds,
            missingPostIds = missingIds,
        )
    }

    suspend fun repairAsset(postId: String, mediaId: String, freshSourceUrl: String? = null): OfflineArchive {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        val offline = loadOfflinePost(cleanPostId)
            ?: throw IllegalStateException("Missing offline post manifest for $cleanPostId")
        val existingAsset = offline.assets[mediaId]
        val spec = resolveSpecFromPost(
            post = offline.post,
            mediaId = mediaId,
            overrideUrl = freshSourceUrl ?: existingAsset?.sourceUrl,
        ) ?: throw IllegalArgumentException("Media $mediaId not found in post $cleanPostId")

        val taskId = assetTaskId(cleanPostId, mediaId)
        val existingTask = downloadDao.findById(taskId)
        val now = clock.now().toEpochMilliseconds()
        val runningTask = DownloadTaskEntity(
            taskId = taskId,
            parentTaskId = existingTask?.parentTaskId,
            postId = cleanPostId,
            mediaId = mediaId,
            kind = spec.downloadKind.name,
            title = "${offline.post.title} · $mediaId",
            sourceUrl = spec.sourceUrl,
            relativePath = spec.relativePath,
            state = DownloadState.RUNNING.name,
            bytesDownloaded = 0L,
            totalBytes = null,
            stopReason = 0,
            failureReason = null,
            createdAtEpochMillis = existingTask?.createdAtEpochMillis ?: now,
            updatedAtEpochMillis = now,
        )
        downloadDao.upsert(runningTask)

        return try {
            val result = executeDownload(taskId, cleanPostId, spec)
            recordAssetSuccess(
                post = offline.post,
                spec = spec,
                result = result,
                taskEntity = runningTask,
            )
            runningTask.parentTaskId?.let { recomputeParentTaskState(it) }
            val entity = refreshOfflineArchiveIndex(cleanPostId)
                ?: error("Offline archive index missing after repair for $cleanPostId")
            entity.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            downloadDao.updateState(
                taskId = taskId,
                state = DownloadState.FAILED.name,
                stopReason = 0,
                failureReason = e.message ?: e::class.simpleName,
                updatedAtEpochMillis = clock.now().toEpochMilliseconds(),
            )
            runningTask.parentTaskId?.let { recomputeParentTaskState(it) }
            throw e
        }
    }

    internal suspend fun awaitIdle() {
        while (true) {
            val pending = coordinatorMutex.withLock {
                activeJobs.values.filter { it.isActive }
            }
            if (pending.isEmpty()) break
            for (job in pending) {
                job.join()
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    private fun launchLeafLocked(
        post: PostDetail,
        spec: MediaSpec,
        initialEntity: DownloadTaskEntity,
    ) {
        val cleanPostId = initialEntity.postId
        val taskId = initialEntity.taskId
        val job = scope.launch {
            try {
                concurrencySemaphore.withPermit {
                    downloadDao.updateState(
                        taskId = taskId,
                        state = DownloadState.RUNNING.name,
                        stopReason = 0,
                        failureReason = null,
                        updatedAtEpochMillis = clock.now().toEpochMilliseconds(),
                    )
                    initialEntity.parentTaskId?.let { recomputeParentTaskState(it) }

                    val result = executeDownload(taskId, cleanPostId, spec)
                    recordAssetSuccess(
                        post = post,
                        spec = spec,
                        result = result,
                        taskEntity = initialEntity,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                downloadDao.updateState(
                    taskId = taskId,
                    state = DownloadState.FAILED.name,
                    stopReason = 0,
                    failureReason = e.message ?: e::class.simpleName,
                    updatedAtEpochMillis = clock.now().toEpochMilliseconds(),
                )
                refreshOfflineArchiveIndex(cleanPostId)
            } finally {
                coordinatorMutex.withLock {
                    activeJobs.remove(taskId)
                }
                initialEntity.parentTaskId?.let { recomputeParentTaskState(it) }
            }
        }
        activeJobs[taskId] = job
    }

    private suspend fun executeDownload(
        taskId: String,
        postId: String,
        spec: MediaSpec,
    ): com.app.mrds.core.domain.EngineDownloadResult {
        var lastReportedBytes = -1L
        var lastReportedTotal: Long? = null
        return engine.downloadAsset(
            EngineDownloadRequest(
                taskId = taskId,
                postId = postId,
                mediaId = spec.mediaId,
                kind = spec.assetKind,
                sourceUrl = spec.sourceUrl,
                targetRelativePath = spec.relativePath,
                targetManifestRelativePath = spec.manifestPath,
            ),
        ) { downloaded, total ->
            if (lastReportedBytes < 0L || downloaded - lastReportedBytes >= PROGRESS_REPORT_STEP_BYTES || total != lastReportedTotal) {
                lastReportedBytes = downloaded
                lastReportedTotal = total
                val now = clock.now().toEpochMilliseconds()
                downloadDao.updateProgress(taskId, downloaded, total, now)
                downloadDao.findById(taskId)?.parentTaskId?.let { recomputeParentProgress(it, now) }
            }
        }
    }

    private suspend fun recordAssetSuccess(
        post: PostDetail,
        spec: MediaSpec,
        result: com.app.mrds.core.domain.EngineDownloadResult,
        taskEntity: DownloadTaskEntity,
    ) {
        val cleanPostId = taskEntity.postId
        val now = clock.now().toEpochMilliseconds()
        downloadDao.upsert(
            taskEntity.copy(
                relativePath = result.relativePath,
                state = DownloadState.COMPLETED.name,
                bytesDownloaded = result.bytes,
                totalBytes = result.bytes,
                stopReason = 0,
                failureReason = null,
                updatedAtEpochMillis = now,
            ),
        )
        manifestMutex.withLock {
            val manifestPath = postManifestPath(cleanPostId)
            val existing = fileSystem.readText(manifestPath)?.let {
                runCatching { PostArchiveManifestDto.decodeFromJson(it) }.getOrNull()
            }
            val newAsset = ArchiveAssetDto(
                mediaId = spec.mediaId,
                kind = spec.assetKind.name,
                sourceUrl = spec.sourceUrl,
                relativePath = ArchiveRelativePaths.validate(result.relativePath),
                manifestPath = result.manifestPath?.let(ArchiveRelativePaths::validate),
                bytes = result.bytes,
                sha256 = result.sha256,
            )
            val mergedAssets = ((existing?.assets.orEmpty().filterNot { it.mediaId == spec.mediaId }) + newAsset)
                .sortedBy { it.mediaId }
            val updatedManifest = post.toManifestDto(
                assets = mergedAssets,
                archivedAtEpochMillis = existing?.archivedAtEpochMillis ?: now,
            )
            fileSystem.writeTextAtomic(manifestPath, updatedManifest.encodeToJson())
        }
        refreshOfflineArchiveIndex(cleanPostId)
    }

    private suspend fun ensureManifestMetadata(post: PostDetail) = manifestMutex.withLock {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(post.id)
        val manifestPath = postManifestPath(cleanPostId)
        val existing = fileSystem.readText(manifestPath)?.let {
            runCatching { PostArchiveManifestDto.decodeFromJson(it) }.getOrNull()
        }
        if (existing == null) {
            val dto = post.toManifestDto(
                assets = emptyList(),
                archivedAtEpochMillis = clock.now().toEpochMilliseconds(),
            )
            fileSystem.writeTextAtomic(manifestPath, dto.encodeToJson())
        }
    }

    private suspend fun refreshOfflineArchiveIndex(
        postId: String,
        overrideFullPost: Boolean? = null,
    ): OfflineArchiveEntity? {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        val manifestPath = postManifestPath(cleanPostId)
        val jsonText = fileSystem.readText(manifestPath) ?: return null
        val dto = runCatching { PostArchiveManifestDto.decodeFromJson(jsonText) }.getOrNull() ?: return null
        val offline = dto.toDomain()
        val isFullPost = overrideFullPost ?: offlineArchiveDao.findByPostId(cleanPostId)?.isFullPost ?: true
        val integrity = verifyArchiveIntegrity(cleanPostId, isFullPost)
        val tagsList = offline.post.tags.mapNotNull { it.text.trim().ifBlank { null } } +
            offline.post.categories.mapNotNull { it.name.trim().ifBlank { null } }
        val bodyText = offline.post.blocks.mapNotNull { block ->
            when (block) {
                is PostBlock.Text -> block.value.trim().ifBlank { null }
                is PostBlock.Hyperlink -> block.label.trim().ifBlank { null }
                is PostBlock.Image -> block.alt.trim().ifBlank { null }
                else -> null
            }
        }.joinToString("\n")
        val now = clock.now().toEpochMilliseconds()
        val entity = OfflineArchiveEntity(
            postId = cleanPostId,
            schemaVersion = dto.schemaVersion,
            manifestPath = manifestPath,
            integrityStatus = integrity.name,
            totalBytes = dto.assets.sumOf { it.bytes },
            imageCount = dto.assets.count { it.kind == ArchiveAssetKind.IMAGE.name },
            videoCount = dto.assets.count { it.kind != ArchiveAssetKind.IMAGE.name },
            title = offline.post.title,
            author = offline.post.author,
            tagsText = tagsList.distinct().joinToString("\n"),
            bodyText = bodyText,
            searchTokens = ArchiveSearchTokenizer.buildSearchTokens(
                postId = cleanPostId,
                title = offline.post.title,
                tags = tagsList,
                bodyText = bodyText,
            ),
            archivedAtEpochMillis = dto.archivedAtEpochMillis,
            updatedAtEpochMillis = now,
            isFullPost = isFullPost,
        )
        offlineArchiveDao.upsert(entity)
        return entity
    }

    private suspend fun verifyArchiveIntegrity(postId: String, isFullPost: Boolean): ArchiveIntegrity {
        val manifestText = fileSystem.readText(postManifestPath(postId)) ?: return ArchiveIntegrity.MISSING
        val manifest = runCatching { PostArchiveManifestDto.decodeFromJson(manifestText) }.getOrNull()
            ?: return ArchiveIntegrity.NEEDS_REPAIR

        for (asset in manifest.assets) {
            val ok = when (ArchiveAssetKind.valueOf(asset.kind)) {
                ArchiveAssetKind.IMAGE, ArchiveAssetKind.VIDEO_MP4 -> {
                    fileSystem.fileSize(asset.relativePath) == asset.bytes &&
                        fileSystem.sha256Hex(asset.relativePath) == asset.sha256
                }
                ArchiveAssetKind.VIDEO_HLS -> verifyHlsAsset(asset)
            }
            if (!ok) return ArchiveIntegrity.NEEDS_REPAIR
        }

        if (!isFullPost) {
            return ArchiveIntegrity.COMPLETE
        }

        val expectedMediaCount = manifest.blocks.count { block ->
            block.type == "image" || (block.type == "video" && block.sources.isNotEmpty())
        }
        return if (manifest.assets.size < expectedMediaCount) {
            ArchiveIntegrity.PARTIAL
        } else {
            ArchiveIntegrity.COMPLETE
        }
    }

    private suspend fun verifyHlsAsset(asset: ArchiveAssetDto): Boolean {
        val manifestPath = asset.manifestPath ?: return false
        val videoJson = fileSystem.readText(manifestPath) ?: return false
        val parsed = runCatching { VideoArchiveManifest.decodeFromJson(videoJson).also { it.validateStructure() } }
            .getOrNull() ?: return false
        val playlistSize = fileSystem.fileSize(asset.relativePath) ?: return false
        val playlistHash = fileSystem.sha256Hex(asset.relativePath) ?: return false
        if (playlistSize != parsed.playlist.bytes || playlistHash != parsed.playlist.sha256) return false
        for (segment in parsed.segments) {
            val segRelPath = ArchiveRelativePaths.resolveSibling(asset.relativePath, segment.path)
            if (fileSystem.fileSize(segRelPath) != segment.bytes) return false
            if (fileSystem.sha256Hex(segRelPath) != segment.sha256) return false
        }
        return engine.verifyVideoArchive(ArchiveRelativePaths.parentOf(asset.relativePath))
    }

    private suspend fun recomputeParentProgress(parentTaskId: String, now: Long) {
        val children = downloadDao.findByParent(parentTaskId)
        if (children.isEmpty()) return
        val downloaded = children.sumOf { it.bytesDownloaded }
        val total = if (children.all { it.totalBytes != null }) children.sumOf { it.totalBytes ?: 0L } else null
        downloadDao.updateProgress(parentTaskId, downloaded, total, now)
    }

    private suspend fun recomputeParentTaskState(parentTaskId: String) {
        val parent = downloadDao.findById(parentTaskId) ?: return
        val children = downloadDao.findByParent(parentTaskId)
        if (children.isEmpty()) return
        val state = when {
            children.any { it.state == DownloadState.RUNNING.name } -> DownloadState.RUNNING
            children.any { it.state == DownloadState.QUEUED.name } -> DownloadState.QUEUED
            children.all { it.state == DownloadState.COMPLETED.name } -> DownloadState.COMPLETED
            children.any { it.state == DownloadState.PAUSED.name } -> DownloadState.PAUSED
            children.any { it.state == DownloadState.FAILED.name } -> DownloadState.FAILED
            children.all { it.state == DownloadState.CANCELLED.name } -> DownloadState.CANCELLED
            else -> DownloadState.FAILED
        }
        val firstFailure = children.firstOrNull { it.state == DownloadState.FAILED.name }?.failureReason
        val bytes = children.sumOf { it.bytesDownloaded }
        val total = if (children.all { it.totalBytes != null }) children.sumOf { it.totalBytes ?: 0L } else null
        val now = clock.now().toEpochMilliseconds()
        downloadDao.upsert(
            parent.copy(
                state = state.name,
                bytesDownloaded = bytes,
                totalBytes = total,
                stopReason = if (state == DownloadState.PAUSED) STOP_REASON_USER_PAUSED else 0,
                failureReason = firstFailure,
                updatedAtEpochMillis = now,
            ),
        )
    }

    private fun collectDownloadSpecs(cleanPostId: String, post: PostDetail): List<MediaSpec> {
        val seen = HashSet<String>()
        val specs = mutableListOf<MediaSpec>()
        for (block in post.blocks) {
            when (block) {
                is PostBlock.Image -> {
                    val safeId = ArchiveRelativePaths.validateSingleSegment(block.mediaId)
                    if (seen.add(safeId)) {
                        specs.add(
                            MediaSpec(
                                mediaId = safeId,
                                downloadKind = DownloadKind.IMAGE,
                                assetKind = ArchiveAssetKind.IMAGE,
                                sourceUrl = block.url,
                                relativePath = imageRelativePath(cleanPostId, safeId),
                                manifestPath = null,
                            ),
                        )
                    }
                }
                is PostBlock.Video -> {
                    val safeId = ArchiveRelativePaths.validateSingleSegment(block.mediaId)
                    val selected = selectBestVideoSource(block.sources) ?: continue
                    if (seen.add(safeId)) {
                        specs.add(videoSpec(cleanPostId, safeId, selected))
                    }
                }
                else -> Unit
            }
        }
        return specs
    }

    private fun resolveSpecFromPost(post: PostDetail, mediaId: String, overrideUrl: String? = null): MediaSpec? {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(post.id)
        for (block in post.blocks) {
            when (block) {
                is PostBlock.Image -> if (block.mediaId == mediaId) {
                    val safeId = ArchiveRelativePaths.validateSingleSegment(mediaId)
                    return MediaSpec(
                        mediaId = safeId,
                        downloadKind = DownloadKind.IMAGE,
                        assetKind = ArchiveAssetKind.IMAGE,
                        sourceUrl = overrideUrl ?: block.url,
                        relativePath = imageRelativePath(cleanPostId, safeId),
                        manifestPath = null,
                    )
                }
                is PostBlock.Video -> if (block.mediaId == mediaId) {
                    val selected = selectBestVideoSource(block.sources) ?: return null
                    val finalUrl = overrideUrl ?: selected.url
                    return videoSpec(cleanPostId, ArchiveRelativePaths.validateSingleSegment(mediaId), selected.copy(url = finalUrl))
                }
                else -> Unit
            }
        }
        return null
    }

    private fun selectBestVideoSource(sources: List<VideoSource>): VideoSource? {
        val valid = sources.filter { it.url.isNotBlank() && it.format != VideoFormat.UNKNOWN }
        return valid.firstOrNull { it.quality == VideoQuality.H264 && it.format == VideoFormat.HLS }
            ?: valid.firstOrNull { it.format == VideoFormat.HLS }
            ?: valid.firstOrNull { it.format == VideoFormat.MP4 }
            ?: sources.firstOrNull { it.url.isNotBlank() }
    }

    private fun videoSpec(postId: String, mediaId: String, source: VideoSource): MediaSpec {
        val cleanPostId = ArchiveRelativePaths.validateSingleSegment(postId)
        val cleanMediaId = ArchiveRelativePaths.validateSingleSegment(mediaId)
        return when (source.format) {
            VideoFormat.MP4 -> MediaSpec(
                mediaId = cleanMediaId,
                downloadKind = DownloadKind.VIDEO_MP4,
                assetKind = ArchiveAssetKind.VIDEO_MP4,
                sourceUrl = source.url,
                relativePath = ArchiveRelativePaths.validate("$cleanPostId/videos/$cleanMediaId/video.mp4"),
                manifestPath = null,
            )
            VideoFormat.HLS, VideoFormat.UNKNOWN -> MediaSpec(
                mediaId = cleanMediaId,
                downloadKind = DownloadKind.VIDEO_HLS,
                assetKind = ArchiveAssetKind.VIDEO_HLS,
                sourceUrl = source.url,
                relativePath = ArchiveRelativePaths.validate("$cleanPostId/videos/$cleanMediaId/index.m3u8"),
                manifestPath = ArchiveRelativePaths.validate("$cleanPostId/videos/$cleanMediaId/manifest.json"),
            )
        }
    }

    private fun imageRelativePath(postId: String, mediaId: String): String =
        ArchiveRelativePaths.validate(
            "${ArchiveRelativePaths.validateSingleSegment(postId)}/images/${ArchiveRelativePaths.validateSingleSegment(mediaId)}.img",
        )

    private fun postManifestPath(postId: String): String =
        ArchiveRelativePaths.validate("${ArchiveRelativePaths.validateSingleSegment(postId)}/post.json")

    private fun postTaskId(postId: String): String = "post:$postId"

    private fun assetTaskId(postId: String, mediaId: String): String = "asset:$postId:$mediaId"

    private data class MediaSpec(
        val mediaId: String,
        val downloadKind: DownloadKind,
        val assetKind: ArchiveAssetKind,
        val sourceUrl: String,
        val relativePath: String,
        val manifestPath: String?,
    )

    private companion object {
        const val STOP_REASON_USER_PAUSED = 1
        const val PROGRESS_REPORT_STEP_BYTES = 16_384L
    }
}
