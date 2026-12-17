package com.archieapps.relay.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

class FileCipherTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val sizes = listOf(0, 1, 15, 16, 17, 4096, 65535, 65536, 65537, 300_001)

    private fun platform(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            doFinal(data)
        }

    private fun file(bytes: ByteArray): File = folder.newFile().apply { writeBytes(bytes) }

    @Test
    fun encryptsExactlyLikeThePlatform() {
        for (size in sizes) {
            val key = Random.nextBytes(32)
            val iv = Random.nextBytes(12)
            val plain = Random.nextBytes(size)
            val output = folder.newFile()
            FileCipher.encrypt(file(plain), output, key, iv)
            assertArrayEquals("tamanho $size", iv + platform(Cipher.ENCRYPT_MODE, key, iv, plain), output.readBytes())
        }
    }

    @Test
    fun decryptsWhatThePlatformEncrypted() {
        for (size in sizes) {
            val key = Random.nextBytes(32)
            val iv = Random.nextBytes(12)
            val plain = Random.nextBytes(size)
            val output = folder.newFile()
            FileCipher.decrypt(file(iv + platform(Cipher.ENCRYPT_MODE, key, iv, plain)), output, key)
            assertArrayEquals("tamanho $size", plain, output.readBytes())
        }
    }

    @Test
    fun rejectsTamperedFilesAndLeavesNothingBehind() {
        val key = Random.nextBytes(32)
        val encrypted = folder.newFile()
        FileCipher.encrypt(file(Random.nextBytes(100_000)), encrypted, key, Random.nextBytes(12))
        val bytes = encrypted.readBytes()
        for (position in listOf(0, 12, 70_000, bytes.size - 1)) {
            val output = folder.newFile()
            val changed = bytes.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertThrows(GeneralSecurityException::class.java) { FileCipher.decrypt(file(changed), output, key) }
            assertFalse(output.exists())
        }
        assertThrows(GeneralSecurityException::class.java) { FileCipher.decrypt(encrypted, folder.newFile(), Random.nextBytes(32)) }
    }

    @Test
    fun handlesFilesLargerThanTheTestHeap() {
        val size = Runtime.getRuntime().maxMemory() + 32L * 1024 * 1024
        val source = folder.newFile()
        java.io.RandomAccessFile(source, "rw").use { it.setLength(size) }
        val key = Random.nextBytes(32)
        val encrypted = folder.newFile()
        val restored = folder.newFile()
        val started = System.nanoTime()
        FileCipher.encrypt(source, encrypted, key, Random.nextBytes(12))
        FileCipher.decrypt(encrypted, restored, key)
        println("FileCipher: ${size / 1_000_000} MB ida e volta em ${(System.nanoTime() - started) / 1_000_000} ms")
        assertEquals(size + FileCipher.IV_BYTES + FileCipher.TAG_BYTES, encrypted.length())
        assertEquals(size, restored.length())
        assertTrue(restored.inputStream().buffered().use { input -> generateSequence { input.read().takeIf { it >= 0 } }.take(1000).all { it == 0 } })
    }
}
