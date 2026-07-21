package com.photoframe.phototrans

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import com.photoframe.phototrans.ui.theme.PhotoReceiverTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalTvMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        checkPermissions()
        startService(Intent(this, LocalSendService::class.java))

        setContent {
            PhotoReceiverTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape
                ) {
                    MainScreen(
                        onClose = { moveTaskToBack(true) },
                        onStop = {
                            stopService(Intent(this@MainActivity, LocalSendService::class.java))
                            finish()
                        }
                    )
                }
            }
        }
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            }
        }
    }
}

@Composable
fun MainScreen(onClose: () -> Unit, onStop: () -> Unit) {
    val ipAddress = LocalSendService.getIPAddress()
    Column(modifier = Modifier.padding(16.dp)) {
        Text(text = "PhotoReceiver（work with LocalSend v1/v2)", style = androidx.tv.material3.MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "Status: Waiting for photos...")
        Text(text = "IP Address: $ipAddress")
        Text(text = "Port: 53317")
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = "Photos will be automatically saved to:")
        Text(text = "USB Storage / photoReceiver", color = androidx.compose.ui.graphics.Color.Gray)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = "(If no USB is found, they are saved to Internal Storage / Pictures / photoReceiver)")
        
        Spacer(modifier = Modifier.height(24.dp))
        Row {
            Button(onClick = onClose) {
                Text(text = "Close Screen (Run in Background)")
            }
            Spacer(modifier = Modifier.width(16.dp))
            Button(onClick = onStop) {
                Text(text = "Stop App")
            }
        }
    }
}
