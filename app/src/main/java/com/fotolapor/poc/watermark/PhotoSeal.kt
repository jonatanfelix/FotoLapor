package com.fotolapor.poc.watermark

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPair
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Signs the exact distributed JPEG, not its ZIP wrapper or the events depicted in it. */
internal object PhotoSeal {
    private val domain = "FotoLapor.PhotoSeal.v1\u0000".toByteArray(Charsets.US_ASCII)
    private const val PHOTO = "foto.jpg"
    private const val PROOF = "fotolapor-seal-v1.bin"
    private const val MAX_PHOTO_BYTES = 24 * 1024 * 1024
    private const val MAX_KEY_BYTES = 256
    private const val MAX_SIGNATURE_BYTES = 144

    enum class Status { VERIFIED, UNKNOWN_KEY, INVALID }
    data class Result(val status: Status, val fingerprint: String? = null)

    fun fingerprint(key: PublicKey): String = MessageDigest.getInstance("SHA-256")
        .digest(key.encoded).joinToString("") { "%02x".format(it.toInt() and 255) }

    fun write(photo: InputStream, output: OutputStream, signer: KeyPair) {
        ZipOutputStream(output).use { zip ->
            zip.setLevel(0) // JPEG is already compressed.
            zip.putNextEntry(ZipEntry(PHOTO))
            val digest = digestPhoto(photo, zip)
            zip.closeEntry()
            val signature = Signature.getInstance("SHA256withECDSA").apply {
                initSign(signer.private)
                update(domain)
                update(digest)
            }.sign()
            val key = signer.public.encoded
            require(key.size in 1..MAX_KEY_BYTES && signature.size in 1..MAX_SIGNATURE_BYTES)
            zip.putNextEntry(ZipEntry(PROOF))
            DataOutputStream(zip).apply {
                writeShort(key.size)
                write(key)
                writeShort(signature.size)
                write(signature)
            }
            zip.closeEntry()
        }
    }

    fun verify(input: InputStream, trusted: Set<String>, photoCopy: OutputStream? = null): Result = try {
        ZipInputStream(input).use { zip ->
            if (zip.nextEntry?.name != PHOTO) return Result(Status.INVALID)
            val digest = digestPhoto(zip, photoCopy)
            if (zip.nextEntry?.name != PROOF) return Result(Status.INVALID)
            val proof = DataInputStream(zip)
            val keySize = proof.readUnsignedShort()
            if (keySize !in 1..MAX_KEY_BYTES) return Result(Status.INVALID)
            val keyBytes = ByteArray(keySize).also(proof::readFully)
            val sigSize = proof.readUnsignedShort()
            if (sigSize !in 1..MAX_SIGNATURE_BYTES) return Result(Status.INVALID)
            val signature = ByteArray(sigSize).also(proof::readFully)
            if (proof.read() != -1 || zip.nextEntry != null) return Result(Status.INVALID)
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
            val valid = Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(domain)
                update(digest)
                verify(signature)
            }
            if (!valid) return Result(Status.INVALID)
            val id = fingerprint(key)
            Result(if (id in trusted) Status.VERIFIED else Status.UNKNOWN_KEY, id)
        }
    } catch (_: IOException) {
        Result(Status.INVALID)
    } catch (_: GeneralSecurityException) {
        Result(Status.INVALID)
    } catch (_: IllegalArgumentException) {
        Result(Status.INVALID)
    }

    private fun digestPhoto(input: InputStream, copyTo: OutputStream? = null): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            if (total + count > MAX_PHOTO_BYTES) throw IOException("Foto segel melebihi 24 MiB.")
            total += count
            digest.update(buffer, 0, count)
            copyTo?.write(buffer, 0, count)
        }
        if (total == 0) throw IOException("Foto segel kosong.")
        return digest.digest()
    }
}
