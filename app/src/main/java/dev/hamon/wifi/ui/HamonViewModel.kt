package dev.hamon.wifi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.hamon.wifi.data.WifiScannerRepository
import dev.hamon.wifi.data.WifiConnectionRepository

class HamonViewModel(application: Application) : AndroidViewModel(application) {
    val scanner = WifiScannerRepository(application)
    val connection = WifiConnectionRepository(application)
    override fun onCleared() {
        scanner.close()
        connection.close()
        super.onCleared()
    }
}
