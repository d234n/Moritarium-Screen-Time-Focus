package com.project.moritarium

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Calendar
import java.util.Locale

@Composable
fun StreakScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    username: String,
    totalTrees: Int,
    onTotalTreesUpdated: (Int) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var monthOffset by remember { mutableStateOf(0) }
    var isLoadingCalendar by remember { mutableStateOf(true) }
    var displayedTotalTrees by remember { mutableStateOf(totalTrees) }

    // Map tanggal ("YYYY-MM-DD") -> nama drawable ("ic_tree", "ic_banyan", "ic_pine")
    var treeLogsMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var calendarCells by remember { mutableStateOf<List<Pair<Int, String?>>>(emptyList()) }

    val treeOptions = listOf(R.drawable.ic_tree, R.drawable.ic_banyan, R.drawable.ic_pine)
    val randomHeaderTree by remember { mutableStateOf(treeOptions.random()) }

    val cardColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "card")
    val outlineColor by animateColorAsState(if (isDarkTheme) Color14 else ColorLightGray, label = "outline")
    val textDark by animateColorAsState(if (isDarkTheme) Color.White else ColorDarkGray, label = "text")
    val textGray by animateColorAsState(if (isDarkTheme) Color(0xFFB0BEC5) else ColorGray, label = "textGray")
    val bgColor by animateColorAsState(if (isDarkTheme) BgDark else BgLight, label = "bg")
    val gradientBrush = Brush.verticalGradient(
        if (isDarkTheme) listOf(TreeGreen, Color(0xFF1B3B1A), BgDark)
        else listOf(TreeGreen, Color(0xFF66C74D), BgLight),
        startY = 0f,
        endY = 1450f
    )

    // Evaluasi hari-hari sebelumnya & muat data Forest Calendar dari Supabase
    LaunchedEffect(username, monthOffset) {
        isLoadingCalendar = true
        try {
            // 1. Ambil daftar Shield aktif milik user
            val activeShields = SupabaseManager.client.from("shields")
                .select {
                    filter {
                        eq("username", username)
                        eq("is_active", true)
                    }
                }
                .decodeList<ShieldRecord>()

            // 2. Evaluasi kepatuhan 7 hari terakhir (kemarin s.d. H-7) jika belum tercatat di database
            if (activeShields.isNotEmpty() && checkUsageStatsPermission(context)) {
                val existingRecentLogs = SupabaseManager.client.from("forest_calendar_logs")
                    .select {
                        filter {
                            eq("username", username)
                            gte("log_date", LocalDate.now().minusDays(7).toString())
                        }
                    }
                    .decodeList<ForestCalendarRecord>()
                val loggedDates = existingRecentLogs.map { it.logDate }.toSet()

                var newlyPlantedCount = 0
                for (dayOffset in -7..-1) {
                    val targetDateStr = LocalDate.now().plusDays(dayOffset.toLong()).toString()
                    if (targetDateStr in loggedDates) continue

                    val dayApps = withContext(Dispatchers.IO) { getTopApps(context, dayOffset) }
                    val usageMap = dayApps.associate { it.packageName to (it.timeInMillis / 60000L).toInt() }

                    // Patuh jika semua aplikasi yang di-Shield tidak melewati batas hariannya
                    val isCompliant = activeShields.all { shield ->
                        val used = usageMap[shield.packageName] ?: 0
                        used <= shield.dailyLimitMinutes
                    }

                    if (isCompliant) {
                        val isGreen = listOf(true, false).random()
                        val variant = if (isGreen) "GREEN" else "ORANGE"
                        val assetName = if (isGreen) "ic_tree" else "ic_banyan"

                        SupabaseManager.client.from("forest_calendar_logs").insert(
                            ForestCalendarRecord(
                                username = username,
                                logDate = targetDateStr,
                                treeType = variant,
                                drawableResName = assetName
                            )
                        )
                        newlyPlantedCount++
                    }
                }

                if (newlyPlantedCount > 0) {
                    val updatedTotal = displayedTotalTrees + newlyPlantedCount
                    SupabaseManager.client.from("users").update({
                        set("total_trees", updatedTotal)
                    }) {
                        filter { eq("username", username) }
                    }
                    displayedTotalTrees = updatedTotal
                    onTotalTreesUpdated(updatedTotal)
                }
            }

            // 3. Ambil seluruh catatan pohon untuk bulan yang sedang dilihat
            val targetYearMonth = YearMonth.now().plusMonths(monthOffset.toLong())
            val startDateStr = targetYearMonth.atDay(1).toString()
            val endDateStr = targetYearMonth.atEndOfMonth().toString()

            val monthLogs = SupabaseManager.client.from("forest_calendar_logs")
                .select {
                    filter {
                        eq("username", username)
                        gte("log_date", startDateStr)
                        lte("log_date", endDateStr)
                    }
                }
                .decodeList<ForestCalendarRecord>()

            val mapResult = monthLogs.associate { it.logDate to it.drawableResName }
            treeLogsMap = mapResult

            // 4. Susun grid sel kalender (Senin - Minggu)
            val firstDayOfWeek = targetYearMonth.atDay(1).dayOfWeek.value // 1 (Senin) .. 7 (Minggu)
            val paddingCells = firstDayOfWeek - 1
            val maxDays = targetYearMonth.lengthOfMonth()

            val cells = mutableListOf<Pair<Int, String?>>()
            repeat(paddingCells) { cells.add(Pair(0, null)) }
            for (day in 1..maxDays) {
                val dateKey = targetYearMonth.atDay(day).toString()
                cells.add(Pair(day, mapResult[dateKey]))
            }
            calendarCells = cells
        } catch (_: Exception) {
        } finally {
            isLoadingCalendar = false
        }
    }

    Box(Modifier.fillMaxSize().background(gradientBrush)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painterResource(R.drawable.ic_back),
                    "Back",
                    Modifier.size(32.dp).clickable { onBackClick() }
                )
                Spacer(Modifier.width(16.dp))
                Text("Streak", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(24.dp))

            // Kartu Ringkasan Total Pohon Tumbuh
            Card(
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, outlineColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "$displayedTotalTrees",
                            color = TreeGreen,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 64.sp
                        )
                        Text(
                            if (isEnglish) "trees grown!" else "pohon tumbuh!",
                            color = TreeGreen,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Image(painterResource(randomHeaderTree), "Tree", Modifier.size(100.dp))
                }
            }

            Spacer(Modifier.height(28.dp))

            Text(
                "Forest Calendar",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(12.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, outlineColor),
                modifier = Modifier.fillMaxWidth()
            ) {
            Column(Modifier.padding(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton({ monthOffset-- }) {
                            Icon(Icons.Default.KeyboardArrowLeft, "Prev", tint = ColorOrange)
                        }
                        Box(
                            Modifier
                                .background(ColorOrange, RoundedCornerShape(50))
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            val cal = Calendar.getInstance()
                            cal.add(Calendar.MONTH, monthOffset)
                            Text(
                                SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        IconButton({ if (monthOffset < 0) monthOffset++ }) {
                            Icon(Icons.Default.KeyboardArrowRight, "Next", tint = ColorOrange)
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { day ->
                            Text(
                                day,
                                color = textGray,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    if (isLoadingCalendar) {
                        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TreeGreen)
                        }
                    } else {
                        calendarCells.chunked(7).forEach { week ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                week.forEach { (date, drawableName) ->
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f).padding(2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (date != 0) {
                                            when (drawableName) {
                                                "ic_tree" -> Image(
                                                    painterResource(R.drawable.ic_tree),
                                                    "Green Tree",
                                                    Modifier.size(26.dp)
                                                )
                                                "ic_banyan" -> Image(
                                                    painterResource(R.drawable.ic_banyan),
                                                    "Orange Tree",
                                                    Modifier.size(26.dp)
                                                )
                                                "ic_pine" -> Image(
                                                    painterResource(R.drawable.ic_pine),
                                                    "Cobalt Tree",
                                                    Modifier.size(26.dp)
                                                )
                                                else -> Text(
                                                    "$date",
                                                    color = textDark,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}