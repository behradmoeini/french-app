# Cap TEF

An Android and iOS app that takes a Persian speaker from zero French to the TEF Canada exam
(target: NCLC 7 in all four skills), in five-minute sessions.

Both apps share one codebase (Kotlin Multiplatform + Compose Multiplatform): the course, the
review system, the TEF simulators and the whole interface live in `shared/`. Only speech,
microphone, notifications, file sharing and updates have a per-platform implementation
(`app/` for Android, `shared/src/iosMain` + `iosApp/` for iOS).

- **Course**: CEFR A1 → B2, one JSON file per unit (`shared/src/commonMain/composeResources/files/content/units`).
  Each unit has vocabulary, ready-made phrases, grammar with drills, a listening dialogue,
  a reading text, a pronunciation point and a writing and a speaking task.
- **Method**: spaced repetition per item, retrieval practice, a recognition → recall ladder,
  listening from day one, errors re-asked in the same session. See `docs/CURRICULUM.md`.
- **TEF Canada**: exam guide, reading and listening simulators in the current format
  (40 questions each, audio played once), timed writing (sections A and B) and speaking
  role-plays (sections A and B).
- **Audio**: Android text-to-speech (France or Canada accent) for listening; Android speech
  recognition for speaking exercises.
- **AI (optional)**: connect any of Gemini (free tier), OpenRouter (free `:free` models), Claude or
  OpenAI in settings and pick which one answers. OpenRouter connects with one tap (OAuth PKCE,
  callback `captef://auth/openrouter`); for the others the app opens the key page and picks the
  new key up from the clipboard when the learner comes back. Used for writing correction against
  the TEF criteria, the speaking examiner, a conversation partner and fresh passages.
- **Pronunciation (optional)**: a model that hears audio (Gemini, an OpenRouter audio model or
  OpenAI gpt-audio) listens to the recording itself; with none connected, the text AI infers
  likely problems from the speech recognizer's transcript.
- **Updates**: every push to the default branch builds a signed APK and an iOS IPA in GitHub
  Actions and publishes them as a release. Both apps check the latest release each time they
  come to the foreground. Android downloads and installs the update itself; iOS hands it to
  AltStore / SideStore (see below).

## Installing on an iPhone

iOS only installs signed apps. Without a paid Apple Developer account the IPA is installed with
**AltStore** or **SideStore** using a free Apple ID; such installs expire after 7 days and AltStore
refreshes them automatically while AltServer runs on the same Wi-Fi.

1. Install AltStore (https://altstore.io) or SideStore (https://sidestore.io) on the iPhone.
2. In AltStore: Browse → Sources → + and add
   `https://github.com/behradmoeini/french-app/releases/download/altstore/altstore-source.json`.
3. Install **Cap TEF** from that source. New versions then show up in AltStore's Updates tab,
   and the app itself offers them on launch.

Alternatively download `cap-tef-<version>.ipa` from the latest release and install it with
Sideloadly. With a paid developer account the same CI job can be extended to upload to TestFlight.

## Build

```
./gradlew assembleSideloadDebug          # APK in app/build/outputs/apk/sideload/debug
./gradlew testSideloadDebugUnitTest      # logic tests + content loading
./gradlew recordRoborazziSideloadDebug   # screenshots in app/build/outputs/roborazzi
python3 tools/validate_content.py
```

Requires JDK 17+ and the Android SDK (platform 36; `bash tools/setup-android-sdk.sh` installs it).

iOS (needs macOS with Xcode and `brew install xcodegen`):

```
cd iosApp && xcodegen generate && open CapTef.xcodeproj   # the build compiles the Kotlin framework
./gradlew :shared:compileKotlinIosArm64                   # also works on Linux: checks the iOS Kotlin code
```

Android has two flavors: `sideload` (the GitHub-release APK: updates itself, no ads) and `play`
(Google Play: no self-update, no `REQUEST_INSTALL_PACKAGES`, AdMob ads).

## Google Play build

```
./gradlew :app:bundlePlayRelease
cp app/build/outputs/bundle/playRelease/app-play-release.aab release/play/CapTEF-play.aab
```

- **Upload key:** read from `~/.play-upload-keys/cap-tef-upload.properties` (`storeFile`,
  `storePassword`, `keyAlias`, `keyPassword`; a relative `storeFile` is resolved next to it).
  It is never in the repo; another path can be given with `PLAY_UPLOAD_PROPERTIES` or
  `-PplayUploadProperties=`. The build stops if the file is missing.
- **Version:** `versionCode` 100 (`-PplayVersionCode=101` for the next upload), `versionName` from
  `-PplayVersionName=`, else `VERSION_NAME`, else `1.0`.
- **Ad ids:** `admobAppId`, `admobBannerId`, `admobInterstitialId`. `gradle.properties` holds
  Google's test ids; put the real ones in `~/.gradle/gradle.properties` (same names), pass them
  with `-P`, or set `ADMOB_APP_ID`, `ADMOB_BANNER_ID`, `ADMOB_INTERSTITIAL_ID`.
- **Ads:** consent (Google UMP) first; an adaptive banner under the main tabs (home, course map,
  practice, TEF menu, profile); an interstitial at most every 4 minutes, only after a lesson,
  review, game or simulator screen is closed. Settings shows "Privacy options" when consent rules
  require it. iOS and the sideload build have no ads (`NoAds`).

## What's new

`release-notes.md` tells learners what an update changed. Rewrite it with every update (do not add to the old lines):

- 1 to 5 lines, each starting with `- `, at most 120 characters, in plain English. Say what the learner notices, nothing
  technical. For something tiny one line is enough, but say where: `- Small bug fixes in listening.`
- The lines are built into the app, which shows them once on the first open after an update, whoever installed it
  (`update/WhatsNew.kt`). They are also the text of the GitHub release, which the update prompt shows before
  updating, and of the AltStore version.
- Put the same lines in Google Play's "What's new" field when uploading the bundle.

If the app's code changed and the lines did not, the release stops before anything is built: in GitHub Actions on the
default branch (compared with the last `v*` tag) and in `bundlePlayRelease` (compared with the last bundle built on
this computer, remembered in the local git ref `refs/play-builds/<versionCode>`). Check by hand with
`python3 tools/check_release_notes.py`.

## Content

Read `docs/CONTENT_GUIDE.md` before touching anything under `shared/src/commonMain/composeResources/files/content`. Units listed in
`course.json` that have no file yet are skipped by the app, so the course can grow release by
release.

## Signing

`keystore/release.jks` is committed on purpose so that every CI build is signed with the same
key and can be installed over the previous one. It protects nothing: anyone can sign an APK
with it. The app only downloads updates from this repository's releases over HTTPS. To use a
private key instead, add the repository secrets `SIGNING_KEYSTORE_BASE64`,
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` (the first build signed
with a new key cannot be installed over an older one; uninstall once).

## Fonts

Vazirmatn (SIL Open Font License 1.1), © The Vazirmatn Project Authors.
