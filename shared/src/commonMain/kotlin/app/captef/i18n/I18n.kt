package app.captef.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A language the learner can study French from. */
enum class AppLang(val code: String, val label: String, val rtl: Boolean, val contentDir: String, val available: Boolean) {
    FA("fa", "فارسی", rtl = true, contentDir = "content", available = true),
    EN("en", "English", rtl = false, contentDir = "content-en", available = true),
    // The Chinese course is not written yet; the interface already has its strings.
    ZH("zh", "中文", rtl = false, contentDir = "content-zh", available = false);

    companion object {
        fun of(code: String): AppLang? = entries.firstOrNull { it.code == code }
        val choices: List<AppLang> get() = entries.filter { it.available }
    }
}

/**
 * The interface language. It is plain observable state (not a CompositionLocal) so that
 * non-composable code (session builder, AI prompts, reminders) can pick the right string too.
 */
object I18n {
    var lang by mutableStateOf(AppLang.FA)
}

/** Picks the string for the current interface language. Chinese falls back to English if empty. */
fun tr(fa: String, en: String, zh: String = ""): String = when (I18n.lang) {
    AppLang.FA -> fa
    AppLang.EN -> en
    AppLang.ZH -> zh.ifEmpty { en }
}

/** The learner's own language, named in English, for AI prompts ("Persian", "English", "Chinese"). */
val learnerLanguageName: String
    get() = when (I18n.lang) { AppLang.FA -> "Persian"; AppLang.EN -> "English"; AppLang.ZH -> "Simplified Chinese" }

private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"

/** Writes the digits of [s] in Persian when the interface is Persian, otherwise leaves them Latin. */
fun localDigits(s: String): String =
    if (I18n.lang != AppLang.FA) s else buildString(s.length) { for (c in s) append(if (c in '0'..'9') FA_DIGITS[c - '0'] else c) }
