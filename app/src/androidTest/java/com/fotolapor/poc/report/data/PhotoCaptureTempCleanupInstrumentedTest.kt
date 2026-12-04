package com.fotolapor.poc.report.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoCaptureTempCleanupInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun creatingCaptureTempRemovesOnlyAbandonedCaptureFiles() {
        val token = UUID.randomUUID().toString().replace("-", "")
        val databaseName = "story12_temp_$token.db"
        val privateRoot = File(context.cacheDir, "story12-temp-$token")
        assertTrue(privateRoot.mkdirs())
        val database = ReportDatabase.open(context, databaseName)
        try {
            val photoRepository = PhotoRepository(database, privateRoot)
            val abandoned = photoRepository.createCaptureTempFile()
            abandoned.writeText("abandoned fixture")
            assertTrue(abandoned.isFile)
            assertTrue(abandoned.setLastModified(System.currentTimeMillis() - 24L * 60 * 60 * 1000))
            val unrelated = File(abandoned.parentFile, "keep-this.txt")
            unrelated.writeText("not a camera capture")
            assertTrue(unrelated.isFile)

            val fresh = photoRepository.createCaptureTempFile()

            assertFalse("A stale capture must not leak indefinitely in private storage", abandoned.exists())
            assertTrue("A fresh capture remains owned by the active camera path", fresh.exists())
            assertTrue("Cleanup must not remove unrelated files", unrelated.exists())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            privateRoot.deleteRecursively()
        }
    }
}
