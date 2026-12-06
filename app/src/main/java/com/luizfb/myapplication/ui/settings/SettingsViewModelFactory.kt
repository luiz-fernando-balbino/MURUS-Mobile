package com.luizfb.myapplication.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.luizfb.myapplication.AppContainer

class SettingsViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
            return SettingsViewModel(
                userPreferences = container.userPreferences,
                serverPreferences = container.serverPreferences,
                backupPreferences = container.backupPreferences,
                backupScheduler = container.backupScheduler,
                backupMonitor = container.backupMonitor,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
