package com.app.mrds.core

import com.app.mrds.core.media.MediaStore
import com.app.mrds.core.parser.VideoSource
import java.nio.ByteBuffer
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class EncryptedHlsTest {
    @Test
    fun sequenceIvAndRotationSurviveDownloadButKeysDoNot() {
        val root = Files.createTempDirectory("hls-check-")
        try {
            LocalNode().use { node ->
                val data = ByteArray(188 * 3) { if (it % 188 == 0) 0x47 else it.toByte() }
                val first = ByteArray(16) { it.toByte() }
                val next = first.reversedArray()
                fun encrypted(key: ByteArray, iv: Long): ByteArray {
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"),
                        IvParameterSpec(ByteBuffer.allocate(16).putLong(8, iv).array()))
                    return cipher.doFinal(data)
                }
                node.content["/first"] = first
                node.content["/next"] = next
                node.content["/a.ts"] = encrypted(first, 42)
                node.content["/b.ts"] = encrypted(first, 43)
                node.content["/c.ts"] = encrypted(next, 15)
                node.content["/index.m3u8"] = """
                    #EXTM3U
                    #EXT-X-MEDIA-SEQUENCE:42
                    #EXT-X-KEY:METHOD=AES-128,URI="first"
                    #EXTINF:1,
                    a.ts
                    #EXTINF:1,
                    b.ts
                    #EXT-X-KEY:METHOD=AES-128,URI="next",IV=0x0F
                    #EXTINF:1,
                    c.ts
                    #EXT-X-ENDLIST
                """.trimIndent().toByteArray()
                val store = MediaStore(setOf(node.origin))
                val source = VideoSource("h264", "hls", node.origin.resolve("/index.m3u8").toString())
                val index = store.video(source, root.resolve("valid"))
                assertFalse("KEY" in Files.readString(index))
                assertEquals(1, node.requests.count { it == "/first" })
                assertEquals(4, Files.list(index.parent).use { it.count().toInt() })
                repeat(3) { assertContentEquals(data, Files.readAllBytes(index.resolveSibling("$it.ts"))) }
                node.content["/next"] = ByteArray(15)
                assertFailsWith<IllegalArgumentException> { store.video(source, root.resolve("invalid")) }
                assertEquals(listOf("valid"), Files.list(root).use { paths -> paths.map { it.fileName.toString() }.toList() })
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
