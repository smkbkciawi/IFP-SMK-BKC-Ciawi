package com.example.kiosk

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Device Admin / Device Owner receiver enabling Android 13 Lock Task Mode, persistent Home
 * Launcher auto-boot, and anti-tamper policies (anti-uninstall, anti-Safe-Mode, anti-factory-reset).
 */
class IfpDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        if (KioskController.isDeviceOwner(context)) {
            KioskController.applyHardenedDeviceOwnerPolicies(context)
        }
    }
}
