# Cap TEF

An Android app that takes a Persian speaker from zero French to the TEF Canada exam
(target: NCLC 7 in all four skills), in five-minute sessions.

- **Course**: CEFR A1 → B2, one JSON file per unit (`app/src/main/assets/content/units`).
  Each unit has vocabulary, ready-made phrases, grammar with drills, a listening dialogue,
  a reading text, a pronunciation point and a writing and a speaking task.
- **Method**: spaced repetition per item, retrieval practice, a recognition → recall ladder,
  listening from day one, errors re-asked in the same session. See `docs/CURRICULUM.md`.
- **TEF Canada**: exam guide, reading and listening simulators in the current format
  (40 questions each, audio played once), timed writing (sections A and B) and speaking
  role-plays (sections A and B).
- **Audio**: Android text-to-speech (France or Canada accent) for listening; Android speech
  recognition for speaking exercises.
- **AI (optional)**: with an OpenRouter key entered in the app's settings: writing correction
  against the published TEF criteria, an examiner for the speaking role-plays, pronunciation
  analysis from a recording, a conversation partner, and fresh reading/listening passages.
- **Updates**: every push to the default branch builds a signed APK in GitHub Actions and
  publishes it as a release. The app checks the latest release each time it comes to the
  foreground and offers to download and install it.

## Build

```
./gradlew assembleDebug          # APK in app/build/outputs/apk/debug
./gradlew testDebugUnitTest      # logic tests + content loading
./gradlew recordRoborazziDebug   # screenshots in app/build/outputs/roborazzi
python3 tools/validate_content.py
```

Requires JDK 17+ and the Android SDK (platform 36).

## Content

Read `docs/CONTENT_GUIDE.md` before touching anything under `assets/content`. Units listed in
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
