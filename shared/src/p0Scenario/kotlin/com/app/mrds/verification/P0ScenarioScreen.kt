package com.app.mrds.verification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.app.mrds.core.media.MediaRuntimePrewarmer
import com.app.mrds.feature.detail.presentation.DetailUiEffect
import com.app.mrds.feature.detail.presentation.DetailVideoPlaybackHost
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.compose.rememberMediampPlayer

@Composable
internal fun P0ScenarioScreen(
    deps: P0ScenarioDeps,
    phase: String, // "online" | "resume" | "offline"
    modifier: Modifier = Modifier,
) {
    val contentRepo = remember(deps.runId, phase) { createP0ContentRepository(deps) }
    DisposableEffect(contentRepo) {
        onDispose { contentRepo.close() }
    }
    val vm = remember(deps.runId, phase) {
        createP0DetailViewModel(deps = deps, phase = phase, contentRepository = contentRepo)
    }
    val vmState by vm.state.collectAsState()

    // Effects are collected from first composition so cold-start auto-anchor ScrollToBlock is captured.
    val receivedEffects = remember(deps.runId, phase) { ArrayList<DetailUiEffect>() }
    LaunchedEffect(vm) {
        vm.effect.collect { effect -> receivedEffects.add(effect) }
    }

    // Warm up the native MediaMP runtime whenever this phase can play video, then create the real player.
    val needsPlayer = phase != "resume"
    val videoRuntimeReady by produceState(MediaRuntimePrewarmer.isReady, needsPlayer) {
        if (!needsPlayer) {
            value = MediaRuntimePrewarmer.isReady
            return@produceState
        }
        if (!value) {
            MediaRuntimePrewarmer.warmUp()
            value = MediaRuntimePrewarmer.isReady
        }
    }
    val player: MediampPlayer? = if (needsPlayer && videoRuntimeReady) rememberMediampPlayer() else null
    val currentPlayer = remember(deps.runId, phase) { mutableStateOf<MediampPlayer?>(null) }
    SideEffect { currentPlayer.value = player }

    if (player != null) {
        DetailVideoPlaybackHost(
            state = vmState,
            player = player,
            onAction = { action -> vm.onAction(action) },
        )
    }

    var steps by remember(deps.runId, phase) { mutableStateOf<List<P0StepResult>>(emptyList()) }
    var finishedReport by remember(deps.runId, phase) { mutableStateOf<P0PhaseReport?>(null) }
    val scenarioContext = remember(deps.runId, phase) {
        P0ScenarioContext(
            deps = deps,
            phase = phase,
            vm = vm,
            playerProvider = { currentPlayer.value },
            effects = { receivedEffects.toList() },
        )
    }

    LaunchedEffect(deps.runId, phase, player != null) {
        if (finishedReport != null) return@LaunchedEffect
        if (needsPlayer && player == null) return@LaunchedEffect

        val completedSteps = withTimeoutOrNull(270_000L) {
            runP0ScenarioPhase(scenarioContext) { snapshot ->
                steps = snapshot
            }
        }
        val finalSteps = completedSteps ?: (
            scenarioContext.steps + P0StepResult(
                name = "overall_phase_timeout",
                passed = false,
                detail = "Phase $phase exceeded 270s budget; last completed steps=${scenarioContext.steps.size}",
            )
            )
        val report = P0PhaseReport(
            runId = deps.runId,
            phase = phase,
            finished = completedSteps != null,
            allPassed = completedSteps != null && finalSteps.isNotEmpty() && finalSteps.all { it.passed },
            steps = finalSteps,
            metrics = scenarioContext.metrics.toMap(),
        )
        steps = finalSteps
        finishedReport = report
        withContext(NonCancellable) {
            deps.writeReport(report)
        }
        println("P0Check report finished phase=$phase allPassed=${report.allPassed}")
    }

    MaterialTheme {
        Surface(modifier = modifier.fillMaxSize(), color = Color(0xFF101413)) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                val report = finishedReport
                Text(
                    text = when {
                        report != null -> "P0 $phase：完成 allPassed=${report.allPassed}"
                        needsPlayer && player == null -> "P0 $phase：播放器初始化中"
                        else -> "P0 $phase：运行中 (${steps.count { it.passed }}/${steps.size} passed)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (report == null) Color.White else if (report.allPassed) Color(0xFF7EE2A8) else Color(0xFFFF8A80),
                )
                Spacer(Modifier.height(8.dp))
                if (player != null) {
                    MediampPlayerSurface(
                        mediampPlayer = player,
                        modifier = Modifier.fillMaxWidth().height(200.dp).background(Color.Black),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    items(steps, key = { it.name }) { step ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(
                                text = "${if (step.passed) "✅" else "❌"} ${step.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                            )
                            if (step.detail.isNotBlank()) {
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB0BEB5),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
