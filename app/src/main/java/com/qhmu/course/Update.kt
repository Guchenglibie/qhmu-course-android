package com.qhmu.course

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class UpdateInfo(val version: String, val downloadUrl: String)

object Update {
    private const val LATEST_RELEASE_URL =
        "https://github.com/Guchenglibie/qhmu-course-android/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /**
     * 返回比当前版本新的更新信息，没有则 null。网络失败抛异常（不冒充“已是最新”）。
     * 不走 GitHub API（未认证限流，移动网络共享出口 IP 容易被限），
     * 改看 releases/latest 的重定向地址解析版本号。
     */
    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("User-Agent", "qhmu-course-android")
            .build()
        val location = noRedirectClient.newCall(request).execute().use { response ->
            response.header("Location")
                ?: throw EduException("检查更新失败（${response.code}）")
        }
        val tag = location.substringAfterLast("/tag/v", "")
            .substringBefore("?").trim()
        if (tag.isBlank()) throw EduException("检查更新失败，无法解析版本号")
        if (!isNewer(tag, currentVersion)) return@withContext null
        UpdateInfo(
            tag,
            "https://github.com/Guchenglibie/qhmu-course-android/releases/download/v$tag/QHMCourse.apk"
        )
    }

    fun isNewer(remote: String, current: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val c = current.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, c.size)) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    /** 下载 APK 到缓存目录，onProgress 回调 0..1（未知总长时 -1）。 */
    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "QHMCourse-update.apk")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "qhmu-course-android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw EduException("更新包下载失败（${response.code}）")
            }
            val body = response.body ?: throw EduException("更新包下载失败")
            val total = body.contentLength()
            body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            withContext(Dispatchers.Main) {
                                onProgress(downloaded.toFloat() / total.toFloat())
                            }
                        }
                    }
                }
            }
        }
        file
    }

    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
