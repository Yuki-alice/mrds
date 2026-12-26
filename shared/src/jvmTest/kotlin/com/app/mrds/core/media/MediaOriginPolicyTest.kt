package com.app.mrds.core.media

import com.app.mrds.core.ui.component.media.streamRequestHeaders
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaOriginPolicyTest {
    @Test
    fun publicHostCheckAcceptsCdnDomainsAndRejectsPrivateAndReservedTargets() {
        assertTrue(isPublicMediaHost("pic.ljsjlr.cn"))
        assertTrue(isPublicMediaHost("pic.utukdp.cn"))
        assertTrue(isPublicMediaHost("CDN.Example-1.com."))
        assertTrue(isPublicMediaHost("8.8.8.8"))

        for (bad in listOf(
            "", "localhost", "sub.localhost", "127.0.0.1", "10.0.0.5", "192.168.1.2", "172.16.0.9", "172.31.255.1",
            "169.254.169.254", "100.64.0.1", "198.18.1.52", "0.0.0.0", "router", "foo.invalid", "foo.test", "foo.local",
            "[::1]", "fe80::1", "pic.ljsjlr.cn:443", "a..b.com", "-bad.com",
        )) {
            assertFalse(isPublicMediaHost(bad), "Expected non-public host: $bad")
        }
    }

    @Test
    fun defaultImagePolicyAllowsRotatingPublicHttpsCdnButNotInsecureOrPrivateUrls() {
        validateImageAddress("https://pic.ljsjlr.cn/path/a.jpg?token=1", origins = null)
        validateImageAddress("https://brand-new-cdn.example-cdn.com/a.webp", origins = null)

        for (bad in listOf(
            "http://pic.ljsjlr.cn/a.jpg",
            "http://127.0.0.1:8080/a.jpg",
            "https://127.0.0.1/a.jpg",
            "https://192.168.1.5/a.jpg",
            "https://user:pw@pic.ljsjlr.cn/a.jpg",
            "https://pic.ljsjlr.cn/a.jpg#frag",
        )) {
            assertFailsWith<IllegalArgumentException>("Expected rejection for $bad") {
                validateImageAddress(bad, origins = null)
            }
        }
    }

    @Test
    fun explicitImageOriginsStillEnforceAllowlistAndLoopbackFixtureRule() {
        val explicit = setOf("http://127.0.0.1:18080", "https://pic.utukdp.cn")
        validateImageAddress("http://127.0.0.1:18080/a.jpg", explicit)
        validateImageAddress("https://pic.utukdp.cn/a.jpg", explicit)
        assertFailsWith<IllegalArgumentException> {
            validateImageAddress("http://127.0.0.1:18081/a.jpg", explicit)
        }
        assertFailsWith<IllegalArgumentException> {
            validateImageAddress("https://pic.ljsjlr.cn/a.jpg", explicit)
        }
    }

    @Test
    fun redirectResolverHandlesAbsoluteProtocolRelativeRootAndDotSegments() {
        val base = "https://pic.example.com/img/sub/cover.jpg?old=1"
        assertEquals("https://cdn.other.net/a/b.jpg", resolveImageRedirectUrl(base, "https://cdn.other.net/a/b.jpg#x"))
        assertEquals("https://cdn.other.net/a.jpg", resolveImageRedirectUrl(base, "//cdn.other.net/a.jpg"))
        assertEquals("https://pic.example.com/new.jpg?k=2", resolveImageRedirectUrl(base, "/new.jpg?k=2"))
        assertEquals("https://pic.example.com/img/top.jpg", resolveImageRedirectUrl(base, "../top.jpg"))
        assertEquals("https://pic.example.com/img/sub/next.jpg", resolveImageRedirectUrl(base, "next.jpg"))

        assertEquals(null, resolveImageRedirectUrl(base, ""))
        assertEquals(null, resolveImageRedirectUrl(base, "   "))
        assertEquals(null, resolveImageRedirectUrl(base, "bad\\path.jpg"))
    }

    @Test
    fun httpPersistentAndStreamHeaderHelpersAreDeterministic() {
        assertEquals("http_persistent=0", withHttpPersistentDisabled(null))
        assertEquals("http_persistent=0", withHttpPersistentDisabled(""))
        assertEquals("protocol_whitelist=file,http_persistent=0", withHttpPersistentDisabled("protocol_whitelist=file"))
        assertEquals("http_persistent=1", withHttpPersistentDisabled("http_persistent=1"))

        assertEquals(mapOf("Connection" to "close"), streamRequestHeaders("https://hls.wobiuy.cn/a.m3u8"))
        assertTrue(streamRequestHeaders("http://127.0.0.1:8080/index.m3u8").isEmpty())
        assertTrue(streamRequestHeaders("file:///tmp/index.m3u8").isEmpty())

        val openStore = MediaStore(emptySet(), allowPublicHttpsOrigins = true)
        assertFailsWith<IllegalArgumentException> {
            openStore.playlist(URI("http://127.0.0.1:9/index.m3u8"))
        }
    }
}
