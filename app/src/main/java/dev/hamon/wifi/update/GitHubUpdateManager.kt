package dev.hamon.wifi.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dev.hamon.wifi.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    companion object {
        fun parse(value: String): AppVersion? {
            val match = Regex("v?(\\d+)\\.(\\d+)\\.(\\d+)").matchEntire(value) ?: return null
            val numbers = match.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
            return AppVersion(numbers[0], numbers[1], numbers[2])
        }
    }
}
data class GitHubRelease(val version: String, val downloadUrl: String, val sha256: String, val bytes: Long)
data class UpdateState(
    val busy: Boolean = false, val message: String = "从 GitHub Releases 检查新版本",
    val release: GitHubRelease? = null, val progress: Float? = null, val downloaded: File? = null
)

class GitHubUpdateManager(context: Context) {
    private val app = context.applicationContext
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(UpdateState())
    val state = mutableState.asStateFlow()

    suspend fun check() = mutex.withLock {
        mutableState.value = UpdateState(busy = true, message = "正在检查 GitHub")
        try {
            val release = withContext(Dispatchers.IO) {
                val connection = open("https://api.github.com/repos/cqc0101/Hamon/releases/latest")
                try {
                    if (connection.responseCode == 404) return@withContext null
                    check(connection.responseCode == 200) { "GitHub 暂不可用或请求已限流" }
                    val json = connection.inputStream.bufferedReader().use { reader ->
                        val text = StringBuilder()
                        val buffer = CharArray(4096)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            check(text.length + count <= 1_000_000) { "更新信息过大" }
                            text.append(buffer, 0, count)
                        }
                        text.toString()
                    }
                    parseRelease(JSONObject(json))
                } finally { connection.disconnect() }
            }
            val current = requireNotNull(AppVersion.parse(BuildConfig.VERSION_NAME))
            if (release == null) mutableState.value = UpdateState(message = "GitHub 尚无带校验 APK 的正式版本")
            else if (requireNotNull(AppVersion.parse(release.version)) <= current) {
                mutableState.value = UpdateState(message = "已是最新版本 ${BuildConfig.VERSION_NAME}")
            } else mutableState.value = UpdateState(message = "发现 ${release.version} · ${release.bytes / 1024 / 1024} MB", release = release)
        } catch (cancelled: CancellationException) { mutableState.value = UpdateState(message = "检查已取消"); throw cancelled }
        catch (_: Exception) { mutableState.value = UpdateState(message = "检查失败，请确认 GitHub 网络可用后重试") }
    }

    suspend fun download() = mutex.withLock {
        val release = mutableState.value.release ?: return@withLock
        mutableState.value = mutableState.value.copy(busy = true, progress = 0f, message = "正在下载 ${release.version}")
        var partial: File? = null
        try {
            val file = withContext(Dispatchers.IO) {
                val directory = File(app.cacheDir, "updates").apply { check(mkdirs() || isDirectory) }
                val target = File(directory, "Hamon-update.apk")
                val temp = File(directory, "Hamon-update.pending.apk")
                partial = temp
                val connection = open(release.downloadUrl)
                try {
                    check(connection.responseCode == 200) { "下载失败" }
                    val digest = MessageDigest.getInstance("SHA-256")
                    var count = 0L
                    var reported = -1
                    connection.inputStream.use { input -> temp.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            count += read
                            check(count <= release.bytes && count <= MAX_APK_BYTES) { "APK 大小异常" }
                            output.write(buffer, 0, read); digest.update(buffer, 0, read)
                            val percent = (count * 100 / release.bytes).toInt()
                            if (percent != reported) {
                                reported = percent
                                mutableState.value = mutableState.value.copy(progress = percent / 100f)
                            }
                        }
                    } }
                    check(count == release.bytes) { "APK 下载不完整" }
                    val expected = release.sha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                    check(MessageDigest.isEqual(expected, digest.digest())) { "APK 校验失败" }
                    validateApk(temp, release.version)
                    if (target.exists()) check(target.delete())
                    check(temp.renameTo(target))
                    target
                } finally { connection.disconnect() }
            }
            mutableState.value = UpdateState(message = "下载、SHA-256 与应用签名校验通过", release = release, downloaded = file)
        } catch (cancelled: CancellationException) {
            partial?.delete(); mutableState.value = UpdateState(message = "下载已取消", release = release); throw cancelled
        } catch (_: Exception) {
            partial?.delete()
            mutableState.value = UpdateState(message = "下载或校验失败，未安装；请重试并确认签名一致", release = release)
        }
    }

    @Suppress("DEPRECATION")
    private fun validateApk(file: File, releaseVersion: String) {
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = app.packageManager.getPackageArchiveInfo(file.absolutePath, flags) ?: error("无效 APK")
        val installed = app.packageManager.getPackageInfo(app.packageName, flags)
        check(archive.packageName == app.packageName)
        check(archive.versionName?.removePrefix("v") == releaseVersion.removePrefix("v"))
        val version = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        check(version > BuildConfig.VERSION_CODE)
        val current = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners else installed.signatures
        val incoming = if (Build.VERSION.SDK_INT >= 28) archive.signingInfo?.apkContentsSigners else archive.signatures
        check(!current.isNullOrEmpty() && !incoming.isNullOrEmpty())
        check(current.map { it.toCharsString() }.toSet() == incoming.map { it.toCharsString() }.toSet())
    }

    companion object {
        const val MAX_APK_BYTES = 150L * 1024 * 1024
        fun parseRelease(json: JSONObject): GitHubRelease? {
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
            val version = json.optString("tag_name")
            if (AppVersion.parse(version) == null) return null
            val assets = json.optJSONArray("assets") ?: return null
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (!asset.optString("name").endsWith(".apk", true)) continue
                val url = asset.optString("browser_download_url")
                val sha = asset.optString("digest").removePrefix("sha256:").lowercase(java.util.Locale.ROOT)
                val bytes = asset.optLong("size")
                if (url.startsWith("https://github.com/cqc0101/Hamon/releases/download/") &&
                    sha.matches(Regex("[0-9a-f]{64}")) && bytes in 1..MAX_APK_BYTES) return GitHubRelease(version, url, sha, bytes)
            }
            return null
        }

        private fun open(address: String): HttpURLConnection {
            var url = URL(address)
            repeat(7) {
                require(url.protocol == "https" && (url.host in setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
                    "objects.githubusercontent.com", "github-releases.githubusercontent.com")))
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Hamon/${BuildConfig.VERSION_NAME}")
                    setRequestProperty("Accept", if (url.host == "api.github.com") "application/vnd.github+json" else "application/octet-stream")
                }
                try {
                    if (connection.responseCode !in listOf(301, 302, 303, 307, 308)) return connection
                    val location = connection.getHeaderField("Location") ?: error("缺少重定向地址")
                    url = URL(url, location)
                } catch (exception: Exception) { connection.disconnect(); throw exception }
                connection.disconnect()
            }
            error("重定向过多")
        }
    }
}
