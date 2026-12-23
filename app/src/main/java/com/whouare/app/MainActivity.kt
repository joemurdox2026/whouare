package com.whouare.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whouare.app.ml.CaptureMode
import com.whouare.app.ml.GeminiVisionClient
import com.whouare.app.ml.SecureKeyStore
import com.whouare.app.ui.screens.CameraScanScreen
import com.whouare.app.ui.screens.HomeScreen
import com.whouare.app.ui.theme.AccentCyan
import com.whouare.app.ui.theme.AccentEmerald
import com.whouare.app.ui.theme.BgDark
import com.whouare.app.ui.theme.SurfaceDark
import com.whouare.app.ui.theme.TextPrimary
import com.whouare.app.ui.theme.TextSecondary
import com.whouare.app.ui.theme.WhoUAreTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WhoUAreTheme {
                var selectedMode by remember { mutableStateOf<CaptureMode?>(null) }
                var geminiApiKey by remember { mutableStateOf(SecureKeyStore.loadApiKey(this)) }
                var geminiModel by remember { mutableStateOf(SecureKeyStore.loadModel(this)) }
                var showSettingsDialog by remember { mutableStateOf(false) }

                val currentMode = selectedMode
                if (currentMode == null) {
                    HomeScreen(
                        hasApiKey = geminiApiKey.isNotBlank(),
                        onSelectMode = { mode -> selectedMode = mode },
                        onOpenSettings = { showSettingsDialog = true }
                    )
                } else {
                    CameraScanScreen(
                        initialMode = currentMode,
                        geminiApiKey = geminiApiKey,
                        geminiModel = geminiModel,
                        onOpenSettings = { showSettingsDialog = true },
                        onBackToHome = { selectedMode = null }
                    )
                }

                if (showSettingsDialog) {
                    var keyDraft by remember(showSettingsDialog) { mutableStateOf(geminiApiKey) }
                    var modelDraft by remember(showSettingsDialog) { mutableStateOf(geminiModel) }

                    AlertDialog(
                        onDismissRequest = { showSettingsDialog = false },
                        containerColor = SurfaceDark,
                        titleContentColor = TextPrimary,
                        textContentColor = TextSecondary,
                        title = {
                            Text("AI Vision Settings", fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Enter your Gemini API Key from Google AI Studio to power Ask Me, Product Lens, Code & SQL debugging, Building recognition, and QR phishing audit.",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = keyDraft,
                                    onValueChange = { keyDraft = it },
                                    label = { Text("Gemini API Key") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = modelDraft,
                                    onValueChange = { modelDraft = it },
                                    label = { Text("Gemini Model") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Privacy: API Key is encrypted with Android Keystore (AES-256-GCM) on this device. Face photos are NEVER sent to the cloud.",
                                    fontSize = 11.sp,
                                    color = AccentEmerald,
                                    lineHeight = 15.sp
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val trimmedKey = keyDraft.trim()
                                    val trimmedModel = modelDraft.trim().ifBlank { GeminiVisionClient.DEFAULT_MODEL }
                                    geminiApiKey = trimmedKey
                                    geminiModel = trimmedModel
                                    SecureKeyStore.saveApiKey(this@MainActivity, trimmedKey)
                                    SecureKeyStore.saveModel(this@MainActivity, trimmedModel)
                                    showSettingsDialog = false
                                    Toast.makeText(
                                        this@MainActivity,
                                        if (trimmedKey.isNotBlank()) "AI Vision enabled (key encrypted)" else "AI Vision disabled",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentCyan,
                                    contentColor = BgDark
                                )
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showSettingsDialog = false }) {
                                Text("Cancel", color = TextSecondary)
                            }
                        }
                    )
                }
            }
        }
    }
}
