package com.bermendevodesign.teledrive.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bermendevodesign.teledrive.data.security.SecureConfigStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(viewModel: SetupViewModel, onConfigured: () -> Unit) {
    val state by viewModel.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Connect TeleDrive") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Cloud, contentDescription = null)
                    Text("Your private Telegram channel as cloud storage", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "1) Create a private Telegram channel.\n" +
                            "2) Create a bot with @BotFather and copy its token.\n" +
                            "3) Add the bot to your channel as an admin (post messages permission).\n" +
                            "4) Find the channel ID (usually -100xxxxxxxxxx). Paste both below.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            OutlinedTextField(
                value = state.botToken,
                onValueChange = viewModel::onTokenChange,
                label = { Text("Bot token") },
                placeholder = { Text(SecureConfigStore.EXAMPLE_BOT_TOKEN) },
                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.channelId,
                onValueChange = viewModel::onChannelChange,
                label = { Text("Private channel ID") },
                placeholder = { Text(SecureConfigStore.EXAMPLE_CHANNEL_ID) },
                leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null) },
                singleLine = true,
                supportingText = { Text("Example: -1001234567890 (include -100 prefix).") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.statusMessage != null) {
                val color = if (state.statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                Text(state.statusMessage!!, color = color, style = MaterialTheme.typography.bodyMedium)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = viewModel::testConnection,
                    enabled = !state.isTesting && !state.isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isTesting) CircularProgressIndicator(strokeWidth = 2.dp) else Text("Test connection")
                }
                Button(
                    onClick = { viewModel.saveAndContinue(onConfigured) },
                    enabled = !state.isTesting && !state.isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isSaving) CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Save & continue")
                    }
                }
            }

            OutlinedButton(onClick = viewModel::saveWithoutTest, modifier = Modifier.fillMaxWidth()) {
                Text("Save without test")
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "Credentials are stored locally in Android EncryptedSharedPreferences (Keystore-backed). " +
                    "This app never hardcodes your token and does not upload it anywhere except Telegram's Bot API.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
