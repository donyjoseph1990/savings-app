package com.savingsapp.daily

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionName: String, val versionCode: Int, val apkUrl: String)

object AutoUpdater {
    private const val RELEASE_API =
        "https://api.github.com/repos/donyjoseph1990/savings-app/releases/latest"

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(RELEASE_API).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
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
        } catch (e: Exception) { null }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = URL(apkUrl).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connect()

            val totalSize = conn.contentLength
            val outFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "daily_savings_update.apk")
            if (outFile.exists()) outFile.delete()

            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var downloaded = 0L
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloaded += bytesRead
                        if (totalSize > 0) onProgress(((downloaded * 100) / totalSize).toInt())
                    }
                }
            }

            withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                }
                context.startActivity(intent)
            }
            true
        } catch (e: Exception) { false }
    }
}
