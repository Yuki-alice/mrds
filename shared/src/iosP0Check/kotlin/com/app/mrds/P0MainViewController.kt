@file:OptIn(ExperimentalForeignApi::class)

package com.app.mrds

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.room3.Room
import coil3.PlatformContext
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.ArticleMediaOrigins
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.data.download.DefaultDownloadRepository
import com.app.mrds.data.download.DownloadCoordinator
import com.app.mrds.data.download.IosArchiveFileSystem
import com.app.mrds.data.download.IosMediaDownloadEngine
import com.app.mrds.data.library.DefaultLibraryRepository
import com.app.mrds.data.settings.DefaultPreferencesRepository
import com.app.mrds.di.DATABASE_NAME
import com.app.mrds.di.DatabaseBuilder
import com.app.mrds.di.iosPlatformModule
import com.app.mrds.verification.P0PhaseReport
import com.app.mrds.verification.P0ScenarioDeps
import com.app.mrds.verification.P0ScenarioScreen
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSLog
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNotificationName
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIViewController

private val iosSupportPath: String by lazy {
    val directory = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    requireNotNull(directory?.path) { "Application Support is unavailable" }
}

private val iosDatabaseBuilder = DatabaseBuilder {
    Room.databaseBuilder<AppDatabase>(name = "$iosSupportPath/$DATABASE_NAME")
}

private val iosPlatform by lazy { iosPlatformModule(iosSupportPath) }

private val p0LifecycleTokens = mutableListOf<Any>()
private val UNSAFE_RUN_ID_CHARS = Regex("[^A-Za-z0-9_-]")
private val SUPPORTED_PHASES = setOf("online", "resume", "offline")

/**
 * Replaces iosMain MainViewController only when `-PverifyIosP0` is set.
 * Without `--mrds-p0-selftest` in process arguments, runs the production AppRoot unchanged.
 */
fun MainViewController(): UIViewController {
    val args = NSProcessInfo.processInfo.arguments.mapNotNull { it as? String }
    if ("--mrds-p0-selftest" !in args) {
        return ComposeUIViewController { AppRoot(iosDatabaseBuilder, iosPlatform) }
    }

    val rawPhase = argValue(args, "--p0-phase") ?: "online"
    val phase = if (rawPhase in SUPPORTED_PHASES) rawPhase else "online"
    val runId = (argValue(args, "--p0-run") ?: "run1")
        .replace(UNSAFE_RUN_ID_CHARS, "")
        .ifBlank { "run1" }
    val serverOrigin = (argValue(args, "--p0-origin") ?: "http://127.0.0.1:18923")
        .trimEnd('/')
    val resetFlag = argValue(args, "--p0-reset")?.lowercase()
    val resetRequested = resetFlag in setOf("true", "1", "yes") || "--p0-reset" in args
    val reset = resetRequested && phase == "online"

    val p0Dir = "$iosSupportPath/mrds-p0/$runId"
    val fileManager = NSFileManager.defaultManager
    if (reset) {
        fileManager.removeItemAtPath(p0Dir, error = null)
        for (p in SUPPORTED_PHASES) {
            fileManager.removeItemAtPath("$iosSupportPath/p0-report-$runId-$p.json", error = null)
        }
    }
    fileManager.createDirectoryAtPath(
        p0Dir,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )

    val db = createAppDatabase(Room.databaseBuilder<AppDatabase>(name = "$p0Dir/db.sqlite"))
    val fileSystem = IosArchiveFileSystem(p0Dir)
    val imageLoader = ArticleImageLoader(
        PlatformContext.INSTANCE,
        origins = ArticleMediaOrigins.images + setOf(serverOrigin),
        cacheDirectory = "$p0Dir/coil-cache".toPath(),
    )
    val engine = IosMediaDownloadEngine(imageLoader, fileSystem)
    val coordinator = DownloadCoordinator(
        downloadDao = db.downloads(),
        offlineArchiveDao = db.offlineArchives(),
        engine = engine,
        fileSystem = fileSystem,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    val lifecycleLogPath = "$p0Dir/p0-lifecycle-$runId.log"
    val logLifecycle: (String) -> Unit = { event ->
        val ts = (NSDate().timeIntervalSince1970 * 1000).toLong()
        val line = "$event phase=$phase runId=$runId ts=$ts"
        NSLog("P0Check $line")
        val existing = NSString.stringWithContentsOfFile(
            lifecycleLogPath,
            encoding = NSUTF8StringEncoding,
            error = null,
        ).orEmpty()
        writeUtf8Atomically(lifecycleLogPath, existing + line + "\n")
    }

    registerLifecycleObserver(UIApplicationDidBecomeActiveNotification) { logLifecycle("LIFECYCLE_ON_START") }
    registerLifecycleObserver(UIApplicationWillResignActiveNotification) { logLifecycle("LIFECYCLE_ON_STOP") }
    registerLifecycleObserver(UIApplicationDidEnterBackgroundNotification) { logLifecycle("LIFECYCLE_ON_STOP") }
    logLifecycle("LIFECYCLE_ON_START")

    val deps = P0ScenarioDeps(
        runId = runId,
        postId = "900001",
        serverOrigin = serverOrigin,
        archiveFileSystem = fileSystem,
        imageLoader = imageLoader,
        libraryRepository = DefaultLibraryRepository(db.library(), db.playback()),
        downloadRepository = DefaultDownloadRepository(coordinator),
        preferencesRepository = DefaultPreferencesRepository(db.appSettings()),
        awaitDownloadsIdle = { coordinator.awaitIdle() },
        localPlaybackUriResolver = com.app.mrds.core.domain.LocalPlaybackUriResolver { abs, isHls ->
            if (isHls) com.app.mrds.data.download.IosLocalHlsServer.urlForIndex(abs) else null
        },
        writeReport = { report: P0PhaseReport ->
            withContext(Dispatchers.IO) {
                val json = report.toJson()
                val supportReportPath = "$iosSupportPath/p0-report-$runId-$phase.json"
                val runReportPath = "$p0Dir/p0-report-$runId-$phase.json"
                val ok1 = writeUtf8Atomically(supportReportPath, json)
                val ok2 = writeUtf8Atomically(runReportPath, json)
                NSLog("P0Check REPORT_READY path=$supportReportPath ok=$ok1 ok2=$ok2 allPassed=${report.allPassed}")
            }
        },
    )

    NSLog("P0Check START phase=$phase runId=$runId origin=$serverOrigin reset=$reset dir=$p0Dir")

    return ComposeUIViewController {
        AppTheme {
            Surface(Modifier.fillMaxSize()) {
                P0ScenarioScreen(
                    deps = deps,
                    phase = phase,
                    modifier = Modifier.fillMaxSize().statusBarsPadding(),
                )
            }
        }
    }
}

private fun argValue(args: List<String>, key: String): String? {
    val prefix = "$key="
    args.firstOrNull { it.startsWith(prefix) }?.let { return it.substring(prefix.length) }
    val index = args.indexOf(key)
    return if (index >= 0) args.getOrNull(index + 1) else null
}

private fun writeUtf8Atomically(path: String, content: String): Boolean {
    val bytes = content.encodeToByteArray()
    val data = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    return data.writeToFile(path, atomically = true)
}

private fun registerLifecycleObserver(name: NSNotificationName, onEvent: () -> Unit) {
    val token = NSNotificationCenter.defaultCenter.addObserverForName(
        name = name,
        `object` = null,
        queue = null,
        usingBlock = { _ -> onEvent() },
    )
    p0LifecycleTokens.add(token)
}
