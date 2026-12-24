package com.app.mrds.data.download

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSData
import platform.Foundation.NSLock
import platform.Foundation.NSMakeRange
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.length
import platform.Foundation.subdataWithRange
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.posix.AF_INET
import platform.posix.SO_REUSEADDR
import platform.posix.SOL_SOCKET
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.listen
import platform.posix.memcpy
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.SOCK_STREAM
import platform.posix.getsockname

/**
 * Minimal loopback HTTP server that serves already-downloaded local HLS archive files (index.m3u8 + .ts segments).
 *
 * AVPlayer's HLS engine (FigStreamPlayer) refuses `file://` m3u8 playlists (HLSPersistentStore error -16913), while
 * serving them over `http://127.0.0.1` exercises AVPlayer's native HLS path with full segment/seek support.
 * Only directories explicitly registered via [urlForIndex] are reachable, and only `.m3u8` and `.ts` file names.
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosLocalHlsServer {
    private val lock = NSLock()
    private val directoriesByToken = LinkedHashMap<String, String>()
    private var started = false
    private var port = 0

    fun urlForIndex(absoluteIndexPath: String): String {
        val cleanPath = absoluteIndexPath.trimEnd('/')
        val parentDir = cleanPath.substringBeforeLast('/', missingDelimiterValue = "")
        val fileName = cleanPath.substringAfterLast('/')
        require(parentDir.isNotEmpty() && fileName.endsWith(".m3u8")) { "Invalid local HLS index path" }

        lock.lock()
        try {
            if (!started) startServerLocked()
            val existingToken = directoriesByToken.entries.firstOrNull { it.value == parentDir }?.key
            val token = existingToken ?: "d${directoriesByToken.size + 1}".also { directoriesByToken[it] = parentDir }
            return "http://127.0.0.1:$port/$token/$fileName"
        } finally {
            lock.unlock()
        }
    }

    private fun startServerLocked() {
        val fd = socket(AF_INET, SOCK_STREAM, 0)
        check(fd >= 0) { "Failed to create loopback HLS socket errno" }
        val boundPort: Int = try {
            memScoped {
                val one = alloc<IntVar>()
                one.value = 1
                setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, one.ptr, 4u)

                val addr = alloc<sockaddr_in>()
                addr.sin_family = AF_INET.toUByte()
                addr.sin_port = 0u
                // Loopback 127.0.0.1 in network byte order -> 0x0100007F on little-endian ARM/x86_64.
                addr.sin_addr.s_addr = 0x0100007Fu
                val bindResult = bind(fd, addr.ptr.reinterpret<sockaddr>(), sizeOf<sockaddr_in>().convert())
                check(bindResult == 0) { "Failed to bind local HLS loopback socket" }

                val outAddr = alloc<sockaddr_in>()
                val outLen = alloc<UIntVar>()
                outLen.value = sizeOf<sockaddr_in>().convert()
                check(getsockname(fd, outAddr.ptr.reinterpret<sockaddr>(), outLen.ptr) == 0) {
                    "getsockname failed for local HLS socket"
                }
                val raw = outAddr.sin_port.toInt() and 0xFFFF
                ((raw and 0xFF) shl 8) or ((raw ushr 8) and 0xFF)
            }
        } catch (e: Throwable) {
            close(fd)
            throw e
        }
        check(listen(fd, 16) == 0) {
            close(fd)
            "Failed to listen on local HLS loopback socket"
        }
        port = boundPort
        started = true
        dispatch_async(dispatch_get_global_queue(2, 0u)) {
            acceptLoop(fd)
        }
    }

    private fun acceptLoop(serverFd: Int) {
        while (true) {
            val client = accept(serverFd, null, null)
            if (client < 0) {
                return
            }
            dispatch_async(dispatch_get_global_queue(2, 0u)) {
                handleClient(client)
            }
        }
    }

    private fun handleClient(clientFd: Int) {
        try {
            val requestText = readRequestHeader(clientFd) ?: return
            val lines = requestText.split("\r\n")
            val parts = lines.firstOrNull()?.split(' ') ?: return
            if (parts.size < 2 || parts[0] != "GET") {
                writeSimpleResponse(clientFd, 400, "Bad Request")
                return
            }
            val path = parts[1].substringBefore('?').trimStart('/')
            val segments = path.split('/')
            if (segments.size != 2) {
                writeSimpleResponse(clientFd, 404, "Not Found")
                return
            }
            val token = segments[0]
            val fileName = segments[1]
            if (token.any { !it.isLetterOrDigit() } || fileName.any { !(it.isLetterOrDigit() || it == '.' || it == '_' || it == '-') } ||
                ".." in fileName || !(fileName.endsWith(".m3u8") || fileName.endsWith(".ts"))
            ) {
                writeSimpleResponse(clientFd, 403, "Forbidden")
                return
            }
            val dir: String?
            lock.lock()
            try {
                dir = directoriesByToken[token]
            } finally {
                lock.unlock()
            }
            if (dir == null) {
                writeSimpleResponse(clientFd, 404, "Not Found")
                return
            }
            val data = NSData.dataWithContentsOfFile("$dir/$fileName") ?: run {
                writeSimpleResponse(clientFd, 404, "Not Found")
                return
            }
            val total = data.length.toLong()
            if (total <= 0L) {
                writeSimpleResponse(clientFd, 404, "Empty")
                return
            }
            val rangeHeader = lines.firstOrNull { it.lowercase().startsWith("range:") }?.substringAfter(':')?.trim()
            var status = 200
            var start = 0L
            var end = total - 1L
            if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                val spec = rangeHeader.removePrefix("bytes=")
                val dash = spec.indexOf('-')
                val first = if (dash >= 0) spec.substring(0, dash).toLongOrNull() else null
                val second = if (dash >= 0) spec.substring(dash + 1).toLongOrNull() else null
                if (first != null) {
                    start = first.coerceIn(0L, total - 1L)
                    if (second != null) end = second.coerceIn(start, total - 1L)
                    status = 206
                } else if (second != null && second > 0L) {
                    start = (total - second).coerceIn(0L, total - 1L)
                    end = total - 1L
                    status = 206
                }
            }
            val length = end - start + 1L
            val contentType = if (fileName.endsWith(".m3u8")) "application/vnd.apple.mpegurl" else "video/mp2t"
            val headerText = buildString {
                append("HTTP/1.1 ").append(status).append(if (status == 206) " Partial Content" else " OK").append("\r\n")
                append("Content-Type: ").append(contentType).append("\r\n")
                append("Content-Length: ").append(length).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                if (status == 206) append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
                append("Connection: close\r\n\r\n")
            }
            sendBytes(clientFd, headerText.encodeToByteArray(), 0, headerText.length)

            val bufferSize = 65_536L
            var pos = start
            val endExclusive = end + 1
            while (pos < endExclusive) {
                val chunkSize = minOf(bufferSize, endExclusive - pos)
                val slice = data.subdataWithRange(NSMakeRange(pos.toULong(), chunkSize.toULong()))
                val bytes = ByteArray(chunkSize.toInt())
                bytes.usePinned { pinned -> memcpy(pinned.addressOf(0), slice.bytes, slice.length) }
                sendBytes(clientFd, bytes, 0, bytes.size)
                pos += chunkSize
            }
        } catch (_: Throwable) {
            // Client disconnects/cancels mid-response are normal during seeking.
        } finally {
            close(clientFd)
        }
    }

    private fun readRequestHeader(clientFd: Int): String? {
        val buffer = ByteArray(2048)
        val out = StringBuilder()
        while (out.length < 16_384) {
            val read = buffer.usePinned { pinned ->
                recv(clientFd, pinned.addressOf(0), buffer.size.toULong(), 0).toInt()
            }
            if (read <= 0) return if (out.isNotEmpty()) out.toString() else null
            out.append(buffer.decodeToString(0, read))
            if ("\r\n\r\n" in out) return out.toString()
        }
        return out.toString()
    }

    private fun writeSimpleResponse(clientFd: Int, status: Int, reason: String) {
        val body = reason.encodeToByteArray()
        val header = "HTTP/1.1 $status $reason\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".encodeToByteArray()
        sendBytes(clientFd, header, 0, header.size)
        sendBytes(clientFd, body, 0, body.size)
    }

    private fun sendBytes(clientFd: Int, bytes: ByteArray, from: Int, count: Int) {
        var sent = 0
        while (sent < count) {
            val n = bytes.usePinned { pinned ->
                send(clientFd, pinned.addressOf(from + sent), (count - sent).toULong(), 0).toInt()
            }
            if (n <= 0) return
            sent += n
        }
    }
}
