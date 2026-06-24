package com.example.numisedge.gemma

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadStatus {
    object Idle : DownloadStatus()
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long, val percent: Float) : DownloadStatus()
    object Success : DownloadStatus()
    data class Failure(val errorMsg: String) : DownloadStatus()
}

object ModelDownloader {
    private const val TAG = "ModelDownloader"
    private const val DOWNLOAD_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    private const val MODEL_FILENAME = "gemma-4-E2B-it.litertlm"
    private const val TEMP_FILENAME = "gemma-4-E2B-it.litertlm.tmp"

    fun downloadModel(context: Context): Flow<DownloadStatus> = flow {
        emit(DownloadStatus.Downloading(0L, 2588147712L, 0f))
        
        val targetFile = File(context.filesDir, MODEL_FILENAME)
        val tempFile = File(context.filesDir, TEMP_FILENAME)

        // Make sure parent dirs exist
        tempFile.parentFile?.mkdirs()

        var connection: HttpURLConnection? = null
        try {
            var urlString = DOWNLOAD_URL
            var redirectCount = 0
            var responseCode = -1

            // Follow HTTP redirects manually (Hugging Face redirects to S3/Cloudflare)
            while (redirectCount < 5) {
                Log.d(TAG, "Connecting to $urlString...")
                val url = URL(urlString)
                connection = url.openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.instanceFollowRedirects = true // Try auto-follow first

                responseCode = connection.responseCode
                Log.d(TAG, "Response code: $responseCode")

                if (responseCode == HttpURLConnection.HTTP_MOVED_TEMP || 
                    responseCode == HttpURLConnection.HTTP_MOVED_PERM || 
                    responseCode == 307 || responseCode == 308) {
                    val newUrl = connection.getHeaderField("Location")
                    Log.d(TAG, "Redirecting to $newUrl")
                    if (newUrl.isNullOrBlank()) {
                        throw Exception("Redirect header 'Location' is missing.")
                    }
                    urlString = newUrl
                    connection.disconnect()
                    redirectCount++
                } else {
                    break
                }
            }

            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw Exception("Server returned HTTP response code $responseCode")
            }

            val conn = connection ?: throw Exception("Connection not initialized")
            val totalBytes = conn.contentLength.toLong().takeIf { it > 0 } ?: 2588147712L
            Log.d(TAG, "Starting download. Total bytes to read: $totalBytes")

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024) // 64 KB buffer for fast reading
                    var bytesRead: Int
                    var totalBytesRead = 0L
                    var lastUpdateMillis = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead

                        val now = System.currentTimeMillis()
                        // Limit UI emission rate to not flood Compose recompositions
                        if (now - lastUpdateMillis > 200 || totalBytesRead == totalBytes) {
                            val percent = (totalBytesRead.toFloat() / totalBytes.toFloat()) * 100f
                            emit(DownloadStatus.Downloading(totalBytesRead, totalBytes, percent))
                            lastUpdateMillis = now
                        }
                    }
                }
            }

            // Successfully finished writing the whole file. Rename temp to final.
            if (tempFile.renameTo(targetFile)) {
                Log.i(TAG, "Model download successful, renamed to ${targetFile.absolutePath}")
                emit(DownloadStatus.Success)
            } else {
                // If rename failed, try copy & delete
                if (targetFile.exists()) targetFile.delete()
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
                Log.i(TAG, "Model download successful, copied to ${targetFile.absolutePath}")
                emit(DownloadStatus.Success)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Download failed", e)
            if (tempFile.exists()) {
                tempFile.delete()
            }
            emit(DownloadStatus.Failure(e.localizedMessage ?: "Unknown download error"))
        } finally {
            connection?.disconnect()
        }
    }.flowOn(Dispatchers.IO)
}
