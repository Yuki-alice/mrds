package com.app.mrds.core.media

import org.openani.mediamp.mpv.MPVHandle
import org.openani.mediamp.mpv.MPVLog

/**
 * FFmpeg 的 h264 解码器在参数集(SPS/PPS)尚未到达的 slice 上会逐帧打印
 * `non-existing PPS 0 referenced`。桌面 mpv 在 surface 就绪前后会有一次
 * 解码器重启（或从断点非关键帧处续播），这类提示会连续刷满终端但随后自行恢复。
 * 保留第一条提示并把完全相同的重复折叠，其它 warning/error 仍按原样输出。
 */
private val ffmpegParameterSetNoise =
    Regex(
        """non-existing (?:PPS|SPS) \d+ referenced|decode_slice_header error|no frame!|Error while decoding frame!|""" +
            """m3u8 list sequence may have been wrapped""",
    )

private val reportedNoise = HashSet<String>()
private var mpvLogHandlerInstalled = false

@Synchronized
fun installDesktopMpvLogHandler() {
    if (mpvLogHandlerInstalled) return
    mpvLogHandlerInstalled = true
    MPVHandle.setLogHandler { message ->
        val line = "[${message.prefix}] ${message.line}"
        if (ffmpegParameterSetNoise.containsMatchIn(message.line)) {
            if (reportedNoise.add(message.line)) {
                println("$line  （同一条 FFmpeg 参数集提示后续重复已折叠）")
            }
            return@setLogHandler
        }
        if (message.level <= MPVLog.WARN) println(line)
    }
}
