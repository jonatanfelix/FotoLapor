package com.fotolapor.poc

import com.fotolapor.poc.watermark.PhotoSeal
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class PhotoSealTest {
    private fun key() = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()

    @Test fun distinguishesTrustedIntactPhotoFromUnknownSignerAndEditedPhoto() {
        val signer = key()
        val expected = PhotoSeal.fingerprint(signer.public)
        val photo = byteArrayOf(-1, -40, 42, -1, -39)
        val bundle = ByteArrayOutputStream().apply {
            PhotoSeal.write(photo.inputStream(), this, signer)
        }.toByteArray()
        val intact = PhotoSeal.verify(bundle.inputStream(), setOf(expected))
        assertEquals(PhotoSeal.Status.VERIFIED, intact.status)
        assertEquals(expected, intact.fingerprint)
        assertEquals(PhotoSeal.Status.UNKNOWN_KEY, PhotoSeal.verify(bundle.inputStream(), setOf(PhotoSeal.fingerprint(key().public))).status)

        val edited = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(bundle)).use { input ->
            ZipOutputStream(edited).use { output ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = input.readBytes()
                    if (entry.name == "foto.jpg") bytes[2] = 99
                    output.putNextEntry(ZipEntry(entry.name))
                    output.write(bytes)
                    output.closeEntry()
                }
            }
        }
        assertEquals(PhotoSeal.Status.INVALID, PhotoSeal.verify(edited.toByteArray().inputStream(), setOf(expected)).status)
        assertEquals(PhotoSeal.Status.INVALID, PhotoSeal.verify(byteArrayOf(1, 2).inputStream(), setOf(expected)).status)
    }
}
