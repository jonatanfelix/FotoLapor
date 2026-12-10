package com.fotolapor.poc

import com.fotolapor.poc.watermark.PhotoSeal
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.ReportManifestSeal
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

    private fun evidenceFields(fingerprint: String) = PhotoEvidenceSeal.Fields(
        evidenceId = "ev-1",
        photoId = "p1",
        reportId = "r1",
        origin = "CAMERA",
        captureTimeUtcEpochMs = 1_796_826_529_000L,
        timestampSource = "DEVICE",
        timezoneOffsetMinutes = 420,
        importedAtEpochMs = 1_796_826_529_000L,
        orientationDegrees = 90,
        sourceSha256 = "a".repeat(64),
        sourceBytes = 1000L,
        sourceMime = "image/jpeg",
        derivativeSha256 = "b".repeat(64),
        derivativeBytes = 500L,
        watermarkConfigSha256 = "c".repeat(64),
        locationLatitude = -6.2,
        locationLongitude = 106.8,
        locationAccuracyMeters = 12.5,
        locationSource = "DEVICE",
        signerFingerprint = fingerprint,
    )

    @Test fun evidenceSignVerifyDistinguishesTrustedUnknownAndTampered() {
        val signer = key()
        val fingerprint = PhotoSeal.fingerprint(signer.public)
        val fields = evidenceFields(fingerprint)
        val signature = PhotoEvidenceSeal.sign(signer.private, PhotoEvidenceSeal.canonicalBytes(fields))

        assertEquals(
            PhotoEvidenceSeal.Status.INTACT_TRUSTED,
            PhotoEvidenceSeal.verify(
                fields, signature, signer.public.encoded,
                fields.sourceSha256, fields.derivativeSha256, setOf(fingerprint),
            ).status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER,
            PhotoEvidenceSeal.verify(
                fields, signature, signer.public.encoded,
                fields.sourceSha256, fields.derivativeSha256, emptySet(),
            ).status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.INVALID_SIGNATURE,
            PhotoEvidenceSeal.verify(
                fields.copy(reportId = "r2"), signature, signer.public.encoded,
                fields.sourceSha256, fields.derivativeSha256, setOf(fingerprint),
            ).status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.SOURCE_MISMATCH,
            PhotoEvidenceSeal.verify(
                fields, signature, signer.public.encoded,
                "d".repeat(64), fields.derivativeSha256, setOf(fingerprint),
            ).status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.DERIVATIVE_MISMATCH,
            PhotoEvidenceSeal.verify(
                fields, signature, signer.public.encoded,
                fields.sourceSha256, "d".repeat(64), setOf(fingerprint),
            ).status,
        )
        val other = key()
        assertEquals(
            PhotoEvidenceSeal.Status.INVALID_SIGNATURE,
            PhotoEvidenceSeal.verify(
                fields, signature, other.public.encoded,
                fields.sourceSha256, fields.derivativeSha256, setOf(PhotoSeal.fingerprint(other.public)),
            ).status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.MALFORMED,
            PhotoEvidenceSeal.verify(
                fields, byteArrayOf(), signer.public.encoded,
                fields.sourceSha256, fields.derivativeSha256, setOf(fingerprint),
            ).status,
        )
    }

    @Test fun manifestSignVerifyDistinguishesTrustedUnknownPdfTamperAndFieldTamper() {
        val signer = key()
        val fingerprint = PhotoSeal.fingerprint(signer.public)
        val fields = ReportManifestSeal.Fields(
            reportId = "r1",
            reportRevision = 3,
            templateId = "builtin.sales",
            templateRevision = 2,
            templateDefinitionSha256 = "a".repeat(64),
            pdfSha256 = "b".repeat(64),
            pdfBytes = 12345L,
            evidenceEntries = "p1|CAMERA|SEALED|" + "c".repeat(64) + "|",
            signerFingerprint = fingerprint,
        )
        val signature = ReportManifestSeal.sign(signer.private, fields)

        assertEquals(
            ReportManifestSeal.Status.INTACT_TRUSTED,
            ReportManifestSeal.verify(fields, signature, signer.public.encoded, fields.pdfSha256, setOf(fingerprint)).status,
        )
        assertEquals(
            ReportManifestSeal.Status.INTACT_UNKNOWN_SIGNER,
            ReportManifestSeal.verify(fields, signature, signer.public.encoded, fields.pdfSha256, emptySet()).status,
        )
        assertEquals(
            ReportManifestSeal.Status.PDF_MISMATCH,
            ReportManifestSeal.verify(fields, signature, signer.public.encoded, "d".repeat(64), setOf(fingerprint)).status,
        )
        assertEquals(
            ReportManifestSeal.Status.INVALID_SIGNATURE,
            ReportManifestSeal.verify(
                fields.copy(reportRevision = 4), signature, signer.public.encoded,
                fields.pdfSha256, setOf(fingerprint),
            ).status,
        )
        assertEquals(
            ReportManifestSeal.Status.MALFORMED,
            ReportManifestSeal.verify(fields, byteArrayOf(), signer.public.encoded, fields.pdfSha256, setOf(fingerprint)).status,
        )
    }
}
