package com.fotolapor.poc.report.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fotolapor.poc.report.PdfImageQuality
import com.fotolapor.poc.report.DefaultPhotoWatermarkPreferences
import com.fotolapor.poc.report.AppThemeMode
import kotlinx.coroutines.flow.first

private val Context.fotoLaporSettingsDataStore by preferencesDataStore(
    name = "fotolapor_settings",
    corruptionHandler = ReplaceFileCorruptionHandler<Preferences> { emptyPreferences() },
)

/** Local, offline-only user defaults shared by the report creation flow. */
class AppSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.fotoLaporSettingsDataStore
    private val defaultStaffNameKey = stringPreferencesKey("default_staff_name")
    private val onboardingCompletedKey = booleanPreferencesKey("onboarding_completed")
    private val hideReportGuideKey = booleanPreferencesKey("hide_report_creation_guide")
    private val defaultPdfImageQualityKey = stringPreferencesKey("default_pdf_image_quality")
    private val appThemeModeKey = stringPreferencesKey("app_theme_mode")
    private val watermarkDefaultsApplyKey = booleanPreferencesKey("watermark_defaults_apply")
    private val watermarkEnabledKey = booleanPreferencesKey("watermark_default_enabled")
    private val watermarkDateKey = booleanPreferencesKey("watermark_default_date")
    private val watermarkTimeKey = booleanPreferencesKey("watermark_default_time")
    private val watermarkLocationKey = booleanPreferencesKey("watermark_default_location")

    suspend fun defaultStaffName(): String = dataStore.data.first()[defaultStaffNameKey].orEmpty()
    suspend fun onboardingCompleted(): Boolean =
        dataStore.data.first()[onboardingCompletedKey] ?: false

    // The report guide is independent of general onboarding. Absence means show it.
    internal suspend fun reportGuideHidden(): Boolean =
        dataStore.data.first()[hideReportGuideKey] ?: false

    internal suspend fun setReportGuideHidden(hidden: Boolean) {
        dataStore.edit { prefs ->
            if (hidden) prefs[hideReportGuideKey] = true else prefs.remove(hideReportGuideKey)
        }
    }

    suspend fun pdfImageQuality(): PdfImageQuality =
        PdfImageQuality.fromPreferenceValue(dataStore.data.first()[defaultPdfImageQualityKey])
    suspend fun appThemeMode(): AppThemeMode =
        AppThemeMode.fromPreferenceValue(dataStore.data.first()[appThemeModeKey])

    suspend fun saveAppThemeMode(value: AppThemeMode) {
        dataStore.edit { it[appThemeModeKey] = value.preferenceValue }
    }
    suspend fun defaultPhotoWatermarkPreferences(): DefaultPhotoWatermarkPreferences {
        val preferences = dataStore.data.first()
        return DefaultPhotoWatermarkPreferences(
            applyToNewReports = preferences[watermarkDefaultsApplyKey] ?: false,
            enabled = preferences[watermarkEnabledKey] ?: true,
            includeDate = preferences[watermarkDateKey] ?: true,
            includeTime = preferences[watermarkTimeKey] ?: false,
            includeLocation = preferences[watermarkLocationKey] ?: false,
        )
    }

    suspend fun saveDefaultPhotoWatermarkPreferences(value: DefaultPhotoWatermarkPreferences) {
        dataStore.edit { preferences ->
            preferences[watermarkDefaultsApplyKey] = value.applyToNewReports
            preferences[watermarkEnabledKey] = value.enabled
            preferences[watermarkDateKey] = value.includeDate
            preferences[watermarkTimeKey] = value.includeTime
            preferences[watermarkLocationKey] = value.includeLocation
        }
    }

    suspend fun savePdfImageQuality(value: PdfImageQuality) {
        dataStore.edit { it[defaultPdfImageQualityKey] = value.preferenceValue }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[onboardingCompletedKey] = completed }
    }

    suspend fun completeOnboarding(defaultStaffName: String?) {
        val normalized = defaultStaffName?.trim()?.takeIf(String::isNotEmpty)
        dataStore.edit { preferences ->
            if (normalized != null) preferences[defaultStaffNameKey] = normalized
            preferences[onboardingCompletedKey] = true
        }
    }

    suspend fun saveDefaultStaffName(value: String) {
        val normalized = value.trim()
        dataStore.edit { preferences ->
            if (normalized.isEmpty()) preferences.remove(defaultStaffNameKey)
            else preferences[defaultStaffNameKey] = normalized
        }
    }
}
