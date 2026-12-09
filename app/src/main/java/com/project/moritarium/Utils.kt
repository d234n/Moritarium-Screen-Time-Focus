package com.project.moritarium

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

val BgDark = Color(0xFF112233)
val BgLight = Color(0xFFFFFFFF)
val BrandColor = Color(0xFF1A4BFF)
val TreeGreen = Color(0xFF22A700)
val ColorDarkGray = Color(0xFF343434)
val ColorGray = Color(0xFF949494)
val ColorLightGray = Color(0xFFE0E0E0)
val ColorAccentRed = Color(0xFFF36B65)
val ColorBlueLight = Color(0xFF99C5FF)
val ColorOrange = Color(0xFFFF9100)
val Color14 = Color(0xFF1F3245)
val Color13 = Color(0xFF073BA6)

data class TopAppInfo(val appName: String, val packageName: String, val timeInMillis: Long, val iconBitmap: Bitmap?)
data class DailyUsage(val dayLetter: String, val durationMillis: Long, val date: Calendar, val dayOffset: Int)

fun formatMillis(millis: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(millis)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
    return "${hours}h ${minutes}m"
}

fun isToday(date: Calendar): Boolean {
    val today = Calendar.getInstance()
    return date.get(Calendar.YEAR) == today.get(Calendar.YEAR) && date.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
}

fun getWeekDateRange(weekOffset: Int): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.WEEK_OF_YEAR, weekOffset)
    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    val start = cal.time
    cal.add(Calendar.DAY_OF_YEAR, 6)
    val end = cal.time
    val fmt = SimpleDateFormat("d MMM", Locale.getDefault())
    return "${fmt.format(start)} - ${fmt.format(end)}"
}

fun getScreenTimeForDay(context: Context, dayOffset: Int): Long {
    val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, dayOffset)
    cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0)
    val start = cal.timeInMillis
    val end = if (dayOffset == 0) System.currentTimeMillis() else {
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59); cal.set(Calendar.SECOND, 59)
        cal.timeInMillis
    }

    val events = usageStatsManager.queryEvents(start, end)
    val appTimes = HashMap<String, Long>()
    val activeApps = HashMap<String, Long>()
    val event = android.app.usage.UsageEvents.Event()

    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.timeStamp < start || event.timeStamp > end) continue

        if (event.eventType == android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE) {
            for ((pkg, resumeTime) in activeApps) {
                val pauseTime = minOf(event.timeStamp, end)
                if (pauseTime > resumeTime) appTimes[pkg] = (appTimes[pkg] ?: 0L) + (pauseTime - resumeTime)
            }
            activeApps.clear()
        } else {
            val isResume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED else @Suppress("DEPRECATION") event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
            val isPause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED else @Suppress("DEPRECATION") event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND

            if (isResume) {
                activeApps[event.packageName] = maxOf(event.timeStamp, start)
            } else if (isPause) {
                val resumeTime = activeApps.remove(event.packageName)
                if (resumeTime != null) {
                    val pauseTime = minOf(event.timeStamp, end)
                    if (pauseTime > resumeTime) appTimes[event.packageName] = (appTimes[event.packageName] ?: 0L) + (pauseTime - resumeTime)
                }
            }
        }
    }
    for ((pkg, resumeTime) in activeApps) {
        if (end > resumeTime) appTimes[pkg] = (appTimes[pkg] ?: 0L) + (end - resumeTime)
    }
    return appTimes.values.sum()
}

fun getWeeklyUsage(context: Context, weekOffset: Int): List<DailyUsage> {
    val weeklyList = mutableListOf<DailyUsage>()
    val daysOfWeek = listOf("S", "S", "R", "K", "J", "S", "M")
    val weekCal = Calendar.getInstance()
    weekCal.add(Calendar.WEEK_OF_YEAR, weekOffset)
    weekCal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    weekCal.set(Calendar.HOUR_OF_DAY, 0); weekCal.set(Calendar.MINUTE, 0); weekCal.set(Calendar.SECOND, 0)
    val todayCal = Calendar.getInstance()
    todayCal.set(Calendar.HOUR_OF_DAY, 0); todayCal.set(Calendar.MINUTE, 0); todayCal.set(Calendar.SECOND, 0)
    val diffInDays = ((weekCal.timeInMillis - todayCal.timeInMillis) / (24 * 60 * 60 * 1000L)).toInt()

    for (i in 0..6) {
        val dayOffset = diffInDays + i
        val dayCal = Calendar.getInstance()
        dayCal.timeInMillis = weekCal.timeInMillis
        dayCal.add(Calendar.DAY_OF_YEAR, i)
        weeklyList.add(DailyUsage(daysOfWeek[i], getScreenTimeForDay(context, dayOffset), dayCal, dayOffset))
    }
    return weeklyList
}

fun calculateStreak(context: Context, limitMillis: Long): Int {
    var streak = 0
    for (i in 0 until 365) {
        if (getScreenTimeForDay(context, -i) <= limitMillis) streak++ else break
    }
    return streak
}

fun getTopApps(context: Context, dayOffset: Int = 0, maxResults: Int = Int.MAX_VALUE): List<TopAppInfo> {
    val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, dayOffset)
    cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0)
    val start = cal.timeInMillis
    val end = if (dayOffset == 0) System.currentTimeMillis() else {
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59); cal.set(Calendar.SECOND, 59)
        cal.timeInMillis
    }
    val events = usageStatsManager.queryEvents(start, end)
    val appTimes = HashMap<String, Long>()
    val activeApps = HashMap<String, Long>()
    val event = android.app.usage.UsageEvents.Event()

    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        if (event.timeStamp < start || event.timeStamp > end) continue

        if (event.eventType == android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE) {
            for ((pkg, resumeTime) in activeApps) {
                val pauseTime = minOf(event.timeStamp, end)
                if (pauseTime > resumeTime) appTimes[pkg] = (appTimes[pkg] ?: 0L) + (pauseTime - resumeTime)
            }
            activeApps.clear()
        } else {
            val isResume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED else @Suppress("DEPRECATION") event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
            val isPause = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED else @Suppress("DEPRECATION") event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_BACKGROUND

            if (isResume) {
                activeApps[event.packageName] = maxOf(event.timeStamp, start)
            } else if (isPause) {
                val resumeTime = activeApps.remove(event.packageName)
                if (resumeTime != null) {
                    val pauseTime = minOf(event.timeStamp, end)
                    if (pauseTime > resumeTime) appTimes[event.packageName] = (appTimes[event.packageName] ?: 0L) + (pauseTime - resumeTime)
                }
            }
        }
    }
    for ((pkg, resumeTime) in activeApps) if (end > resumeTime) appTimes[pkg] = (appTimes[pkg] ?: 0L) + (end - resumeTime)

    val pm = context.packageManager
    return appTimes.entries
        .filter { it.key != "android" && it.value > 0 }
        .sortedByDescending { it.value }
        .take(maxResults)
        .map { entry ->
            val appName = try { pm.getApplicationLabel(pm.getApplicationInfo(entry.key, 0)).toString() } catch (e: Exception) { entry.key }
            val iconBitmap = try { pm.getApplicationIcon(entry.key).toBitmap(96, 96, Bitmap.Config.ARGB_8888) } catch (e: Exception) { null }
            TopAppInfo(appName, entry.key, entry.value, iconBitmap)
        }
}

fun checkUsageStatsPermission(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) else @Suppress("DEPRECATION") appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    return mode == AppOpsManager.MODE_ALLOWED
}

fun requestUsagePermission(context: Context) {
    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
}