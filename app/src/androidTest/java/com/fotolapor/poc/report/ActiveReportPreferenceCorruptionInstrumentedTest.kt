package com.fotolapor.poc.report

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ActiveReportPreferenceCorruptionInstrumentedTest {
    private val baseContext = ApplicationProvider.getApplicationContext<Context>()

    @Test fun corruptPrivatePreferencesFileIsReplacedAndStoreRemainsUsable() {
        runBlocking {
            val root = File(baseContext.cacheDir, "active-pref-corruption-${UUID.randomUUID()}")
            try {
                val filesDirectory = File(root, "files")
                assertTrue(filesDirectory.mkdirs())
                val isolatedContext = object : ContextWrapper(baseContext) {
                    override fun getApplicationContext(): Context = this
                    override fun getFilesDir(): File = filesDirectory
                    override fun getDataDir(): File = root
                }

                val preferencesFile = isolatedContext.preferencesDataStoreFile("active_report")
                assertTrue(preferencesFile.parentFile?.mkdirs() == true || preferencesFile.parentFile?.isDirectory == true)
                preferencesFile.writeBytes(byteArrayOf(0, 1, 2, 3))

                val store = PreferenceActiveReportStore(isolatedContext, "active_report_test")
                assertNull(store.get())
                store.set("draft-after-recovery")
                assertEquals("draft-after-recovery", store.get())
            } finally {
                root.deleteRecursively()
            }
        }
    }
}
