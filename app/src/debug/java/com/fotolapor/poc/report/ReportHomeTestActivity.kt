package com.fotolapor.poc.report

import android.content.Context
import android.content.res.Configuration
import com.fotolapor.poc.report.data.PhotoDao
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDao
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportEntity
import java.io.IOException
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicBoolean
class ReportHomeTestActivity : ReportHomeActivity() {
    override fun onboardingAllowed(): Boolean = testOnboardingMode
    override fun betaExperienceEnabled(): Boolean = testBetaExperience
    override fun reportDatabaseName(): String = requireNotNull(testDatabaseName)
        .also { require(it.matches(Regex("reports_test_[0-9a-f]{32}\\.db"))) }

    override fun activeReportPreferenceKey(): String = requireNotNull(testActiveKey)
        .also { require(it.matches(Regex("active_report_test_[0-9a-f]{32}"))) }
    override fun lastProjectPreferenceKey(): String {
        val key = testLastProjectKey ?: activeReportPreferenceKey()
            .replace("active_report_test_", "last_project_test_")
        return key.also { require(it.matches(Regex("last_project_test_[0-9a-f]{32}"))) }
    }


    override fun templateStoreDirectory(): File {
        val name = testTemplateStoreDirectoryName ?: return super.templateStoreDirectory()
        require(name.matches(Regex("templates_test_[0-9a-f]{32}")))
        return File(filesDir, name)
    }
    override fun reportDao(database: ReportDatabase): ReportDao {
        val delegate = database.reportDao()
        val shouldFailAll = AtomicBoolean(testFailFirstReportRead)
        val shouldFailLatest = AtomicBoolean(testFailFirstLatestRead)
        return object : ReportDao by delegate {
            override suspend fun all(): List<ReportEntity> {
                if (shouldFailAll.compareAndSet(true, false)) {
                    throw IOException("Injected report-list read failure")
                }
                return delegate.all()
            }

            override suspend fun byId(id: String): ReportEntity? {
                if (id == testFailByIdRead && testFailByIdReadOnce.compareAndSet(false, true)) {
                    throw IOException("Injected active-report selection failure")
                }
                return delegate.byId(id)
            }

            override suspend fun latest(): ReportEntity? {
                if (shouldFailLatest.compareAndSet(true, false)) {
                    throw IOException("Injected active-session resolution failure")
                }
                return delegate.latest()
            }

            override suspend fun insert(report: ReportEntity): Long {
                testSaveGate?.await()
                return delegate.insert(report)
            }
            // createDraft goes through the @Transaction default method below, whose
            // internal insert() self-call dispatches on the Room delegate (Kotlin
            // delegation forwards the default method to it), bypassing the gated
            // insert() override above. Gate here so the whole transaction waits.
            override suspend fun insertDraftForActiveProject(report: ReportEntity): ReportEntity {
                testSaveGate?.await()
                return delegate.insertDraftForActiveProject(report)
            }


            override suspend fun archivedProjects() = delegate.archivedProjects()

            override suspend fun setProjectArchived(id: String, archived: Boolean, updatedAt: Long) =
                delegate.setProjectArchived(id, archived, updatedAt)

            override suspend fun fieldValues(reportId: String) = delegate.fieldValues(reportId)

            override suspend fun upsertFieldValues(values: List<com.fotolapor.poc.report.data.ReportFieldValueEntity>) =
                delegate.upsertFieldValues(values)

            override suspend fun deleteFieldValues(reportId: String) = delegate.deleteFieldValues(reportId)

            override suspend fun updateFieldValuesRevision(
                reportId: String,
                expectedRevision: Int,
                updatedAtEpochMs: Long,
            ) = delegate.updateFieldValuesRevision(reportId, expectedRevision, updatedAtEpochMs)

            override suspend fun replaceReportFieldValues(
                reportId: String,
                expectedRevision: Int,
                updatedAtEpochMs: Long,
                values: List<com.fotolapor.poc.report.data.ReportFieldValueEntity>,
            ) = delegate.replaceReportFieldValues(
                reportId,
                expectedRevision,
                updatedAtEpochMs,
                values,
            )
        }
    }
    internal override fun photoRepository(database: ReportDatabase): PhotoRepository {
        val delegate = database.photoDao()
        return PhotoRepository(
            database,
            filesDir,
            object : PhotoDao by delegate {
                override suspend fun countForReport(reportId: String): Int {
                    val count = delegate.countForReport(reportId)
                    if (count > 0 && testFailPostCommitPhotoCount.compareAndSet(true, false)) {
                        throw IOException("Injected post-commit photo-count failure")
                    }
                    return count
                }
                override suspend fun photoForReport(reportId: String, photoId: String) =
                    delegate.photoForReport(reportId, photoId)

                override suspend fun updatePlacement(reportId: String, photoId: String, placementJson: String) =
                    delegate.updatePlacement(reportId, photoId, placementJson)
            },
            templateStore = com.fotolapor.poc.template.TemplateDocumentStore(templateStoreDirectory()),
        )
    }


    override fun attachBaseContext(newBase: Context) {
        val scale = testFontScaleOverride
        val context = if (scale == null) {
            newBase
        } else {
            Configuration(newBase.resources.configuration).apply { fontScale = scale }
                .let(newBase::createConfigurationContext)
        }
        super.attachBaseContext(context)
    }

    companion object {
        @Volatile var testDatabaseName: String? = null
        @Volatile var testTemplateStoreDirectoryName: String? = null
        @Volatile var testActiveKey: String? = null
        @Volatile var testLastProjectKey: String? = null
        @Volatile var testOnboardingMode: Boolean = false
        @Volatile var testBetaExperience: Boolean = false
        @Volatile var testFontScaleOverride: Float? = null
        @Volatile var testSaveGate: CompletableDeferred<Unit>? = null
        @Volatile var testFailFirstReportRead: Boolean = false
        @Volatile var testFailFirstLatestRead: Boolean = false
        @Volatile var testFailByIdRead: String? = null
        val testFailPostCommitPhotoCount = AtomicBoolean(false)
        val testFailByIdReadOnce = AtomicBoolean(false)
    }
}
