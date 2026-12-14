package com.app.mrds.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

internal class LocalNode : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val origin = URI("http://127.0.0.1:" + server.address.port)
    val requests = CopyOnWriteArrayList<String>()
    val content = mutableMapOf("/" to "<main>ready</main>".toByteArray())
    @Volatile var delayMs = 0L
    @Volatile var pageDelayMs = 0L
    @Volatile var responseCode = 200

    // A cancelled slow probe can still be sleeping when the next network generation starts.
    private val workers = Executors.newFixedThreadPool(4)

    init {
        server.executor = workers
        server.createContext("/") { exchange ->
            exchange.use {
                val path = it.requestURI.path
                requests.add(path)
                Thread.sleep(if (path == "/") delayMs else pageDelayMs)
                val bytes = content[path]
                val code = when {
                    path == "/" -> 200
                    bytes == null -> 404
                    else -> responseCode
                }
                it.sendResponseHeaders(code, bytes?.size?.toLong() ?: -1)
                if (bytes != null) it.responseBody.write(bytes)
            }
        }
        server.start()
    }

    override fun close() {
        server.stop(0)
        workers.shutdownNow()
    }
}
