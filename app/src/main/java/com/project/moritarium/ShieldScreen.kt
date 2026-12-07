package com.project.moritarium

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class ShieldedApp(
    val shieldId: Long? = null,
    val appName: String,
    val packageName: String,
    val iconBitmap: Bitmap?,
    var limitMinutes: Int = 90,
    var usedMinutes: Int = 0
) {
    val remainingPercentage: Int
        get() = if (limitMinutes > 0) {
            (((limitMinutes - usedMinutes).toFloat() / limitMinutes.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
        } else 0

    fun isLockedByStrictMode(isStrictModeActive: Boolean): Boolean {
        return isStrictModeActive && limitMinutes > 0 && usedMinutes >= (limitMinutes * 0.5f)
    }
}

fun syncShieldCacheToPrefs(context: Context, list: List<ShieldedApp>) {
    val prefs = context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
    val serialized = list.joinToString(";;") { "${it.packageName}|${it.appName}|${it.limitMinutes}" }
    prefs.edit().putString("cached_shields_raw", serialized).apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    username: String,
    isStrictModeActive: Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var activeShields by remember { mutableStateOf<List<ShieldedApp>>(emptyList()) }
    var isLoadingShields by remember { mutableStateOf(true) }
    var showAppSelector by remember { mutableStateOf(false) }
    var allApps by remember { mutableStateOf<List<TopAppInfo>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var editingShield by remember { mutableStateOf<ShieldedApp?>(null) }
    var editLimitText by remember { mutableStateOf("") }

    var hasOverlayPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        )
    }

    // Perbarui status izin otomatis saat pengguna kembali dari layar Pengaturan HP
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.canDrawOverlays(context)
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bgColor = if (isDarkTheme) BgDark else BgLight
    val cardColor = if (isDarkTheme) Color(0xFF252A35) else Color.White
    val textDark = if (isDarkTheme) Color.White else ColorDarkGray
    val textGray = ColorGray

    // Muat daftar aplikasi terpasang & data Shield dari Supabase
    LaunchedEffect(username) {
        isLoadingShields = true
        val installed = withContext(Dispatchers.IO) { getAllInstalledApps(context) }
        allApps = installed

        val todayUsages = withContext(Dispatchers.IO) {
            if (checkUsageStatsPermission(context)) getTopApps(context, 0) else emptyList()
        }
        val usageMap = todayUsages.associate { it.packageName to (it.timeInMillis / 60000L).toInt() }
        val iconMap = installed.associate { it.packageName to it.iconBitmap }

        try {
            val savedRecords = SupabaseManager.client.from("shields")
                .select {
                    filter {
                        eq("username", username)
                        eq("is_active", true)
                    }
                }
                .decodeList<ShieldRecord>()

            val loadedList = savedRecords.map { rec ->
                ShieldedApp(
                    shieldId = rec.shieldId,
                    appName = rec.appName,
                    packageName = rec.packageName,
                    iconBitmap = iconMap[rec.packageName],
                    limitMinutes = rec.dailyLimitMinutes,
                    usedMinutes = usageMap[rec.packageName] ?: 0
                )
            }
            activeShields = loadedList
            syncShieldCacheToPrefs(context, loadedList)
        } catch (_: Exception) {
        } finally {
            isLoadingShields = false
        }
    }

    val filteredApps = allApps.filter { it.appName.contains(searchQuery, ignoreCase = true) }

    if (editingShield != null) {
        AlertDialog(
            onDismissRequest = { editingShield = null },
            title = { Text(if (isEnglish) "Set Timer" else "Atur Timer", color = textDark) },
            text = {
                Column {
                    Text("${editingShield?.appName}", color = textGray)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editLimitText,
                        onValueChange = { editLimitText = it },
                        label = { Text(if (isEnglish) "Limit (Minutes)" else "Batas (Menit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        val target = editingShield
                        editingShield = null
                        if (target != null) {
                            val updatedList = activeShields.filterNot { it.packageName == target.packageName }
                            activeShields = updatedList
                            syncShieldCacheToPrefs(context, updatedList)
                            coroutineScope.launch {
                                try {
                                    SupabaseManager.client.from("shields").delete {
                                        filter {
                                            eq("username", username)
                                            eq("package_name", target.packageName)
                                        }
                                    }
                                } catch (_: Exception) { }
                            }
                        }
                    }) { Text("Hapus", color = ColorAccentRed) }

                    Row {
                        TextButton(onClick = { editingShield = null }) { Text("Batal", color = textGray) }
                        TextButton(onClick = {
                            val newLimit = (editLimitText.toIntOrNull() ?: 90).coerceAtLeast(1)
                            val target = editingShield
                            editingShield = null
                            if (target != null) {
                                val updatedList = activeShields.map {
                                    if (it.packageName == target.packageName) it.copy(limitMinutes = newLimit) else it
                                }
                                activeShields = updatedList
                                syncShieldCacheToPrefs(context, updatedList)
                                coroutineScope.launch {
                                    try {
                                        SupabaseManager.client.from("shields").update({
                                            set("daily_limit_minutes", newLimit)
                                        }) {
                                            filter {
                                                eq("username", username)
                                                eq("package_name", target.packageName)
                                            }
                                        }
                                    } catch (_: Exception) { }
                                }
                            }
                        }) { Text("Simpan", color = BrandColor) }
                    }
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(bgColor).statusBarsPadding().padding(16.dp)) {
        Text(
            "Shield",
            color = textDark,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        // Kartu peringatan jika izin "Tampilkan di atas aplikasi lain" belum aktif
        if (!hasOverlayPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Spacer(Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = ColorAccentRed.copy(alpha = 0.12f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Permission Warning",
                        tint = ColorAccentRed,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isEnglish) "Overlay Permission Required" else "Izin Tampil di Atas Aplikasi Belum Aktif",
                            color = ColorAccentRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isEnglish) {
                                "Tap here to allow Moritarium to block apps automatically when time runs out."
                            } else {
                                "Ketuk di sini agar Moritarium bisa menutup aplikasi otomatis saat batas waktu habis."
                            },
                            color = textDark,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = cardColor),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column {
                Box(Modifier.fillMaxWidth().background(BrandColor).padding(16.dp)) {
                    Text("Active Shields", color = Color.White, fontWeight = FontWeight.Bold)
                }
                when {
                    isLoadingShields -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BrandColor)
                        }
                    }
                    activeShields.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (isEnglish) "No apps shielded." else "Belum ada aplikasi.", color = textGray)
                        }
                    }
                    else -> {
                        LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
                            items(activeShields) { shield ->
                                val isLocked = shield.isLockedByStrictMode(isStrictModeActive)
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (shield.iconBitmap != null) {
                                        Image(
                                            BitmapPainter(shield.iconBitmap.asImageBitmap()),
                                            shield.appName,
                                            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(shield.appName, color = textDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${shield.limitMinutes}m limit • ${shield.usedMinutes}m used", color = textGray, fontSize = 11.sp)
                                    }
                                    Text("${shield.remainingPercentage}%", color = textDark, fontWeight = FontWeight.Bold)
                                    IconButton(onClick = {
                                        if (isLocked) {
                                            Toast.makeText(
                                                context,
                                                "Terkunci oleh Strict Mode (pemakaian sudah ≥ 50%)",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            editingShield = shield
                                            editLimitText = shield.limitMinutes.toString()
                                        }
                                    }) {
                                        Icon(
                                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.Edit,
                                            contentDescription = "Edit",
                                            tint = if (isLocked) ColorAccentRed else textGray
                                        )
                                    }
                                }
                                HorizontalDivider(color = ColorLightGray.copy(alpha = 0.3f))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { showAppSelector = true },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
            shape = RoundedCornerShape(12.dp)
        ) { Text("Add Shield", fontWeight = FontWeight.Bold) }
    }

    if (showAppSelector) {
        ModalBottomSheet(
            onDismissRequest = { showAppSelector = false },
            containerColor = if (isDarkTheme) Color(0xFF1E2128) else Color.White
        ) {
            Column(Modifier.padding(16.dp).fillMaxHeight(0.9f)) {
                Text("Select An App", color = textDark, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search", color = textGray) },
                    leadingIcon = { Icon(Icons.Default.Search, "Search", tint = textGray) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                )
                Spacer(Modifier.height(16.dp))
                LazyColumn {
                    items(filteredApps) { app ->
                        val isAlreadyShielded = activeShields.any { it.packageName == app.packageName }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isAlreadyShielded) {
                                    showAppSelector = false
                                    coroutineScope.launch {
                                        val todayUsed = withContext(Dispatchers.IO) {
                                            if (checkUsageStatsPermission(context)) {
                                                getTopApps(context, 0).find { it.packageName == app.packageName }?.let {
                                                    (it.timeInMillis / 60000L).toInt()
                                                } ?: 0
                                            } else 0
                                        }
                                        val newApp = ShieldedApp(
                                            appName = app.appName,
                                            packageName = app.packageName,
                                            iconBitmap = app.iconBitmap,
                                            limitMinutes = 90,
                                            usedMinutes = todayUsed
                                        )
                                        val updatedList = activeShields + newApp
                                        activeShields = updatedList
                                        syncShieldCacheToPrefs(context, updatedList)
                                        try {
                                            SupabaseManager.client.from("shields").insert(
                                                ShieldRecord(
                                                    username = username,
                                                    packageName = app.packageName,
                                                    appName = app.appName,
                                                    dailyLimitMinutes = 90
                                                )
                                            )
                                        } catch (_: Exception) { }
                                    }
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.iconBitmap != null) {
                                Image(
                                    BitmapPainter(app.iconBitmap.asImageBitmap()),
                                    app.appName,
                                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Text(
                                app.appName,
                                color = if (isAlreadyShielded) textGray else textDark,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (isAlreadyShielded) Text("Added", color = BrandColor, fontSize = 12.sp)
                        }
                        HorizontalDivider(color = ColorLightGray.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
}

fun getAllInstalledApps(context: Context): List<TopAppInfo> {
    val pm = context.packageManager
    return pm.getInstalledApplications(PackageManager.GET_META_DATA)
        .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
        .map {
            val appName = try { pm.getApplicationLabel(it).toString() } catch (_: Exception) { it.packageName }
            val iconBitmap = try { pm.getApplicationIcon(it.packageName).toBitmap(96, 96, Bitmap.Config.ARGB_8888) } catch (_: Exception) { null }
            TopAppInfo(appName, it.packageName, 0L, iconBitmap)
        }
        .sortedBy { it.appName }
}