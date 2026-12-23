package com.example.data

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Manages personal per-teacher materials on the 75" Hisense IFP:
 * 1. App-private Smart Cache (`filesDir/teacher_materials/<teacherId>/`) with 500 MB LRU cap
 *    — instant offline reopening ("Siap Offline") and invisible to students browsing File Manager.
 * 2. Native open via `FileProvider` + `Intent.ACTION_VIEW` (or browser for web links).
 * 3. Optional one-tap export "Simpan ke Berkas IFP" to `Download/IFP SMK BKC/<Folder>/<File>`
 *    using zero-permission `MediaStore.Downloads` on Android 10–13+.
 * 4. Automatic deletion of `secretAutoClean` cached files when the teacher locks the IFP session.
 */
object TeacherMaterialManager {

    private const val ROOT_CACHE_DIR = "teacher_materials"
    private const val MAX_SMART_CACHE_BYTES = 500L * 1024L * 1024L // 500 MB LRU cap
    private const val PREFS_NAME = "ifp_teacher_materials_meta"
    private const val KEY_RECENT_PREFIX = "recent_ids_"
    private const val MAX_RECENT_ITEMS = 12

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val lanDownloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun sanitizeSegment(raw: String, fallback: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.')
        return cleaned.take(64).ifBlank { fallback }
    }

    private fun sanitizeFolderDisplayName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(48).ifBlank { "Umum" }
    }

    private fun teacherCacheDir(context: Context, teacherId: String): File {
        val safeTid = sanitizeSegment(teacherId, "guru")
        val dir = File(File(context.filesDir, ROOT_CACHE_DIR), safeTid)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun cacheFileForItem(context: Context, teacherId: String, item: TeacherMaterialItemDto): File {
        val safeId = sanitizeSegment(item.id, "mat")
        val rawName = item.fileName.ifBlank { "${item.title}.${item.ext.ifBlank { "bin" }}" }
        val safeFileName = sanitizeSegment(rawName, "materi.bin")
        return File(teacherCacheDir(context, teacherId), "${safeId}__${safeFileName}")
    }

    fun isCachedOffline(context: Context, teacherId: String, item: TeacherMaterialItemDto): Boolean {
        if (item.kind == "link" || teacherId.isBlank() || item.id.isBlank()) return false
        val file = cacheFileForItem(context, teacherId, item)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        if (item.sizeBytes > 0L && file.length() != item.sizeBytes) return false
        return true
    }

    fun getCachedMaterialIds(
        context: Context,
        teacherId: String,
        items: List<TeacherMaterialItemDto>
    ): Set<String> {
        if (teacherId.isBlank()) return emptySet()
        return items.filter { isCachedOffline(context, teacherId, it) }.map { it.id }.toSet()
    }

    fun getRecentMaterialIds(context: Context, teacherId: String): List<String> {
        if (teacherId.isBlank()) return emptyList()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_RECENT_PREFIX${sanitizeSegment(teacherId, "guru")}", "").orEmpty()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    fun recordRecentlyOpened(context: Context, teacherId: String, materialId: String) {
        if (teacherId.isBlank() || materialId.isBlank()) return
        val key = "$KEY_RECENT_PREFIX${sanitizeSegment(teacherId, "guru")}"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = getRecentMaterialIds(context, teacherId).filterNot { it == materialId }
        val updated = (listOf(materialId) + existing).take(MAX_RECENT_ITEMS)
        prefs.edit().putString(key, updated.joinToString(",")).apply()
    }

    /**
     * Deletes all cached files marked `secretAutoClean = true` for this teacher
     * immediately when the IFP session is locked or expires.
     */
    suspend fun cleanSecretMaterials(
        context: Context,
        teacherId: String,
        items: List<TeacherMaterialItemDto>
    ): Int = withContext(Dispatchers.IO) {
        if (teacherId.isBlank()) return@withContext 0
        var removed = 0
        val dir = teacherCacheDir(context, teacherId)
        items.filter { it.secretAutoClean && it.kind != "link" }.forEach { item ->
            val file = cacheFileForItem(context, teacherId, item)
            if (file.exists() && file.delete()) {
                removed++
            }
            val safePrefix = "${sanitizeSegment(item.id, "mat")}__"
            dir.listFiles()?.forEach { candidate ->
                if (candidate.name.startsWith(safePrefix) && candidate.delete()) {
                    removed++
                }
            }
        }
        removed
    }

    /**
     * Prunes cached files whose material IDs were deleted by the teacher in Portal Guru.
     */
    suspend fun pruneDeletedMaterials(
        context: Context,
        teacherId: String,
        currentItems: List<TeacherMaterialItemDto>
    ) = withContext(Dispatchers.IO) {
        if (teacherId.isBlank()) return@withContext
        val dir = teacherCacheDir(context, teacherId)
        val activePrefixes = currentItems.map { "${sanitizeSegment(it.id, "mat")}__" }.toSet()
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part")) {
                file.delete()
            } else if (activePrefixes.none { file.name.startsWith(it) }) {
                file.delete()
            }
        }
    }

    private fun enforceSmartCacheLruCap(context: Context) {
        val root = File(context.filesDir, ROOT_CACHE_DIR)
        if (!root.exists()) return
        val allFiles = root.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }.toList()
        var totalBytes = allFiles.sumOf { it.length() }
        if (totalBytes <= MAX_SMART_CACHE_BYTES) return
        val oldestFirst = allFiles.sortedBy { it.lastModified() }
        for (file in oldestFirst) {
            if (totalBytes <= (MAX_SMART_CACHE_BYTES * 85L) / 100L) break
            val len = file.length()
            if (file.delete()) {
                totalBytes -= len
            }
        }
    }

    private fun isPrivateLanUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("://192.168.") ||
            lower.contains("://10.") ||
            lower.contains("://127.") ||
            lower.contains("://localhost")
    }

    private fun buildPreferredBaseUrls(serverBaseUrls: List<String>): List<String> {
        val clean = serverBaseUrls.map { it.trim().trimEnd('/') }.filter { it.startsWith("http") }.distinct()
        val lanFirst = clean.filter { isPrivateLanUrl(it) }
        val publicNext = clean.filterNot { isPrivateLanUrl(it) }
        return lanFirst + publicNext
    }

    private fun ensureMaterialDownloadedSync(
        context: Context,
        teacherId: String,
        item: TeacherMaterialItemDto,
        serverBaseUrls: List<String>,
        apiToken: String
    ): Result<File> {
        val targetFile = cacheFileForItem(context, teacherId, item)
        if (isCachedOffline(context, teacherId, item)) {
            targetFile.setLastModified(System.currentTimeMillis())
            return Result.success(targetFile)
        }

        val relPath = item.downloadPath.trim().takeIf { it.startsWith("/") }
            ?: "/api/ifp/teacher-materials/${Uri.encode(teacherId.trim())}/${Uri.encode(item.id.trim())}/download"

        val candidates = buildPreferredBaseUrls(serverBaseUrls)
        if (candidates.isEmpty()) {
            return Result.failure(IllegalStateException("URL server sekolah belum dikonfigurasi."))
        }

        var lastError = "Gagal mengunduh materi dari server CasaOS."
        for (baseUrl in candidates) {
            val fullUrl = "$baseUrl$relPath"
            val client = if (isPrivateLanUrl(baseUrl)) lanDownloadClient else downloadClient
            val reqBuilder = Request.Builder().url(fullUrl).get()
            if (apiToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
            }
            val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
            try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "Server merespons kode ${response.code}"
                        return@use
                    }
                    val body = response.body ?: run {
                        lastError = "Respons file kosong dari server."
                        return@use
                    }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var totalRead = 0L
                    FileOutputStream(partFile).use { out ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                totalRead += read
                            }
                        }
                    }
                    if (totalRead <= 0L) {
                        partFile.delete()
                        lastError = "File yang diunduh kosong (0 byte)."
                        return@use
                    }
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (item.sha256.isNotBlank() && !actualSha.equals(item.sha256.trim(), ignoreCase = true)) {
                        partFile.delete()
                        lastError = "Checksum SHA-256 file tidak cocok (unduhan terputus)."
                        return@use
                    }
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    targetFile.setLastModified(System.currentTimeMillis())
                    enforceSmartCacheLruCap(context)
                    return Result.success(targetFile)
                }
            } catch (e: Exception) {
                partFile.delete()
                lastError = e.message?.take(80) ?: "Koneksi ke server sekolah gagal."
            }
        }
        return Result.failure(IllegalStateException(lastError))
    }

    /**
     * Downloads (or reuses Smart Cache) and opens a material using the native Android app
     * on the Hisense IFP (WPS Office, PDF Viewer, Gallery, Video Player, Browser, etc.).
     */
    suspend fun downloadAndOpenMaterial(
        context: Context,
        teacherId: String,
        item: TeacherMaterialItemDto,
        serverBaseUrls: List<String>,
        apiToken: String
    ): Result<String> {
        if (item.kind == "link") {
            val cleanUrl = item.url.trim()
            if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
                !cleanUrl.startsWith("https://", ignoreCase = true)
            ) {
                return Result.failure(IllegalArgumentException("Tautan materi tidak valid."))
            }
            recordRecentlyOpened(context, teacherId, item.id)
            return withContext(Dispatchers.Main) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    "Membuka tautan: ${item.title}"
                }.recoverCatching {
                    throw IllegalStateException("Tidak ada browser di IFP untuk membuka tautan ini.")
                }
            }
        }

        val wasCached = isCachedOffline(context, teacherId, item)
        val fileResult = withContext(Dispatchers.IO) {
            ensureMaterialDownloadedSync(context, teacherId, item, serverBaseUrls, apiToken)
        }
        val localFile = fileResult.getOrElse { return Result.failure(it) }
        recordRecentlyOpened(context, teacherId, item.id)

        val resolvedMime = resolveMimeType(item)
        return withContext(Dispatchers.Main) {
            runCatching {
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    localFile
                )
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, resolvedMime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(viewIntent)
                } catch (_: ActivityNotFoundException) {
                    val fallback = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(contentUri, "*/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val chooser = Intent.createChooser(fallback, "Buka ${item.title} dengan...").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                }
                if (wasCached) {
                    "Membuka dari Smart Cache (Offline): ${item.title}"
                } else {
                    "Materi diunduh & dibuka: ${item.title}"
                }
            }.recoverCatching { err ->
                if (err is ActivityNotFoundException) {
                    throw IllegalStateException(
                        "Belum ada aplikasi di IFP untuk membuka format .${item.ext.ifBlank { "file" }} · Pasang WPS Office / PDF Viewer via Admin."
                    )
                }
                throw err
            }
        }
    }

    /**
     * Exports a material permanently to public IFP Downloads (`Download/IFP SMK BKC/<Folder>/<File>`)
     * using zero-permission MediaStore.Downloads on Android 10–13+ (Google Play Policy compliant).
     */
    suspend fun saveMaterialToIfpDownloads(
        context: Context,
        teacherId: String,
        folderName: String,
        item: TeacherMaterialItemDto,
        serverBaseUrls: List<String>,
        apiToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (item.kind == "link") {
            return@withContext Result.failure(IllegalArgumentException("Tautan web tidak perlu disimpan ke berkas IFP."))
        }
        val localFile = ensureMaterialDownloadedSync(context, teacherId, item, serverBaseUrls, apiToken)
            .getOrElse { return@withContext Result.failure(it) }

        val safeFolder = sanitizeFolderDisplayName(folderName)
        val displayFileName = item.fileName.trim()
            .ifBlank { "${item.title.trim().ifBlank { "Materi" }}.${item.ext.ifBlank { "bin" }}" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val mime = resolveMimeType(item)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_DOWNLOADS}/IFP SMK BKC/$safeFolder"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayFileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, relPath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Gagal membuat berkas di folder Download IFP."))
            try {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    FileInputStream(localFile).use { input ->
                        input.copyTo(out, bufferSize = 16 * 1024)
                    }
                } ?: throw IllegalStateException("Tidak bisa menulis berkas ke Download IFP.")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(insertedUri, doneValues, null, null)
                Result.success("Tersimpan di Berkas IFP: Download/IFP SMK BKC/$safeFolder/$displayFileName")
            } catch (e: Exception) {
                runCatching { resolver.delete(insertedUri, null, null) }
                Result.failure(IllegalStateException("Gagal menyimpan ke Berkas IFP: ${e.message ?: "error"}"))
            }
        } else {
            // App-scoped external downloads fallback for Android < 10 (still zero storage permissions)
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return@withContext Result.failure(IllegalStateException("Penyimpanan eksternal tidak tersedia."))
            val targetDir = File(File(baseDir, "IFP SMK BKC"), safeFolder).apply { mkdirs() }
            val outFile = File(targetDir, displayFileName)
            localFile.copyTo(outFile, overwrite = true)
            Result.success("Tersimpan di Berkas IFP: IFP SMK BKC/$safeFolder/$displayFileName")
        }
    }

    fun resolveMimeType(item: TeacherMaterialItemDto): String {
        val provided = item.mimeType.trim()
        if (provided.isNotBlank() && provided != "application/octet-stream") {
            return provided
        }
        return when (item.ext.trim().lowercase().removePrefix(".")) {
            "pdf" -> "application/pdf"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "txt" -> "text/plain"
            "zip" -> "application/zip"
            else -> "*/*"
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L -> "%.1f MB".format(safe / (1024.0 * 1024.0))
            safe >= 1024L -> "${(safe / 1024L).coerceAtLeast(1L)} KB"
            else -> "$safe B"
        }
    }
}
