package app.captef

import app.captef.i18n.tr
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import app.captef.audio.AndroidStt
import app.captef.audio.AndroidTts
import app.captef.audio.WavRecorder
import app.captef.notify.ReminderWorker
import app.captef.update.ReleaseInfo
import app.captef.update.Updater

class AndroidPlatform(context: Context) : Platform {
    private val app = context.applicationContext as Application
    override val os = "android"
    override val versionName: String = BuildConfig.VERSION_NAME
    override val buildId: String = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    override val updatedInstall: Boolean? = try {
        app.packageManager.getPackageInfo(app.packageName, 0).let { it.firstInstallTime != it.lastUpdateTime }
    } catch (_: Exception) {
        null
    }
    override val githubRepo: String = BuildConfig.GITHUB_REPO
    override val updateAsset = ".apk"
    override val dataDir: String = app.filesDir.absolutePath
    override val secretsDir: String = app.noBackupFilesDir.absolutePath
    override val cacheDir: String = app.cacheDir.absolutePath
    override val tts = AndroidTts(app)
    override val stt = AndroidStt(app)
    override val recorder = WavRecorder()
    override val ads: Ads = Flavor.ads(app)
    override val selfUpdate: Boolean = BuildConfig.SELF_UPDATE

    override fun openUrl(url: String): Boolean = try {
        app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) {
        false
    }

    override fun installVoices() = tts.installVoices(app)

    override fun setReminders(enabled: Boolean) = ReminderWorker.schedule(app, enabled)

    override suspend fun applyUpdate(release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String =
        Flavor.applyUpdate(app, release, updater, onProgress)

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
                tr("پشتیبان ذخیره شد.", "Backup saved.", "备份已保存。")
            } catch (_: Exception) {
                tr("ذخیره نشد.", "Couldn't save.", "保存失败。")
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
