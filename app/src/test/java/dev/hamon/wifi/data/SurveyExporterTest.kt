package dev.hamon.wifi.data

import dev.hamon.wifi.ui.PreviewFixtures
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking
import android.content.Intent

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SurveyExporterTest {
    @Test fun bomQuotedNewlinesUnicodeAndFormulaProtectionArePreserved() {
        val out = ByteArrayOutputStream()
        val network = PreviewFixtures.networks.first().copy(ssid = "=危险,\"SSID\"\n二行")
        SurveyExporter.writeCsv(out, listOf(network), { "华为" }, Instant.EPOCH)
        val bytes = out.toByteArray()
        assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), bytes.take(3).toByteArray())
        val text = bytes.drop(3).toByteArray().toString(Charsets.UTF_8)
        assertTrue(text.contains("\"'=危险,\"\"SSID\"\"\n二行\""))
        assertTrue(text.contains("\"华为\""))
        assertTrue(text.endsWith("\r\n"))
        assertTrue(text.contains("\"-43\""))
    }
    @Test fun privateCacheScopeAndReadOnlySharingIntentAreConfigured() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val exporter = SurveyExporter(app, OuiLookupManager(app))
        val file = exporter.createReport(PreviewFixtures.networks)
        // Test the application boundary; Android FileProvider canonical paths assume '/' while
        // this Robolectric host uses Windows '\\'. Verify manifest scope independently below.
        assertEquals(java.io.File(app.cacheDir, "surveys").canonicalFile, file.parentFile!!.canonicalFile)
        val chooser = exporter.shareUri(android.net.Uri.parse("content://${app.packageName}.files/surveys/${file.name}"))
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        val uri = send.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)!!
        assertEquals("content", uri.scheme)
        assertEquals("${app.packageName}.files", uri.authority)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals("text/csv", send.type)
        val provider = app.packageManager.resolveContentProvider("${app.packageName}.files", android.content.pm.PackageManager.GET_META_DATA)!!
        assertFalse(provider.exported)
        assertTrue(provider.grantUriPermissions)
        app.resources.getXml(provider.metaData.getInt("android.support.FILE_PROVIDER_PATHS")).use { xml ->
            val paths = mutableListOf<Pair<String, String>>()
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && xml.name != "paths")
                    paths += xml.name to xml.getAttributeValue(null, "path")
            }
            assertEquals(listOf("cache-path" to "surveys/"), paths)
        }
        file.delete()
        Unit
    }
}
