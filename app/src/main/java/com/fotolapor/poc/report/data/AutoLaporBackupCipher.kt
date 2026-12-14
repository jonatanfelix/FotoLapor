package com.fotolapor.poc.report.data

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * FLBK v1. A new random key salt per archive. AES-GCM frames have ordered 96-bit nonces,
 * authenticated lengths and a mandatory authenticated EOF. One-shot GCM decryption may
 * otherwise buffer a user's entire photo library until the tag has been checked.
 * The plaintext payload also ends in a SHA-256 checksum. No Android signing key is read.
 */
internal object AutoLaporBackupCipher {
    private const val MAGIC = 0x464c424b
    private const val VERSION = 1
    private const val CHUNK = 64 * 1024
    private const val TAG = 16
    private const val ROUNDS = 210_000

    private class Frames(salt: ByteArray, password: CharArray) {
        private val key: SecretKeySpec
        private var next = 0L
        init {
            require(password.size in 8..128) { "Pakai kata sandi 8–128 karakter." }
            // Android 7 supports PBKDF2-HMAC-SHA1. The SHA256 variant requires API 26.
            val spec = PBEKeySpec(password, salt, ROUNDS, 256)
            try {
                val data = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
                try { key = SecretKeySpec(data, "AES") } finally { data.fill(0) }
            } finally {
                spec.clearPassword()
            }
        }
        fun cipher(mode: Int, length: Int): Cipher {
            require(length in 0..CHUNK && next < Long.MAX_VALUE) { "Ukuran bagian cadangan tidak valid." }
            val nonce = ByteBuffer.allocate(12).putInt(MAGIC).putLong(next++).array()
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, key, GCMParameterSpec(128, nonce))
                updateAAD(ByteBuffer.allocate(12).putInt(MAGIC).putInt(VERSION).putInt(length).array())
            }
        }
    }

    fun write(destination: OutputStream, password: CharArray, save: (DataOutputStream) -> Unit) {
        val out = DataOutputStream(destination)
        val salt = ByteArray(32).also(SecureRandom()::nextBytes)
        val frames = Frames(salt, password)
        out.writeInt(MAGIC)
        out.writeInt(VERSION)
        out.write(salt)
        val encrypted = object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                var sent = 0
                while (sent < len) {
                    val size = minOf(CHUNK, len - sent)
                    out.writeInt(size)
                    out.write(frames.cipher(Cipher.ENCRYPT_MODE, size).doFinal(b, off + sent, size))
                    sent += size
                }
            }
        }.buffered(CHUNK)
        val digest = MessageDigest.getInstance("SHA-256")
        val payload = DataOutputStream(DigestOutputStream(encrypted, digest))
        save(payload)
        encrypted.write(digest.digest())
        encrypted.flush()
        out.writeInt(0)
        out.write(frames.cipher(Cipher.ENCRYPT_MODE, 0).doFinal(ByteArray(0)))
        out.flush()
    }

    fun read(source: InputStream, password: CharArray, restore: (DataInputStream) -> Unit) {
        val input = DataInputStream(source)
        require(input.readInt() == MAGIC) { "Pilih file cadangan FotoLapor (.flbk)." }
        require(input.readInt() == VERSION) { "Versi cadangan belum didukung aplikasi ini." }
        val frames = Frames(ByteArray(32).also(input::readFully), password)
        val decrypted = object : InputStream() {
            private var chunk = ByteArray(0)
            private var at = 0
            private var ended = false
            private fun availableFrame(): Boolean {
                if (ended) return false
                if (at < chunk.size) return true
                val size = input.readInt()
                val cipher = frames.cipher(Cipher.DECRYPT_MODE, size)
                val bytes = ByteArray(size + TAG).also(input::readFully)
                chunk = cipher.doFinal(bytes)
                require(chunk.size == size) { "Panjang bagian cadangan tidak cocok." }
                at = 0
                if (size == 0) {
                    require(input.read() == -1) { "Ada data tidak dikenal setelah akhir cadangan." }
                    ended = true
                }
                return !ended
            }
            override fun read(): Int = if (availableFrame()) chunk[at++].toInt() and 255 else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (!availableFrame()) return -1
                val n = minOf(chunk.size - at, len)
                chunk.copyInto(b, off, at, at + n)
                at += n
                return n
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        restore(DataInputStream(DigestInputStream(decrypted, digest)))
        val checksum = ByteArray(32).also { DataInputStream(decrypted).readFully(it) }
        require(MessageDigest.isEqual(checksum, digest.digest()) && decrypted.read() == -1) {
            "Checksum cadangan tidak cocok."
        }
    }
}
