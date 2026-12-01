package dev.hamon.wifi

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import dev.hamon.wifi.ui.SettingsScreen
import dev.hamon.wifi.update.UpdateInstaller
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hamon.wifi.data.WifiScannerRepository
import dev.hamon.wifi.ui.MainScreen
import dev.hamon.wifi.ui.HamonTheme
import dev.hamon.wifi.ui.HamonViewModel

class MainActivity : ComponentActivity() {
    private val model: HamonViewModel by viewModels()
    private var pendingInstall = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by model.preferences.themeMode.collectAsStateWithLifecycle()
            val accent by model.preferences.themeAccent.collectAsStateWithLifecycle()
            val dark = themeMode.isDark(isSystemInDarkTheme())
            HamonTheme(darkTheme = dark, accent = accent) {
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                val uiScope = rememberCoroutineScope()
                val state by model.scanner.state.collectAsStateWithLifecycle()
                val ouiState by model.oui.state.collectAsStateWithLifecycle()
                val rootEnabled by model.preferences.rootMode.collectAsStateWithLifecycle()
                val rootStatus by model.scanner.rootStatus.collectAsStateWithLifecycle()
                val update by model.updates.state.collectAsStateWithLifecycle()
                val connectedBssids by model.connection.connectedBssids.collectAsStateWithLifecycle()
                LaunchedEffect(state.access.canScan) { model.connection.refreshAccess() }
                val permissions = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { model.scanner.refreshAccess(); model.connection.refreshAccess() }
                MainScreen(
                    state = state,
                    connectedBssids = connectedBssids,
                    onRequestPermissions = { permissions.launch(WifiScannerRepository.runtimePermissions()) },
                    onOpenAppSettings = {
                        openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)))
                    },
                    onOpenLocationSettings = { openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    onOpenWifiSettings = { openSettings(Intent(Settings.ACTION_WIFI_SETTINGS)) },
                    onScan = model.scanner::requestScan,
                    vendorLookup = { bssid -> if (ouiState.loaded) model.oui.lookup(bssid) else "载入中" },
                    onExport = { snapshot -> uiScope.launch {
                        try { startActivity(model.survey.shareIntent(model.survey.createReport(snapshot))) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (_: Exception) { Toast.makeText(this@MainActivity, "导出失败，请重试", Toast.LENGTH_SHORT).show() }
                    } },
                    settingsContent = {
                        SettingsScreen(rootEnabled, rootStatus, ouiState, update,
                            onBack = {}, onRoot = model.preferences::setRootMode,
                            onCheck = model::checkUpdates, onDownload = model::downloadUpdate,
                            onInstall = {
                                if (!packageManager.canRequestPackageInstalls()) {
                                    pendingInstall = true
                                    openSettings(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                                } else uiScope.launch { installDownloadedUpdate() }
                            }, themeMode = themeMode, accent = accent,
                            onThemeMode = model.preferences::setThemeMode, onAccent = model.preferences::setThemeAccent,
                            embedded = true)
                    }
                )
            }
        }
    }

    private suspend fun installDownloadedUpdate() {
        val file = model.updates.state.value.downloaded ?: return
        try { UpdateInstaller(this).install(file) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { Toast.makeText(this, "无法启动更新安装，请重试", Toast.LENGTH_SHORT).show() }
    }

    override fun onResume() {
        super.onResume()
        if (pendingInstall) {
            pendingInstall = false
            if (packageManager.canRequestPackageInstalls()) lifecycleScope.launch { installDownloadedUpdate() }
        }
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "系统未提供对应设置页面", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, "系统限制了此设置页面的访问", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        model.scanner.start()
        model.connection.start()
    }

    override fun onStop() {
        model.scanner.stop()
        model.connection.stop()
        super.onStop()
    }
}
