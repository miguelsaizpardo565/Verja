package com.saizpardo.portero

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class CallVideoItem(
    val id: String,
    val name: String,
    val displayLabel: String,
    val streamUrl: String
)

object DriveCallsRepository {

    private data class DriveConfig(
        val folderId: String,
        val apiKey: String,
        val clientId: String,
        val clientSecret: String,
        val refreshToken: String
    )

    private fun loadConfig(context: Context): DriveConfig {
        val appCtx = context.applicationContext
        return DriveConfig(
            folderId = appCtx.getString(R.string.drive_folder_id).trim(),
            apiKey = appCtx.getString(R.string.drive_api_key).trim(),
            clientId = appCtx.getString(R.string.drive_oauth_client_id).trim(),
            clientSecret = appCtx.getString(R.string.drive_oauth_client_secret).trim(),
            refreshToken = appCtx.getString(R.string.drive_oauth_refresh_token).trim()
        )
    }

    suspend fun fetchRecentCalls(context: Context): Result<List<CallVideoItem>> =
        withContext(Dispatchers.IO) {
            try {
                val cfg = loadConfig(context)
                val query = "'${cfg.folderId}' in parents and mimeType = 'video/mp4' and trashed = false"
                val endpoint = Uri.Builder()
                    .scheme("https")
                    .authority("www.googleapis.com")
                    .path("drive/v3/files")
                    .appendQueryParameter("q", query)
                    .appendQueryParameter("fields", "files(id,name,createdTime)")
                    .appendQueryParameter("pageSize", "100")
                    .appendQueryParameter("key", cfg.apiKey)
                    .build()
                    .toString()

                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }

                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Error Drive API ($code): $body")
                    )
                }

                val root = JSONObject(body)
                val filesArray = root.optJSONArray("files")
                    ?: return@withContext Result.success(emptyList())

                val items = mutableListOf<CallVideoItem>()
                for (i in 0 until filesArray.length()) {
                    val obj = filesArray.getJSONObject(i)
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isBlank() || name.isBlank()) continue

                    val streamUrl =
                        "https://www.googleapis.com/drive/v3/files/$id?alt=media&key=${cfg.apiKey}"
                    items.add(
                        CallVideoItem(
                            id = id,
                            name = name,
                            displayLabel = formatCallLabelFromFilename(name),
                            streamUrl = streamUrl
                        )
                    )
                }

                Result.success(items.sortedByDescending { it.name })
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun deleteCallVideo(context: Context, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (fileId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("ID de archivo vacío"))
            }

            val cfg = loadConfig(context)
            val accessToken = refreshAccessToken(cfg).getOrElse {
                return@withContext Result.failure(it)
            }

            try {
                val conn = (URL("https://www.googleapis.com/drive/v3/files/$fileId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    setRequestProperty("Authorization", "Bearer $accessToken")
                    connectTimeout = 10_000
                    readTimeout = 10_000
                }

                val code = conn.responseCode
                val errBody = if (code !in 200..299) {
                    conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                } else {
                    ""
                }
                conn.disconnect()

                if (code in 200..299) {
                    Result.success(Unit)
                } else {
                    Result.failure(IllegalStateException("Error al borrar en Drive ($code): $errBody"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun refreshAccessToken(cfg: DriveConfig): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val formBody = listOf(
                    "client_id" to Uri.encode(cfg.clientId),
                    "client_secret" to Uri.encode(cfg.clientSecret),
                    "refresh_token" to Uri.encode(cfg.refreshToken),
                    "grant_type" to "refresh_token"
                ).joinToString("&") { (k, v) -> "$k=$v" }

                val conn = (URL("https://oauth2.googleapis.com/token").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    outputStream.bufferedWriter().use { it.write(formBody) }
                }

                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                conn.disconnect()

                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Error refrescando token ($code): $body")
                    )
                }

                val token = JSONObject(body).optString("access_token")
                if (token.isBlank()) {
                    Result.failure(IllegalStateException("Respuesta sin access_token"))
                } else {
                    Result.success(token)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun formatCallLabelFromFilename(filename: String): String {
        val base = filename.substringBeforeLast('.')
        val regex = Regex("""(\d{4})[-_]?(\d{2})[-_]?(\d{2})[T_-](\d{2})[-_:]?(\d{2})(?:[-_:]?(\d{2}))?""")
        val match = regex.find(base)
        return if (match != null) {
            val (y, m, d, hh, mm, ss) = match.destructured
            val hora = if (ss.isNotEmpty()) "$hh:$mm:$ss" else "$hh:$mm"
            "Llamada verja · $d/$m/$y $hora"
        } else {
            base
        }
    }
}