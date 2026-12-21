package com.app.mrds

import android.net.ConnectivityManager
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.room3.Room
import com.app.mrds.core.database.createAppDatabase
import com.app.mrds.core.database.AppDatabase
import com.app.mrds.core.media.ArticleMediaOrigins
import com.app.mrds.core.media.ArticlePlayback
import com.app.mrds.core.parser.ContentBlock
import com.app.mrds.core.parser.DetailParser
import com.app.mrds.core.ui.theme.AppTheme
import kotlinx.coroutines.*
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.exoplayer.ExoPlayerMediampPlayer
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val TAG = "PlaybackCheck"

/** Opt-in emulator probe. No media addresses or player commands are accepted via intents. */
class PlaybackCheckActivity : ComponentActivity() {
    private var active by mutableStateOf<ExoPlayerMediampPlayer?>(null)
    private var status by mutableStateOf("正在打开视频")
    private var checkpoint by mutableLongStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val offline = intent.getBooleanExtra("offline", false)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("火箭发射  ·  8316", style = MaterialTheme.typography.headlineSmall)
                        Text(if (offline) "本地 HLS" else "在线 HLS")
                        active?.let { Controls(it) } ?: Text(status)
                        Text("Room  ·  已保存 ${checkpoint} ms")
                    }
                }
            }
        }
        lifecycleScope.launch {
            val db = createAppDatabase(Room.databaseBuilder<AppDatabase>(applicationContext, "check.db"))
            try {
                val (article, id) = withContext(Dispatchers.IO) { File(filesDir, "article").readLines() }
                val online = getSystemService(ConnectivityManager::class.java).activeNetwork != null
                Log.i(TAG, "open offline=$offline network=$online")
                val uri = withContext(Dispatchers.IO) {
                    if (offline) File(filesDir, "offline/index.m3u8").toURI().toString()
                    else resolveVideo(article, id)
                }
                val playback = ArticlePlayback(applicationContext, db.playback())
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val saved = db.playback().find("8316", id)
                    Log.i(TAG, "start saved=${saved?.positionMs} intent=${saved?.playWhenReady}")
                    try {
                        playback.withPlayer("8316", id, uri, configure = {
                            // Attach the Compose surface while preparing, including paused cold starts.
                            val exo = (it as ExoPlayerMediampPlayer).impl
                            exo.volume = 0f
                            val surfaceReady = CompletableDeferred<Unit>()
                            exo.addListener(object : Player.Listener {
                                override fun onSurfaceSizeChanged(width: Int, height: Int) {
                                    if (width > 0 && height > 0) surfaceReady.complete(Unit)
                                }

                                override fun onRenderedFirstFrame() {
                                    Log.i(TAG, "frame pos=${exo.currentPosition}")
                                }
                            })
                            active = it
                            withTimeout(10_000) { surfaceReady.await() }
                        }) { player ->
                            val exo = (player as ExoPlayerMediampPlayer).impl
                            while (isActive) {
                                val state = player.state.value
                                check(state.mediaStatus !is MediaStatus.Error)
                                checkpoint = db.playback().find("8316", id)?.positionMs ?: 0
                                Log.i(TAG, "tick pos=${exo.currentPosition} play=${exo.isPlaying} " +
                                    "intent=${state.playWhenReady} native=${exo.playbackState} " +
                                    "width=${exo.videoSize.width} height=${exo.videoSize.height} saved=$checkpoint")
                                delay(350)
                            }
                        }
                    } finally {
                        active = null
                        withContext(NonCancellable) {
                            val row = db.playback().find("8316", id)
                            Log.i(TAG, "released saved=${row?.positionMs} intent=${row?.playWhenReady}")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "打开失败"
                Log.e(TAG, "failure " + generateSequence<Throwable>(e) { it.cause }.joinToString { it.javaClass.simpleName })
            } finally {
                db.close()
            }
        }
    }

    private fun resolveVideo(article: String, id: String): String {
        val url = URL(article)
        require(url.protocol == "https" && url.path == "/archives/8316/")
        val connection = url.openConnection() as HttpsURLConnection
        val html = try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            require(connection.responseCode == 200)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val post = DetailParser.parse(html, article)
        require(post.id == "8316" && "火箭" in post.title)
        val video = post.blocks.filterIsInstance<ContentBlock.Video>().single { it.id == id }
        val media = video.sources.first { it.type == "hls" && it.quality == "h264" }.url
        require(URL(media).run { protocol == "https" && host in ArticleMediaOrigins.playlistHosts })
        Log.i(TAG, "article=8316 matched=true quality=h264")
        return media
    }
}

@Composable
private fun Modifier.reportBounds(name: String): Modifier {
    var previous by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    return onGloballyPositioned {
        val bounds = it.boundsInWindow()
        if (previous != bounds) {
            previous = bounds
            Log.i(TAG, "$name x=${bounds.center.x.toInt()} y=${bounds.center.y.toInt()} w=${bounds.width.toInt()}")
        }
    }
}

@Composable
private fun Controls(player: ExoPlayerMediampPlayer) {
    val position by player.currentPositionMillis.collectAsState()
    val properties by player.mediaProperties.collectAsState()
    val state by player.state.collectAsState()
    val duration = properties?.durationMillis?.takeIf { it > 0 } ?: 1L
    var drag by remember(player) { mutableStateOf<Float?>(null) }
    var moves by remember(player) { mutableIntStateOf(0) }

    MediampPlayerSurface(player, Modifier.fillMaxWidth().aspectRatio(852f / 480).reportBounds("video"))
    Text("${drag?.toLong() ?: position} / $duration ms")
    val slider = remember(player, duration) { SliderState(trackRange = 0f..duration.toFloat()) }
    LaunchedEffect(slider, position, drag) { slider.value = drag ?: position.toFloat() }
    Slider(
        state = slider,
        modifier = Modifier.fillMaxWidth().reportBounds("slider"),
        onValueChange = { drag = it; moves++ },
        onValueChangeFinished = {
            drag?.let {
                Log.i(TAG, "drag target=${it.toLong()} moves=$moves")
                player.seekTo(it.toLong())
            }
            drag = null
            moves = 0
        },
    )
    Button(
        onClick = { if (player.state.value.playWhenReady) player.pause() else player.play() },
        modifier = Modifier.fillMaxWidth().reportBounds("button"),
    ) { Text(if (state.playWhenReady) "暂停" else "播放") }
}
