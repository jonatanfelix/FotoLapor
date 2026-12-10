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

/**
 * Capture-time evidence record v2 (OpenSpec C03 R11-R13).
 *
 * The canonical bytes are an unambiguous, length-prefixed encoding of every signed
 * field under a domain separator, so any change to a bound field or to either
 * referenced asset breaks verification. This proves integrity and signer identity
 * only — it never proves that the depicted event, time, or place truly happened.
 */
internal object PhotoEvidenceSeal {
    const val FORMAT_VERSION = 2
    private val domain = "FotoLapor.PhotoEvidence.v2\u0000".toByteArray(Charsets.US_ASCII)

    enum class Status { INTACT_TRUSTED, INTACT_UNKNOWN_SIGNER, INVALID_SIGNATURE, MALFORMED, SOURCE_MISMATCH, DERIVATIVE_MISMATCH }

    data class Verification(val status: Status, val fingerprint: String? = null)

    data class Fields(
        val evidenceId: String,
        val photoId: String,
        val reportId: String,
        val origin: String,
        val captureTimeUtcEpochMs: Long?,
        val timestampSource: String,
        val timezoneOffsetMinutes: Int,
        val importedAtEpochMs: Long,
        val orientationDegrees: Int,
        val sourceSha256: String,
        val sourceBytes: Long,
        val sourceMime: String,
        val derivativeSha256: String,
        val derivativeBytes: Long,
        val watermarkConfigSha256: String,
        val locationLatitude: Double?,
        val locationLongitude: Double?,
        val locationAccuracyMeters: Double?,
        val locationSource: String?,
        val signerFingerprint: String,
    )

    fun canonicalBytes(fields: Fields): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(domain)
        fun field(value: String?) {
            if (value == null) {
                out.write(byteArrayOf(-1, -1, -1, -1))
            } else {
                val bytes = value.toByteArray(Charsets.UTF_8)
                val len = bytes.size
                out.write(byteArrayOf(
                    (len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte(),
                ))
                out.write(bytes)
            }
        }
        field(FORMAT_VERSION.toString())
        field(fields.evidenceId)
        field(fields.photoId)
        field(fields.reportId)
        field(fields.origin)
        field(fields.captureTimeUtcEpochMs?.toString())
        field(fields.timestampSource)
        field(fields.timezoneOffsetMinutes.toString())
        field(fields.importedAtEpochMs.toString())
        field(fields.orientationDegrees.toString())
        field(fields.sourceSha256)
        field(fields.sourceBytes.toString())
        field(fields.sourceMime)
        field(fields.derivativeSha256)
        field(fields.derivativeBytes.toString())
        field(fields.watermarkConfigSha256)
        field(fields.locationLatitude?.let { String.format(java.util.Locale.ROOT, "%.5f", it) })
        field(fields.locationLongitude?.let { String.format(java.util.Locale.ROOT, "%.5f", it) })
        field(fields.locationAccuracyMeters?.toString())
        field(fields.locationSource)
        field(fields.signerFingerprint)
        return out.toByteArray()
    }

    fun sign(privateKey: java.security.PrivateKey, canonical: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").apply {
            initSign(privateKey)
            update(canonical)
        }.sign()

    fun verify(
        fields: Fields,
        signature: ByteArray,
        publicKeyEncoded: ByteArray,
        actualSourceSha256: String,
        actualDerivativeSha256: String,
        trustedFingerprints: Set<String>,
    ): Verification {
        if (signature.isEmpty() || signature.size > 144 || publicKeyEncoded.isEmpty() || publicKeyEncoded.size > 256) {
            return Verification(Status.MALFORMED)
        }
        if (actualSourceSha256 != fields.sourceSha256) return Verification(Status.SOURCE_MISMATCH)
        if (actualDerivativeSha256 != fields.derivativeSha256) return Verification(Status.DERIVATIVE_MISMATCH)
        val publicKey = try {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKeyEncoded))
        } catch (_: GeneralSecurityException) {
            return Verification(Status.MALFORMED)
        }
        val fingerprint = PhotoSeal.fingerprint(publicKey)
        if (fingerprint != fields.signerFingerprint) return Verification(Status.INVALID_SIGNATURE, fingerprint)
        val valid = try {
            Signature.getInstance("SHA256withECDSA").apply {
                initVerify(publicKey)
                update(canonicalBytes(fields))
            }.verify(signature)
        } catch (_: GeneralSecurityException) {
            false
        }
        if (!valid) return Verification(Status.INVALID_SIGNATURE, fingerprint)
        return Verification(
            if (fingerprint in trustedFingerprints) Status.INTACT_TRUSTED else Status.INTACT_UNKNOWN_SIGNER,
            fingerprint,
        )
    }
}

/** Shared AndroidKeyStore signing key for explicit share seals (v1) and capture evidence (v2). */
internal object PhotoSealKey {
    private const val ALIAS = "fotolapor-photo-seal-v1"

    private fun store() = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized fun signingKey(): java.security.KeyPair {
        val entry = store().getEntry(ALIAS, null) as? java.security.KeyStore.PrivateKeyEntry
        if (entry != null) return java.security.KeyPair(entry.certificate.publicKey, entry.privateKey)
        return java.security.KeyPairGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_EC,
            "AndroidKeyStore",
        ).apply {
            initialize(
                android.security.keystore.KeyGenParameterSpec.Builder(
                    ALIAS,
                    android.security.keystore.KeyProperties.PURPOSE_SIGN,
                )
                    .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
                    .setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256)
                    .build(),
            )
        }.generateKeyPair()
    }

    fun localFingerprint(): String? =
        store().getCertificate(ALIAS)?.publicKey?.let(PhotoSeal::fingerprint)
}

/**
 * Detached signed manifest over the exact exported PDF (OpenSpec C07 R33/R34).
 * The manifest binds the PDF digest, the pinned report/template revisions, and
 * the ordered per-photo evidence status. It makes no legal-signature claim:
 * verification reports intact vs trusted signer vs invalid, nothing more.
 */
internal object ReportManifestSeal {
    const val FORMAT_VERSION = 1
    private val domain = "FotoLapor.ReportManifest.v1\u0000".toByteArray(Charsets.US_ASCII)

    enum class Status { INTACT_TRUSTED, INTACT_UNKNOWN_SIGNER, INVALID_SIGNATURE, PDF_MISMATCH, MALFORMED }

    data class Verification(val status: Status, val fingerprint: String? = null)

    data class Fields(
        val reportId: String,
        val reportRevision: Int,
        val templateId: String,
        val templateRevision: Int,
        val templateDefinitionSha256: String,
        val pdfSha256: String,
        val pdfBytes: Long,
        val evidenceEntries: String,
        val signerFingerprint: String,
    )

    fun canonicalBytes(fields: Fields): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(domain)
        fun field(value: String?) {
            if (value == null) {
                out.write(byteArrayOf(-1, -1, -1, -1))
            } else {
                val bytes = value.toByteArray(Charsets.UTF_8)
                val len = bytes.size
                out.write(byteArrayOf(
                    (len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte(),
                ))
                out.write(bytes)
            }
        }
        field(FORMAT_VERSION.toString())
        field(fields.reportId)
        field(fields.reportRevision.toString())
        field(fields.templateId)
        field(fields.templateRevision.toString())
        field(fields.templateDefinitionSha256)
        field(fields.pdfSha256)
        field(fields.pdfBytes.toString())
        field(fields.evidenceEntries)
        field(fields.signerFingerprint)
        return out.toByteArray()
    }

    fun sign(privateKey: java.security.PrivateKey, fields: Fields): ByteArray =
        PhotoEvidenceSeal.sign(privateKey, canonicalBytes(fields))

    fun verify(
        fields: Fields,
        signature: ByteArray,
        publicKeyEncoded: ByteArray,
        actualPdfSha256: String,
        trustedFingerprints: Set<String>,
    ): Verification {
        if (signature.isEmpty() || signature.size > 144 ||
            publicKeyEncoded.isEmpty() || publicKeyEncoded.size > 256
        ) {
            return Verification(Status.MALFORMED)
        }
        if (actualPdfSha256 != fields.pdfSha256) return Verification(Status.PDF_MISMATCH)
        val publicKey = try {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKeyEncoded))
        } catch (_: GeneralSecurityException) {
            return Verification(Status.MALFORMED)
        }
        val fingerprint = PhotoSeal.fingerprint(publicKey)
        if (fingerprint != fields.signerFingerprint) return Verification(Status.INVALID_SIGNATURE, fingerprint)
        val valid = try {
            Signature.getInstance("SHA256withECDSA").apply {
                initVerify(publicKey)
                update(canonicalBytes(fields))
            }.verify(signature)
        } catch (_: GeneralSecurityException) {
            false
        }
        if (!valid) return Verification(Status.INVALID_SIGNATURE, fingerprint)
        return Verification(
            if (fingerprint in trustedFingerprints) Status.INTACT_TRUSTED else Status.INTACT_UNKNOWN_SIGNER,
            fingerprint,
        )
    }
}
