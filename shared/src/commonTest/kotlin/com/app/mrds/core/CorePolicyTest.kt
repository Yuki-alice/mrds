package com.app.mrds.core

import com.app.mrds.core.media.HlsPlaylist
import com.app.mrds.core.network.RouteTracker
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class CorePolicyTest {
    @Test
    fun networkResetHysteresisAndRecovery() {
        val nodes = RouteTracker(listOf("a", "b"))
        nodes.record("a", 0, 100, true)
        nodes.record("b", 0, 120, true)
        assertEquals("a", nodes.select(0))
        nodes.record("b", 100, 20, true)
        assertEquals("a", nodes.select(100))
        nodes.record("b", 200, 20, true)
        assertEquals("b", nodes.select(200))
        nodes.record("b", 300, 10, false)
        assertEquals("a", nodes.select(301))
        assertNull(nodes.select(301, excluded = "a"))
        assertEquals("b", nodes.select(5300, excluded = "a"))
        nodes.networkChanged()
        assertEquals(listOf(null, null), nodes.snapshot().map { it.latencyMs })
    }

    @Test
    fun keysFollowMediaSequenceAndNeverAppearInTheOfflineIndex() {
        val manifest = """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:12
            #EXT-X-KEY:METHOD=AES-128,URI="first,key"
            #EXTINF:3,
            a.ts
            #EXT-X-KEY:METHOD=AES-128,URI="next",IV=0xA,KEYFORMAT="identity"
            #EXTINF:3,
            b.ts
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:2,
            c.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val vod = HlsPlaylist.parse(manifest) as HlsPlaylist.Vod
        assertEquals(listOf(12L, 13L, 14L), vod.segments.map { it.sequence })
        assertEquals(listOf("first,key", "next", null), vod.segments.map { it.key?.uri })
        assertNull(vod.segments.first().key?.iv)
        assertEquals("A".padStart(32, '0'), vod.segments[1].key?.iv)
        assertFalse("KEY" in vod.localIndex())
        for ((old, new) in listOf("identity" to "unknown", "0xA" to "0xg", "AES-128" to "SAMPLE-AES")) {
            assertFailsWith<IllegalArgumentException> { HlsPlaylist.parse(manifest.replace(old, new)) }
        }
    }

    @Test
    fun playlistSelectionAndOfflineRewrite() {
        val master = HlsPlaylist.parse("""
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=300000
            slow/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1500000
            fast/index.m3u8
        """.trimIndent()) as HlsPlaylist.Master
        assertEquals("slow/index.m3u8", master.select(500000).uri)
        assertEquals("fast/index.m3u8", master.select(2000000).uri)
        val prefix = "#EXTM3U\n#EXTINF:1,\npart.ts?signature=secret\n"
        val vod = HlsPlaylist.parse(prefix + "#EXT-X-ENDLIST") as HlsPlaylist.Vod
        assertFalse("secret" in vod.localIndex())
        assertFailsWith<IllegalArgumentException> { HlsPlaylist.parse(prefix) }
        assertFailsWith<IllegalArgumentException> {
            HlsPlaylist.parse(prefix + "#EXT-X-KEY:METHOD=AES-128\n#EXT-X-ENDLIST")
        }
    }
}
