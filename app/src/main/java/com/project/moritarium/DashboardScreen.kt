package com.project.moritarium

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.rememberAsyncImagePainter
import com.canhub.cropper.*
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.abs

suspend fun uploadAvatarToSupabase(context: Context, imageUri: Uri, authId: String, username: String): String {
    val bytes = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(imageUri) ?: throw Exception("Gagal membaca gambar")
        val originalBitmap = BitmapFactory.decodeStream(inputStream)
        inputStream.close()
        val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 400, 400, true)
        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 82, outputStream)
        outputStream.toByteArray()
    }
    val filePath = "$authId/avatar_${System.currentTimeMillis()}.jpg"
    val bucket = SupabaseManager.client.storage.from("avatars")
    bucket.upload(filePath, bytes) { upsert = true }
    val publicUrl = bucket.publicUrl(filePath)
    SupabaseManager.client.from("users").update({ set("avatar_url", publicUrl) }) { filter { eq("username", username) } }
    return publicUrl
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    username: String,
    authId: String,
    totalTrees: Int,
    avatarUrl: String?,
    profileImageUri: Uri?,
    dailyLimitMinutes: Int,
    onAvatarUploaded: (String) -> Unit,
    onProfileImageChange: (Uri) -> Unit,
    onProfileClick: () -> Unit,
    onStreakClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var hasPermission by remember { mutableStateOf(checkUsageStatsPermission(context)) }
    var todayScreenTime by remember { mutableStateOf(0L) }
    var yesterdayScreenTime by remember { mutableStateOf(0L) }
    var weeklyData by remember { mutableStateOf<List<DailyUsage>>(emptyList()) }
    var topApps by remember { mutableStateOf<List<TopAppInfo>>(emptyList()) }
    var weekOffset by remember { mutableStateOf(0) }
    var isExpandedApps by remember { mutableStateOf(false) }
    var selectedDayUsage by remember { mutableStateOf<DailyUsage?>(null) }
    var selectedDayApps by remember { mutableStateOf<List<TopAppInfo>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    val cropImageLauncher = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) {
            result.uriContent?.let { croppedUri ->
                try { context.contentResolver.takePersistableUriPermission(croppedUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                onProfileImageChange(croppedUri)
                isUploadingAvatar = true
                coroutineScope.launch {
                    try {
                        val publicUrl = uploadAvatarToSupabase(context, croppedUri, authId, username)
                        onAvatarUploaded(publicUrl)
                        Toast.makeText(context, if (isEnglish) "Profile photo saved!" else "Foto profil tersimpan di cloud!", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Gagal upload: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    } finally { isUploadingAvatar = false }
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            cropImageLauncher.launch(CropImageContractOptions(uri, CropImageOptions(aspectRatioX = 1, aspectRatioY = 1, cropShape = CropImageView.CropShape.OVAL)))
        }
    }
    fun loadData() {
        coroutineScope.launch {
            hasPermission = checkUsageStatsPermission(context)
            if (!hasPermission) return@launch
            val (today, yesterday, weekly, apps) = withContext(Dispatchers.IO) {
                listOf(
                    getScreenTimeForDay(context, 0),
                    getScreenTimeForDay(context, -1),
                    getWeeklyUsage(context, weekOffset),
                    getTopApps(context, 0)
                )
            }
            todayScreenTime = today as Long
            yesterdayScreenTime = yesterday as Long
            weeklyData = weekly as List<DailyUsage>
            topApps = apps as List<TopAppInfo>
        }
    }

    LaunchedEffect(weekOffset, hasPermission, dailyLimitMinutes) { loadData() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) loadData() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bgColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "bg")
    val cardColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "card")
    val outlineColor by animateColorAsState(if (isDarkTheme) Color14 else ColorLightGray, label = "outline")
    val textDark by animateColorAsState(if (isDarkTheme) Color.White else ColorDarkGray, label = "text")
    val chartInactive by animateColorAsState(if (isDarkTheme) Color(0xFF8FA3C0) else ColorBlueLight, label = "chart")
    val trackColor by animateColorAsState(if (isDarkTheme) Color(0xFF34495E).copy(alpha = 0.5f) else ColorLightGray.copy(alpha = 0.5f), label = "track")
    val textGray by animateColorAsState(if (isDarkTheme) Color(0xFFB0BEC5) else ColorGray, label = "textGray")
    val trendIsGood = (todayScreenTime - yesterdayScreenTime) <= 0
    val trendPercent = if (yesterdayScreenTime == 0L) 100 else ((abs(todayScreenTime - yesterdayScreenTime).toFloat() / yesterdayScreenTime) * 100).toInt()
    val displayedAvatarModel: Any? = avatarUrl ?: profileImageUri

    if (selectedDayUsage != null) {
        AlertDialog(
            onDismissRequest = { selectedDayUsage = null },
            title = { Text("Usage Details", color = textDark) },
            text = {
                Column {
                    Text("Screen Time: ${formatMillis(selectedDayUsage?.durationMillis ?: 0L)}", color = textDark, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    if (isLoadingApps) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).size(24.dp), color = BrandColor)
                    else selectedDayApps.take(3).forEach { app ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            if (app.iconBitmap != null) Image(BitmapPainter(app.iconBitmap.asImageBitmap()), app.appName, modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)))
                            Spacer(Modifier.width(8.dp))
                            Text(app.appName, color = textDark, modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Text(formatMillis(app.timeInMillis), color = textGray, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedDayUsage = null }) { Text("Close") } }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(bgColor).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 80.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(ColorLightGray).combinedClickable(onClick = { onProfileClick() }, onLongClick = { photoPickerLauncher.launch(arrayOf("image/*")) }),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isUploadingAvatar -> CircularProgressIndicator(color = BrandColor, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    displayedAvatarModel != null -> Image(rememberAsyncImagePainter(displayedAvatarModel), "Profile", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else -> Text("👤", fontSize = 24.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, outlineColor, RoundedCornerShape(16.dp)).background(cardColor).clickable { onStreakClick() }.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Image(painterResource(R.drawable.ic_tree), "Tree", Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
                Text("$totalTrees", color = textDark, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }

        Spacer(Modifier.height(24.dp))

        Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, outlineColor), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Your Screen Time Today", color = textGray, fontSize = 12.sp)
                        Text(formatMillis(todayScreenTime), color = textDark, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.background(if (trendIsGood) Color(0xFFE8F5E9) else Color(0xFFFFEBEE), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Icon(if (trendIsGood) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, "Trend", tint = if (trendIsGood) TreeGreen else ColorAccentRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$trendPercent%", color = if (trendIsGood) TreeGreen else ColorAccentRed, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Spacer(Modifier.height(24.dp))

                @SuppressLint("UnusedBoxWithConstraintsScope")
                BoxWithConstraints(Modifier.fillMaxWidth().height(140.dp)) {
                    val stepHeight = this.maxHeight / 6
                    listOf("12h+", "10h", "8h", "6h", "4h", "2h", "0").forEachIndexed { index, label ->
                        Text(label, color = textGray, fontSize = 10.sp, modifier = Modifier.offset(y = (stepHeight * index) - 6.dp))
                    }
                    Box(Modifier.fillMaxSize().padding(start = 30.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                            for (i in 0..6) drawLine(ColorLightGray.copy(alpha = 0.3f), Offset(0f, i * (size.height / 6)), Offset(size.width, i * (size.height / 6)), 2f, pathEffect = dashPathEffect)
                        }
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                            weeklyData.forEach { data ->
                                BarOnlyItem((data.durationMillis.toFloat() / (12 * 60 * 60 * 1000f)).coerceIn(0f, 1f), isToday(data.date), chartInactive, trackColor) {
                                    selectedDayUsage = data
                                    isLoadingApps = true
                                    coroutineScope.launch {
                                        selectedDayApps = withContext(Dispatchers.IO) { getTopApps(context, data.dayOffset) }
                                        isLoadingApps = false
                                    }
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth().padding(start = 30.dp, top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    weeklyData.forEach { data -> Text(data.dayLetter, color = if (isToday(data.date)) BrandColor else textGray, fontSize = 12.sp) }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Row(Modifier.background(ColorAccentRed, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.KeyboardArrowLeft, "Prev", tint = Color.White, modifier = Modifier.size(24.dp).clickable { weekOffset-- })
                        Text(getWeekDateRange(weekOffset), color = Color.White, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Default.KeyboardArrowRight, "Next", tint = Color.White, modifier = Modifier.size(24.dp).clickable { if (weekOffset < 0) weekOffset++ })
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, outlineColor), modifier = Modifier.fillMaxWidth()) {
        Column {
                Box(Modifier.fillMaxWidth().background(BrandColor).padding(16.dp)) { Text("Most Used Apps", color = Color.White, fontWeight = FontWeight.Bold) }
                Column(Modifier.padding(16.dp)) {
                    (if (isExpandedApps) topApps else topApps.take(3)).forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (app.iconBitmap != null) Image(BitmapPainter(app.iconBitmap.asImageBitmap()), app.appName, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
                                Spacer(Modifier.width(16.dp))
                                Text(app.appName, color = textDark, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            }
                            Text(formatMillis(app.timeInMillis), color = textGray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ColorLightGray.copy(alpha = 0.5f)))
                    Row(Modifier.fillMaxWidth().clickable { isExpandedApps = !isExpandedApps }.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
                        Text(if (isExpandedApps) "Tampilkan Lebih Sedikit" else "Lihat Semua Aplikasi", color = textGray, fontSize = 14.sp)
                        Icon(Icons.Default.KeyboardArrowDown, "Expand", tint = textGray, modifier = Modifier.rotate(if (isExpandedApps) 180f else 0f))
                    }
                }
            }
        }
        if (!hasPermission) Button({ requestUsagePermission(context) }, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Beri Izin Akses Data") }
    }
}

@Composable
fun BarOnlyItem(heightPercent: Float, isActive: Boolean, inactiveColor: Color, trackColor: Color, onClick: () -> Unit) {
    val animatedHeight by animateFloatAsState(targetValue = heightPercent, animationSpec = tween(800), label = "bar")
    Box(Modifier.width(24.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(trackColor), contentAlignment = Alignment.BottomCenter) {
        if (heightPercent > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(animatedHeight.coerceAtLeast(0.01f)).background(if (isActive) BrandColor else inactiveColor, RoundedCornerShape(8.dp)).clickable { onClick() })
    }
}