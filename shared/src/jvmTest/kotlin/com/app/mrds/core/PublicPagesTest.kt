package com.app.mrds.core

import com.app.mrds.core.network.NoHealthyOrigin
import com.app.mrds.core.network.NonRetryableHttpException
import com.app.mrds.core.network.PageAttemptsFailed
import com.app.mrds.core.network.PublicPages
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PublicPagesTest {
    @Test
    fun rejectedHomeAndRedirectNeverReceiveAReplayOnTheSameOrigin(): Unit = runBlocking {
        LocalNode().use { node ->
            PublicPages(allowTestLoopback = true, origins = listOf(node.origin.toString())).use { pages ->
                assertFailsWith<NoHealthyOrigin> {
                    pages.get("/post", { false }) { _, _ -> error("Invalid home") }
                }
                assertEquals(listOf("/"), node.requests.toList())
                pages.networkChanged()
                node.content["/post"] = byteArrayOf()
                node.responseCode = 302
                assertFailsWith<PageAttemptsFailed> {
                    pages.get("/post", { true }) { _, _ -> error("Redirect followed") }
                }
                assertEquals(1, pages.status().single().failures)
            }
        }
    }

    @Test
    fun timeoutRetriesOnceAndClientErrorsNeverReplay(): Unit = runBlocking {
        LocalNode().use { first ->
            LocalNode().use { second ->
                first.content["/post"] = "late".toByteArray()
                second.content["/post"] = "ok".toByteArray()
                second.delayMs = 250
                PublicPages(allowTestLoopback = true, origins = listOf(first.origin.toString(), second.origin.toString()), timeoutMs = 900L).use { pages ->
                    suspend fun get() = pages.get("/post", { "ready" in it }) { html, _ -> html }
                    first.responseCode = 403
                    assertFailsWith<NonRetryableHttpException> { get() }
                    assertEquals(0, second.requests.count { it == "/post" })
                    first.responseCode = 200
                    first.pageDelayMs = 1400
                    assertEquals("ok", get())
                    assertEquals(1, pages.status().first().failures)
                    assertEquals(1, second.requests.count { it == "/post" })
                }
            }
        }
    }

    @Test
    fun changeNetworkAndFailOverOnce(): Unit = runBlocking {
        LocalNode().use { first ->
            LocalNode().use { second ->
                first.content["/post"] = "first".toByteArray()
                second.content["/post"] = "second".toByteArray()
                var network = 1L
                PublicPages(
                    allowTestLoopback = true,
                    origins = listOf(first.origin.toString(), second.origin.toString()),
                    networkKey = { network },
                ).use { pages ->
                    suspend fun get() = pages.get("/post", { "ready" in it }) { html, _ -> html }
                    first.delayMs = 300
                    assertEquals("second", get())
                    first.delayMs = 0
                    second.delayMs = 300
                    network++
                    assertEquals("first", get())
                    first.responseCode = 503
                    assertEquals("second", get())
                    assertEquals(1, pages.status().first().failures)
                    second.responseCode = 404
                    assertFailsWith<NonRetryableHttpException> { get() }
                    assertEquals(2, first.requests.count { it == "/post" })
                    assertEquals(3, second.requests.count { it == "/post" })
                    assertFailsWith<IllegalArgumentException> {
                        pages.get("//invalid.example/path", { true }) { html, _ -> html }
                    }
                }
            }
        }
    }
}
