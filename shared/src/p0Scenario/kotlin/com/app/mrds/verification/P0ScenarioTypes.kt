package com.app.mrds.verification

import com.app.mrds.core.domain.ArchiveFileSystem
import com.app.mrds.core.domain.DownloadRepository
import com.app.mrds.core.domain.LibraryRepository
import com.app.mrds.core.domain.LocalPlaybackUriResolver
import com.app.mrds.core.domain.PreferencesRepository
import com.app.mrds.core.media.ArticleImageLoader
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal data class P0StepResult(
    val name: String,
    val passed: Boolean,
    val detail: String = "",
)

internal data class P0PhaseReport(
    val runId: String,
    val phase: String,
    val finished: Boolean,
    val allPassed: Boolean,
    val steps: List<P0StepResult>,
    val metrics: Map<String, String> = emptyMap(),
) {
    fun toJson(): String = buildJsonObject {
        put("runId", runId)
        put("phase", phase)
        put("finished", finished)
        put("allPassed", allPassed)
        put(
            "steps",
            buildJsonArray {
                for (step in steps) {
                    add(
                        buildJsonObject {
                            put("name", step.name)
                            put("passed", step.passed)
                            put("detail", step.detail)
                        } as JsonObject,
                    )
                }
            },
        )
        put(
            "metrics",
            buildJsonObject {
                for ((key, value) in metrics) put(key, value)
            },
        )
    }.toString()
}

/**
 * Platform-injected real repositories and callbacks for the P0 main-path scenario.
 * Hosts supply isolated Room database instances and archive directories per runId.
 */
internal class P0ScenarioDeps(
    val runId: String,
    val postId: String,
    val serverOrigin: String,
    val archiveFileSystem: ArchiveFileSystem,
    val imageLoader: ArticleImageLoader,
    val libraryRepository: LibraryRepository,
    val downloadRepository: DownloadRepository,
    val preferencesRepository: PreferencesRepository,
    val awaitDownloadsIdle: suspend () -> Unit,
    val writeReport: suspend (P0PhaseReport) -> Unit,
    val localPlaybackUriResolver: LocalPlaybackUriResolver? = null,
)
