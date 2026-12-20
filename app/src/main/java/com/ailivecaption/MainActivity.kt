package com.ailivecaption

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    private val projectionRequest = 1001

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
                        fontSize = 26.sp
                    )

                    Spacer(Modifier.height(24.dp))

                    Button(onClick = {
                        if (!Settings.canDrawOverlays(this@MainActivity)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                            startActivity(intent)
                        } else {
                            val manager = getSystemService(
                                MEDIA_PROJECTION_SERVICE
                            ) as MediaProjectionManager

                            startActivityForResult(
                                manager.createScreenCaptureIntent(),
                                projectionRequest
                            )
                        }
                    }) {
                        Text("MULAI OVERLAY")
                    }

                    Spacer(Modifier.height(12.dp))

                    Button(onClick = {
                        stopService(
                            Intent(
                                this@MainActivity,
                                CaptionOverlayService::class.java
                            )
                        )
                    }) {
                        Text("HENTIKAN OVERLAY")
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        "Izinkan penangkapan audio internal jika diminta.",
                        color = Color.LightGray
                    )
                }
            }
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == projectionRequest &&
            resultCode == RESULT_OK &&
            data != null
        ) {
            val serviceIntent = Intent(
                this,
                CaptionOverlayService::class.java
            ).apply {
                putExtra("resultCode", resultCode)
                putExtra("projectionData", data)
            }

            startForegroundService(serviceIntent)
        }
    }
}
