package app.captef.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.captef.data.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

data class ReleaseInfo(val tag: String, val version: String, val notes: String, val apkUrl: String, val size: Long)

/**
 * In-app updates from the GitHub releases of the app's own repository: every push to the
 * default branch builds an APK in CI and publishes it as release `v<versionName>`.
 */
class Updater(
    private val http: OkHttpClient,
    private val repo: String,
    private val currentVersion: String,
    private val apiBase: String = "https://api.github.com",
) {
    /** The latest release if it is newer than the installed build, otherwise null. */
    suspend fun check(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("$apiBase/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json").header("User-Agent", "cap-tef-app").build()
            http.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@runCatching null // no release yet
                if (!resp.isSuccessful) error("GitHub ${resp.code}")
                parseRelease(resp.body?.string().orEmpty())?.takeIf { isNewer(it.version, currentVersion) }
            }
        }
    }

    suspend fun download(info: ReleaseInfo, dest: File, onProgress: (Float) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, dest.name + ".part")
            http.newCall(Request.Builder().url(info.apkUrl).header("User-Agent", "cap-tef-app").build()).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("empty body")
                val total = body.contentLength().takeIf { it > 0 } ?: info.size
                body.byteStream().use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            if (tmp.length() < 100_000) error("downloaded file is too small")
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) error("cannot move downloaded file")
            dest
        }
    }

    companion object {
        fun parseRelease(json: String): ReleaseInfo? {
            val o = try { AppJson.parseToJsonElement(json).jsonObject } catch (_: Exception) { return null }
            val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
            if (o["draft"]?.jsonPrimitive?.content == "true") return null
            val asset = o["assets"]?.jsonArray?.map { it as JsonObject }
                ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true } ?: return null
            val url = asset["browser_download_url"]?.jsonPrimitive?.content ?: return null
            val notes = o["body"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.content.orEmpty()
            return ReleaseInfo(tag, tag.removePrefix("v"), notes, url, asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0)
        }

        fun versionParts(v: String): List<Int> =
            Regex("\\d+").findAll(v.substringBefore('-').substringBefore('+')).map { it.value.toIntOrNull() ?: 0 }.toList()

        /** Numeric comparison of dotted versions ("1.0.12" > "1.0.9"). */
        fun isNewer(candidate: String, current: String): Boolean {
            val a = versionParts(candidate)
            val b = versionParts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        fun canInstall(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

        /** Opens the system screen where the user allows this app to install updates. */
        fun requestInstallPermission(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
        }

        fun install(context: Context, apk: File): Boolean = try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", apk)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }
}
