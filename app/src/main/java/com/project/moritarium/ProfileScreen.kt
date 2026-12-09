package com.project.moritarium

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.canhub.cropper.*
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun ProfileScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    onThemeChange: (Boolean) -> Unit,
    onLanguageChange: (Boolean) -> Unit,
    avatarUrl: String?,
    profileImageUri: Uri?,
    userName: String,
    userHandle: String,
    authId: String,
    totalTrees: Int,
    onUpdateProfile: (String, String) -> Unit,
    onAvatarUploaded: (String) -> Unit,
    onProfileImageChange: (Uri) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showEditBio by remember { mutableStateOf(false) }
    var tempName by remember { mutableStateOf(userName) }
    var tempHandle by remember { mutableStateOf(userHandle.removePrefix("@")) }
    var editError by remember { mutableStateOf<String?>(null) }
    var isSavingBio by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    val bgColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "bg")
    val cardColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "card")
    val outlineColor by animateColorAsState(if (isDarkTheme) Color14 else ColorLightGray, label = "outline")
    val textDark by animateColorAsState(if (isDarkTheme) Color.White else ColorDarkGray, label = "text")
    val textGray by animateColorAsState(if (isDarkTheme) Color(0xFFB0BEC5) else ColorGray, label = "textGray")

    val displayedAvatarModel: Any? = avatarUrl ?: profileImageUri
    val currentUsername = userHandle.removePrefix("@").trim()

    val cropImageLauncher = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) result.uriContent?.let { croppedUri ->
            try { context.contentResolver.takePersistableUriPermission(croppedUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            onProfileImageChange(croppedUri)
            isUploadingAvatar = true
            coroutineScope.launch {
                try {
                    val publicUrl = uploadAvatarToSupabase(context, croppedUri, authId, currentUsername)
                    onAvatarUploaded(publicUrl)
                    Toast.makeText(context, if (isEnglish) "Profile photo saved!" else "Foto profil tersimpan di cloud!", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Gagal upload foto: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                } finally { isUploadingAvatar = false }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            cropImageLauncher.launch(CropImageContractOptions(uri, CropImageOptions(aspectRatioX = 1, aspectRatioY = 1, cropShape = CropImageView.CropShape.OVAL)))
        }
    }
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(if (isEnglish) "Settings" else "Pengaturan", color = textDark) },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth().clickable { onThemeChange(!isDarkTheme) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isEnglish) "Dark Theme" else "Tema Gelap", color = textDark); Spacer(Modifier.weight(1f)); Switch(isDarkTheme, { onThemeChange(it) })
                    }
                    Row(Modifier.fillMaxWidth().clickable { onLanguageChange(!isEnglish) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isEnglish) "English Language" else "Bahasa Inggris", color = textDark); Spacer(Modifier.weight(1f)); Switch(isEnglish, { onLanguageChange(it) })
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = ColorLightGray.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showSettings = false
                                showLicenses = true
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEnglish) "About & Open-Source Licenses" else "Tentang & Lisensi Pihak Ketiga",
                            color = BrandColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = { TextButton({ showSettings = false }) { Text("OK") } }
        )
    }
    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = {
                Text(
                    text = if (isEnglish) "About & Licenses" else "Tentang & Lisensi",
                    color = textDark,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Moritarium v0.1 (Beta)", color = BrandColor, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isEnglish) {
                            "Copyright © 2026 Group 3 — XI RPL 3, SMKN 5 Telkom Banda Aceh. All Rights Reserved."
                        } else {
                            "Hak Cipta © 2026 Kelompok 3 — XI RPL 3, SMKN 5 Telkom Banda Aceh. Seluruh hak cipta dilindungi."
                        },
                        color = textGray,
                        fontSize = 12.sp
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = ColorLightGray.copy(alpha = 0.4f))
                    Text(
                        text = if (isEnglish) "Third-Party Components:" else "Lisensi Komponen Pihak Ketiga:",
                        color = textDark,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    val licensesList = listOf(
                        "• Kotlin & Jetpack Compose (Apache 2.0)",
                        "• Material Design 3 & Icons (Apache 2.0)",
                        "• Supabase-kt SDK (MIT License)",
                        "• Ktor Client & Coil Compose (Apache 2.0)",
                        "• Android Image Cropper / CanHub (Apache 2.0)",
                        "• Nunito Font Family (SIL OFL 1.1)"
                    )
                    licensesList.forEach { item ->
                        Text(item, color = textGray, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text(if (isEnglish) "Close" else "Tutup", color = BrandColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
    if (showEditBio) {
        AlertDialog(
            onDismissRequest = { if (!isSavingBio) showEditBio = false },
            title = { Text("Edit Profil", color = textDark) },
            text = {
                Column {
                    OutlinedTextField(
                        value = tempName,
                        onValueChange = { tempName = it; editError = null },
                        label = { Text("Nama") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = tempHandle,
                        onValueChange = { input ->
                            if (input.length <= 30) {
                                tempHandle = input
                                editError = validateUsernameRules(input)
                            }
                        },
                        label = { Text("Username") },
                        isError = editError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (editError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(editError!!, color = ColorAccentRed, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSavingBio,
                    onClick = {
                        val cleanNewUsername = tempHandle.removePrefix("@").trim()
                        val validationErr = validateUsernameRules(cleanNewUsername)
                        if (tempName.isBlank()) { editError = "Nama tidak boleh kosong."; return@TextButton }
                        if (validationErr != null) { editError = validationErr; return@TextButton }
                        if (cleanNewUsername == currentUsername) {
                            onUpdateProfile(tempName.trim(), "@$cleanNewUsername")
                            showEditBio = false
                            return@TextButton
                        }
                        isSavingBio = true
                        coroutineScope.launch {
                            try {
                                val available = SupabaseManager.client.postgrest.rpc(
                                    function = "is_username_available",
                                    parameters = buildJsonObject { put("p_username", cleanNewUsername) }
                                ).decodeAs<Boolean>()
                                if (!available) editError = "Username tersebut telah ada yang punya."
                                else {
                                    onUpdateProfile(tempName.trim(), "@$cleanNewUsername")
                                    showEditBio = false
                                }
                            } catch (e: Exception) {
                                editError = "Gagal memeriksa username: ${e.localizedMessage}"
                            } finally { isSavingBio = false }
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(enabled = !isSavingBio, onClick = { showEditBio = false }) { Text("Batal") } }
        )
    }

    Column(Modifier.fillMaxSize().background(bgColor)) {
        Box(Modifier.fillMaxWidth().height(220.dp).background(BrandColor)) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 16.dp, start = 24.dp, end = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Image(painterResource(R.drawable.ic_back), "Back", Modifier.size(32.dp).clickable { onBackClick() })
                Image(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(32.dp).clickable { showSettings = true })
            }
        }
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Box(Modifier.size(100.dp).clip(CircleShape).background(ColorLightGray).clickable { photoPickerLauncher.launch(arrayOf("image/*")) }, contentAlignment = Alignment.Center) {
                when {
                    isUploadingAvatar -> CircularProgressIndicator(color = BrandColor)
                    displayedAvatarModel != null -> Image(rememberAsyncImagePainter(displayedAvatarModel), "Profile", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else -> Text("👤", fontSize = 48.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.clickable { tempName = userName; tempHandle = currentUsername; editError = null; showEditBio = true }, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(userName, color = textDark, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(userHandle, color = textGray, fontSize = 14.sp)
                }
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.Edit, "Edit", tint = BrandColor, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(24.dp))
            Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, outlineColor), elevation = CardDefaults.cardElevation(0.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_tree), "Tree", Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("$totalTrees pohon", color = textDark, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}