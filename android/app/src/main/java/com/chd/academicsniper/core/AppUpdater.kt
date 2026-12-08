package com.chd.academicsniper.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * GitHub Release 检查更新与 APK 下载安装器（零第三方依赖 + 免 API 限流兜底）。
 *
 * 仓库：https://github.com/sany1i/chd-academic-sniper
 * - 优先请求 GitHub Releases API 获取完整更新日志与文件大小（兼容正式版与 -beta 预发布版）；
 * - 若因校园网/共享节点导致 api.github.com 触发 403 限流（60次/小时），
 *   自动降级走网页端 `releases/latest` 302 跳转 + `expanded_assets` 解析最新版本号与 APK 链接，
 *   不消耗 GitHub API 额度；
 * - 下载完成后经 FileProvider 唤起系统安装器，同时保留浏览器直达 Release 页兜底。
 */
object AppUpdater {
    const val GITHUB_OWNER = "sany1i"
    const val GITHUB_REPO = "chd-academic-sniper"
    const val RELEASES_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"
    const val RELEASES_PAGE_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"
    const val RELEASES_LATEST_WEB_URL =
        "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val MIRROR_CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 6
    private const val MIN_APK_BYTES = 100_000L

    /** 国内 GitHub Release 加速节点（按优先级依次尝试，最后自动回退 GitHub 直连） */
    internal val DOWNLOAD_MIRRORS: List<Pair<String, String>> = listOf(
        "国内加速 1" to "https://ghfast.top/",
        "国内加速 2" to "https://gh-proxy.com/",
        "国内加速 3" to "https://ghproxy.net/"
    )

    private val EXPANDED_APK_HREF_REGEX = Regex(
        """href="([^"]*/releases/download/[^"]+\.apk)""""
    )

    data class ApkAsset(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long
    )

    data class ReleaseInfo(
        val tagName: String,
        val version: String,
        val title: String,
        val notes: String,
        val htmlUrl: String,
        val prerelease: Boolean,
        val publishedAt: String?,
        val apk: ApkAsset?
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val latestTag: String?) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    /**
     * 向 GitHub 查询是否有比 [currentVersion] 更新的 Release。
     * API 限流（403）或异常时自动降级为网页跳转解析，避免校园网共享 IP 频繁触发限额。
     */
    fun checkLatestRelease(
        currentVersion: String,
        apiUrl: String = RELEASES_API_URL
    ): CheckResult {
        var apiError: String? = null
        try {
            val conn = openConnection(apiUrl, accept = "application/vnd.github+json")
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()
                when {
                    code in 200..299 -> return parseCheckResult(body, currentVersion)
                    code == 404 -> return CheckResult.UpToDate(null)
                    code == 403 -> apiError = "GitHub API 限流，已尝试网页检查"
                    else -> apiError = "GitHub 返回 HTTP $code"
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            apiError = "连接 GitHub 失败：${e.message ?: "网络异常"}"
        }

        // 免 API 限流兜底：直接通过 github.com/.../releases/latest 302 跳转获取最新 Tag 与 APK
        val fallback = checkViaWebFallback(currentVersion)
        return if (fallback is CheckResult.Error && apiError != null) {
            CheckResult.Error(apiError)
        } else {
            fallback
        }
    }

    /**
     * 免 API 限流网页兜底：
     * 1. 请求 `releases/latest`（禁止自动重定向）读取 Location 中的 `/releases/tag/<tag>`；
     * 2. 若版本更新，再读取 `releases/expanded_assets/<tag>` 提取 release APK 下载链接。
     */
    internal fun checkViaWebFallback(
        currentVersion: String,
        latestWebUrl: String = RELEASES_LATEST_WEB_URL
    ): CheckResult {
        return try {
            val conn = (URL(latestWebUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "CHD-Academic-Sniper-Android")
            }
            val code: Int
            val location: String?
            try {
                code = conn.responseCode
                location = conn.getHeaderField("Location")
            } finally {
                conn.disconnect()
            }

            if (code == 404 || location.isNullOrBlank()) {
                return CheckResult.UpToDate(null)
            }
            val resolvedLoc = URL(URL(latestWebUrl), location).toString()
            val tag = extractTagFromRedirectUrl(resolvedLoc) ?: return CheckResult.UpToDate(null)
            val normalized = normalizeVersion(tag)
            if (!isNewer(normalized, currentVersion)) {
                return CheckResult.UpToDate(tag)
            }

            // 解析该版本下的 APK 附件
            val expandedUrl = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/expanded_assets/$tag"
            val apk = runCatching {
                val assetConn = openConnection(expandedUrl, accept = "text/html")
                try {
                    if (assetConn.responseCode in 200..299) {
                        val html = assetConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        parseApkAssetFromExpandedHtml(html)
                    } else null
                } finally {
                    assetConn.disconnect()
                }
            }.getOrNull()

            CheckResult.UpdateAvailable(
                ReleaseInfo(
                    tagName = tag,
                    version = normalized,
                    title = tag,
                    notes = "",
                    htmlUrl = resolvedLoc,
                    prerelease = tag.contains("-"),
                    publishedAt = null,
                    apk = apk
                )
            )
        } catch (e: Exception) {
            CheckResult.Error("连接 GitHub 失败：${e.message ?: "网络异常"}")
        }
    }

    /**
     * 从 `https://github.com/.../releases/tag/v1.4.0` 中提取版本号标签 `v1.4.0`。
     */
    internal fun extractTagFromRedirectUrl(url: String): String? {
        val marker = "/releases/tag/"
        val idx = url.indexOf(marker)
        if (idx < 0) return null
        val raw = url.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .trim('/')
        if (raw.isEmpty()) return null
        return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    }

    /**
     * 从 GitHub `releases/expanded_assets/<tag>` HTML 片段中提取最适合安装的 APK 资产。
     */
    internal fun parseApkAssetFromExpandedHtml(
        html: String,
        hostPrefix: String = "https://github.com"
    ): ApkAsset? {
        val apks = EXPANDED_APK_HREF_REGEX.findAll(html).mapNotNull { m ->
            val href = m.groupValues[1].trim()
            if (href.isEmpty()) return@mapNotNull null
            val fullUrl = if (href.startsWith("http://") || href.startsWith("https://")) {
                href
            } else {
                "$hostPrefix$href"
            }
            val rawName = href.substringAfterLast('/')
            val name = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
            ApkAsset(name = name, downloadUrl = fullUrl, sizeBytes = -1L)
        }.distinctBy { it.downloadUrl }.toList()
        return choosePreferredApk(apks)
    }

    /**
     * 纯函数解析 GitHub Releases JSON 数组并与当前版本比对（供单元测试直接调用）。
     */
    internal fun parseCheckResult(jsonText: String, currentVersion: String): CheckResult {
        val arr = JSONArray(jsonText)
        var best: ReleaseInfo? = null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val tag = obj.optString("tag_name").trim()
            if (tag.isEmpty()) continue
            val apk = obj.optJSONArray("assets")?.let { pickApkAsset(it) }
            val candidate = ReleaseInfo(
                tagName = tag,
                version = normalizeVersion(tag),
                title = obj.optString("name").trim().ifEmpty { tag },
                notes = obj.optString("body").trim(),
                htmlUrl = obj.optString("html_url").trim().ifEmpty { RELEASES_PAGE_URL },
                prerelease = obj.optBoolean("prerelease", false),
                publishedAt = obj.optString("published_at").trim().ifEmpty { null },
                apk = apk
            )
            if (best == null) {
                best = candidate
            } else {
                val cmp = compareVersions(candidate.version, best.version)
                if (cmp > 0 || (cmp == 0 && best.apk == null && candidate.apk != null)) {
                    best = candidate
                }
            }
        }
        val latest = best ?: return CheckResult.UpToDate(null)
        return if (isNewer(latest.version, currentVersion)) {
            CheckResult.UpdateAvailable(latest)
        } else {
            CheckResult.UpToDate(latest.tagName)
        }
    }

    internal fun pickApkAsset(assets: JSONArray): ApkAsset? {
        val apks = mutableListOf<ApkAsset>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name").trim()
            val url = a.optString("browser_download_url").trim()
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotEmpty()) {
                apks += ApkAsset(
                    name = name,
                    downloadUrl = url,
                    sizeBytes = a.optLong("size", -1L)
                )
            }
        }
        return choosePreferredApk(apks)
    }

    private fun choosePreferredApk(apks: List<ApkAsset>): ApkAsset? {
        if (apks.isEmpty()) return null
        return apks.firstOrNull {
            it.name.contains("release", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
        } ?: apks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
            ?: apks.first()
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").trim()

    fun compareVersions(a: String, b: String): Int {
        val na = normalizeVersion(a)
        val nb = normalizeVersion(b)
        val (coreA, preA) = splitPreRelease(na)
        val (coreB, preB) = splitPreRelease(nb)

        val numsA = coreA.split('.').map { it.toIntOrNull() ?: 0 }
        val numsB = coreB.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(numsA.size, numsB.size)
        for (i in 0 until maxLen) {
            val va = numsA.getOrElse(i) { 0 }
            val vb = numsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }

        if (preA == null && preB == null) return 0
        if (preA == null) return 1
        if (preB == null) return -1

        val tokensA = preA.lowercase().split('.', '-', '_')
        val tokensB = preB.lowercase().split('.', '-', '_')
        val preLen = maxOf(tokensA.size, tokensB.size)
        for (i in 0 until preLen) {
            val ta = tokensA.getOrNull(i)
            val tb = tokensB.getOrNull(i)
            if (ta == null && tb == null) return 0
            if (ta == null) return -1
            if (tb == null) return 1
            val ia = ta.toIntOrNull()
            val ib = tb.toIntOrNull()
            val cmp = if (ia != null && ib != null) ia.compareTo(ib) else ta.compareTo(tb)
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun isNewer(remote: String, local: String): Boolean = compareVersions(remote, local) > 0

    private fun splitPreRelease(v: String): Pair<String, String?> {
        val idx = v.indexOf('-')
        return if (idx < 0) v to null else v.substring(0, idx) to v.substring(idx + 1).ifBlank { null }
    }

    /**
     * 构造 APK 下载候选线路列表：
     * - 开启加速时优先遍历国内镜像节点，末尾固定兜底 GitHub 直连；
     * - 关闭加速或非 github.com 链接时仅保留直连。
     */
    internal fun buildDownloadCandidates(
        rawUrl: String,
        preferMirror: Boolean
    ): List<Pair<String, String>> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (!preferMirror || !trimmed.startsWith("https://github.com/")) {
            return listOf("GitHub 直连" to trimmed)
        }
        return DOWNLOAD_MIRRORS.map { (name, prefix) -> name to "$prefix$trimmed" } +
            ("GitHub 直连" to trimmed)
    }

    /** 校验文件是否为合法 APK（大小下限 + ZIP/APK 魔数 PK\x03\x04，防止镜像站返回 HTML 错误页） */
    internal fun isValidApkFile(file: File, minBytes: Long = MIN_APK_BYTES): Boolean {
        if (!file.exists() || file.length() < minBytes) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    fun downloadApk(
        context: Context,
        asset: ApkAsset,
        preferMirror: Boolean = true,
        onRouteChanged: (routeName: String) -> Unit = {},
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { old ->
            if (old.name != asset.name) old.delete()
        }
        val safeName = asset.name.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
        val target = File(dir, safeName)
        val temp = File(dir, "$safeName.part")

        val candidates = buildDownloadCandidates(asset.downloadUrl, preferMirror)
        if (candidates.isEmpty()) {
            throw IOException("安装包下载地址为空")
        }

        var lastError: Exception? = null
        for ((routeName, url) in candidates) {
            if (temp.exists()) temp.delete()
            onRouteChanged(routeName)
            val isMirror = routeName != "GitHub 直连"
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(
                    rawUrl = url,
                    accept = "application/octet-stream",
                    connectTimeoutMs = if (isMirror) MIRROR_CONNECT_TIMEOUT_MS else CONNECT_TIMEOUT_MS
                )
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("$routeName 返回 HTTP $code")
                }
                val contentType = conn.contentType.orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    throw IOException("$routeName 返回网页而非安装包")
                }
                val headerLen = conn.contentLengthLong
                val total = if (headerLen > 0L) headerLen else asset.sizeBytes
                var downloaded = 0L
                var lastEmit = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(temp).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 80 || (total > 0 && downloaded >= total)) {
                                lastEmit = now
                                onProgress(downloaded, total)
                            }
                        }
                        output.flush()
                    }
                }
                if (!isValidApkFile(temp) || (headerLen > 0L && downloaded < headerLen)) {
                    throw IOException("$routeName 校验安装包失败")
                }
                onProgress(downloaded, if (total > 0) total else downloaded)
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                return target
            } catch (e: Exception) {
                temp.delete()
                lastError = e
            } finally {
                conn?.disconnect()
            }
        }
        throw IOException("所有下载线路均失败：${lastError?.message ?: "网络异常"}", lastError)
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(settingsIntent)
                }
            }
            false
        }
    }

    fun openInBrowser(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    private fun openConnection(
        rawUrl: String,
        accept: String,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS
    ): HttpURLConnection {
        var currentUrl = rawUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "CHD-Academic-Sniper-Android")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IOException("重定向地址为空")
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        throw IOException("重定向次数过多")
    }
}
