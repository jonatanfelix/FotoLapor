package com.fotolapor.poc.report

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
class BackupExclusionInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val allAppDataDomains = setOf(
        "root",
        "file",
        "database",
        "sharedpref",
        "external",
        "device_root",
        "device_file",
        "device_database",
        "device_sharedpref",
    )

    @Test fun backupsAndDeviceTransferExcludeAllFotoLaporDataDomains() {
        val applicationInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertFalse(applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0)

        val dataExtractionRules = context.resources.getIdentifier(
            "data_extraction_rules",
            "xml",
            context.packageName,
        )
        val fullBackupContent = context.resources.getIdentifier(
            "full_backup_content",
            "xml",
            context.packageName,
        )
        val expectedExclusions = allAppDataDomains.associateWith { "." }
        assertExcludes(dataExtractionRules, "cloud-backup", expectedExclusions)
        assertExcludes(dataExtractionRules, "device-transfer", expectedExclusions)
        assertExcludes(fullBackupContent, "full-backup-content", expectedExclusions)
    }

    private fun assertExcludes(resourceId: Int, section: String, expectedExclusions: Map<String, String>) {
        assertTrue("Backup rules resource for $section is not configured", resourceId != 0)
        val parser = context.resources.getXml(resourceId)
        try {
            val actual = excludedPaths(parser, section)
            assertEquals("Every $section app-data path must be excluded", expectedExclusions, actual)
        } finally {
            parser.close()
        }
    }

    private fun excludedPaths(parser: XmlResourceParser, sectionName: String): Map<String, String> {
        val excluded = linkedMapOf<String, String>()
        var sectionDepth = -1
        var depth = 0
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    depth++
                    if (parser.name == sectionName) sectionDepth = depth
                    else if (sectionDepth > 0 && depth == sectionDepth + 1 && parser.name == "exclude") {
                        val domain = requireNotNull(parser.getAttributeValue(null, "domain"))
                        val path = requireNotNull(parser.getAttributeValue(null, "path"))
                        excluded[domain] = path
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (depth == sectionDepth) sectionDepth = -1
                    depth--
                }
            }
        }
        return excluded
    }
}
