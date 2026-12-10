package com.saizpardo.portero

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

    // Sustituye por el ID de la carpeta "videos-portero-cantueso" (el tramo tras /folders/ en su URL)
    private const val FOLDER_ID = "1A5MvTTcjg5Qy-S1-nOEld8XPhkBVKd7U"

    // API Key de Google Cloud con "Google Drive API" habilitada
    private const val API_KEY = "AIzaSyBH76KID8_yKp7NPsvf32q5JurJQqBmqKA"

    suspend fun fetchRecentCalls(): Result<List<CallVideoItem>> = withContext(Dispatchers.IO) {
        try {
            val query = "'$FOLDER_ID' in parents and mimeType = 'video/mp4' and trashed = false"
            val endpoint = Uri.Builder()
                .scheme("https")
                .authority("www.googleapis.com")
                .path("drive/v3/files")
                .appendQueryParameter("q", query)
                .appendQueryParameter("fields", "files(id,name,createdTime)")
                .appendQueryParameter("pageSize", "100")
                .appendQueryParameter("key", API_KEY)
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
            val filesArray = root.optJSONArray("files") ?: return@withContext Result.success(emptyList())

            val items = mutableListOf<CallVideoItem>()
            for (i in 0 until filesArray.length()) {
                val obj = filesArray.getJSONObject(i)
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue

                val streamUrl = "https://www.googleapis.com/drive/v3/files/$id?alt=media&key=$API_KEY"
                items.add(
                    CallVideoItem(
                        id = id,
                        name = name,
                        displayLabel = formatCallLabelFromFilename(name),
                        streamUrl = streamUrl
                    )
                )
            }

            // Ordenar del más reciente al más antiguo usando fecha/hora en el nombre
            val sorted = items.sortedByDescending { it.name }
            Result.success(sorted)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun formatCallLabelFromFilename(filename: String): String {
        val base = filename.substringBeforeLast('.')
        // Busca patrones tipo 2026-12-09_21-00-25 o 20261209_210025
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