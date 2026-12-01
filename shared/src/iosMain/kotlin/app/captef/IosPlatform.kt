package app.captef

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.captef.data.Progress
import app.captef.domain.ReminderPlan
import app.captef.domain.Srs
import app.captef.domain.TextUtil
import app.captef.domain.urlEncode
import app.captef.update.ReleaseInfo
import app.captef.update.Updater
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioSession
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject

@OptIn(ExperimentalForeignApi::class)
class IosPlatform : Platform {
    private val info = NSBundle.mainBundle.infoDictionary
    override val os = "ios"
    override val versionName: String = info?.get("CFBundleShortVersionString") as? String ?: "0.0.0-dev"
    override val githubRepo: String = info?.get("CapTefRepo") as? String ?: "behradmoeini/french-app"
    override val updateAsset = ".ipa"
    override val dataDir: String = appSupportDir()
    override val secretsDir: String = "$dataDir/private"
    override val cacheDir: String = NSTemporaryDirectory().trimEnd('/')
    override val tts = IosTts()
    override val stt = IosStt()
    override val recorder = IosRecorder()

    // UIKit keeps only a weak reference to a document picker's delegate.
    private var pickerDelegate: NSObject? = null

    private fun appSupportDir(): String {
        val base = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).firstOrNull() as? String
            ?: (NSHomeDirectory() + "/Library/Application Support")
        return "$base/CapTef"
    }

    override fun openUrl(url: String): Boolean {
        val u = NSURL.URLWithString(url) ?: return false
        val app = UIApplication.sharedApplication
        if (!app.canOpenURL(u)) return false
        app.openURL(u, options = emptyMap<Any?, Any?>(), completionHandler = null)
        return true
    }

    /** iOS has no direct link to the voice settings; this opens the app's own settings page. */
    override fun installVoices() {
        openUrl(UIApplicationOpenSettingsURLString)
    }

    override fun setReminders(enabled: Boolean) {
        if (!enabled) UNUserNotificationCenter.currentNotificationCenter().removeAllPendingNotificationRequests()
    }

    /** iOS apps cannot run code when a reminder is due, so the next three days are planned now. */
    override fun onAppHidden(progress: Progress) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.removeAllPendingNotificationRequests()
        val now = nowMillis()
        val today = TextUtil.today(now)
        val due = progress.cards.values.count { Srs.isDue(it, today) }
        ReminderPlan.plan(progress, now, utcOffsetMillis(now), due).forEachIndexed { i, r ->
            val content = UNMutableNotificationContent()
            content.setTitle("Cap TEF")
            content.setBody(r.text)
            content.setSound(UNNotificationSound.defaultSound)
            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(r.inSeconds.toDouble(), repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("captef-$i", content, trigger), withCompletionHandler = null)
        }
    }

    /**
     * An iPhone cannot install an app file by itself: the update goes to AltStore or SideStore
     * when one of them is installed, otherwise the release page opens.
     */
    override suspend fun applyUpdate(release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String {
        for (scheme in listOf("altstore", "sidestore")) {
            if (openUrl("$scheme://install?url=${urlEncode(release.assetUrl)}")) return "نسخه‌ی جدید به ${if (scheme == "altstore") "AltStore" else "SideStore"} فرستاده شد؛ نصب را آنجا تأیید کن."
        }
        openUrl(release.pageUrl.ifBlank { release.assetUrl })
        return "صفحه‌ی نسخه‌ی جدید باز شد؛ فایل IPA را با AltStore یا Sideloadly نصب کن."
    }

    @Composable
    override fun rememberPermission(permission: Permission): ((Boolean) -> Unit) -> Unit = remember(permission) {
        { onResult ->
            val reply: (Boolean) -> Unit = { ok -> onMain { onResult(ok) } }
            when (permission) {
                Permission.MICROPHONE -> AVAudioSession.sharedInstance().requestRecordPermission { granted -> reply(granted) }
                Permission.SPEECH -> SFSpeechRecognizer.requestAuthorization { status ->
                    reply(status == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized)
                }
                Permission.NOTIFICATIONS -> UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                    UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
                ) { granted, _ -> reply(granted) }
            }
        }
    }

    @Composable
    override fun rememberExport(onDone: (String) -> Unit): ((String, String) -> Unit)? {
        val done by rememberUpdatedState(onDone)
        return remember {
            { fileName, text ->
                val path = cacheDir + "/" + fileName
                try {
                    SystemFileSystem.write(path.toPath()) { writeUtf8(text) }
                    val top = topViewController()
                    if (top == null) done("ذخیره نشد.") else {
                        val sheet = UIActivityViewController(activityItems = listOf(NSURL.fileURLWithPath(path)), applicationActivities = null)
                        sheet.popoverPresentationController?.sourceView = top.view
                        top.presentViewController(sheet, animated = true, completion = null)
                        done("فایل پشتیبان آماده است؛ «Save to Files» را بزن یا برای خودت بفرست.")
                    }
                } catch (_: Exception) {
                    done("ذخیره نشد.")
                }
            }
        }
    }

    @Composable
    override fun rememberImport(onText: (String?) -> Unit): (() -> Unit)? {
        val deliver by rememberUpdatedState(onText)
        return remember {
            {
                val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                        val path = (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.path
                        val text = path?.let { p -> try { SystemFileSystem.read(p.toPath()) { readUtf8() } } catch (_: Exception) { null } }
                        pickerDelegate = null
                        deliver(text)
                    }

                    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                        pickerDelegate = null
                        deliver(null)
                    }
                }
                pickerDelegate = delegate
                val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON), asCopy = true)
                picker.delegate = delegate
                topViewController()?.presentViewController(picker, animated = true, completion = null)
            }
        }
    }

    private fun topViewController(): UIViewController? {
        var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (vc?.presentedViewController != null) vc = vc.presentedViewController
        return vc
    }
}
