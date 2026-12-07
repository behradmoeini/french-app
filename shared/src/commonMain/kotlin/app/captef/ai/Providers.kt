package app.captef.ai

import app.captef.i18n.tr
import app.captef.SystemFileSystem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/**
 * The AI services the learner can connect. Only OpenRouter lets another app create a key for the user
 * (OAuth PKCE); for the rest the app opens the key page and picks the key up from the clipboard on return.
 */
enum class ProviderId(
    val id: String,
    val title: String,
    val free: Boolean,
    /** Can listen to a recording. */
    val hearsAudio: Boolean,
    val keyFile: String,
    val keyPage: String,
    private val keyPattern: Regex,
    private val noteText: () -> String,
) {
    GEMINI(
        "gemini", "Gemini (Google)", free = true, hearsAudio = true, keyFile = "gemini.key",
        keyPage = "https://aistudio.google.com/apikey", // Keys made in AI Studio since 28 May 2026 are "auth keys" (AQ.…); older ones start with AIza.
        keyPattern = Regex("AQ\\.[A-Za-z0-9_.\\-]{20,}|AIza[0-9A-Za-z_\\-]{30,}"),
        noteText = { tr("رایگان با حساب گوگل؛ صدا را مستقیم می‌شنود. در ایران بدون VPN در دسترس نیست.", "Free with a Google account; hears your voice directly. Not available in Iran without a VPN.", "使用 Google 账号免费；可以直接听你的声音。在伊朗需要 VPN 才能使用。") },
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", free = true, hearsAudio = true, keyFile = "openrouter.key",
        keyPage = "https://openrouter.ai/keys", keyPattern = Regex("sk-or-[A-Za-z0-9_\\-]{20,}"),
        noteText = { tr("مدل‌های رایگان (:free) با سقف روزانه؛ اتصال با یک دکمه.", "Free models (:free) with a daily limit; one-tap connect.", "免费模型（:free），有每日上限；一键连接。") },
    ),
    CLAUDE(
        "claude", "Claude (Anthropic)", free = false, hearsAudio = false, keyFile = "anthropic.key",
        keyPage = "https://platform.claude.com/settings/keys", keyPattern = Regex("sk-ant-[A-Za-z0-9_\\-]{20,}"),
        noteText = { tr("پولی (به‌ازای مصرف)؛ بهترین تصحیح نوشته. صدا نمی‌شنود. اشتراک Claude.ai کار نمی‌کند.", "Paid (pay as you go); best writing correction. Can't hear audio. A Claude.ai subscription won't work.", "付费（按用量计费）；写作批改最好。不能听音频。Claude.ai 订阅不可用。") },
    ),
    OPENAI(
        "openai", "OpenAI", free = false, hearsAudio = true, keyFile = "openai.key",
        keyPage = "https://platform.openai.com/api-keys", keyPattern = Regex("sk-(?!ant-|or-)[A-Za-z0-9_\\-]{20,}"),
        noteText = { tr("پولی (به‌ازای مصرف)؛ مدل صوتی gpt-audio صدا را می‌شنود. اشتراک ChatGPT کار نمی‌کند.", "Paid (pay as you go); the gpt-audio model hears your voice. A ChatGPT subscription won't work.", "付费（按用量计费）；gpt-audio 语音模型可以听你的声音。ChatGPT 订阅不可用。") },
    );

    /** A short description in the interface language. */
    val note: String get() = noteText()

    /** Finds this provider's key inside copied text, or null. */
    fun findKey(text: String?): String? {
        val t = text?.trim().orEmpty()
        keyPattern.find(t)?.let { return it.value }
        // The service may change its key format again: a copied single token that is no other service's key is taken as is.
        val token = Regex("[A-Za-z0-9_.\\-]{30,300}")
        return t.takeIf { token.matches(it) && ProviderId.entries.none { p -> p != this && p.keyPattern.containsMatchIn(it) } }
    }

    companion object {
        fun of(id: String): ProviderId? = entries.firstOrNull { it.id == id }
    }
}

/** API keys, one file per provider, in a directory that is never backed up. */
class KeyStore(private val dir: Path, private val fs: FileSystem = SystemFileSystem) {
    private val cache = HashMap<ProviderId, String>()

    operator fun get(p: ProviderId): String = cache.getOrPut(p) {
        val f = dir / p.keyFile
        try { if (fs.exists(f)) fs.read(f) { readUtf8() }.trim() else "" } catch (_: Exception) { "" }
    }

    operator fun set(p: ProviderId, value: String) {
        cache[p] = value.trim()
        try {
            fs.createDirectories(dir)
            val f = dir / p.keyFile
            if (value.isBlank()) fs.delete(f, mustExist = false) else fs.write(f) { writeUtf8(value.trim()) }
        } catch (_: Exception) {
        }
    }

    companion object {
        fun at(dir: String) = KeyStore(dir.toPath())
    }
}

/** URLs that open the app (captef://…), e.g. the OpenRouter sign-in callback. */
object DeepLinks {
    private val flow = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
    val links: SharedFlow<String> get() = flow

    /** Called by the Android activity and the iOS app when the system opens a captef:// URL. */
    fun handle(url: String) {
        flow.tryEmit(url)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun consumed() = flow.resetReplayCache()
}
