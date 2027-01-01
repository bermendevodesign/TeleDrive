package com.bermendevodesign.teledrive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import com.bermendevodesign.teledrive.ui.navigation.TeleDriveApp
import com.bermendevodesign.teledrive.ui.theme.TeleDriveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as TeleDriveApplication
        setContent {
            TeleDriveTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TeleDriveApp(repository = app.repository)
                }
            }
        }
    }
}
