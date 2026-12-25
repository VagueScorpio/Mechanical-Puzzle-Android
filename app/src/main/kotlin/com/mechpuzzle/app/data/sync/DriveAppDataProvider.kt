package com.mechpuzzle.app.data.sync

import android.app.Activity
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.mechpuzzle.app.data.local.SaveFileSerializer
import com.mechpuzzle.sim.model.SaveFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Google Drive REST API v3 `appDataFolder` provider storing a hidden `progress.json`
 * inside the user's private Drive AppData space using modern Android Identity AuthorizationClient.
 */
class DriveAppDataProvider : CloudSyncProvider {

    override val kind: CloudProviderKind = CloudProviderKind.GOOGLE_DRIVE_APPDATA

    @Volatile
    private var cachedAccessToken: String? = null

    private val driveJson = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class DriveFileItem(val id: String, val name: String = "")

    @Serializable
    private data class DriveFileListResponse(val files: List<DriveFileItem> = emptyList())

    override suspend fun isSignedIn(activity: Activity?): Boolean {
        if (!cachedAccessToken.isNullOrBlank()) return true
        val act = activity ?: return false
        return runCatching { requestAccessToken(act) != null }.getOrDefault(false)
    }

    override suspend fun signIn(activity: Activity): Result<String> = runCatching {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()
        val result = Identity.getAuthorizationClient(activity).authorize(request).await()
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
            if (pendingIntent != null) {
                activity.startIntentSenderForResult(
                    pendingIntent.intentSender,
                    REQUEST_CODE_DRIVE_AUTH,
                    null,
                    0,
                    0,
                    0
                )
            }
            error("Grant Google Drive AppData permission in the system prompt, then tap Sync again.")
        }
        val token = result.accessToken ?: error("Google Drive OAuth access token was unavailable.")
        cachedAccessToken = token
        "Google Drive Authorized"
    }

    override suspend fun downloadSaveFile(activity: Activity?): Result<SaveFile?> = withContext(Dispatchers.IO) {
        runCatching {
            val token = obtainToken(activity) ?: error("Sign in to Google Drive first.")
            val fileId = findProgressFileId(token) ?: return@runCatching null
            val raw = downloadFileContent(token, fileId)
            if (raw.isBlank()) null else SaveFileSerializer.decodeSaveFile(raw)
        }
    }

    override suspend fun uploadSaveFile(activity: Activity?, saveFile: SaveFile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = obtainToken(activity) ?: error("Sign in to Google Drive first.")
            val payload = SaveFileSerializer.encodeSaveFile(saveFile)
            val existingFileId = findProgressFileId(token)
            if (existingFileId == null) {
                createAppDataFile(token, payload)
            } else {
                updateAppDataFile(token, existingFileId, payload)
            }
        }
    }

    private suspend fun obtainToken(activity: Activity?): String? {
        cachedAccessToken?.let { return it }
        val act = activity ?: return null
        return requestAccessToken(act)?.also { cachedAccessToken = it }
    }

    private suspend fun requestAccessToken(activity: Activity): String? {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()
        val result = Identity.getAuthorizationClient(activity).authorize(request).await()
        if (result.hasResolution()) return null
        return result.accessToken
    }

    private fun findProgressFileId(accessToken: String): String? {
        val query = URLEncoder.encode("name='$PROGRESS_FILENAME' and trashed=false", "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&fields=files(id,name)&q=$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("Drive list failed with HTTP $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = driveJson.decodeFromString(DriveFileListResponse.serializer(), body)
            return parsed.files.firstOrNull()?.id
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadFileContent(accessToken: String, fileId: String): String {
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("Drive download failed with HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun createAppDataFile(accessToken: String, jsonPayload: String) {
        val boundary = "mech_puzzle_boundary_${System.currentTimeMillis()}"
        val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            val metadata = """{"name":"$PROGRESS_FILENAME","parents":["appDataFolder"]}"""
            val body = buildString {
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadata).append("\r\n")
                append("--").append(boundary).append("\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(jsonPayload).append("\r\n")
                append("--").append(boundary).append("--\r\n")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            if (code !in 200..299) error("Drive upload create failed with HTTP $code")
        } finally {
            conn.disconnect()
        }
    }

    private fun updateAppDataFile(accessToken: String, fileId: String, jsonPayload: String) {
        val url = URL("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "PATCH"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonPayload) }
            val code = conn.responseCode
            if (code !in 200..299) error("Drive upload update failed with HTTP $code")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val PROGRESS_FILENAME = "progress.json"
        const val REQUEST_CODE_DRIVE_AUTH = 9402
    }
}
