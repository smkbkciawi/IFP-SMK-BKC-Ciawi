package com.example.ota

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.ManagedSchoolAppDto
import com.example.kiosk.KioskController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ManagedAppInstallOutcome(
    val appId: String,
    val status: String, // INSTALLED | SKIPPED_ALREADY_INSTALLED | FAILED
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val sha256: String,
    val message: String
)

/**
 * Silent MDM installer for school-distributed APKs (Chrome, WPS Office, GeoGebra, etc.)
 * on Device Owner Hisense IFP panels. Downloads over school Wi-Fi/LAN, verifies SHA-256,
 * inspects PackageManager metadata, installs silently with zero prompts, and cleans cache.
 */
object ManagedAppDeployer {

    private const val PREFS_NAME = "ifp_managed_apps_state"
    private const val ACTION_PREFIX = "com.example.action.MANAGED_APP_INSTALL_RESULT."

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isAlreadyApplied(context: Context, app: ManagedSchoolAppDto): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val recordedSha = prefs.getString("sha_${app.id}", "").orEmpty()
        val cleanSha = app.sha256.trim().lowercase()
        if (cleanSha.length == 64 && recordedSha == cleanSha) {
            // Double-check package wasn't manually removed if packageName is known
            val knownPkg = app.packageName.ifBlank { prefs.getString("pkg_${app.id}", "").orEmpty() }
            if (knownPkg.isBlank() || isPackageInstalledAtLeast(context, knownPkg, app.versionCode.toLong())) {
                return true
            }
        }
        if (app.packageName.isNotBlank() && app.versionCode > 0 &&
            isPackageInstalledAtLeast(context, app.packageName, app.versionCode.toLong())
        ) {
            return true
        }
        return false
    }

    private fun markApplied(
        context: Context,
        appId: String,
        sha256: String,
        packageName: String
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("sha_$appId", sha256.trim().lowercase())
            .apply {
                if (packageName.isNotBlank()) putString("pkg_$appId", packageName)
            }
            .apply()
    }

    private fun isPackageInstalledAtLeast(
        context: Context,
        packageName: String,
        minVersionCode: Long
    ): Boolean {
        if (packageName.isBlank()) return false
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            if (minVersionCode <= 0L) true else installedCode >= minVersionCode
        }.getOrDefault(false)
    }

    suspend fun deployOneApp(
        context: Context,
        app: ManagedSchoolAppDto,
        serverBaseUrls: List<String>,
        apiToken: String
    ): ManagedAppInstallOutcome = withContext(Dispatchers.IO) {
        if (!KioskController.isDeviceOwner(context)) {
            return@withContext ManagedAppInstallOutcome(
                appId = app.id,
                status = "FAILED",
                packageName = app.packageName,
                versionCode = app.versionCode.toLong(),
                versionName = app.versionName,
                sha256 = app.sha256,
                message = "Panel belum berstatus Device Owner"
            )
        }

        if (app.packageName.isNotBlank() && app.versionCode > 0 &&
            isPackageInstalledAtLeast(context, app.packageName, app.versionCode.toLong())
        ) {
            markApplied(context, app.id, app.sha256, app.packageName)
            return@withContext ManagedAppInstallOutcome(
                appId = app.id,
                status = "SKIPPED_ALREADY_INSTALLED",
                packageName = app.packageName,
                versionCode = app.versionCode.toLong(),
                versionName = app.versionName,
                sha256 = app.sha256,
                message = "Sudah terpasang versi sama/lebih baru"
            )
        }

        val dir = File(context.cacheDir, "managed-apps").apply { mkdirs() }
        val apkFile = File(dir, "${app.id.replace(Regex("[^A-Za-z0-9_-]"), "_")}.apk")

        try {
            val actualSha = downloadAndVerify(
                apkFile = apkFile,
                downloadPath = app.downloadPath.ifBlank { "/api/managed-apps/${app.id}/download" },
                serverBaseUrls = serverBaseUrls,
                apiToken = apiToken,
                expectedSha256 = app.sha256
            )

            // Inspect APK archive using Android PackageManager to discover real packageName & versionCode
            val archiveInfo = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }
            }.getOrNull()

            val resolvedPkg = archiveInfo?.packageName?.trim().orEmpty().ifBlank { app.packageName }
            val resolvedVerCode = if (archiveInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
                else {
                    @Suppress("DEPRECATION")
                    archiveInfo.versionCode.toLong()
                }
            } else {
                app.versionCode.toLong()
            }
            val resolvedVerName = archiveInfo?.versionName?.trim().orEmpty().ifBlank { app.versionName }

            if (resolvedPkg == context.packageName) {
                return@withContext ManagedAppInstallOutcome(
                    appId = app.id,
                    status = "FAILED",
                    packageName = resolvedPkg,
                    versionCode = resolvedVerCode,
                    versionName = resolvedVerName,
                    sha256 = actualSha,
                    message = "Gunakan menu Update OTA untuk APK utama IFP"
                )
            }

            if (resolvedPkg.isNotBlank() && resolvedVerCode > 0L &&
                isPackageInstalledAtLeast(context, resolvedPkg, resolvedVerCode)
            ) {
                markApplied(context, app.id, actualSha, resolvedPkg)
                return@withContext ManagedAppInstallOutcome(
                    appId = app.id,
                    status = "SKIPPED_ALREADY_INSTALLED",
                    packageName = resolvedPkg,
                    versionCode = resolvedVerCode,
                    versionName = resolvedVerName,
                    sha256 = actualSha,
                    message = "Sudah terpasang di IFP"
                )
            }

            val (statusCode, statusMsg) = commitSilentInstallAndWait(context, apkFile, resolvedPkg)
            if (statusCode == PackageInstaller.STATUS_SUCCESS) {
                markApplied(context, app.id, actualSha, resolvedPkg)
                ManagedAppInstallOutcome(
                    appId = app.id,
                    status = "INSTALLED",
                    packageName = resolvedPkg,
                    versionCode = resolvedVerCode,
                    versionName = resolvedVerName,
                    sha256 = actualSha,
                    message = "Terpasang otomatis (Silent-Install)"
                )
            } else {
                ManagedAppInstallOutcome(
                    appId = app.id,
                    status = "FAILED",
                    packageName = resolvedPkg,
                    versionCode = resolvedVerCode,
                    versionName = resolvedVerName,
                    sha256 = actualSha,
                    message = statusMsg.ifBlank { "Gagal install (kode $statusCode)" }
                )
            }
        } catch (t: Throwable) {
            ManagedAppInstallOutcome(
                appId = app.id,
                status = "FAILED",
                packageName = app.packageName,
                versionCode = app.versionCode.toLong(),
                versionName = app.versionName,
                sha256 = app.sha256,
                message = (t.message ?: "Gagal unduh/pasang APK").take(180)
            )
        } finally {
            runCatching { if (apkFile.exists()) apkFile.delete() }
        }
    }

    private fun downloadAndVerify(
        apkFile: File,
        downloadPath: String,
        serverBaseUrls: List<String>,
        apiToken: String,
        expectedSha256: String
    ): String {
        var lastError: Throwable? = null
        val normPath = if (downloadPath.startsWith("/")) downloadPath else "/$downloadPath"
        val tmpFile = File(apkFile.parentFile, "${apkFile.name}.part")

        for (rawBase in serverBaseUrls) {
            val base = rawBase.trim().trimEnd('/')
            if (base.isBlank()) continue
            val url = "$base$normPath"
            try {
                if (tmpFile.exists()) tmpFile.delete()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .get()
                if (apiToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
                }
                downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Body kosong")
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var headerChecked = false

                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                if (!headerChecked) {
                                    headerChecked = true
                                    if (read < 2 || buf[0].toInt() != 0x50 || buf[1].toInt() != 0x4B) {
                                        throw IllegalStateException("Bukan file APK valid")
                                    }
                                }
                                output.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                downloaded += read
                            }
                            output.flush()
                        }
                    }
                    if (downloaded < 4_096L) {
                        throw IllegalStateException("File APK terlalu kecil")
                    }
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    val cleanExpected = expectedSha256.trim().lowercase()
                    if (cleanExpected.length == 64 && actualSha != cleanExpected) {
                        throw IllegalStateException("Checksum SHA-256 tidak cocok")
                    }
                    if (apkFile.exists()) apkFile.delete()
                    if (!tmpFile.renameTo(apkFile)) {
                        tmpFile.copyTo(apkFile, overwrite = true)
                        tmpFile.delete()
                    }
                    return actualSha
                }
            } catch (t: Throwable) {
                lastError = t
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
            }
        }
        throw lastError ?: IllegalStateException("Server tidak terjangkau saat unduh APK")
    }

    private suspend fun commitSilentInstallAndWait(
        context: Context,
        apkFile: File,
        packageName: String
    ): Pair<Int, String> {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            if (packageName.isNotBlank()) setAppPackageName(packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        val callbackAction = "$ACTION_PREFIX$sessionId"
        val resultDeferred = CompletableDeferred<Pair<Int, String>>()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != callbackAction) return
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                if (!resultDeferred.isCompleted) {
                    resultDeferred.complete(status to msg)
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(callbackAction),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        var session: PackageInstaller.Session? = null
        try {
            session = installer.openSession(sessionId)
            session.openWrite("base.apk", 0L, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
                session.fsync(out)
            }

            val callbackIntent = Intent(callbackAction).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, flags)
            session.commit(pendingIntent.intentSender)
            session.close()
            session = null

            return withTimeoutOrNull(120_000L) { resultDeferred.await() }
                ?: (PackageInstaller.STATUS_FAILURE to "Timeout menunggu hasil PackageInstaller")
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            runCatching { session?.close() }
            return PackageInstaller.STATUS_FAILURE to (t.message ?: "Error PackageInstaller")
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}
