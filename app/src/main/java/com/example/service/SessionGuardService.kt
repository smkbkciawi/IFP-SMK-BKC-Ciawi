package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ApiResult
import com.example.data.AppConfig
import com.example.data.AppRole
import com.example.data.CasaOsApiClient
import com.example.data.ConfigRepository
import com.example.data.DEFAULT_LAN_FALLBACK_URL
import com.example.data.DEFAULT_SCHOOL_SERVER_URL
import com.example.data.UnlockSource
import com.example.kiosk.KioskController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service active while the IFP screen is unlocked.
 * Provides:
 * 1) A sticky notification with remaining session time and a 1-tap "Kunci Layar" action.
 * 2) Automatic lock when the teacher's session timer expires.
 * 3) Periodic CasaOS LAN polling so a teacher can remotely lock the IFP from their phone.
 */
class SessionGuardService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: ConfigRepository
    private val apiClient = CasaOsApiClient()
    private var monitorJob: Job? = null
    private var isScreenReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                serviceScope.launch {
                    val cfg = repository.getCurrentConfig()
                    if (cfg.isMaintenancePausedNow()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else if (cfg.role == AppRole.IFP && !cfg.isLocked && cfg.lockOnScreenOff) {
                        triggerLockAndNotifyServer(reason = "screen_off_auto_lock")
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = ConfigRepository(applicationContext)
        ensureNotificationChannel()
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isScreenReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LOCK_FROM_NOTIFICATION -> {
                serviceScope.launch {
                    triggerLockAndNotifyServer()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_GUARD -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val initialNotification = buildNotification(
            roomName = "IFP",
            remainingLabel = "Sesi aktif"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun serverCandidates(config: AppConfig): List<String> {
        val primary = config.casaOsUrl.trim().trimEnd('/').ifBlank { DEFAULT_SCHOOL_SERVER_URL }
        return if (primary.equals(DEFAULT_SCHOOL_SERVER_URL, ignoreCase = true)) {
            listOf(primary, DEFAULT_LAN_FALLBACK_URL)
        } else {
            listOf(primary)
        }
    }

    private fun startMonitoringLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            var initialRemoteUpdatedAt = -1L
            var tickCount = 0
            while (isActive) {
                val config = repository.getCurrentConfig()
                if (config.role != AppRole.IFP || config.isLocked || config.isMaintenancePausedNow()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                val now = System.currentTimeMillis()
                val expiresAt = config.unlockExpiresAtMillis
                if (expiresAt > 0L && now >= expiresAt) {
                    triggerLockAndNotifyServer()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                val remainingLabel = if (expiresAt > 0L) {
                    val remainingSec = ((expiresAt - now) / 1000L).coerceAtLeast(0L)
                    val mins = remainingSec / 60L
                    val secs = remainingSec % 60L
                    "Otomatis kunci dalam %02d:%02d".format(mins, secs)
                } else {
                    "Mode manual · Ketuk Kunci saat selesai"
                }

                val notificationManager =
                    getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(
                    NOTIFICATION_ID,
                    buildNotification(config.roomName, remainingLabel)
                )

                // Poll CasaOS every 3 seconds (with automatic LAN fallback) for remote lock command
                if (tickCount % 3 == 0 && config.casaOsApiToken.isNotBlank()) {
                    var statusResult: ApiResult<com.example.data.DeviceStatusDto>? = null
                    for (url in serverCandidates(config)) {
                        val res = apiClient.fetchDeviceStatus(
                            baseUrl = url,
                            apiToken = config.casaOsApiToken,
                            deviceId = config.deviceId
                        )
                        statusResult = res
                        if (res !is ApiResult.NetworkError) break
                    }
                    if (statusResult is ApiResult.Success) {
                        val remote = statusResult.data
                        val isOnlineSession = config.unlockSource == UnlockSource.ONLINE_CASAOS ||
                            config.unlockSource == UnlockSource.QR_SCAN
                        if (initialRemoteUpdatedAt < 0L) {
                            // Capture server-side timestamp baseline on first poll so IFP/server clock skew never breaks remote lock
                            initialRemoteUpdatedAt = if (remote.locked && !isOnlineSession) remote.updatedAtMillis else 0L
                        }
                        if (remote.locked) {
                            val isExplicitRemoteLock = remote.source == "remote_lock" ||
                                remote.source == "web_teacher_lock" ||
                                remote.source == "teacher_finish" ||
                                remote.source == "telegram_lock" ||
                                remote.source == "emergency_lock_all" ||
                                remote.source == "telegram_lock_all" ||
                                remote.source == "web_lock_all" ||
                                remote.source == "web_admin"
                            val isFreshRemoteLock = isExplicitRemoteLock &&
                                remote.updatedAtMillis > initialRemoteUpdatedAt
                            if (isOnlineSession || isFreshRemoteLock) {
                                repository.lockScreen()
                                KioskController.syncKioskState(
                                    context = this@SessionGuardService,
                                    isIfpRole = true,
                                    isLocked = true
                                )
                                bringLockScreenToFront()
                                stopForeground(STOP_FOREGROUND_REMOVE)
                                stopSelf()
                                break
                            }
                        } else if (remote.updatedAtMillis > initialRemoteUpdatedAt) {
                            initialRemoteUpdatedAt = remote.updatedAtMillis
                        }
                    }
                }

                tickCount++
                delay(1000L)
            }
        }
    }

    private suspend fun triggerLockAndNotifyServer(reason: String = "session_ended") {
        val config = repository.getCurrentConfig()
        repository.lockScreen(pendingServerSync = true)
        KioskController.syncKioskState(
            context = this,
            isIfpRole = true,
            isLocked = true
        )
        if (config.casaOsApiToken.isNotBlank()) {
            for (url in serverCandidates(config)) {
                val res = apiClient.remoteLock(
                    baseUrl = url,
                    apiToken = config.casaOsApiToken,
                    deviceId = config.deviceId,
                    roomName = config.roomName,
                    reason = reason
                )
                if (res is ApiResult.Success) {
                    repository.clearPendingServerLockSync()
                    break
                }
                if (res !is ApiResult.NetworkError) break
            }
        }
        bringLockScreenToFront()
    }

    private fun bringLockScreenToFront() {
        val lockIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_LOCK_NOW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(lockIntent) }
    }

    private fun buildNotification(roomName: String, remainingLabel: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockActionIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, SessionGuardService::class.java).apply {
                action = ACTION_LOCK_FROM_NOTIFICATION
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_lock)
            .setContentTitle("${getString(R.string.notif_unlocked_title)} · $roomName")
            .setContentText(remainingLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_lock_lock,
                getString(R.string.notif_lock_action),
                lockActionIntent
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_session_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_session_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        if (isScreenReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            isScreenReceiverRegistered = false
        }
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "ifp_guard_session_channel"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_START_GUARD = "com.example.action.START_GUARD"
        const val ACTION_STOP_GUARD = "com.example.action.STOP_GUARD"
        const val ACTION_LOCK_FROM_NOTIFICATION = "com.example.action.LOCK_FROM_NOTIFICATION"

        fun start(context: Context) {
            val intent = Intent(context, SessionGuardService::class.java).apply {
                action = ACTION_START_GUARD
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SessionGuardService::class.java).apply {
                action = ACTION_STOP_GUARD
            }
            runCatching { context.startService(intent) }
        }
    }
}
