package dev.hamon.wifi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import dev.hamon.wifi.data.*
import dev.hamon.wifi.update.GitHubUpdateManager
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class HamonViewModel(application: Application) : AndroidViewModel(application) {
    val preferences = HamonPreferences(application)
    val scanner = WifiScanCoordinator(application, onRootUnavailable = { preferences.setRootMode(false) })
    val connection = WifiConnectionRepository(application)
    val oui = OuiLookupManager(application)
    val survey = SurveyExporter(application, oui)
    val updates = GitHubUpdateManager(application)
    init {
        viewModelScope.launch { oui.load() }
        viewModelScope.launch { preferences.rootMode.collect { scanner.setRootEnabled(it) } }
    }
    fun checkUpdates() { viewModelScope.launch { updates.check() } }
    fun downloadUpdate() { viewModelScope.launch { updates.download() } }
    override fun onCleared() {
        scanner.close()
        connection.close()
        super.onCleared()
    }
}
