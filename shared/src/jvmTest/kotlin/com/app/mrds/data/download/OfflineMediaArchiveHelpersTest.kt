package com.app.mrds.data.download

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OfflineMediaArchiveHelpersTest {
    @Test
    fun resolveMediaUriKeepsAbsoluteHttpUrls() {
        assertEquals(
            "https://cdn.example.com/a/1.ts",
            resolveMediaUri("https://other.example.com/base.m3u8", "https://cdn.example.com/a/1.ts"),
        )
        assertEquals(
            "http://cdn.example.com/key.bin?token=abc",
            resolveMediaUri("https://cdn.example.com/base.m3u8", "http://cdn.example.com/key.bin?token=abc"),
        )
    }

    @Test
    fun resolveMediaUriInheritsSchemeForProtocolRelativeUrls() {
        assertEquals(
            "https://edge.example.com/live/1.ts",
            resolveMediaUri("https://origin.example.com/a/b/master.m3u8", "//edge.example.com/live/1.ts"),
        )
        assertEquals(
            "http://edge.example.com/k.bin",
            resolveMediaUri("http://origin.example.com:8080/a/master.m3u8", "//edge.example.com/k.bin"),
        )
    }

    @Test
    fun resolveMediaUriResolvesRootRelativePaths() {
        assertEquals(
            "https://origin.example.com:8443/vod/seg.ts",
            resolveMediaUri("https://origin.example.com:8443/a/b/master.m3u8", "/vod/seg.ts"),
        )
        assertEquals(
            "https://origin.example.com/seg.ts",
            resolveMediaUri("https://origin.example.com/a/b/c/master.m3u8?auth=xyz", "/a/../seg.ts"),
        )
    }

    @Test
    fun resolveMediaUriResolvesRelativePathsAndDotSegments() {
        val base = "https://cdn.example.com/a/b/master.m3u8?token=secret#frag"
        assertEquals("https://cdn.example.com/a/b/0.ts", resolveMediaUri(base, "0.ts"))
        assertEquals("https://cdn.example.com/a/keys/key.bin?token=xyz", resolveMediaUri(base, "../keys/key.bin?token=xyz"))
        assertEquals("https://cdn.example.com/a/b/sub/3.ts", resolveMediaUri(base, "./sub/./x/../3.ts"))
        assertEquals("https://cdn.example.com/0.ts", resolveMediaUri("https://cdn.example.com/master.m3u8", "0.ts"))
        assertEquals("https://cdn.example.com/0.ts", resolveMediaUri("https://cdn.example.com", "0.ts"))
        assertEquals("https://cdn.example.com/a/0.ts", resolveMediaUri(base, "../0.ts"))
        assertEquals("https://cdn.example.com/0.ts", resolveMediaUri(base, "../../0.ts"))
        assertEquals("https://cdn.example.com/a/b/master.m3u8?new=1", resolveMediaUri(base, "?new=1"))
    }

    @Test
    fun resolveMediaUriRejectsInvalidBase() {
        assertFailsWith<IllegalArgumentException> {
            resolveMediaUri("not-a-url", "0.ts")
        }
    }

    @Test
    fun sequenceToIv16WritesBigEndianSequence() {
        assertEquals(
            "00000000000000000000000000000000",
            sequenceToIv16(0L).toHexStringForTest(),
        )
        assertEquals(
            "00000000000000000000000000000001",
            sequenceToIv16(1L).toHexStringForTest(),
        )
        assertEquals(
            "00000000000000000102030405060708",
            sequenceToIv16(0x0102030405060708L).toHexStringForTest(),
        )
        assertEquals(
            "0000000000000000000000000000000a",
            sequenceToIv16(10L).toHexStringForTest(),
        )
        assertFailsWith<IllegalArgumentException> { sequenceToIv16(-1L) }
    }

    @Test
    fun parseHexIvPadsAndValidatesHex() {
        assertContentEquals(ByteArray(16), parseHexIv("0x0"))
        assertContentEquals(
            byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(),
                0x99.toByte(), 0xaa.toByte(), 0xbb.toByte(), 0xcc.toByte(), 0xdd.toByte(), 0xee.toByte(), 0xff.toByte(), 0x00),
            parseHexIv("0x112233445566778899aabbccddeeFF00"),
        )
        val full = parseHexIv("00112233445566778899aabbccddeeff")
        assertEquals(16, full.size)
        assertFailsWith<IllegalArgumentException> { parseHexIv("xyz") }
        assertFailsWith<IllegalArgumentException> { parseHexIv("") }
        assertFailsWith<IllegalArgumentException> { parseHexIv("0x" + "a".repeat(33)) }
    }

    @Test
    fun hlsSegmentCipherDecryptsJcePkcs7CiphertextForNonBlockAlignedLengths() {
        val random = SecureRandom()
        val key = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(16).also(random::nextBytes)

        for (plainLength in intArrayOf(1, 15, 16, 17, 37, 188, 376, 4096 + 13)) {
            val plain = ByteArray(plainLength).also(random::nextBytes)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            val encrypted = cipher.doFinal(plain)

            val decrypted = HlsSegmentCipher.decrypt(key, iv, encrypted)
            assertContentEquals(plain, decrypted, "Plain length $plainLength should round-trip without residual padding")
        }
    }

    @Test
    fun hlsSegmentCipherDecryptsUsingSequenceDerivedIv() {
        val key = ByteArray(16) { (it + 1).toByte() }
        val sequence = 42L
        val iv = sequenceToIv16(sequence)
        val plain = ByteArray(701) { 0x47 }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val decrypted = HlsSegmentCipher.decrypt(key, iv, cipher.doFinal(plain))
        assertContentEquals(plain, decrypted)
    }

    @Test
    fun hlsSegmentCipherValidatesInputs() {
        val key = ByteArray(16)
        val iv = ByteArray(16)
        val block = ByteArray(16)
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(ByteArray(15), iv, block) }
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(ByteArray(32), iv, block) }
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(key, ByteArray(15), block) }
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(key, ByteArray(32), block) }
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(key, iv, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { HlsSegmentCipher.decrypt(key, iv, ByteArray(17)) }
    }

    @Test
    fun hlsProgressCodecRoundTripsSortedEntriesAndDeduplicatesOnDecode() {
        val entries = listOf(
            HlsSegmentProgress(index = 5, bytes = 500L, sha256 = "b".repeat(64)),
            HlsSegmentProgress(index = 0, bytes = 100L, sha256 = "a".repeat(64)),
            HlsSegmentProgress(index = 2, bytes = 200L, sha256 = "c".repeat(64)),
        )
        val encoded = HlsProgressCodec.encode("https://cdn.example.com/vod/index.m3u8", entries)
        val decoded = assertNotNull(HlsProgressCodec.decode(encoded))
        assertEquals("https://cdn.example.com/vod/index.m3u8", decoded.sourceUrl)
        assertEquals(setOf(0, 2, 5), decoded.completed.keys)
        assertEquals(500L, decoded.completed[5]?.bytes)
        assertEquals("c".repeat(64), decoded.completed[2]?.sha256)

        assertTrue(encoded.indexOf("\"index\":0") < encoded.indexOf("\"index\":2"))
        assertTrue(encoded.indexOf("\"index\":2") < encoded.indexOf("\"index\":5"))
    }

    @Test
    fun hlsProgressCodecRejectsCorruptOrMalformedRecords() {
        assertNull(HlsProgressCodec.decode("not json"))
        assertNull(HlsProgressCodec.decode("{}"))
        assertNull(
            HlsProgressCodec.decode(
                """{"version":1,"segments":[{"index":0,"bytes":0,"sha256":"${"a".repeat(64)}"}]}""",
            ),
        )
        assertNull(
            HlsProgressCodec.decode(
                """{"version":1,"segments":[{"index":0,"bytes":100,"sha256":"not-hex"}]}""",
            ),
        )
        val tamperedIndex = HlsProgressCodec.decode(
            """{"version":1,"segments":[{"index":-1,"bytes":100,"sha256":"${"a".repeat(64)}"}]}""",
        )
        assertNull(tamperedIndex)
    }

    private fun ByteArray.toHexStringForTest(): String = joinToString("") { byte ->
        (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
    }
}
