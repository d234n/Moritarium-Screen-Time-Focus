package com.project.moritarium

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.*

class ShieldBlockerService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var monitorJob: Job? = null
    private var lastKnownForegroundApp: String? = null
    private var lastBlockedPkg: String = ""
    private var lastBlockedTime: Long = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        startMonitoringLoop()
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "moritarium_shield_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Moritarium Shield Guard",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Moritarium Shield Aktif")
            .setContentText("Menjaga batas waktu harian aplikasi kamu")
            .setSmallIcon(R.drawable.shield)
            .setOngoing(true)
            .build()

        startForeground(101, notification)
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var cachedShields: List<ShieldRecord> = loadLocalShieldCache()
            var lastSyncTime = 0L

            while (isActive) {
                try {
                    val prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
                    val username = prefs.getString("current_username", null)

                    // Selalu baca cache lokal terbaru jika ada perubahan langsung dari ShieldScreen
                    val localCache = loadLocalShieldCache()
                    if (localCache.isNotEmpty()) {
                        cachedShields = localCache
                    }

                    // Sinkronkan dari Supabase setiap 20 detik
                    if (!username.isNullOrBlank() && System.currentTimeMillis() - lastSyncTime > 20_000L) {
                        val remote = SupabaseManager.client.from("shields")
                            .select {
                                filter {
                                    eq("username", username)
                                    eq("is_active", true)
                                }
                            }
                            .decodeList<ShieldRecord>()
                        cachedShields = remote
                        saveLocalShieldCache(remote)
                        lastSyncTime = System.currentTimeMillis()
                    }

                    val foregroundPkg = updateAndGetForegroundPackage()
                    if (foregroundPkg != null && foregroundPkg != packageName) {
                        val matchedShield = cachedShields.find { it.packageName == foregroundPkg }
                        if (matchedShield != null) {
                            val usedMillis = getTopApps(this@ShieldBlockerService, 0)
                                .find { it.packageName == foregroundPkg }?.timeInMillis ?: 0L
                            val usedMinutes = (usedMillis / 60000L).toInt()

                            if (usedMinutes >= matchedShield.dailyLimitMinutes) {
                                val now = System.currentTimeMillis()
                                if (foregroundPkg != lastBlockedPkg || now - lastBlockedTime > 1500L) {
                                    lastBlockedPkg = foregroundPkg
                                    lastBlockedTime = now
                                    triggerBlockScreen(matchedShield.appName, matchedShield.dailyLimitMinutes)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
                delay(1000L)
            }
        }
    }

    private fun updateAndGetForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 60_000L
        val events = usm.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResumed && !event.packageName.isNullOrBlank()) {
                lastKnownForegroundApp = event.packageName
            }
        }
        return lastKnownForegroundApp
    }

    private fun loadLocalShieldCache(): List<ShieldRecord> {
        val prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("cached_shields_raw", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(";;").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size == 3) {
                ShieldRecord(
                    username = "",
                    packageName = parts[0],
                    appName = parts[1],
                    dailyLimitMinutes = parts[2].toIntOrNull() ?: 90
                )
            } else null
        }
    }

    private fun saveLocalShieldCache(list: List<ShieldRecord>) {
        val prefs = getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
        val serialized = list.joinToString(";;") { "${it.packageName}|${it.appName}|${it.dailyLimitMinutes}" }
        prefs.edit().putString("cached_shields_raw", serialized).apply()
    }

    private fun triggerBlockScreen(appName: String, limitMinutes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return
        }
        val blockIntent = Intent(this, BlockedAppActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra("BLOCKED_APP_NAME", appName)
            putExtra("LIMIT_MINUTES", limitMinutes)
        }
        startActivity(blockIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}