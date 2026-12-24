package com.example.kiosk

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager

object KioskController {

    private const val HOME_ALIAS_CLASS_NAME = "com.example.IfpHomeLauncherAlias"

    fun adminComponentName(context: Context): ComponentName =
        ComponentName(context, IfpDeviceAdminReceiver::class.java)

    fun homeLauncherAliasComponent(context: Context): ComponentName =
        ComponentName(context.packageName, HOME_ALIAS_CLASS_NAME)

    fun isDeviceOwner(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return dpm.isDeviceOwnerApp(context.packageName)
    }

    fun isInLockTaskMode(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false
        return am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }

    fun isHomeLauncherEnabled(context: Context): Boolean {
        return runCatching {
            val state = context.packageManager.getComponentEnabledSetting(homeLauncherAliasComponent(context))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
    }

    fun isUninstallBlocked(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!dpm.isDeviceOwnerApp(context.packageName)) return false
        return runCatching {
            dpm.isUninstallBlocked(adminComponentName(context), context.packageName)
        }.getOrDefault(false)
    }

    fun isHardeningActive(context: Context): Boolean {
        if (!isDeviceOwner(context)) return false
        val um = context.getSystemService(Context.USER_SERVICE) as? UserManager
        val safeBootBlocked = um?.hasUserRestriction(UserManager.DISALLOW_SAFE_BOOT) == true
        val resetBlocked = um?.hasUserRestriction(UserManager.DISALLOW_FACTORY_RESET) == true
        return isUninstallBlocked(context) && (safeBootBlocked || resetBlocked)
    }

    fun applyLockTaskPolicy(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!dpm.isDeviceOwnerApp(context.packageName)) return false

        val admin = adminComponentName(context)
        return runCatching {
            dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Hardens an Android 13 IFP under Device Owner:
     * - Blocks students from uninstalling the lock app
     * - Blocks Safe Mode reboot bypass (DISALLOW_SAFE_BOOT)
     * - Blocks Factory Reset bypass from Settings (DISALLOW_FACTORY_RESET)
     */
    fun applyHardenedDeviceOwnerPolicies(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!dpm.isDeviceOwnerApp(context.packageName)) return false

        val admin = adminComponentName(context)
        return runCatching {
            applyLockTaskPolicy(context)
            dpm.setUninstallBlocked(admin, context.packageName, true)
            dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)
            true
        }.getOrDefault(false)
    }

    data class DeviceOwnerClearResult(
        val deviceOwnerCleared: Boolean,
        val activeAdminCleared: Boolean,
        val errorDetail: String? = null
    )

    /**
     * Temporarily releases uninstall/safe-boot/factory-reset locks, LockTask whitelist,
     * and persistent Home launcher so IT Admin can perform maintenance or cleanly uninstall/reset.
     */
    fun releaseHardenedPoliciesForMaintenance(context: Context): Boolean {
        setHomeLauncherActive(context, enabled = false)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        if (!dpm.isDeviceOwnerApp(context.packageName)) return false

        val admin = adminComponentName(context)
        return runCatching {
            dpm.setLockTaskPackages(admin, emptyArray())
            dpm.clearPackagePersistentPreferredActivities(admin, context.packageName)
            dpm.setUninstallBlocked(admin, context.packageName, false)
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET)
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_UNINSTALL_APPS)
            true
        }.getOrDefault(false)
    }

    /**
     * Releases all Device Owner restrictions, relinquishes Device Owner status, AND deactivates
     * the residual Device Admin receiver so Android Settings immediately enables Uninstall.
     */
    @Suppress("DEPRECATION")
    fun clearDeviceOwnerForUninstallDetailed(context: Context): DeviceOwnerClearResult {
        releaseHardenedPoliciesForMaintenance(context)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return DeviceOwnerClearResult(false, false, "DevicePolicyManager tidak tersedia")
        val admin = adminComponentName(context)
        var capturedError: String? = null

        if (dpm.isDeviceOwnerApp(context.packageName)) {
            runCatching {
                dpm.clearDeviceOwnerApp(context.packageName)
            }.onFailure { err ->
                capturedError = "${err.javaClass.simpleName}: ${err.message ?: "ditolak Android"}"
            }
        }

        val ownerCleared = !dpm.isDeviceOwnerApp(context.packageName)
        if (ownerCleared && dpm.isAdminActive(admin)) {
            runCatching {
                dpm.removeActiveAdmin(admin)
            }.onFailure { err ->
                if (capturedError == null) {
                    capturedError = "Admin aktif belum terlepas: ${err.message ?: err.javaClass.simpleName}"
                }
            }
        }
        val adminCleared = !dpm.isAdminActive(admin)
        return DeviceOwnerClearResult(
            deviceOwnerCleared = ownerCleared,
            activeAdminCleared = adminCleared,
            errorDetail = capturedError
        )
    }

    fun clearDeviceOwnerForUninstall(context: Context): Boolean {
        val res = clearDeviceOwnerForUninstallDetailed(context)
        return res.deviceOwnerCleared && res.activeAdminCleared
    }

    fun launchUninstallSelf(context: Context): Boolean {
        return runCatching {
            val uninstallIntent = Intent(Intent.ACTION_DELETE).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(uninstallIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Controls the IFP Home Launcher alias:
     * - When enabled (IFP locked or booting): enables HOME alias and, if Device Owner,
     *   registers it as the persistent Home activity so Android 13 boots straight into the lock screen.
     * - When disabled (Teacher phone, Admin Settings, or IFP unlocked for teaching):
     *   clears persistent Home and disables the alias so the teacher can freely use the native IFP desktop.
     */
    fun setHomeLauncherActive(context: Context, enabled: Boolean) {
        val pm = context.packageManager
        val aliasComponent = homeLauncherAliasComponent(context)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val isOwner = dpm?.isDeviceOwnerApp(context.packageName) == true

        runCatching {
            if (enabled) {
                pm.setComponentEnabledSetting(
                    aliasComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
                if (isOwner && dpm != null) {
                    val homeFilter = IntentFilter(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addCategory(Intent.CATEGORY_DEFAULT)
                    }
                    dpm.addPersistentPreferredActivity(
                        adminComponentName(context),
                        homeFilter,
                        aliasComponent
                    )
                }
            } else {
                if (isOwner && dpm != null) {
                    dpm.clearPackagePersistentPreferredActivities(
                        adminComponentName(context),
                        context.packageName
                    )
                }
                pm.setComponentEnabledSetting(
                    aliasComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }

    /**
     * Synchronizes all IFP boot & kiosk protections based on current role and lock state.
     * - Teacher phones or incomplete setup: Home alias disabled, zero interference.
     * - IFP locked: Device Owner hardening + Home Launcher persistent + ready for LockTask.
     * - IFP unlocked: Device Owner hardening stays active, Home Launcher temporarily yielded so
     *   teachers can use Whiteboard/Browser/PPT smoothly.
     */
    fun syncKioskState(
        context: Context,
        isIfpRole: Boolean,
        isLocked: Boolean,
        isAppPaused: Boolean = false
    ) {
        if (!isIfpRole) {
            setHomeLauncherActive(context, enabled = false)
            return
        }
        if (isDeviceOwner(context)) {
            applyHardenedDeviceOwnerPolicies(context)
        }
        setHomeLauncherActive(context, enabled = isLocked && !isAppPaused)
    }

    fun engageLockTask(activity: Activity): Boolean {
        setHomeLauncherActive(activity, enabled = true)
        if (!isDeviceOwner(activity)) return false
        applyHardenedDeviceOwnerPolicies(activity)
        return runCatching {
            if (!isInLockTaskMode(activity)) {
                activity.startLockTask()
            }
            true
        }.getOrDefault(false)
    }

    fun releaseLockTask(activity: Activity, yieldHomeLauncher: Boolean = true) {
        if (yieldHomeLauncher) {
            setHomeLauncherActive(activity, enabled = false)
        }
        runCatching {
            if (isInLockTaskMode(activity)) {
                activity.stopLockTask()
            }
        }
    }

    /**
     * Releases lock task & temporarily yields the Home launcher alias, then opens the IFP's
     * native Android desktop so teachers can launch Whiteboard, Browser, or PPT immediately.
     */
    fun openNativeIfpDesktop(activity: Activity) {
        releaseLockTask(activity, yieldHomeLauncher = true)
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching {
            activity.startActivity(homeIntent)
        }.onFailure {
            activity.moveTaskToBack(true)
        }
    }

    fun adbDeviceOwnerCommand(context: Context): String {
        return "adb shell dpm set-device-owner ${context.packageName}/${IfpDeviceAdminReceiver::class.java.name}"
    }
}
