package com.example.ota

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.example.MainActivity
import com.example.data.AppRole
import com.example.data.ConfigRepository
import com.example.kiosk.KioskController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives silent PackageInstaller OTA callbacks and Android's MY_PACKAGE_REPLACED broadcast.
 * Immediately after a silent OTA self-update finishes on an IFP panel, this receiver re-enforces
 * Kiosk/Device Owner state and relaunches the lock screen automatically without human intervention.
 */
class OtaInstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = ConfigRepository(appContext)
                        val cfg = repo.getCurrentConfig()
                        if (cfg.isSetupComplete && cfg.role == AppRole.IFP) {
                            if (cfg.isMaintenancePausedNow()) {
                                KioskController.setHomeLauncherActive(appContext, enabled = false)
                            } else {
                                if (cfg.isAppPaused) {
                                    repo.clearAppPaused()
                                }
                                repo.lockScreen(pendingServerSync = false)
                                KioskController.syncKioskState(
                                    context = appContext,
                                    isIfpRole = true,
                                    isLocked = true
                                )
                                val launch = Intent(appContext, MainActivity::class.java).apply {
                                    this.action = MainActivity.ACTION_LOCK_NOW
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                }
                                runCatching { appContext.startActivity(launch) }
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            OtaUpdateManager.ACTION_OTA_INSTALL_RESULT -> {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (confirmIntent != null) {
                        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { appContext.startActivity(confirmIntent) }
                    }
                }
            }
        }
    }
}
