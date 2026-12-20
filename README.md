# Kris Keyboard (KKB)

A personal Android keyboard for Kris's Xiaomi 17 Ultra: Thai Kedmanee and English layouts, Gemini dictation
that mixes Thai and English, on-phone suggestions and autocorrect (with Thai word-pair context), ✨ แก้ sentence
fixes with Gemini, emoji, and a usage/cost view. Sideloaded only; never published.

- Design doc: https://claude.ai/artifact/UEZgZZXhrWqrwtsvn2BCXt
- Plans: `docs/superpowers/plans/`

## Getting a new version

Every push to `main` runs **Actions → Build APK**, which tests, builds a signed APK and attaches it to a new
**Release**. On the phone: open the latest Release, download `Kris-Keyboard-<version>.apk`, install over the old one.

## Signing

The APK is signed with `keystore/kris-keyboard.jks` (alias `kris`). The key file and its passwords are **never
committed**; the build reads them from these repository secrets:

| Secret | What it holds |
|---|---|
| `KEYSTORE_BASE64` | the .jks file, base64-encoded |
| `KEYSTORE_PASSWORD` | the keystore password |
| `KEY_PASSWORD` | the key password |

Keep an offline copy of the key file and passwords. If they are lost, a new build can't install over the app
already on the phone (it would have to be uninstalled, losing settings and learned words).

## Building locally

JDK 21 and the Android SDK (platform 36). Put the key in `keystore/` and the passwords in
`keystore/signing.properties` (`storePassword=…`, `keyPassword=…`), then `./gradlew testDebugUnitTest assembleRelease`.

## Data sources

See `app/src/main/assets/dict/SOURCES.md` and `app/src/main/assets/emoji/SOURCES.md`.

## License

The code is under the [MIT License](LICENSE): use, change and share it, also commercially, as long as you keep the
copyright notice. The word lists, emoji data and Bloody Bunny picture have their own terms; see
[THIRD_PARTY.md](THIRD_PARTY.md).
