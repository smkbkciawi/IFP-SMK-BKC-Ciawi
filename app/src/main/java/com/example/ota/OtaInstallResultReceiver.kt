package com.example.ota

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.ApiResult
import com.example.data.AppConfig
import com.example.data.AppRole
import com.example.data.CasaOsApiClient
import com.example.data.ConfigRepository
import com.example.data.DEFAULT_LAN_FALLBACK_URL
import com.example.data.DEFAULT_SCHOOL_SERVER_URL
import com.example.kiosk.KioskController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives silent PackageInstaller OTA callbacks and Android's MY_PACKAGE_REPLACED broadcast.
 * Immediately after a silent OTA self-update finishes on an IFP panel, this receiver re-enforces
 * Kiosk/Device Owner state, relaunches the lock screen automatically, and reports OTA outcomes
 * (success or PackageInstaller error codes such as signature conflicts) back to CasaOS.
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
                            reportOtaStatusToServer(
                                cfg = cfg,
                                status = "OK",
                                message = "Berhasil update ke ${OtaUpdateManager.currentAppVersionTag()}"
                            )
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
                } else if (status != PackageInstaller.STATUS_SUCCESS) {
                    val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().trim()
                    val statusTag = when (status) {
                        PackageInstaller.STATUS_FAILURE_CONFLICT -> "INSTALL_FAILED_CONFLICT"
                        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "INSTALL_FAILED_UPDATE_INCOMPATIBLE"
                        PackageInstaller.STATUS_FAILURE_STORAGE -> "INSTALL_FAILED_INSUFFICIENT_STORAGE"
                        PackageInstaller.STATUS_FAILURE_INVALID -> "INSTALL_FAILED_INVALID_APK"
                        PackageInstaller.STATUS_FAILURE_BLOCKED -> "INSTALL_FAILED_BLOCKED"
                        PackageInstaller.STATUS_FAILURE_ABORTED -> "INSTALL_FAILED_ABORTED"
                        else -> "INSTALL_FAILED_$status"
                    }
                    val detail = if (rawMsg.isNotBlank()) "$statusTag: $rawMsg" else statusTag
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val cfg = ConfigRepository(appContext).getCurrentConfig()
                            if (cfg.isSetupComplete && cfg.role == AppRole.IFP) {
                                reportOtaStatusToServer(
                                    cfg = cfg,
                                    status = "FAILED",
                                    message = detail
                                )
                            }
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }

    private suspend fun reportOtaStatusToServer(
        cfg: AppConfig,
        status: String,
        message: String
    ) {
        val token = cfg.casaOsApiToken.trim()
        if (token.isBlank() || cfg.deviceId.isBlank()) return
        val client = CasaOsApiClient()
        val urls = buildList {
            val primary = cfg.casaOsUrl.trim().trimEnd('/')
            if (primary.isNotBlank()) add(primary)
            add(DEFAULT_LAN_FALLBACK_URL)
            add(DEFAULT_SCHOOL_SERVER_URL)
        }.distinct()

        for (url in urls) {
            val res = runCatching {
                client.reportOtaResult(
                    baseUrl = url,
                    apiToken = token,
                    deviceId = cfg.deviceId,
                    roomName = cfg.roomName,
                    status = status,
                    message = message,
                    appVersionCode = BuildConfig.VERSION_CODE
                )
            }.getOrNull()
            if (res is ApiResult.Success) break
        }
    }
}

