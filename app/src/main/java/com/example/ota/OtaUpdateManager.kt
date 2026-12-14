package com.example.ota

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.kiosk.KioskController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val sha256: String,
    val sizeBytes: Long,
    val updatedAtMillis: Long,
    val autoUpdateEnabled: Boolean = true,
    val windowHoursWib: String = "15-22",
    val triggerId: Int = 0
)

/**
 * Handles private school OTA APK updates from CasaOS:
 * - On Device Owner IFP panels: downloads, verifies SHA-256, and silently replaces the APK via
 *   PackageInstaller with zero user prompts; OtaInstallResultReceiver restarts the lock screen
 *   automatically via MY_PACKAGE_REPLACED.
 * - On Teacher phones: downloads and launches the standard Android Update screen (in-place update
 *   without uninstalling the previous APK).
 */
object OtaUpdateManager {

    const val ACTION_OTA_INSTALL_RESULT = "com.example.action.OTA_INSTALL_RESULT"

    /**
     * Produces a concise, character-for-character identical build tag shown across APK screens
     * and Web Admin CasaOS (e.g., "v1.15 · BKC-115") so operators can verify updates at a glance.
     */
    fun formatVersionTag(versionName: String?, versionCode: Int): String {
        val cleanName = versionName
            ?.trim()
            ?.removePrefix("v")
            ?.removePrefix("V")
            ?.takeIf { it.isNotBlank() }
            ?: "1.$versionCode"
        return "v$cleanName · BKC-$versionCode"
    }

    fun currentAppVersionTag(): String =
        formatVersionTag(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun isWithinWibWindow(windowSpec: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val match = Regex("""^(\d{1,2})\s*-\s*(\d{1,2})$""").find(windowSpec.trim())
        val startHour = (match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 15).coerceIn(0, 24)
        val endHour = (match?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 22).coerceIn(0, 24)
        if (startHour == endHour || (startHour == 0 && endHour == 24)) return true

        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
            timeInMillis = nowMillis
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return if (startHour < endHour) {
            hour in startHour until endHour
        } else {
            hour >= startHour || hour < endHour
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        serverBaseUrls: List<String>,
        updatedAtMillis: Long,
        expectedSha256: String,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }
        val tmpFile = File(otaDir, "ifp-update.tmp")
        val targetFile = File(otaDir, "ifp-update.apk")

        var lastError: Throwable? = null
        val versionQuery = if (updatedAtMillis > 0L) "?v=$updatedAtMillis" else ""

        for (rawBase in serverBaseUrls) {
            val base = rawBase.trim().trimEnd('/')
            if (base.isBlank()) continue
            val url = "$base/download/apk$versionQuery"
            try {
                if (tmpFile.exists()) tmpFile.delete()
                val req = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build()

                downloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Server merespons HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Respons APK kosong")
                    val contentLength = body.contentLength()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var headerChecked = false
                    var lastReportedPct = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                if (!headerChecked) {
                                    headerChecked = true
                                    if (read < 2 || buffer[0].toInt() != 0x50 || buffer[1].toInt() != 0x4B) {
                                        throw IllegalStateException("File yang diunduh bukan APK Android valid")
                                    }
                                }
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                if (contentLength > 0L) {
                                    val pct = ((downloaded * 100L) / contentLength).toInt().coerceIn(0, 100)
                                    if (pct != lastReportedPct && (pct == 100 || pct - lastReportedPct >= 5)) {
                                        lastReportedPct = pct
                                        onProgress(pct)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded < 100_000L) {
                        throw IllegalStateException("Ukuran file APK terlalu kecil ($downloaded byte)")
                    }

                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    val cleanExpected = expectedSha256.trim().lowercase()
                    if (cleanExpected.length == 64 && actualSha != cleanExpected) {
                        throw IllegalStateException("Verifikasi SHA-256 APK tidak cocok (file terpotong)")
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(100)
                return@withContext Result.success(targetFile)
            } catch (t: Throwable) {
                lastError = t
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
            }
        }
        Result.failure(lastError ?: IllegalStateException("Gagal mengunduh APK dari server sekolah"))
    }

    /**
     * Silently installs an updated APK on Device Owner IFP panels with zero user interaction.
     */
    suspend fun installSilentlyAsDeviceOwner(context: Context, apkFile: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!KioskController.isDeviceOwner(context)) {
                return@withContext Result.failure(IllegalStateException("Perangkat belum berstatus Device Owner"))
            }
            if (!apkFile.exists() || apkFile.length() < 100_000L) {
                return@withContext Result.failure(IllegalStateException("File APK update tidak ditemukan"))
            }

            var session: PackageInstaller.Session? = null
            try {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(apkFile.length())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    }
                }
                val sessionId = installer.createSession(params)
                session = installer.openSession(sessionId)

                session.openWrite("base.apk", 0L, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { input ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                    }
                    session.fsync(out)
                }

                val callbackIntent = Intent(context, OtaInstallResultReceiver::class.java).apply {
                    action = ACTION_OTA_INSTALL_RESULT
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val statusPendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    flags
                )
                session.commit(statusPendingIntent.intentSender)
                session.close()
                session = null
                Result.success(Unit)
            } catch (t: Throwable) {
                runCatching { session?.abandon() }
                runCatching { session?.close() }
                Result.failure(t)
            }
        }

    /**
     * Launches Android's standard 1-tap Update screen on Teacher phones (in-place update, no uninstall).
     */
    fun launchInteractiveApkInstall(context: Context, apkFile: File): Result<Boolean> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(permIntent)
                return@runCatching false
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            true
        }
    }
}
