package app.captef.update

import app.captef.data.AppJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import app.captef.SystemFileSystem
import okio.FileSystem
import okio.Path

data class ReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    /** This platform's build (APK or IPA). */
    val assetUrl: String,
    val size: Long,
    /** The release page on GitHub. */
    val pageUrl: String,
)

/**
 * In-app updates from the GitHub releases of the app's own repository: every push to the
 * default branch builds the apps in CI and publishes them as release `v<versionName>`.
 */
class Updater(
    private val http: HttpClient,
    private val repo: String,
    private val currentVersion: String,
    private val assetSuffix: String,
    private val apiBase: String = "https://api.github.com",
) {
    /** The latest release if it is newer than the installed build and has a build for this platform. */
    suspend fun check(): Result<ReleaseInfo?> = withContext(Dispatchers.Default) {
        runCatching {
            val resp = http.get("$apiBase/repos/$repo/releases/latest") {
                header("Accept", "application/vnd.github+json")
                header("User-Agent", "cap-tef-app")
            }
            if (resp.status.value == 404) return@runCatching null // no release yet
            if (!resp.status.isSuccess()) error("GitHub ${resp.status.value}")
            parseRelease(resp.bodyAsText(), assetSuffix)?.takeIf { isNewer(it.version, currentVersion) }
        }
    }

    /** Downloads the release's build to [dest] (Android installs it from there). */
    suspend fun download(info: ReleaseInfo, dest: Path, onProgress: (Float) -> Unit, fs: FileSystem = SystemFileSystem): Result<Path> =
        withContext(Dispatchers.Default) {
            runCatching {
                dest.parent?.let { fs.createDirectories(it) }
                val tmp = dest.parent!! / (dest.name + ".part")
                http.prepareGet(info.assetUrl) { header("User-Agent", "cap-tef-app") }.execute { resp ->
                    if (!resp.status.isSuccess()) error("HTTP ${resp.status.value}")
                    val total = resp.contentLength()?.takeIf { it > 0 } ?: info.size
                    val channel = resp.bodyAsChannel()
                    fs.write(tmp) {
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = channel.readAvailable(buf, 0, buf.size)
                            if (n < 0) break
                            if (n == 0) { if (channel.isClosedForRead) break else continue }
                            write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if ((fs.metadataOrNull(tmp)?.size ?: 0L) < 100_000) error("downloaded file is too small")
                fs.atomicMove(tmp, dest)
                dest
            }
        }

    companion object {
        fun parseRelease(json: String, assetSuffix: String = ".apk"): ReleaseInfo? {
            val o = try { AppJson.parseToJsonElement(json).jsonObject } catch (_: Exception) { return null }
            val tag = o["tag_name"]?.jsonPrimitive?.content ?: return null
            if (o["draft"]?.jsonPrimitive?.content == "true") return null
            val asset = o["assets"]?.jsonArray?.map { it as JsonObject }
                ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(assetSuffix) == true } ?: return null
            val url = asset["browser_download_url"]?.jsonPrimitive?.content ?: return null
            fun str(key: String) = o[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content.orEmpty()
            return ReleaseInfo(tag, tag.removePrefix("v"), str("body"), url,
                asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0, str("html_url"))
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
    }
}
