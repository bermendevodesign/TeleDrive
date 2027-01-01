package com.bermendevodesign.teledrive.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.bermendevodesign.teledrive.domain.model.TelegramConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stores Telegram credentials in EncryptedSharedPreferences backed by Android Keystore.
 * Never hardcode real tokens or channel IDs in source.
 */
class SecureConfigStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "teledrive_secure_config",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private val _configFlow = MutableStateFlow(read())
    val configFlow: StateFlow<TelegramConfig> = _configFlow.asStateFlow()

    fun read(): TelegramConfig = TelegramConfig(
        botToken = prefs.getString(KEY_BOT_TOKEN, "") ?: "",
        channelId = prefs.getString(KEY_CHANNEL_ID, "") ?: "",
    )

    fun save(config: TelegramConfig) {
        prefs.edit()
            .putString(KEY_BOT_TOKEN, config.botToken.trim())
            .putString(KEY_CHANNEL_ID, config.channelId.trim())
            .apply()
        _configFlow.value = read()
    }

    fun clear() {
        prefs.edit().clear().apply()
        _configFlow.value = TelegramConfig()
    }

    companion object {
        private const val KEY_BOT_TOKEN = "bot_token"
        private const val KEY_CHANNEL_ID = "channel_id"

        // Placeholder examples only. Real values are entered by the user at runtime.
        const val EXAMPLE_CHANNEL_ID = "-1001234567890"
        const val EXAMPLE_BOT_TOKEN = "123456789:AAExampleTokenFromBotFather"
    }
}
