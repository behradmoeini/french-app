package app.captef

import app.captef.i18n.tr
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.captef.update.ReleaseInfo
import app.captef.update.Updater
import okio.Path.Companion.toPath
import java.io.File

/** The sideloaded build: updates itself from GitHub releases and shows no ads. */
object Flavor {
    fun ads(app: Application): Ads = NoAds

    suspend fun applyUpdate(app: Application, release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            try {
                app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
            return tr("اول اجازه‌ی «نصب برنامه از این منبع» را به Cap TEF بده، بعد دوباره «به‌روزرسانی» را بزن.", "First allow Cap TEF to “Install unknown apps”, then tap “Update” again.", "请先允许 Cap TEF“安装未知应用”，然后再次点击“更新”。")
        }
        val dest = File(app.cacheDir, "updates/cap-tef-${release.version}.apk")
        return updater.download(release, dest.absolutePath.toPath(), onProgress).fold(
            onSuccess = {
                try {
                    val uri = FileProvider.getUriForFile(app, app.packageName + ".files", dest)
                    app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                    tr("دانلود شد؛ نصب را تأیید کن.", "Downloaded. Confirm the install.", "已下载，请确认安装。")
                } catch (_: Exception) {
                    tr("باز کردن نصب‌کننده ناموفق بود.", "Couldn't open the installer.", "无法打开安装程序。")
                }
            },
            onFailure = { tr("دانلود ناموفق بود: ${it.message}", "Download failed: ${it.message}", "下载失败：${it.message}") },
        )
    }
}
