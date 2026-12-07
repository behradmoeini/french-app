# Translating the Cap TEF interface (Persian → English + Chinese)

The app's interface strings are hard-coded Persian literals in Kotlin. The app now has an
interface language (Persian, English, later Chinese). Helper:
`shared/src/commonMain/kotlin/app/captef/i18n/I18n.kt`:

- `tr(fa, en, zh)` returns the string for the current language (`I18n.lang`). It reads
  Compose state, so it works in composables **and** in plain code (session builder, AI prompts,
  notifications).
- `learnerLanguageName` = "Persian" / "English" / "Simplified Chinese" (for AI prompts).
- `localDigits(s)`, `faNum(n)`, `faNum2(n)`: digits follow the language already.
- `I18n.lang.rtl`: the layout is RTL for Persian, LTR otherwise (already wired in the theme).

## Your job, for the files assigned to you

1. Wrap **every user-visible Persian string** in `tr("…persian…", "…English…", "…简体中文…")`.
   Keep the Persian argument byte-for-byte as it was. Write natural, short app-UI English and
   Simplified Chinese (not literal). Interpolations (`"${x}"`) go into all three.
   Persian punctuation like `؛ ، ؟ «»` must not leak into en/zh.
   If a string is built from pieces, translate the pieces; do not concatenate Persian grammar.
   Plurals: English needs them (`1 lesson` / `2 lessons`), Chinese does not.
2. **AI prompts** (system prompts, grading instructions): where the model is told to answer or
   explain in Persian, make it use `learnerLanguageName` instead (English instructions to the model
   are fine and preferred). Parsing of model output must keep working in every language.
   Keep French-related behaviour as it is.
3. **English gloss next to the native gloss:** content items have `fa` (the learner's language,
   which for English learners is English) and `en` (English gloss). Wherever the UI shows the
   `en` gloss in addition to `fa` (the `showEnglish` setting), show it only when
   `I18n.lang == AppLang.FA`; also hide the `showEnglish` toggle otherwise.
4. Text-direction code: things that assume the interface is RTL (`TextDirection.Rtl` hard-coded,
   `isRtl` checks deciding where Persian goes) must work in LTR too. `Ltr { }` wrappers around
   French stay.
5. Comments may stay Persian or English, they are not shown.

## Rules

- Edit **only your assigned files**. Other agents edit other files at the same time.
- Compile: `cd /Users/behrad/Documents/projects/french-app && export JAVA_HOME=~/.gradle/jdks/microsoft-21-aarch64-os_x.2/jdk-21.0.12+8/Contents/Home ANDROID_HOME=/opt/homebrew/share/android-commandlinetools && ./gradlew -q :shared:compileDebugKotlinAndroid`
  (for `app/` files: `./gradlew -q :app:compilePlayDebugKotlin`). Errors in files that are not yours
  may be another agent's work in progress: wait and retry, do not touch them.
- When done, check no Persian literal is left outside the first argument of `tr(`:
  `grep -n '[ا-ی]' <file>` and look at each hit.
- Do not commit.
