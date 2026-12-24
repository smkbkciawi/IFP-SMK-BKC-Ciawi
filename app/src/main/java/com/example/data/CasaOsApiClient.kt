package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>()
    data class NetworkError(val message: String) : ApiResult<Nothing>()
}

/**
 * Hybrid HTTP client for communicating with the self-hosted CasaOS IFP Guard server
 * (both public HTTPS via Cloudflare Tunnel and local school LAN fallback).
 */
class CasaOsApiClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val anyJsonAdapter = moshi.adapter(Any::class.java)

    // Generous timeout for public HTTPS / Cloudflare Tunnel on school Wi-Fi or cellular
    private val primaryClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8000, TimeUnit.MILLISECONDS)
        .readTimeout(12000, TimeUnit.MILLISECONDS)
        .writeTimeout(12000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Fast timeout for private LAN fallback (192.168.x.x / 10.x.x.x) so off-campus devices fail fast
    private val lanClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3000, TimeUnit.MILLISECONDS)
        .readTimeout(5000, TimeUnit.MILLISECONDS)
        .writeTimeout(5000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    fun isValidServerUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        return (parsed.scheme == "http" || parsed.scheme == "https") && parsed.host.isNotBlank()
    }

    private fun isPrivateLanUrl(url: String): Boolean {
        val host = url.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.matches(Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\..*"))
    }

    suspend fun pingHealth(baseUrl: String, apiToken: String): ApiResult<HealthResponse> {
        return get(baseUrl, "/api/health", apiToken, HealthResponse::class.java)
    }

    suspend fun fetchClasses(baseUrl: String, apiToken: String): ApiResult<ClassesListResponse> {
        return get(baseUrl, "/api/classes", apiToken, ClassesListResponse::class.java)
    }

    suspend fun upsertClass(
        baseUrl: String,
        apiToken: String,
        entry: ClassRoomEntry
    ): ApiResult<ClassesListResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/classes",
            apiToken = apiToken,
            bodyObj = entry,
            bodyClass = ClassRoomEntry::class.java,
            responseClass = ClassesListResponse::class.java
        )
    }

    suspend fun deleteClass(
        baseUrl: String,
        apiToken: String,
        classId: String
    ): ApiResult<ClassesListResponse> = withContext(Dispatchers.IO) {
        val safeId = sanitizePathSegment(classId)
        val url = buildEndpointUrl(baseUrl, "/api/classes/$safeId")
            ?: return@withContext ApiResult.NetworkError("URL server CasaOS tidak valid.")
        val requestBuilder = Request.Builder().url(url).delete()
        if (apiToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
        }
        executeRequest(requestBuilder.build(), ClassesListResponse::class.java)
    }

    suspend fun pairDevice(
        baseUrl: String,
        apiToken: String,
        className: String
    ): ApiResult<PairResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/pair",
            apiToken = apiToken,
            bodyObj = PairRequest(className = className.trim()),
            bodyClass = PairRequest::class.java,
            responseClass = PairResponse::class.java
        )
    }

    suspend fun fullSync(
        baseUrl: String,
        apiToken: String,
        request: FullSyncRequest
    ): ApiResult<FullSyncResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/sync",
            apiToken = apiToken,
            bodyObj = request,
            bodyClass = FullSyncRequest::class.java,
            responseClass = FullSyncResponse::class.java
        )
    }

    suspend fun fetchDevices(baseUrl: String, apiToken: String): ApiResult<DevicesListResponse> {
        return get(baseUrl, "/api/devices", apiToken, DevicesListResponse::class.java)
    }

    suspend fun fetchDeviceStatus(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String? = null,
        appVersionCode: Int? = null,
        appVersionName: String? = null,
        isDeviceOwner: Boolean? = null
    ): ApiResult<DeviceStatusDto> {
        val safeId = sanitizePathSegment(deviceId)
        val params = mutableListOf<String>()
        roomName?.trim()?.takeIf { it.isNotBlank() }?.let {
            params.add("roomName=${java.net.URLEncoder.encode(it, "UTF-8")}")
        }
        if (appVersionCode != null && appVersionCode > 0) {
            params.add("appVersionCode=$appVersionCode")
        }
        appVersionName?.trim()?.takeIf { it.isNotBlank() }?.let {
            params.add("appVersionName=${java.net.URLEncoder.encode(it, "UTF-8")}")
        }
        if (isDeviceOwner != null) {
            params.add("deviceOwner=${if (isDeviceOwner) 1 else 0}")
        }
        val query = if (params.isNotEmpty()) "?${params.joinToString("&")}" else ""
        return get(baseUrl, "/api/devices/$safeId/status$query", apiToken, DeviceStatusDto::class.java)
    }

    suspend fun verifyToken(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String?,
        token: String,
        durationMinutes: Int
    ): ApiResult<VerifyTokenResponse> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/verify",
            apiToken = apiToken,
            bodyObj = VerifyTokenRequest(
                token = token,
                durationMinutes = durationMinutes,
                roomName = roomName
            ),
            bodyClass = VerifyTokenRequest::class.java,
            responseClass = VerifyTokenResponse::class.java
        )
    }

    suspend fun verifyRfid(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String?,
        rfidUid: String,
        durationMinutes: Int
    ): ApiResult<VerifyTokenResponse> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/rfid-unlock",
            apiToken = apiToken,
            bodyObj = VerifyRfidRequest(
                rfidUid = rfidUid,
                durationMinutes = durationMinutes,
                roomName = roomName
            ),
            bodyClass = VerifyRfidRequest::class.java,
            responseClass = VerifyTokenResponse::class.java
        )
    }

    suspend fun qrUnlock(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        timeSlot: Long,
        signatureHex: String,
        durationMinutes: Int,
        teacherName: String? = null
    ): ApiResult<DeviceStatusDto> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/qr-unlock",
            apiToken = apiToken,
            bodyObj = QrUnlockRequest(
                timeSlot = timeSlot,
                signatureHex = signatureHex,
                durationMinutes = durationMinutes,
                teacherName = teacherName
            ),
            bodyClass = QrUnlockRequest::class.java,
            responseClass = DeviceStatusDto::class.java
        )
    }

    suspend fun remoteUnlock(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String?,
        durationMinutes: Int,
        teacherName: String? = null
    ): ApiResult<DeviceStatusDto> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/unlock",
            apiToken = apiToken,
            bodyObj = RemoteUnlockRequest(
                durationMinutes = durationMinutes,
                roomName = roomName,
                teacherName = teacherName
            ),
            bodyClass = RemoteUnlockRequest::class.java,
            responseClass = DeviceStatusDto::class.java
        )
    }

    suspend fun remoteLock(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String?,
        reason: String = "teacher_lock"
    ): ApiResult<DeviceStatusDto> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/lock",
            apiToken = apiToken,
            bodyObj = RemoteLockRequest(reason = reason, roomName = roomName),
            bodyClass = RemoteLockRequest::class.java,
            responseClass = DeviceStatusDto::class.java
        )
    }

    suspend fun reportManagedAppStatus(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        request: ManagedAppReportRequest
    ): ApiResult<SimpleOkResponse> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/managed-apps/report",
            apiToken = apiToken,
            bodyObj = request,
            bodyClass = ManagedAppReportRequest::class.java,
            responseClass = SimpleOkResponse::class.java
        )
    }

    suspend fun lockAllDevices(
        baseUrl: String,
        apiToken: String,
        reason: String = "emergency_lock_all"
    ): ApiResult<LockAllResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/lock-all",
            apiToken = apiToken,
            bodyObj = RemoteLockRequest(reason = reason),
            bodyClass = RemoteLockRequest::class.java,
            responseClass = LockAllResponse::class.java
        )
    }

    suspend fun fetchTeachers(baseUrl: String, apiToken: String): ApiResult<TeachersListResponse> {
        return get(baseUrl, "/api/teachers", apiToken, TeachersListResponse::class.java)
    }

    suspend fun upsertTeacher(
        baseUrl: String,
        apiToken: String,
        entry: TeacherEntry
    ): ApiResult<TeachersListResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/teachers",
            apiToken = apiToken,
            bodyObj = entry,
            bodyClass = TeacherEntry::class.java,
            responseClass = TeachersListResponse::class.java
        )
    }

    suspend fun deleteTeacher(
        baseUrl: String,
        apiToken: String,
        teacherId: String
    ): ApiResult<TeachersListResponse> = withContext(Dispatchers.IO) {
        val safeId = sanitizePathSegment(teacherId)
        val url = buildEndpointUrl(baseUrl, "/api/teachers/$safeId")
            ?: return@withContext ApiResult.NetworkError("URL server CasaOS tidak valid.")
        val requestBuilder = Request.Builder().url(url).delete()
        if (apiToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
        }
        executeRequest(requestBuilder.build(), TeachersListResponse::class.java)
    }

    suspend fun teacherLogin(
        baseUrl: String,
        apiToken: String,
        username: String,
        password: String
    ): ApiResult<TeacherLoginResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/teachers/login",
            apiToken = apiToken,
            bodyObj = TeacherLoginRequest(username = username.trim(), password = password.trim()),
            bodyClass = TeacherLoginRequest::class.java,
            responseClass = TeacherLoginResponse::class.java
        )
    }

    suspend fun sendAlerts(
        baseUrl: String,
        apiToken: String,
        alerts: List<SecurityAlertEvent>
    ): ApiResult<AlertsBatchResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/alerts",
            apiToken = apiToken,
            bodyObj = AlertsBatchRequest(alerts = alerts),
            bodyClass = AlertsBatchRequest::class.java,
            responseClass = AlertsBatchResponse::class.java
        )
    }

    suspend fun fetchSupportMessages(
        baseUrl: String,
        apiToken: String
    ): ApiResult<SupportMessagesResponse> {
        return get(baseUrl, "/api/support/messages", apiToken, SupportMessagesResponse::class.java)
    }

    suspend fun sendSupportMessage(
        baseUrl: String,
        apiToken: String,
        text: String,
        roomName: String,
        teacherName: String,
        teacherUsername: String
    ): ApiResult<SendSupportMessageResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/support/messages",
            apiToken = apiToken,
            bodyObj = SendSupportMessageRequest(
                text = text.trim(),
                roomName = roomName.trim(),
                teacherName = teacherName.trim(),
                teacherUsername = teacherUsername.trim()
            ),
            bodyClass = SendSupportMessageRequest::class.java,
            responseClass = SendSupportMessageResponse::class.java
        )
    }

    suspend fun redeemPairingCode(
        baseUrl: String,
        code: String,
        className: String = ""
    ): ApiResult<PairingRedeemResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/pairing/redeem",
            apiToken = "",
            bodyObj = PairingRedeemRequest(
                code = code.filter { it.isDigit() }.take(6),
                className = className.trim()
            ),
            bodyClass = PairingRedeemRequest::class.java,
            responseClass = PairingRedeemResponse::class.java
        )
    }

    suspend fun fetchTeacherSync(
        baseUrl: String,
        bearerToken: String
    ): ApiResult<TeacherSyncResponse> {
        return get(baseUrl, "/api/teacher/sync", bearerToken, TeacherSyncResponse::class.java)
    }

    suspend fun fetchIfpTeacherMaterials(
        baseUrl: String,
        apiToken: String,
        teacherId: String
    ): ApiResult<TeacherMaterialsResponse> {
        val encoded = java.net.URLEncoder.encode(teacherId.trim(), "UTF-8")
        return get(
            baseUrl = baseUrl,
            path = "/api/ifp/teacher-materials?teacherId=$encoded",
            apiToken = apiToken,
            responseClass = TeacherMaterialsResponse::class.java
        )
    }

    suspend fun reportOtaResult(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String,
        status: String,
        message: String,
        appVersionCode: Int
    ): ApiResult<OtaReportResponse> {
        return post(
            baseUrl = baseUrl,
            path = "/api/ota/report",
            apiToken = apiToken,
            bodyObj = OtaReportRequest(
                deviceId = deviceId,
                roomName = roomName,
                status = status,
                message = message,
                appVersionCode = appVersionCode
            ),
            bodyClass = OtaReportRequest::class.java,
            responseClass = OtaReportResponse::class.java
        )
    }

    suspend fun setDeviceGuardEnabled(
        baseUrl: String,
        apiToken: String,
        deviceId: String,
        roomName: String,
        enabled: Boolean,
        reason: String = "ifp_switch"
    ): ApiResult<GuardToggleResponse> {
        val safeId = sanitizePathSegment(deviceId)
        return post(
            baseUrl = baseUrl,
            path = "/api/devices/$safeId/guard-toggle",
            apiToken = apiToken,
            bodyObj = GuardToggleRequest(
                enabled = enabled,
                roomName = roomName,
                reason = reason
            ),
            bodyClass = GuardToggleRequest::class.java,
            responseClass = GuardToggleResponse::class.java
        )
    }

    private suspend fun <R> get(
        baseUrl: String,
        path: String,
        apiToken: String,
        responseClass: Class<R>
    ): ApiResult<R> = withContext(Dispatchers.IO) {
        val url = buildEndpointUrl(baseUrl, path)
            ?: return@withContext ApiResult.NetworkError("URL server CasaOS tidak valid.")

        val requestBuilder = Request.Builder().url(url).get()
        if (apiToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
        }
        executeRequest(requestBuilder.build(), responseClass)
    }

    private suspend fun <B, R> post(
        baseUrl: String,
        path: String,
        apiToken: String,
        bodyObj: B,
        bodyClass: Class<B>,
        responseClass: Class<R>
    ): ApiResult<R> = withContext(Dispatchers.IO) {
        val url = buildEndpointUrl(baseUrl, path)
            ?: return@withContext ApiResult.NetworkError("URL server CasaOS tidak valid.")

        val bodyJson = moshi.adapter(bodyClass).toJson(bodyObj)
        val requestBody = bodyJson.toRequestBody(jsonMediaType)
        val requestBuilder = Request.Builder().url(url).post(requestBody)
        if (apiToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${apiToken.trim()}")
        }
        executeRequest(requestBuilder.build(), responseClass)
    }

    internal fun <R> parseJsonNullSafe(rawBody: String, responseClass: Class<R>): R? {
        if (rawBody.isBlank()) return null
        val adapter = moshi.adapter(responseClass)
        val sanitized = runCatching {
            val generic = anyJsonAdapter.fromJson(rawBody) ?: return@runCatching null
            stripNullMapValues(generic)
        }.getOrNull()
        if (sanitized != null) {
            val fromSanitized = runCatching { adapter.fromJsonValue(sanitized) }.getOrNull()
            if (fromSanitized != null) return fromSanitized
        }
        return adapter.fromJson(rawBody)
    }

    private fun stripNullMapValues(value: Any?): Any? = when (value) {
        is Map<*, *> -> {
            val clean = LinkedHashMap<Any?, Any?>(value.size)
            for ((k, v) in value) {
                if (v != null) {
                    clean[k] = stripNullMapValues(v)
                }
            }
            clean
        }
        is List<*> -> value.mapNotNull { item ->
            if (item == null) null else stripNullMapValues(item)
        }
        else -> value
    }

    private fun <R> executeRequest(request: Request, responseClass: Class<R>): ApiResult<R> {
        val activeClient = if (isPrivateLanUrl(request.url.toString())) lanClient else primaryClient
        return try {
            activeClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverErr = runCatching {
                        val m = anyJsonAdapter.fromJson(rawBody) as? Map<*, *>
                        m?.get("error")?.toString()?.takeIf { it.isNotBlank() }
                    }.getOrNull()
                    return ApiResult.HttpError(
                        code = response.code,
                        message = serverErr ?: "Server merespons kode ${response.code}"
                    )
                }
                val parsed = parseJsonNullSafe(rawBody, responseClass)
                if (parsed != null) {
                    ApiResult.Success(parsed)
                } else {
                    ApiResult.NetworkError("Format respons server tidak dikenali.")
                }
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.NetworkError("Timeout menghubungi server CasaOS (jaringan lambat / server sibuk).")
        } catch (_: UnknownHostException) {
            ApiResult.NetworkError("Domain server tidak ditemukan (cek DNS / koneksi internet).")
        } catch (_: SSLException) {
            ApiResult.NetworkError("Koneksi HTTPS gagal (cek tanggal & jam perangkat IFP).")
        } catch (_: ConnectException) {
            ApiResult.NetworkError("Koneksi ditolak server CasaOS (pastikan container ifp-bkc menyala).")
        } catch (e: IOException) {
            ApiResult.NetworkError("Server CasaOS tidak dapat dijangkau (${e.javaClass.simpleName}).")
        } catch (e: Exception) {
            ApiResult.NetworkError("Gagal membaca respons server (${e.javaClass.simpleName}: ${e.message?.take(60) ?: "unknown"}).")
        }
    }

    private fun buildEndpointUrl(baseUrl: String, path: String): String? {
        val normalized = baseUrl.trim().trimEnd('/')
        if (!isValidServerUrl(normalized)) return null
        return "$normalized$path"
    }

    private fun sanitizePathSegment(segment: String): String {
        return segment.trim().replace(Regex("[^A-Za-z0-9_-]"), "-").ifBlank { "IFP-DEFAULT" }
    }
}
