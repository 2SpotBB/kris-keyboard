# Kris Keyboard (KKB)

A free Android keyboard for people who type in both Thai and English: Thai Kedmanee and English layouts,
suggestions and autocorrect that work on the phone, voice typing that mixes both languages, ✨ แก้ sentence fixes and
translation with Gemini, emoji, and a usage/cost view.

**[Download the latest version](https://github.com/2SpotBB/kris-keyboard/releases/latest)** (the `.apk` file under
Assets). It is not on Google Play, so Android asks you to allow the install.

- Design doc: https://claude.ai/artifact/UEZgZZXhrWqrwtsvn2BCXt
- Plans: `docs/superpowers/plans/`

## Features

### Typing
- Thai (Kedmanee) and English layouts; the 🌐 key switches between them, and each new text field starts in English
- English number row; hold a digit for its symbol (1 → !)
- Numbers on the Thai layout: hold a top-row key for 1–0, or press Shift for ๑–๐
- Number pad and a symbols page; the pad opens by itself in number and phone fields
- Slide on the space bar to move the cursor
- Hold Delete to keep deleting, or slide left from it to delete whole words
- Double-tap Shift for caps lock, double-tap space for a full stop (English)
- Automatic capitals at the start of English sentences

### Suggestions and autocorrect
- Up to three word suggestions while you type, plus next-word suggestions, in Thai and English
- Works on the phone, without internet
- Fixes typos when you press space; Delete straight after brings back what you typed
- Finds typos inside Thai text written without spaces, and fixes doubled or swapped Thai marks
- Learns the words you use

### Voice typing (needs a Gemini key)
- Speak Thai and English, mixed in the same sentence
- Words appear live while you speak
- Stops by itself after a pause (1 to 3 seconds, your choice); up to 2 minutes at a time
- Undo after inserting, Retry if it fails
- Your own word list for names and special terms
- Optional clean-up of "umm" and self-corrections (when live text is off)

### ✨ Fix and translate (needs a Gemini key)
- Fixes spelling in the current line and highlights each change
- Translates the line, Thai → English or English → Thai
- Nothing changes until you tap to accept

### Emoji
- Full emoji panel with recent emoji
- Search in Thai or English
- Skin tones: hold an emoji to choose; your choice is remembered

### Clipboard
- Keeps the last 20 copied texts; pin the ones you want to keep
- One-tap paste button right after you copy something
- Skips text marked as sensitive and anything copied in a password field

### Shortcuts and quick buttons
- Text shortcuts: type a short code and space to get the full text
- 🏠 and $ buttons type your saved address or payment number in one tap

### Look and feel
- Seven themes: Follow system, Light, Dark, Neon RGB, Neon 3D, Apple light, Apple dark
- Adjustable lighting speed and glow for the neon themes
- Key colours: a tint for Enter and Shift, one for the space bar, and lighter or darker Thai vowel and tone keys
- Separate key height and letter size for Thai and English
- Vibration on key press, on or off

### Gemini key and cost
- Uses your own Gemini API key, with a button to test it
- Choose which Gemini models to use
- Shows this month's use and estimated cost in baht, with a six-month chart

### Privacy
- Learned words, clipboard, shortcuts and settings stay on the phone and are left out of phone backups
- The Gemini key is stored encrypted
- Does not learn from password fields, or where an app asks keyboards not to (such as incognito tabs)
- Voice recordings and ✨ text go to Google Gemini, only when you use those features

Needs Android 13 or newer.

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
