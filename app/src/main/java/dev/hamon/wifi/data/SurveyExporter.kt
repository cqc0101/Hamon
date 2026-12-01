package dev.hamon.wifi.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.hamon.wifi.domain.WifiNetworkInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.util.UUID

class SurveyExporter(context: Context, private val oui: OuiLookupManager) {
    private val app = context.applicationContext

    suspend fun createReport(networks: List<WifiNetworkInfo>): File {
        oui.load()
        return withContext(Dispatchers.IO) {
            val directory = File(app.cacheDir, "surveys").apply { check(mkdirs() || isDirectory) }
            directory.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 7 * 86_400_000L }
                ?.forEach { it.delete() }
            val file = File(directory, "Hamon-survey-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.csv")
            try { file.outputStream().use { writeCsv(it, networks, oui::lookup, Instant.now()) }; file }
            catch (exception: Exception) { file.delete(); throw exception }
        }
    }

    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
        return shareUri(uri)
    }

    internal fun shareUri(uri: android.net.Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Hamon survey", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "导出无线地勘记录").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        fun writeCsv(out: OutputStream, networks: List<WifiNetworkInfo>, vendor: (String) -> String, exportedAt: Instant) {
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            val writer = out.writer(Charsets.UTF_8)
            writer.write("observed_at,ssid,bssid,vendor,band,channel,bandwidth_mhz,rssi_dbm,security,exported_at\r\n")
            networks.forEach { network ->
                val row = listOf(network.lastUpdatedAt?.toString().orEmpty(), safeText(network.ssid.orEmpty()),
                    network.bssid, safeText(vendor(network.bssid)), network.band?.label.orEmpty(),
                    network.channel?.toString().orEmpty(), network.bandwidth.label.replace(" MHz", ""),
                    network.rssiDbm.toString(), network.security.label, exportedAt.toString())
                writer.write(row.joinToString(",") { cell(it) } + "\r\n")
            }
            writer.flush()
        }

        fun cell(value: String): String = "\"${value.replace("\"", "\"\"")}\""
        // Protect spreadsheet imports from a malicious AP name becoming a formula.
        fun safeText(value: String): String = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@') ||
            value.startsWith('\t') || value.startsWith('\r')) "'$value" else value
    }
}
