package com.example.recitationofwords.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object WebDavHelper {
    private const val BACKUP_FILENAME = "recitation_words_backup.json"

    private fun getFullUrl(baseUrl: String): String {
        var trimmed = baseUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed = "https://$trimmed"
        }
        return if (trimmed.endsWith("/")) {
            "$trimmed$BACKUP_FILENAME"
        } else {
            "$trimmed/$BACKUP_FILENAME"
        }
    }

    suspend fun uploadBackup(
        baseUrl: String,
        username: String,
        password: String,
        jsonContent: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val fullUrl = getFullUrl(baseUrl)
            val url = URL(fullUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "PUT"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")

            // Setup Basic Authentication
            val auth = "$username:$password"
            val authHeader = "Basic " + Base64.encodeToString(auth.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            connection.setRequestProperty("Authorization", authHeader)

            connection.outputStream.use { os ->
                OutputStreamWriter(os, Charsets.UTF_8).use { writer ->
                    writer.write(jsonContent)
                }
            }

            val responseCode = connection.responseCode
            if (responseCode in 200..299) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("HTTP error code: $responseCode - ${connection.responseMessage}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadBackup(
        baseUrl: String,
        username: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val fullUrl = getFullUrl(baseUrl)
            val url = URL(fullUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000

            // Setup Basic Authentication
            val auth = "$username:$password"
            val authHeader = "Basic " + Base64.encodeToString(auth.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            connection.setRequestProperty("Authorization", authHeader)

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                Result.failure(Exception("未在 WebDAV 服务器上找到备份文件。请先备份。"))
            } else if (responseCode in 200..299) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                val content = reader.use { it.readText() }
                Result.success(content)
            } else {
                Result.failure(Exception("HTTP error code: $responseCode - ${connection.responseMessage}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
