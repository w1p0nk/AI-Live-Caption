
package com.ailivecaption

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF101820))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "AI LIVE CAPTION",
                        color = Color.White,
                        fontSize = 25.sp
                    )

                    Spacer(Modifier.height(20.dp))

                    Text(
                        "Aktifkan izin agar subtitle dapat tampil di atas aplikasi lain.",
                        color = Color.LightGray
                    )

                    Spacer(Modifier.height(20.dp))

                    Button(onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    }) {
                        Text("AKTIFKAN IZIN OVERLAY")
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        "Setelah izin diberikan, kembali ke aplikasi.",
                        color = Color.Gray
                    )
                }
            }
        }
    }
}
