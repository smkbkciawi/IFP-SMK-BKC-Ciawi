package com.example.kiosk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.data.AppRole
import com.example.data.ConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Automatically locks the IFP, re-enforces Android 13 Home Launcher & Device Owner protections,
 * queues a reboot security alert for CasaOS/Telegram, and brings the lock screen to the foreground
 * whenever the panel is powered on or restarted.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val repo = ConfigRepository(appContext)
                val config = repo.getCurrentConfig()
                if (config.isSetupComplete && config.role == AppRole.IFP) {
                    repo.lockScreen()
                    KioskController.syncKioskState(
                        context = appContext,
                        isIfpRole = true,
                        isLocked = true
                    )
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
                } else {
                    KioskController.setHomeLauncherActive(appContext, enabled = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
