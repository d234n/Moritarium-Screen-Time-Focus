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
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource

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
    val bgMain = if (isDarkTheme) BgDark else BgLight
    val outlineColor = if (isDarkTheme) Color14 else ColorLightGray
    val gradientBrush = Brush.verticalGradient(
        colors = if (isDarkTheme) listOf(BrandColor, Color13, BgDark)
        else listOf(BrandColor, ColorBlueLight, BgLight),
        startY = 0f,
        endY = 1350f
    )
    val headingColor = if (isDarkTheme) Color.White else ColorDarkGray
    val subtitleColor = ColorGray
    val lockDrawable = when {
        showActivateDialog -> R.drawable.lock_closed
        showDeactivateDialog -> R.drawable.lock_open
        isStrictModeActive -> R.drawable.lock_closed
        else -> R.drawable.lock_open
    }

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
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Strict Mode", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.weight(0.35f))
            Image(painterResource(id = lockDrawable), "Lock", modifier = Modifier.size(165.dp))
            Spacer(Modifier.weight(0.25f))

            when {
                showActivateDialog -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = bgMain),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, outlineColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (isEnglish) "Ready to lock?" else "Siap mengunci?", color = headingColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.height(20.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { showActivateDialog = false; updateStrictModeInCloud(true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.3f).height(48.dp)
                                ) { Text(if (isEnglish) "Yes, activate it" else "Ya, aktifkan", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                                OutlinedButton(
                                    onClick = { showActivateDialog = false },
                                    border = BorderStroke(1.dp, outlineColor),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (isEnglish) "No" else "Tidak", color = subtitleColor, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                            }
                        }
                    }
                }
                showDeactivateDialog -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = bgMain),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, outlineColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (isEnglish) "Turn off Strict\nMode?" else "Matikan Strict\nMode?", color = headingColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(20.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedButton(
                                    onClick = { showDeactivateDialog = false; updateStrictModeInCloud(false) },
                                    border = BorderStroke(1.dp, outlineColor),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.3f).height(48.dp)
                                ) { Text(if (isEnglish) "Yes, turn off" else "Ya, matikan", color = subtitleColor, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                                Button(
                                    onClick = { showDeactivateDialog = false },
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (isEnglish) "No" else "Tidak", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                            }
                        }
                    }
                }
                isStrictModeActive -> {
                    Text("Active", color = headingColor, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.weight(0.55f))
                    OutlinedButton(
                        onClick = { showDeactivateDialog = true },
                        enabled = !isUpdating,
                        border = BorderStroke(1.dp, outlineColor),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = bgMain),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Deactivate", color = subtitleColor, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                }
                else -> {
                    Text(if (isEnglish) "Make room for what\nmatters" else "Beri ruang untuk\nhal penting", color = headingColor, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 34.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(if (isEnglish) "Keep distractions away and give your\nattention to what matters most." else "Jauhkan gangguan dan berikan perhatianmu\npada hal yang paling utama.", color = subtitleColor, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.weight(0.45f))
                    Button(
                        onClick = { showActivateDialog = true },
                        enabled = !isUpdating,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Activate Lock", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}