package com.bermendevodesign.teledrive.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bermendevodesign.teledrive.data.repository.TeleDriveRepository
import com.bermendevodesign.teledrive.domain.model.AppResult
import com.bermendevodesign.teledrive.domain.model.TelegramConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val botToken: String = "",
    val channelId: String = "",
    val isTesting: Boolean = false,
    val isSaving: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val configured: Boolean = false,
)

class SetupViewModel(private val repo: TeleDriveRepository) : ViewModel() {
    private val _ui = MutableStateFlow(SetupUiState())
    val ui: StateFlow<SetupUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            repo.configFlow.collect { cfg ->
                _ui.update { it.copy(botToken = cfg.botToken, channelId = cfg.channelId, configured = cfg.isConfigured) }
            }
        }
    }

    fun onTokenChange(v: String) = _ui.update { it.copy(botToken = v, statusMessage = null) }
    fun onChannelChange(v: String) = _ui.update { it.copy(channelId = v, statusMessage = null) }

    fun testConnection() {
        val cfg = currentConfig()
        if (!cfg.isConfigured) {
            _ui.update { it.copy(statusMessage = "Enter both bot token and channel ID.", statusIsError = true) }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isTesting = true, statusMessage = null) }
            when (val result = repo.telegram.testConnection(cfg)) {
                is AppResult.Success -> _ui.update { it.copy(isTesting = false, statusMessage = result.data, statusIsError = false) }
                is AppResult.Error -> _ui.update { it.copy(isTesting = false, statusMessage = result.message, statusIsError = true) }
            }
        }
    }

    fun saveAndContinue(onDone: () -> Unit) {
        val cfg = currentConfig()
        if (!cfg.isConfigured) {
            _ui.update { it.copy(statusMessage = "Enter both bot token and channel ID.", statusIsError = true) }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(isSaving = true, statusMessage = null) }
            when (val result = repo.telegram.testConnection(cfg)) {
                is AppResult.Success -> {
                    repo.configStore.save(cfg)
                    _ui.update { it.copy(isSaving = false, configured = true, statusMessage = "Connected. Configuration saved securely.", statusIsError = false) }
                    onDone()
                }
                is AppResult.Error -> _ui.update { it.copy(isSaving = false, statusMessage = result.message, statusIsError = true) }
            }
        }
    }

    fun saveWithoutTest() {
        val cfg = currentConfig()
        repo.configStore.save(cfg)
        _ui.update { it.copy(statusMessage = "Saved locally. Use Test Connection to verify access.", statusIsError = false, configured = cfg.isConfigured) }
    }

    fun clearConfig(onDone: () -> Unit) {
        repo.configStore.clear()
        _ui.update { SetupUiState(statusMessage = "Configuration cleared.", statusIsError = false) }
        onDone()
    }

    private fun currentConfig() = TelegramConfig(botToken = _ui.value.botToken, channelId = _ui.value.channelId)

    companion object {
        fun factory(repo: TeleDriveRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SetupViewModel(repo) as T
        }
    }
}
