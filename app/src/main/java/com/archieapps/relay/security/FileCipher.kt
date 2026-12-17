package com.archieapps.relay.security

import java.io.File
import java.io.InputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object FileCipher {
    const val IV_BYTES = 12
    const val TAG_BYTES = 16
    private const val BUFFER_BYTES = 64 * 1024

    fun encrypt(input: File, output: File, key: ByteArray, iv: ByteArray) {
        val stream = GcmStream(key, iv)
        output.parentFile?.mkdirs()
        input.inputStream().use { source ->
            output.outputStream().use { sink ->
                sink.write(iv)
                val plain = ByteArray(BUFFER_BYTES)
                while (true) {
                    val count = source.readFully(plain, plain.size)
                    if (count == 0) break
                    val encrypted = stream.transform(plain, count)
                    stream.authenticate(encrypted, count)
                    sink.write(encrypted, 0, count)
                }
                sink.write(stream.tag())
            }
        }
    }

    fun decrypt(input: File, output: File, key: ByteArray) {
        if (input.length() < IV_BYTES + TAG_BYTES) throw IllegalArgumentException("Arquivo criptografado inválido")
        output.parentFile?.mkdirs()
        try {
            input.inputStream().use { source ->
                val iv = ByteArray(IV_BYTES)
                source.readFully(iv, iv.size)
                val stream = GcmStream(key, iv)
                var remaining = input.length() - IV_BYTES - TAG_BYTES
                output.outputStream().use { sink ->
                    val encrypted = ByteArray(BUFFER_BYTES)
                    while (remaining > 0) {
                        val count = source.readFully(encrypted, minOf(encrypted.size.toLong(), remaining).toInt())
                        if (count == 0) throw GeneralSecurityException("Arquivo criptografado incompleto.")
                        stream.authenticate(encrypted, count)
                        sink.write(stream.transform(encrypted, count), 0, count)
                        remaining -= count
                    }
                }
                val tag = ByteArray(TAG_BYTES)
                source.readFully(tag, tag.size)
                if (!MessageDigest.isEqual(tag, stream.tag())) throw GeneralSecurityException("Não foi possível abrir o arquivo com esta chave.")
            }
        } catch (error: Throwable) {
            output.delete()
            throw error
        }
    }

    private fun InputStream.readFully(buffer: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val count = read(buffer, total, length - total)
            if (count < 0) break
            total += count
        }
        return total
    }
}

private class GcmStream(key: ByteArray, iv: ByteArray) {
    private val counter = Cipher.getInstance("AES/CTR/NoPadding")
    private val tagMask: ByteArray
    private val tableHigh = Array(16) { LongArray(256) }
    private val tableLow = Array(16) { LongArray(256) }
    private var hashHigh = 0L
    private var hashLow = 0L
    private var length = 0L

    init {
        require(iv.size == FileCipher.IV_BYTES)
        val secret = SecretKeySpec(key, "AES")
        val block = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret) }
        buildTables(block.doFinal(ByteArray(16)))
        tagMask = block.doFinal(iv + byteArrayOf(0, 0, 0, 1))
        counter.init(Cipher.ENCRYPT_MODE, secret, IvParameterSpec(iv + byteArrayOf(0, 0, 0, 2)))
    }

    fun transform(data: ByteArray, count: Int): ByteArray = counter.update(data, 0, count) ?: ByteArray(0)

    fun authenticate(encrypted: ByteArray, count: Int) {
        length += count
        var offset = 0
        while (offset + 16 <= count) {
            absorb(readLong(encrypted, offset), readLong(encrypted, offset + 8))
            offset += 16
        }
        if (offset < count) {
            val last = encrypted.copyOfRange(offset, count).copyOf(16)
            absorb(readLong(last, 0), readLong(last, 8))
        }
    }

    fun tag(): ByteArray {
        absorb(0L, length * 8)
        return ByteArray(16) { index ->
            val word = if (index < 8) hashHigh else hashLow
            ((word ushr (56 - 8 * (index % 8))).toInt() xor tagMask[index].toInt()).toByte()
        }
    }

    private fun absorb(high: Long, low: Long) {
        val x = hashHigh xor high
        val y = hashLow xor low
        var nextHigh = 0L
        var nextLow = 0L
        for (index in 0 until 8) {
            val shift = 56 - 8 * index
            val a = (x ushr shift).toInt() and 0xFF
            val b = (y ushr shift).toInt() and 0xFF
            nextHigh = nextHigh xor tableHigh[index][a] xor tableHigh[index + 8][b]
            nextLow = nextLow xor tableLow[index][a] xor tableLow[index + 8][b]
        }
        hashHigh = nextHigh
        hashLow = nextLow
    }

    private fun buildTables(hashKey: ByteArray) {
        var high = readLong(hashKey, 0)
        var low = readLong(hashKey, 8)
        for (position in 0 until 16) {
            val rowHigh = tableHigh[position]
            val rowLow = tableLow[position]
            var bit = 0x80
            while (bit > 0) {
                rowHigh[bit] = high
                rowLow[bit] = low
                val carry = low and 1L
                low = (low ushr 1) or (high shl 63)
                high = high ushr 1
                if (carry != 0L) high = high xor (0xE1L shl 56)
                bit = bit shr 1
            }
            for (value in 1 until 256) {
                val lowest = value and -value
                if (lowest != value) {
                    rowHigh[value] = rowHigh[lowest] xor rowHigh[value xor lowest]
                    rowLow[value] = rowLow[lowest] xor rowLow[value xor lowest]
                }
            }
        }
    }

    private fun readLong(data: ByteArray, offset: Int): Long {
        var value = 0L
        for (index in 0 until 8) value = (value shl 8) or (data[offset + index].toLong() and 0xFF)
        return value
    }
}
