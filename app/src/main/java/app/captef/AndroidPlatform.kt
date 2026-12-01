package app.captef

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import app.captef.audio.AndroidStt
import app.captef.audio.AndroidTts
import app.captef.audio.WavRecorder
import app.captef.notify.ReminderWorker
import app.captef.update.ReleaseInfo
import app.captef.update.Updater
import okio.Path.Companion.toPath
import java.io.File

class AndroidPlatform(context: Context) : Platform {
    private val app = context.applicationContext
    override val os = "android"
    override val versionName: String = BuildConfig.VERSION_NAME
    override val githubRepo: String = BuildConfig.GITHUB_REPO
    override val updateAsset = ".apk"
    override val dataDir: String = app.filesDir.absolutePath
    override val secretsDir: String = app.noBackupFilesDir.absolutePath
    override val cacheDir: String = app.cacheDir.absolutePath
    override val tts = AndroidTts(app)
    override val stt = AndroidStt(app)
    override val recorder = WavRecorder()

    override fun openUrl(url: String): Boolean = try {
        app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) {
        false
    }

    override fun installVoices() = tts.installVoices(app)

    override fun setReminders(enabled: Boolean) = ReminderWorker.schedule(app, enabled)

    override suspend fun applyUpdate(release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            try {
                app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
            return "اول اجازه‌ی «نصب برنامه از این منبع» را به Cap TEF بده، بعد دوباره «به‌روزرسانی» را بزن."
        }
        val dest = File(app.cacheDir, "updates/cap-tef-${release.version}.apk")
        return updater.download(release, dest.absolutePath.toPath(), onProgress).fold(
            onSuccess = {
                try {
                    val uri = FileProvider.getUriForFile(app, app.packageName + ".files", dest)
                    app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                    "دانلود شد؛ نصب را تأیید کن."
                } catch (_: Exception) {
                    "باز کردن نصب‌کننده ناموفق بود."
                }
            },
            onFailure = { "دانلود ناموفق بود: ${it.message}" },
        )
    }

    @Composable
    override fun rememberPermission(permission: Permission): ((Boolean) -> Unit) -> Unit {
        val context = LocalContext.current
        val name = when (permission) {
            Permission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
            Permission.SPEECH -> null // covered by the microphone permission on Android
            Permission.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
        }
        val pending = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            pending[0]?.invoke(ok); pending[0] = null
        }
        return { onResult ->
            when {
                name == null -> onResult(true)
                ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED -> onResult(true)
                else -> { pending[0] = onResult; launcher.launch(name) }
            }
        }
    }

    @Composable
    override fun rememberExport(onDone: (String) -> Unit): ((String, String) -> Unit) {
        val context = LocalContext.current
        val done by rememberUpdatedState(onDone)
        val text = remember { arrayOf("") }
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) done(try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text[0].toByteArray()) }
                "پشتیبان ذخیره شد."
            } catch (_: Exception) {
                "ذخیره نشد."
            })
        }
        return { fileName, content -> text[0] = content; launcher.launch(fileName) }
    }

    @Composable
    override fun rememberImport(onText: (String?) -> Unit): (() -> Unit) {
        val context = LocalContext.current
        val deliver by rememberUpdatedState(onText)
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            deliver(uri?.let {
                try { context.contentResolver.openInputStream(it)?.use { s -> s.readBytes().toString(Charsets.UTF_8) } } catch (_: Exception) { null }
            })
        }
        return { launcher.launch(arrayOf("application/json", "*/*")) }
    }
}
