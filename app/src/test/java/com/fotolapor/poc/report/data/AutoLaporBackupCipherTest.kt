package com.fotolapor.poc.report.data

import java.io.ByteArrayOutputStream
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLaporBackupCipherTest {
    private val pass = "Tes lokal 2026".toCharArray()
    private val data = ByteArray(3 * 65536 + 77).also(Random(99)::nextBytes)
    private fun encode(): ByteArray = ByteArrayOutputStream().apply {
        AutoLaporBackupCipher.write(this, pass) { out ->
            out.writeUTF("Identitas privat")
            out.write(data)
        }
    }.toByteArray()
    private fun load(bytes: ByteArray, key: CharArray = pass) {
        AutoLaporBackupCipher.read(bytes.inputStream(), key) { input ->
            assertTrue(input.readUTF() == "Identitas privat")
            assertArrayEquals(data, ByteArray(data.size).also(input::readFully))
        }
    }
    @Test fun randomSaltAndBoundedAuthenticatedFramesRoundTrip() {
        val a = encode()
        load(a)
        assertFalse(a.contentEquals(encode()))
        assertFalse(a.toString(Charsets.ISO_8859_1).contains("Identitas privat"))
    }
    @Test fun rejectsWrongPasswordTamperTruncationReorderedFramesAndTrailingData() {
        val bytes = encode()
        assertTrue(runCatching { load(bytes, "Not the same".toCharArray()) }.isFailure)
        val frame = 65536 + 4 + 16
        val swapped = bytes.clone().also {
            bytes.copyInto(it, 40, 40 + frame, 40 + 2 * frame)
            bytes.copyInto(it, 40 + frame, 40, 40 + frame)
        }
        for (changed in listOf(
            bytes.copyOf(bytes.size - 1), bytes + 0.toByte(), swapped,
            bytes.clone().also { it[12345] = (it[12345].toInt() xor 1).toByte() },
            bytes.clone().also { it[7] = 3 },
        )) assertTrue(runCatching { load(changed) }.isFailure)
    }
}
