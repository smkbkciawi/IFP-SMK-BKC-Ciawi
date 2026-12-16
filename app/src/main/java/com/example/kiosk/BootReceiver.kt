package com.example.kiosk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.MainActivity
import com.example.data.ApiResult
import com.example.data.AppConfig
import com.example.data.AppRole
import com.example.data.CasaOsApiClient
import com.example.data.ConfigRepository
import com.example.data.DEFAULT_LAN_FALLBACK_URL
import com.example.data.DEFAULT_SCHOOL_SERVER_URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles both IFP power-off (ACTION_SHUTDOWN) and power-on (BOOT_COMPLETED):
 * - On Shutdown: immediately locks and re-enables the persistent Home Launcher alias BEFORE power
 *   turns off so the next boot opens straight into the lock screen with zero delay.
 * - On Boot: locks locally, marks pendingServerLockSync = true, attempts to notify CasaOS so stale
 *   pre-reboot unlock sessions can never auto-reopen the screen, and launches the lock screen.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isShutdown = action == Intent.ACTION_SHUTDOWN || action == ACTION_QUICKBOOT_POWEROFF
        val isBoot = action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        if (!isShutdown && !isBoot) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val repo = ConfigRepository(appContext)
                val config = repo.getCurrentConfig()
                val currentBootCount = runCatching {
                    Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
                }.getOrDefault(-1)

                if (config.isSetupComplete && config.role == AppRole.IFP) {
                    val now = System.currentTimeMillis()
                    if (config.isMaintenancePausedNow(now)) {
                        if (isBoot && currentBootCount > 0) {
                            repo.saveBootCount(currentBootCount)
                        }
                        KioskController.setHomeLauncherActive(appContext, enabled = false)
                    } else {
                        if (config.isAppPaused) {
                            repo.clearAppPaused()
                        }
                        repo.lockScreen(pendingServerSync = true)
                        if (isBoot && currentBootCount > 0) {
                            repo.saveBootCount(currentBootCount)
                        }
                        KioskController.syncKioskState(
                            context = appContext,
                            isIfpRole = true,
                            isLocked = true
                        )

                        val lockReason = if (isShutdown) "device_shutdown" else "device_rebooted"
                        val synced = pushLockToCasaOs(config, lockReason)
                        if (synced) {
                            repo.clearPendingServerLockSync()
                        }

                        if (isBoot) {
                            repo.enqueueAlert(
                                type = "DEVICE_REBOOTED",
                                actorName = "Sistem",
                                detail = "Panel ${config.roomName} baru saja dinyalakan/di-restart dan otomatis terkunci."
                            )
                            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                                this.action = MainActivity.ACTION_LOCK_NOW
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            runCatching { appContext.startActivity(launchIntent) }
                        }
                    }
                } else {
                    KioskController.setHomeLauncherActive(appContext, enabled = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun pushLockToCasaOs(config: AppConfig, reason: String): Boolean {
        if (config.casaOsApiToken.isBlank()) return false
        val apiClient = CasaOsApiClient()
        val primary = config.casaOsUrl.trim().trimEnd('/').ifBlank { DEFAULT_SCHOOL_SERVER_URL }
        val candidates = if (primary.equals(DEFAULT_SCHOOL_SERVER_URL, ignoreCase = true)) {
            listOf(primary, DEFAULT_LAN_FALLBACK_URL)
        } else {
            listOf(primary)
        }
        for (url in candidates) {
            val res = apiClient.remoteLock(
                baseUrl = url,
                apiToken = config.casaOsApiToken,
                deviceId = config.deviceId,
                roomName = config.roomName,
                reason = reason
            )
            if (res is ApiResult.Success) return true
            if (res !is ApiResult.NetworkError) return false
        }
        return false
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWEROFF = "android.intent.action.QUICKBOOT_POWEROFF"
    }
}
