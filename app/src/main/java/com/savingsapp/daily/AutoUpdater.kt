package com.savingsapp.daily

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class UpdateInfo(val versionName: String, val versionCode: Int, val apkUrl: String)

data class UpdateState(
    val progress: Int = 0,
    val statusText: String = "Starting download..."
)

object AutoUpdater {
    private const val RELEASE_API =
        "https://api.github.com/repos/donyjoseph1990/savings-app/releases/latest"
    private const val STALL_TIMEOUT_MS = 45_000L

    @Volatile
    private var activeDownloadId: Long = -1L

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 8000
                readTimeout = 8000
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tagName = json.optString("tag_name", "")
                val remoteCode = tagName.substringAfterLast(".").toIntOrNull() ?: return@withContext null

                if (remoteCode > BuildConfig.VERSION_CODE) {
                    val assets = json.optJSONArray("assets") ?: return@withContext null
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk")) {
                            val url = asset.optString("browser_download_url")
                            if (url.isNotEmpty()) return@withContext UpdateInfo(tagName, remoteCode, url)
                        }
                    }
                }
                null
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun cancelActive(context: Context) {
        val id = activeDownloadId
        if (id != -1L) {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.remove(id)
            activeDownloadId = -1L
        }
    }

    fun openInBrowser(context: Context, apkUrl: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    private fun resolveFinalUrl(rawUrl: String): String {
        var current = rawUrl
        repeat(5) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val code = conn.responseCode
                if (code in 301..308) {
                    val loc = conn.getHeaderField("Location") ?: return rawUrl
                    current = URL(URL(current), loc).toString()
                } else if (code in 200..299) {
                    return current
                } else {
                    return rawUrl
                }
            } catch (_: Exception) {
                return rawUrl
            } finally {
                conn?.disconnect()
            }
        }
        return rawUrl
    }

    private fun formatMb(bytes: Long): String =
        String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Boolean = downloadAndInstallWithState(context, apkUrl) { state ->
        onProgress(state.progress)
    } == null

    suspend fun downloadAndInstallWithState(
        context: Context,
        apkUrl: String,
        onState: (UpdateState) -> Unit
    ): String? = withContext(Dispatchers.IO) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        var downloadId = -1L
        try {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return@withContext "Storage unavailable."
            val outFile = File(dir, "daily_savings_update.apk")
            if (outFile.exists()) outFile.delete()

            withContext(Dispatchers.Main) {
                onState(UpdateState(0, "Connecting to server..."))
            }
            val finalUrl = resolveFinalUrl(apkUrl)

            val request = DownloadManager.Request(Uri.parse(finalUrl))
                .setTitle("Daily Savings Update")
                .setDescription("Downloading latest version...")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    "daily_savings_update.apk"
                )
                .setAllowedNetworkTypes(
                    DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
                )
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            downloadId = dm.enqueue(request)
            activeDownloadId = downloadId

            var lastBytes = 0L
            var lastProgressTime = System.currentTimeMillis()

            while (true) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = dm.query(query)
                if (cursor == null || !cursor.moveToFirst()) {
                    cursor?.close()
                    activeDownloadId = -1L
                    return@withContext "Download cancelled."
                }
                var errorToReturn: String? = null
                var succeeded = false
                cursor.use { c ->
                    val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    val downloaded = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))

                    if (downloaded > lastBytes) {
                        lastBytes = downloaded
                        lastProgressTime = System.currentTimeMillis()
                    }

                    val pct = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                    val sizeText = if (total > 0) "${formatMb(downloaded)} / ${formatMb(total)} ($pct%)" else formatMb(downloaded)

                    when (status) {
                        DownloadManager.STATUS_PENDING -> {
                            withContext(Dispatchers.Main) {
                                onState(UpdateState(pct, "Queued... waiting to start"))
                            }
                        }
                        DownloadManager.STATUS_RUNNING -> {
                            withContext(Dispatchers.Main) {
                                onState(UpdateState(pct, "Downloading $sizeText"))
                            }
                        }
                        DownloadManager.STATUS_PAUSED -> {
                            val why = when (reason) {
                                DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for internet..."
                                DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection slow — retrying..."
                                DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi (file too large)..."
                                else -> "Download paused..."
                            }
                            withContext(Dispatchers.Main) {
                                onState(UpdateState(pct, why))
                            }
                        }
                        DownloadManager.STATUS_SUCCESSFUL -> succeeded = true
                        DownloadManager.STATUS_FAILED -> {
                            errorToReturn = when (reason) {
                                DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough storage space."
                                DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Too many redirects. Use Browser."
                                DownloadManager.ERROR_HTTP_DATA_ERROR -> "Network error. Use Browser."
                                else -> "Download failed (code $reason). Use Browser."
                            }
                        }
                    }

                    if (!succeeded && errorToReturn == null &&
                        System.currentTimeMillis() - lastProgressTime > STALL_TIMEOUT_MS
                    ) {
                        errorToReturn = "Download stalled (slow network). Tap Browser to download directly."
                    }
                }

                if (succeeded) {
                    activeDownloadId = -1L
                    withContext(Dispatchers.Main) {
                        onState(UpdateState(100, "Opening installer..."))
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            outFile
                        )
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        context.startActivity(intent)
                    }
                    return@withContext null
                }

                if (errorToReturn != null) {
                    dm.remove(downloadId)
                    activeDownloadId = -1L
                    return@withContext errorToReturn
                }

                delay(600)
            }
            @Suppress("UNREACHABLE_CODE")
            null
        } catch (ce: CancellationException) {
            if (downloadId != -1L) dm.remove(downloadId)
            activeDownloadId = -1L
            throw ce
        } catch (e: Exception) {
            if (downloadId != -1L) dm.remove(downloadId)
            activeDownloadId = -1L
            "Download error: ${e.message ?: "unknown"}"
        }
    }
}
