package com.project.moritarium

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val coroutineScope = rememberCoroutineScope()
    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgLight)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Moritarium",
            color = BrandColor,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (isRegisterMode) {
                "Buat akun baru untuk mulai menanam kebiasaan baik"
            } else {
                "Masuk untuk menyinkronkan hutan & Shield kamu"
            },
            color = ColorGray,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it.trim(); errorMessage = null },
            label = { Text("Email") },
            leadingIcon = { Icon(Icons.Default.Email, contentDescription = "Email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMessage = null },
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = "Password") },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Toggle Password"
                    )
                }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMessage != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = errorMessage!!,
                color = ColorAccentRed,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = {
                if (email.isBlank() || password.length < 6) {
                    errorMessage = "Masukkan email valid dan password minimal 6 karakter."
                    return@Button
                }
                isLoading = true
                errorMessage = null
                coroutineScope.launch {
                    try {
                        if (isRegisterMode) {
                            SupabaseManager.client.auth.signUpWith(Email) {
                                this.email = email
                                this.password = password
                            }
                            if (SupabaseManager.client.auth.currentSessionOrNull() == null) {
                                errorMessage = "Pendaftaran berhasil! Cek inbox email kamu untuk verifikasi, lalu silakan Masuk."
                                isRegisterMode = false
                            } else {
                                onAuthSuccess()
                            }
                        } else {
                            SupabaseManager.client.auth.signInWith(Email) {
                                this.email = email
                                this.password = password
                            }
                            onAuthSuccess()
                        }
                    } catch (e: Exception) {
                        errorMessage = "Gagal masuk: ${e.localizedMessage ?: "Periksa kembali email/password kamu."}"
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Text(if (isRegisterMode) "Daftar Sekarang" else "Masuk", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = ColorLightGray)
            Text("  atau  ", color = ColorGray, fontSize = 12.sp)
            HorizontalDivider(modifier = Modifier.weight(1f), color = ColorLightGray)
        }

        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                isLoading = true
                errorMessage = null
                coroutineScope.launch {
                    try {
                        SupabaseManager.client.auth.signInWith(Google)
                    } catch (e: Exception) {
                        errorMessage = "Gagal membuka Login Google: ${e.localizedMessage}"
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            border = BorderStroke(1.dp, ColorLightGray),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Lanjutkan dengan Google", color = ColorDarkGray, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(Modifier.height(24.dp))

        Row(horizontalArrangement = Arrangement.Center) {
            Text(
                text = if (isRegisterMode) "Sudah punya akun? " else "Belum punya akun? ",
                color = ColorGray,
                fontSize = 14.sp
            )
            Text(
                text = if (isRegisterMode) "Masuk" else "Daftar",
                color = BrandColor,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.clickable {
                    isRegisterMode = !isRegisterMode
                    errorMessage = null
                }
            )
        }
    }
}

fun validateUsernameRules(username: String): String? {
    if (username.length < 3) return "Username minimal 3 karakter."
    if (username.length > 30) return "Username maksimal 30 karakter."
    if (username.any { it.isUpperCase() }) return "Username tidak boleh menggunakan huruf kapital."
    if (username.contains(" ")) return "Username tidak boleh mengandung spasi."
    if (!username.matches(Regex("^[a-z0-9._]+$"))) {
        return "Hanya boleh huruf kecil, angka, titik (.), dan underscore (_)."
    }
    if (username.startsWith(".") || username.endsWith(".")) {
        return "Username tidak boleh diawali atau diakhiri dengan titik (.)."
    }
    if (username.contains("..")) {
        return "Titik (.) tidak boleh digunakan secara berurutan (..)."
    }
    return null
}

@Composable
fun UsernameSetupScreen(onProfileCreated: (UserProfile) -> Unit) {
    val coroutineScope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgLight)
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Lengkapi Profilmu",
            color = ColorDarkGray,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Buat username unik sebagai identitas akun Moritarium kamu.",
            color = ColorGray,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(28.dp))

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it; errorMessage = null },
            label = { Text("Nama Tampilan") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = "Nama") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { input ->
                if (input.length <= 30) {
                    username = input
                    errorMessage = validateUsernameRules(input)
                }
            },
            label = { Text("Username") },
            leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = "Username") },
            supportingText = {
                Text("3-30 karakter: huruf kecil, angka, titik (.), atau underscore (_).")
            },
            isError = errorMessage != null,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMessage != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorMessage!!,
                color = ColorAccentRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                val formatError = validateUsernameRules(username)
                if (displayName.isBlank()) {
                    errorMessage = "Nama tampilan tidak boleh kosong."
                    return@Button
                }
                if (formatError != null) {
                    errorMessage = formatError
                    return@Button
                }

                isSaving = true
                errorMessage = null
                coroutineScope.launch {
                    try {
                        val isAvailable = SupabaseManager.client.postgrest.rpc(
                            function = "is_username_available",
                            parameters = buildJsonObject { put("p_username", username) }
                        ).decodeAs<Boolean>()

                        if (!isAvailable) {
                            errorMessage = "Username tersebut telah ada yang punya. Silakan pilih username lain."
                            isSaving = false
                            return@launch
                        }

                        val currentUser = SupabaseManager.client.auth.currentUserOrNull()
                            ?: throw Exception("Sesi login tidak ditemukan.")

                        val newProfile = UserProfile(
                            username = username,
                            authId = currentUser.id,
                            displayName = displayName.trim(),
                            email = currentUser.email ?: ""
                        )

                        SupabaseManager.client.from("users").insert(newProfile)
                        onProfileCreated(newProfile)
                    } catch (e: Exception) {
                        val msg = e.message ?: ""
                        errorMessage = if (msg.contains("23505") || msg.contains("duplicate", ignoreCase = true)) {
                            "Username tersebut telah ada yang punya."
                        } else {
                            "Gagal menyimpan profil: ${e.localizedMessage}"
                        }
                    } finally {
                        isSaving = false
                    }
                }
            },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isSaving) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                Text("Simpan & Lanjutkan", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}