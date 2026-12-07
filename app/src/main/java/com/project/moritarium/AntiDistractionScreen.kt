package com.project.moritarium

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun AntiDistractionScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    username: String,
    isStrictModeActive: Boolean,
    onStrictModeChange: (Boolean) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var showActivateDialog by remember { mutableStateOf(false) }
    var showDeactivateDialog by remember { mutableStateOf(false) }
    var isUpdating by remember { mutableStateOf(false) }

    val gradientBrush = Brush.verticalGradient(
        if (isDarkTheme) listOf(Color(0xFF1A4BFF), Color(0xFF252A35), BgDark)
        else listOf(Color(0xFF1A4BFF), Color(0xFFB0C4FF), Color.White),
        0f, 1200f
    )
    val textColor = if (isDarkTheme) Color.White else Color(0xFF1E1E1E)
    val subtitleColor = if (isDarkTheme) Color(0xFFB0BEC5) else Color(0xFF757575)
    val buttonColor = Color(0xFF1A4BFF)

    fun updateStrictModeInCloud(newState: Boolean) {
        isUpdating = true
        onStrictModeChange(newState)
        coroutineScope.launch {
            try {
                SupabaseManager.client.from("users").update({
                    set("is_strict_mode", newState)
                    set("strict_mode_activated_at", if (newState) Instant.now().toString() else null)
                }) {
                    filter { eq("username", username) }
                }
            } catch (_: Exception) {
                onStrictModeChange(!newState)
            } finally {
                isUpdating = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(gradientBrush)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Strict Mode",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 16.dp)
            )
            Spacer(Modifier.weight(0.2f))
            Icon(
                if (isStrictModeActive) Icons.Default.Lock else Icons.Default.LockOpen,
                "Lock",
                tint = Color(0xFF1A4BFF),
                modifier = Modifier.size(140.dp)
            )
            Spacer(Modifier.weight(0.2f))
            Text(
                if (isStrictModeActive) "Active"
                else (if (isEnglish) "Make room for what\nmatters" else "Beri ruang untuk\nhal penting"),
                color = if (isStrictModeActive) textColor else Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            if (!isStrictModeActive) {
                Spacer(Modifier.height(12.dp))
                Text(
                    if (isEnglish) "Keep distractions away." else "Jauhkan gangguan.",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.weight(1f))
            if (isStrictModeActive) {
                OutlinedButton(
                    onClick = { showDeactivateDialog = true },
                    enabled = !isUpdating,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, subtitleColor)
                ) {
                    Text("Deactivate", color = subtitleColor, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { showActivateDialog = true },
                    enabled = !isUpdating,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Activate Lock", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (showActivateDialog) Dialog({ showActivateDialog = false }) {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(
                        "Ready to lock?",
                        color = ColorDarkGray,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                showActivateDialog = false
                                updateStrictModeInCloud(true)
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                        ) { Text("Ya", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { showActivateDialog = false },
                            modifier = Modifier.weight(1f)
                        ) { Text("Tidak", color = ColorDarkGray, fontSize = 12.sp) }
                    }
                }
            }
        }

        if (showDeactivateDialog) Dialog({ showDeactivateDialog = false }) {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(24.dp)) {
                    Text(
                        "Turn off?",
                        color = ColorDarkGray,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                showDeactivateDialog = false
                                updateStrictModeInCloud(false)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Ya", color = ColorDarkGray, fontSize = 12.sp) }
                        Button(
                            onClick = { showDeactivateDialog = false },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = buttonColor)
                        ) { Text("Tidak", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}