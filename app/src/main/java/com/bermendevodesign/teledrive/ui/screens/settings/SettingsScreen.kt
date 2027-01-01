package com.bermendevodesign.teledrive.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.bermendevodesign.teledrive.ui.screens.setup.SetupViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SetupViewModel,
    onBack: () -> Unit,
    onResetDone: () -> Unit,
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Telegram connection", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = state.botToken,
                onValueChange = viewModel::onTokenChange,
                label = { Text("Bot token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.channelId,
                onValueChange = viewModel::onChannelChange,
                label = { Text("Private channel ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.statusMessage != null) {
                val color = if (state.statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                Text(state.statusMessage!!, color = color)
            }

            OutlinedButton(onClick = viewModel::testConnection, modifier = Modifier.fillMaxWidth()) { Text("Test connection") }
            Button(onClick = viewModel::saveWithoutTest, modifier = Modifier.fillMaxWidth()) { Text("Save changes") }

            Spacer(Modifier.height(12.dp))
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("How to get credentials", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "• Create a private Telegram channel and add your bot as admin.\n" +
                            "• Bot token comes from @BotFather.\n" +
                            "• Channel ID is usually -100xxxxxxxxxx. Forward a channel message to @userinfobot / @getidsbot to confirm it.\n" +
                            "• Bot API limits: uploads up to ~50 MB and downloads up to ~20 MB per file. For larger files, swap BotApiTelegramClient for a TDLib/MTProto implementation behind TelegramStorageClient.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { viewModel.clearConfig(onResetDone) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Reset configuration / sign out") }
        }
    }
}
