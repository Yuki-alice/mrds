package com.app.mrds

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.room3.Room
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.media.ArticleDownloadStore
import com.app.mrds.core.media.ArticleImageLoader
import com.app.mrds.core.media.ArticleMediaOrigins
import com.app.mrds.core.ui.theme.AppTheme
import com.app.mrds.data.download.AndroidArchiveFileSystem
import com.app.mrds.data.download.AndroidMediaDownloadEngine
import com.app.mrds.data.download.DefaultDownloadRepository
import com.app.mrds.data.download.DownloadCoordinator
import com.app.mrds.data.library.DefaultLibraryRepository
import com.app.mrds.data.settings.DefaultPreferencesRepository
import com.app.mrds.verification.P0PhaseReport
import com.app.mrds.verification.P0ScenarioDeps
import com.app.mrds.verification.P0ScenarioScreen
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath

private const val TAG = "P0Check"
private val UNSAFE_RUN_ID_CHARS = Regex("[^A-Za-z0-9_-]")
private val SUPPORTED_PHASES = setOf("online", "resume", "offline")

/**
 * Opt-in emulator host for the shared P0 main-path scenario.
 * Launched explicitly via:
 * adb shell am start -n com.app.mrds.p0check/com.app.mrds.P0CheckActivity \
 *   --es phase online --es runId run1 --es serverOrigin http://127.0.0.1:18923 --ez reset true
 */
class P0CheckActivity : ComponentActivity() {
    private var store: ArticleDownloadStore? = null
    private var coordinator: DownloadCoordinator? = null
    private var imageLoader: ArticleImageLoader? = null
    private var db: AppDatabase? = null
    private val lifecycleLogLock = Any()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val rawPhase = intent.getStringExtra("phase") ?: "online"
        val phase = if (rawPhase in SUPPORTED_PHASES) rawPhase else "online"
        val runId = (intent.getStringExtra("runId") ?: "run1")
            .replace(UNSAFE_RUN_ID_CHARS, "")
            .ifBlank { "run1" }
        val serverOrigin = (intent.getStringExtra("serverOrigin") ?: "http://127.0.0.1:18923")
            .trimEnd('/')
        val reset = intent.getBooleanExtra("reset", false) && phase == "online"
        val dbName = "p0-$runId.db"
        val archiveRoot = File(filesDir, "p0-archives-$runId")
        val coilCacheDir = File(cacheDir, "p0-coil-$runId")

        if (reset) {
            deleteDatabase(dbName)
            File(filesDir, "$dbName-wal").delete()
            File(filesDir, "$dbName-shm").delete()
            File(filesDir, "$dbName-journal").delete()
            archiveRoot.deleteRecursively()
            coilCacheDir.deleteRecursively()
            filesDir.listFiles()
                ?.filter { it.name.startsWith("p0-report-$runId-") }
                ?.forEach { it.delete() }
            File(filesDir, "p0-lifecycle-$runId.log").delete()
            Log.i(TAG, "RESET runId=$runId phase=$phase db=$dbName")
        }

        val downloadStore = ArticleDownloadStore.get(applicationContext)
        downloadStore.allowLoopbackForVerification = true
        store = downloadStore

        val database = createAppDatabase(Room.databaseBuilder<AppDatabase>(applicationContext, dbName))
        db = database
        archiveRoot.mkdirs()

        val fileSystem = AndroidArchiveFileSystem(archiveRoot)
        val loader = ArticleImageLoader(
            applicationContext,
            origins = ArticleMediaOrigins.images + setOf(serverOrigin),
            cacheDirectory = coilCacheDir.absolutePath.toPath(),
        )
        imageLoader = loader
        val engine = AndroidMediaDownloadEngine(
            appContext = applicationContext,
            imageLoader = loader,
            fileSystem = fileSystem,
        )
        val coord = DownloadCoordinator(
            downloadDao = database.downloads(),
            offlineArchiveDao = database.offlineArchives(),
            engine = engine,
            fileSystem = fileSystem,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        coordinator = coord

        val deps = P0ScenarioDeps(
            runId = runId,
            postId = "900001",
            serverOrigin = serverOrigin,
            archiveFileSystem = fileSystem,
            imageLoader = loader,
            libraryRepository = DefaultLibraryRepository(database.library(), database.playback()),
            downloadRepository = DefaultDownloadRepository(coord),
            preferencesRepository = DefaultPreferencesRepository(database.appSettings()),
            awaitDownloadsIdle = { coord.awaitIdle() },
            writeReport = { report: P0PhaseReport ->
                writeReportFile(report, runId, phase)
            },
        )

        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    appendLifecycleLog("LIFECYCLE_ON_START", phase, runId)
                }

                override fun onStop(owner: LifecycleOwner) {
                    appendLifecycleLog("LIFECYCLE_ON_STOP", phase, runId)
                }
            },
        )
        Log.i(
            TAG,
            "START phase=$phase runId=$runId origin=$serverOrigin reset=$reset " +
                "archives=${archiveRoot.absolutePath}",
        )

        setContent {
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

    private suspend fun writeReportFile(report: P0PhaseReport, runId: String, phase: String) {
        withContext(Dispatchers.IO) {
            val file = File(filesDir, "p0-report-$runId-$phase.json")
            file.writeText(report.toJson())
            Log.i(TAG, "REPORT_READY path=${file.absolutePath} allPassed=${report.allPassed}")
        }
    }

    private fun appendLifecycleLog(event: String, phase: String, runId: String) {
        val line = "$event phase=$phase runId=$runId ts=${System.currentTimeMillis()}"
        Log.i(TAG, line)
        synchronized(lifecycleLogLock) {
            runCatching {
                File(filesDir, "p0-lifecycle-$runId.log").appendText(line + "\n")
            }
        }
    }

    override fun onDestroy() {
        // Keep DB/coordinator/loader alive across configuration changes so any retained
        // scenario state and in-flight downloads continue writing to the same files.
        if (isFinishing) {
            store?.allowLoopbackForVerification = false
            coordinator?.close()
            imageLoader?.close()
            db?.close()
            coordinator = null
            imageLoader = null
            db = null
            store = null
        }
        super.onDestroy()
    }
}
