package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val htmlUrl: String,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object GitHubReleaseUpdater {

    const val REPO_OWNER = "mdtoufik420"
    const val REPO_NAME = "AstraKey-apk"
    const val LATEST_RELEASE_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_FALLBACK_URL = LATEST_RELEASE_PAGE_URL
    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"

    suspend fun checkForLatestRelease(installedVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(LATEST_RELEASE_PAGE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                }

                val code = connection.responseCode
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("GitHub returned HTTP $code")
                }

                val finalUrl = connection.url.toString()
                val htmlBody = runCatching {
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull()

                val release = parseReleasePageHtml(finalUrl, htmlBody)
                    ?: return@withContext UpdateCheckResult.Error("No published release tag found")

                if (isRemoteVersionNewer(release.tagName, installedVersion)) {
                    UpdateCheckResult.UpdateAvailable(release)
                } else {
                    UpdateCheckResult.UpToDate
                }
            } catch (t: Throwable) {
                UpdateCheckResult.Error(t.localizedMessage ?: "Unable to reach GitHub")
            } finally {
                connection?.disconnect()
            }
        }

    fun parseReleasePageHtml(redirectedUrl: String, htmlBody: String?): ReleaseInfo? {
        if (!redirectedUrl.contains("/tag/")) return null
        val tagName = redirectedUrl
            .substringAfterLast("/tag/")
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .trimEnd('/')
        if (tagName.isEmpty()) return null

        val cleanVersion = normalizeVersionString(tagName)
        val releasePageUrl = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/tag/$tagName"
        val apkFileName = sanitizeFileName("AstraKey-$tagName.apk")
        val apkDownloadUrl =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/$tagName/AstraKey-$tagName.apk"

        val parsedDescription = extractOgDescription(htmlBody)
        val releaseNotes = if (!parsedDescription.isNullOrBlank()) {
            formatReleaseNotes(parsedDescription)
        } else {
            defaultBanglaReleaseNotes(tagName)
        }

        return ReleaseInfo(
            tagName = tagName,
            cleanVersion = cleanVersion,
            releaseNotes = releaseNotes,
            apkDownloadUrl = apkDownloadUrl,
            apkFileName = apkFileName,
            htmlUrl = releasePageUrl,
        )
    }

    fun defaultBanglaReleaseNotes(tagName: String): String {
        return "AstraKey $tagName সর্বশেষ বিল্ড এখন ডাউনলোডের জন্য প্রস্তুত।"
    }

    fun extractOgDescription(htmlBody: String?): String? {
        if (htmlBody.isNullOrBlank()) return null
        val metaRegex = Regex("<meta\\b[^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val propertyRegex = Regex(
            """\bproperty\s*=\s*(?:"([^"]*)"|'([^']*)')""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val contentRegex = Regex(
            """\bcontent\s*=\s*(?:"([^"]*)"|'([^']*)')""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        for (match in metaRegex.findAll(htmlBody)) {
            val tag = match.value
            val propMatch = propertyRegex.find(tag) ?: continue
            val propValue = (propMatch.groupValues[1].ifEmpty { propMatch.groupValues[2] }).trim()
            if (!propValue.equals("og:description", ignoreCase = true)) continue

            val contentMatch = contentRegex.find(tag) ?: continue
            val rawContent = contentMatch.groupValues[1].ifEmpty { contentMatch.groupValues[2] }
            val unescaped = unescapeHtmlEntities(rawContent).trim()
            if (unescaped.isNotEmpty()) {
                return unescaped
            }
        }
        return null
    }

    fun unescapeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        val entityRegex = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
        return entityRegex.replace(input) { match ->
            val token = match.groupValues[1]
            when {
                token.startsWith("#x", ignoreCase = true) -> {
                    val codePoint = token.substring(2).toIntOrNull(16)
                    if (codePoint != null) String(Character.toChars(codePoint)) else match.value
                }
                token.startsWith("#") -> {
                    val codePoint = token.substring(1).toIntOrNull(10)
                    if (codePoint != null) String(Character.toChars(codePoint)) else match.value
                }
                else -> when (token) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    else -> match.value
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseReleaseJson(rawJson: String): ReleaseInfo? {
        return try {
            val root = MiniJsonParser(rawJson).parseValue() as? Map<String, Any?> ?: return null
            val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
            if (tagName.isEmpty()) return null

            val cleanVersion = normalizeVersionString(tagName)
            val notes = formatReleaseNotes(root["body"] as? String)
            val htmlUrl = (root["html_url"] as? String)?.trim()
                ?.ifEmpty { RELEASES_FALLBACK_URL }
                ?: RELEASES_FALLBACK_URL

            var apkUrl: String? = null
            var apkName = "AstraKey-$cleanVersion.apk"
            val assets = root["assets"] as? List<Any?>
            if (assets != null) {
                for (entry in assets) {
                    val asset = entry as? Map<String, Any?> ?: continue
                    val name = asset["name"] as? String ?: ""
                    val downloadUrl = asset["browser_download_url"] as? String ?: ""
                    if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                        apkUrl = downloadUrl
                        apkName = sanitizeFileName(name)
                        break
                    }
                }
            }

            ReleaseInfo(
                tagName = tagName,
                cleanVersion = cleanVersion,
                releaseNotes = notes,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                htmlUrl = htmlUrl,
            )
        } catch (_: Throwable) {
            null
        }
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= src.length) return null
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumberOrLiteral()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos < src.length && src[pos] == ':') pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWhitespace()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            if (pos >= src.length || src[pos] != '"') return ""
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') break
                if (c == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else {
                pos += 5
                false
            }
        }

        private fun parseNull(): Any? {
            pos += 4
            return null
        }

        private fun parseNumberOrLiteral(): Any? {
            val start = pos
            while (pos < src.length && src[pos] !in charArrayOf(',', '}', ']', ' ', '\n', '\r', '\t')) {
                pos++
            }
            val token = src.substring(start, pos)
            return token.toLongOrNull() ?: token.toDoubleOrNull() ?: token
        }

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }
    }

    fun normalizeVersionString(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V")
    }

    fun formatReleaseNotes(rawBody: String?): String {
        val trimmed = rawBody?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return "Bug fixes, stability improvements, and keyboard refinements."
        }
        return trimmed
            .replace("\r\n", "\n")
            .replace("**", "")
            .replace("`", "")
            .lines()
            .joinToString("\n") { line ->
                val noHeading = line.replace(Regex("^\\s*#{1,6}\\s+"), "")
                noHeading.replace(Regex("^(\\s*)\\*\\s+"), "$1- ")
            }
            .trim()
            .ifEmpty { "Bug fixes, stability improvements, and keyboard refinements." }
    }

    fun isRemoteVersionNewer(remoteTag: String, installedVersion: String): Boolean {
        val remoteParts = parseNumericSemver(remoteTag)
        val localParts = parseNumericSemver(installedVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseNumericSemver(raw: String): List<Int> {
        val core = normalizeVersionString(raw).substringBefore('-').substringBefore('+')
        return core.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("No APK asset found in release"))

        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: return@withContext Result.failure(IllegalStateException("Download directory unavailable"))
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }

        val targetFile = File(downloadsDir, release.apkFileName)
        val tempFile = File(downloadsDir, "${release.apkFileName}.part")
        if (tempFile.exists()) tempFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openConnectionFollowingRedirects(downloadUrl)
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download failed (HTTP $code)"))
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastReportedPct = -1

            BufferedInputStream(connection.inputStream, 16 * 1024).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", BROWSER_USER_AGENT)
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), next).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many HTTP redirects")
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun getInstalledVersionName(context: Context): String {
        val pkgName = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0),
                ).versionName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }
        }.getOrNull()
        return pkgName?.takeIf { it.isNotBlank() } ?: com.example.BuildConfig.VERSION_NAME
    }

    fun openReleaseInBrowser(context: Context, htmlUrl: String?) {
        val target = htmlUrl?.takeIf { it.isNotBlank() } ?: RELEASES_FALLBACK_URL
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "AstraKey-update.apk" }
    }
}
