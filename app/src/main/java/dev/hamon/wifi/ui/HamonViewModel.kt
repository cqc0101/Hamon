package dev.hamon.wifi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.hamon.wifi.data.WifiScannerRepository

class HamonViewModel(application: Application) : AndroidViewModel(application) {
    val scanner = WifiScannerRepository(application)
    override fun onCleared() {
        scanner.close()
        super.onCleared()
    }
}
