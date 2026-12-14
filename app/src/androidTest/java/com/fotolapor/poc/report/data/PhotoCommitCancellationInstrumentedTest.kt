package com.fotolapor.poc.report.data

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoCommitCancellationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun cancellationDuringPhotoInsertKeepsCommittedFileAndRowTogether() = runBlocking {
        val token = UUID.randomUUID().toString().replace("-", "")
        val databaseName = "story12_cancel_$token.db"
        val activeKey = "story12_cancel_active_$token"
        val privateRoot = File(context.cacheDir, "story12-cancel-$token")
        assertTrue(privateRoot.mkdirs())

        val insertEntered = CountDownLatch(1)
        val releaseInsert = CountDownLatch(1)
        val callbackExecutor = Executor { command -> command.run() }
        var database: ReportDatabase? = null
        var signer: PhotoRepository? = null
        var captureJob: kotlinx.coroutines.Job? = null
        val captureScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val activeStore = PreferenceActiveReportStore(context, activeKey)

        try {
            database = Room.databaseBuilder(context, ReportDatabase::class.java, databaseName)
                .setQueryCallback(
                    RoomDatabase.QueryCallback { sql, _ ->
                        if (sql.startsWith("INSERT", ignoreCase = true) &&
                            sql.contains("photos", ignoreCase = true) &&
                            insertEntered.count > 0L
                        ) {
                            insertEntered.countDown()
                            if (!releaseInsert.await(10, TimeUnit.SECONDS)) {
                                throw IOException("Photo insert cancellation checkpoint timed out")
                            }
                        }
                    },
                    callbackExecutor,
                )
                .build()
            val openDatabase = requireNotNull(database)
            openDatabase.openHelper.writableDatabase
            val reportRepository = ReportRepository(openDatabase.reportDao(), activeStore)
            val report = reportRepository.createDraft(
                reportRepository.createProject("Fixture project").id,
                com.fotolapor.poc.report.BuiltInTemplates.all.first(),
                "Cancellation commit test",
                "2026-10-26",
                "QA fixture",
                null,
                "story12-$token",
            )
            val photoRepository = PhotoRepository(openDatabase, privateRoot).also { signer = it }
            val temporaryFile = photoRepository.createCaptureTempFile()
            val bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888)
            try {
                FileOutputStream(temporaryFile).use { output ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                }
            } finally {
                bitmap.recycle()
            }

            captureJob = captureScope.launch {
                photoRepository.commitCapturedFile(report.id, temporaryFile, 1_798_000_000_000L)
            }
            assertTrue("Photo row insert was not reached", insertEntered.await(10, TimeUnit.SECONDS))
            captureJob.cancel()
            releaseInsert.countDown()
            captureJob.join()

            val photo = withTimeout(10_000L) { openDatabase.photoDao().latestForReport(report.id) }
            assertNotNull("Cancellation after row insertion must not undo a committed photo", photo)
            val committed = requireNotNull(photo)
            val privateOriginal = File(privateRoot, committed.sourceRelativePath)
            assertTrue("The committed row must resolve to its preserved private source", privateOriginal.isFile)
            assertFalse("Committed source must no longer remain in the pending directory", temporaryFile.exists())
        } finally {
            releaseInsert.countDown()
            captureJob?.cancelAndJoin()
            captureScope.cancel()
            // The cancelled submitter is not the owner of the post-commit seal.
            // Keep the fixture database and files alive through that real job.
            withTimeout(25_000L) { signer?.finishSealing()?.join() }
            database?.close()
            activeStore.set(null)
            context.deleteDatabase(databaseName)
            privateRoot.deleteRecursively()
        }
    }
}
