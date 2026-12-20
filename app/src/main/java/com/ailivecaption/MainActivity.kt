
package com.ailivecaption

import android.os.Bundle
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
            LiveCaptionApp()
        }
    }
}

@Composable
fun LiveCaptionApp() {
    var isRunning by remember {
        mutableStateOf(false)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF10131B)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(35.dp))

            Text(
                text = "AI LIVE CAPTION",
                color = Color.White,
                fontSize = 27.sp
            )

            Text(
                text = "Multilingual AI Translator",
                color = Color.LightGray,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(45.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF202737)
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    Text(
                        text = "LIVE SUBTITLE",
                        color = Color(0xFF62D9B5),
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = if (isRunning)
                            "Menunggu audio video..."
                        else
                            "Subtitle akan muncul di sini",
                        color = Color.White,
                        fontSize = 19.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Terjemahan Bahasa Indonesia",
                        color = Color.LightGray,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(35.dp))

            Button(
                onClick = {
                    isRunning = !isRunning
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(55.dp),
                shape = RoundedCornerShape(15.dp)
            ) {
                Text(
                    text = if (isRunning)
                        "BERHENTI"
                    else
                        "MULAI LIVE CAPTION"
                )
            }

            Spacer(modifier = Modifier.height(25.dp))

            Text(
                text = "AI Engine: Whisper Local",
                color = Color.LightGray,
                fontSize = 13.sp
            )

            Text(
                text = "Translation: Offline AI",
                color = Color.LightGray,
                fontSize = 13.sp
            )
        }
    }
}
