package com.lyldz.ab.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val notes: String,
    val sizeBytes: Long,
    /** Aynı sürümün `<apk>.sha256` dosyası; indirme için zorunludur. */
    val sha256Url: String? = null,
)

sealed interface DownloadResult {
    data class Ok(val file: File) : DownloadResult
    data object Failed : DownloadResult
    data object HashMismatch : DownloadResult
    data object IncompatibleApk : DownloadResult
}

/**
 * GitHub sürümlerinden uygulama içi güncelleme. Yalnızca kullanıcı "Güncellemeyi denetle"ye
 * dokununca açık depoya (lyldz/ab) istek yapar; kimlik, konum ya da cihaz bilgisi gönderilmez.
 * İndirilen APK: adres yalnızca bu deponun sürüm adresi olabilir, yönlendirmeler yalnızca GitHub'ın
 * HTTPS alan adlarına gidebilir, SHA-256 özeti ve kurulu uygulamayla aynı imza anahtarı doğrulanır;
 * doğrulanmayan dosya kurulum ekranına verilmez.
 */
object Updater {
    private const val REPO = "lyldz/ab"
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private val API_HEADERS = mapOf("Accept" to "application/vnd.github+json")
    private const val TRUSTED_HOST = "github.com"
    private val TRUSTED_PATH = Regex("^/$REPO/releases/download/[^/]+/[^/]+$")
    private val TRUSTED_DOWNLOAD_HOSTS = setOf(
        TRUSTED_HOST,
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
    private val API_HOSTS = setOf("api.github.com")
    private val TRUSTED_REDIRECT_HOSTS = TRUSTED_DOWNLOAD_HOSTS + API_HOSTS
    private const val MAX_APK_BYTES = 100L * 1024 * 1024
    private const val MAX_REDIRECTS = 4
    const val USER_AGENT = "ab-android"

    /** "v0.3.0" > "0.2.0" gibi sayısal sürüm karşılaştırması. */
    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").trim().split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val r = parts(remote)
        val c = parts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** İndirme adresi yalnızca bu deponun GitHub sürüm adresi olabilir (https, sorgu/parça yok). */
    fun isTrustedUrl(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme?.equals("https", ignoreCase = true) == true &&
            uri.host?.equals(TRUSTED_HOST, ignoreCase = true) == true &&
            (uri.port == -1 || uri.port == 443) &&
            uri.rawUserInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null &&
            uri.rawPath?.let(TRUSTED_PATH::matches) == true
    }.getOrDefault(false)

    /** Yönlendirme yalnızca GitHub'ın HTTPS API/indirme/CDN alan adlarına gidebilir. */
    internal fun isAllowedRedirectHost(host: String?): Boolean =
        host != null && TRUSTED_REDIRECT_HOSTS.any { it.equals(host, ignoreCase = true) }

    internal fun isAllowedRedirectUrl(url: URL): Boolean =
        url.protocol.equals("https", ignoreCase = true) &&
            (url.port == -1 || url.port == 443) &&
            isAllowedRedirectHost(url.host)

    /** Sürüm notundan yalnızca madde satırları: "- **Başlık:** metin" -> "• Başlık: metin". */
    fun cleanNotes(body: String): String = body.lines()
        .map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .joinToString("\n") { "• " + it.drop(2).replace("**", "").replace("`", "") }

    /** `sha256sum` çıktısından ("<64 hex>  dosya") özeti alır; biçim bozuksa null. */
    fun parseSha256(text: String): String? =
        text.trim().split(Regex("\\s+")).firstOrNull()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

    fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** GitHub "latest release" yanıtından sürüm, APK adresi ve notlar; güvenilir APK adresi yoksa null. */
    fun parseRelease(json: String): UpdateInfo? = runCatching {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").takeIf { it.isNotEmpty() } ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        var apk: JSONObject? = null
        var apkName = ""
        val urls = mutableMapOf<String, String>()
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (url.isEmpty() || !isTrustedUrl(url)) continue
            urls[name] = url
            if (apk == null && name.endsWith(".apk")) {
                apk = a
                apkName = name
            }
        }
        val found = apk ?: return null
        UpdateInfo(
            tag, urls.getValue(apkName), cleanNotes(o.optString("body")), found.optLong("size", 0L),
            sha256Url = urls["$apkName.sha256"],
        )
    }.getOrNull()

    fun currentVersion(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0"

    internal fun open(
        url: String,
        timeout: Int,
        headers: Map<String, String> = emptyMap(),
        isAllowedRedirect: (URL) -> Boolean = ::isAllowedRedirectUrl,
    ): HttpURLConnection {
        var current = URL(url)
        repeat(MAX_REDIRECTS + 1) { attempt ->
            val conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = timeout
                readTimeout = timeout
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                headers.forEach { (name, value) -> setRequestProperty(name, value) }
            }
            val code = try {
                conn.responseCode
            } catch (e: Throwable) {
                conn.disconnect()
                throw e
            }
            if (code in 300..399 && code != 304) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (attempt == MAX_REDIRECTS) throw IOException("Too many redirects")
                if (location.isNullOrBlank()) throw IOException("Redirect without location")
                val next = URL(current, location)
                if (!isAllowedRedirect(next)) {
                    throw IOException("Untrusted redirect host")
                }
                current = next
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects")
    }

    suspend fun fetchLatest(): UpdateInfo? = fetchLatest(LATEST_RELEASE_URL)

    internal suspend fun fetchLatest(
        url: String,
        isAllowedRedirect: (URL) -> Boolean = ::isAllowedRedirectUrl,
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = open(url, 8000, API_HEADERS, isAllowedRedirect)
            try {
                if (conn.responseCode != 200) null else parseRelease(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    private fun fetchText(url: String): String? = runCatching {
        val conn = open(url, 8000)
        try {
            if (conn.responseCode == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** Checks the package identity, update version and signing certificates before handing off to Android. */
    private fun isCompatibleUpdate(ctx: Context, apk: File): Boolean {
        return runCatching {
            val pm = ctx.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val archive = pm.getPackageArchiveInfo(apk.path, flags) ?: return false
            val installed = pm.getPackageInfo(ctx.packageName, flags)
            if (archive.packageName != ctx.packageName ||
                PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed)
            ) return false
            if (Build.VERSION.SDK_INT >= 28) {
                signingCertificatesMatch(
                    archive.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet(),
                    installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet(),
                )
            } else {
                signingCertificatesMatch(
                    archive.signatures?.map { it.toCharsString() }?.toSet(),
                    installed.signatures?.map { it.toCharsString() }?.toSet(),
                )
            }
        }.getOrDefault(false)
    }

    internal fun signingCertificatesMatch(archive: Set<String>?, own: Set<String>?): Boolean =
        !archive.isNullOrEmpty() && !own.isNullOrEmpty() && archive == own

    /** APK'yı önbelleğe indirir ve doğrular; [onProgress] 0..1 (boyut bilinmiyorsa -1). */
    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit): DownloadResult = withContext(Dispatchers.IO) {
        if (!isTrustedUrl(info.downloadUrl) || info.sizeBytes > MAX_APK_BYTES) return@withContext DownloadResult.Failed
        val expected = info.sha256Url?.takeIf(::isTrustedUrl)?.let { fetchText(it) }?.let(::parseSha256)
            ?: return@withContext DownloadResult.HashMismatch
        val out = runCatching {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            val conn = open(info.downloadUrl, 30_000)
            var file: File? = null
            var complete = false
            try {
                if (conn.responseCode != 200) return@runCatching null
                val total = conn.contentLengthLong
                if (total > MAX_APK_BYTES) return@runCatching null
                val staleBefore = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                dir.listFiles()?.filter { it.lastModified() < staleBefore }?.forEach { it.delete() }
                val destination = File.createTempFile("ab-", ".apk", dir)
                file = destination
                var done = 0L
                var last = 0L
                conn.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_APK_BYTES) return@runCatching null
                            output.write(buf, 0, n)
                            val now = System.currentTimeMillis()
                            if (now - last > 150) {
                                last = now
                                val p = if (total > 0) done.toFloat() / total else -1f
                                withContext(Dispatchers.Main) { onProgress(p) }
                            }
                        }
                    }
                }
                complete = done > 0 && (total <= 0 || done == total)
                destination.takeIf { complete }
            } finally {
                conn.disconnect()
                if (!complete) file?.delete()
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            ?: return@withContext DownloadResult.Failed
        if (sha256Of(out) != expected) {
            out.delete()
            return@withContext DownloadResult.HashMismatch
        }
        if (!isCompatibleUpdate(ctx, out)) {
            out.delete()
            return@withContext DownloadResult.IncompatibleApk
        }
        DownloadResult.Ok(out)
    }

    /** Sistemin paket yükleyicisini açar. */
    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
