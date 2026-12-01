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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hamon.wifi.data.WifiScannerRepository
import dev.hamon.wifi.ui.HamonScreen
import dev.hamon.wifi.ui.HamonTheme
import dev.hamon.wifi.ui.HamonViewModel

class MainActivity : ComponentActivity() {
    private val model: HamonViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HamonTheme {
                val state by model.scanner.state.collectAsStateWithLifecycle()
                val permissions = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { model.scanner.refreshAccess() }
                HamonScreen(
                    state = state,
                    onRequestPermissions = { permissions.launch(WifiScannerRepository.runtimePermissions()) },
                    onOpenAppSettings = {
                        openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)))
                    },
                    onOpenLocationSettings = { openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                    onOpenWifiSettings = { openSettings(Intent(Settings.ACTION_WIFI_SETTINGS)) },
                    onScan = model.scanner::requestScan
                )
            }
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
    }

    override fun onStop() {
        model.scanner.stop()
        super.onStop()
    }
}
