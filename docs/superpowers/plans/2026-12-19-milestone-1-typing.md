# Kris Keyboard — Milestone 1 (Typing) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An installable APK that replaces Gboard for everyday typing in English and Thai (no voice, suggestions, autocorrect or emoji yet), with a settings app that stores the Gemini key for milestone 2.

**Architecture:** One Gradle module. A pure-Kotlin core (`layout/`, `ime/KeyboardController`, `ime/TextEdits`, `ime/FieldKind`) holds every rule and is unit-tested on the JVM. A thin Android shell (`KrisImeService`, Compose `ui/`, `settings/`) wires that core to the input connection, the screen and storage, and is tested with Robolectric.

**Tech Stack:** Kotlin 2.2.0, Android Gradle Plugin 8.12.0, Gradle 8.14.3 (already installed here), JDK 21 toolchain targeting Java 17 bytecode, Jetpack Compose BOM 2025.07.00, AndroidX DataStore Preferences 1.1.7, JUnit 4.13.2, Robolectric 4.15.1, Compose ui-test-junit4. Versions are pinned in `gradle/libs.versions.toml`; if one fails to resolve, take the nearest newer stable release and note it in the commit.

**Spec:** Kris Keyboard design document — https://claude.ai/artifact/UEZgZZXhrWqrwtsvn2BCXt. Reference UI (approved) — https://claude.ai/artifact/3AZ2nBGfcYehzJdE8Skysk, artboards *Thai Kedmanee · dark*, *Thai shift layer*, *Numbers · numpad*, *Settings*.

**Later milestones get their own plans:** 2 Voice, 3 Suggestions + autocorrect, 4 Emoji, 5 Polish.

## Global Constraints

- Package and application id: `com.kris.keyboard`. App label: `Kris Keyboard`.
- minSdk 33, targetSdk 36, compileSdk 36. Only device: Xiaomi 17 Ultra, HyperOS, Android 16.
- The APK is built in this workspace with `./gradlew assembleRelease` and sent to Kris; GitHub Actions is added for later, not relied on.
- Release signing key: `keystore/kris-keyboard.jks`, alias `kris`, generated once in Task 1. It is git-ignored and sent to Kris to keep, because every future APK must be signed with it to install over the last one.
- Key text uses the phone's system font (`FontFamily.Default`); no bundled fonts.
- Typed text never leaves the phone. Milestone 1 declares `RECORD_AUDIO` and `INTERNET` in the manifest (needed by milestone 2) but makes no network call.
- Thai main layer: the first three top-row positions are blank, non-tappable space (no ๅ / _). Number hints 4–0 stay on ภ ถ ค ต จ ข ช.
- Thai shift layer top row is exactly `+ ๑ ๒ ๓ ๔ ๕ ๖ ๗ ๘ ๙ ๐ -`; ◌ู is the first key of row 2; there is no ฿ key anywhere on the Thai layers.
- Combining Thai marks are labelled with a leading U+00A0 for display but commit the bare mark.
- Dark colours (from the approved mockup): board `#1E1F22`, letter key `#3A3B3F`, function key `#3B4555`, Enter `#46536A`, text `#E6E6E9`, hint `#A2A5AB`, shift-on key `#D3E3FD` with `#0B1D3A` icon. Light colours: board `#EEF0F3`, letter key `#FFFFFF`, function key `#D3DBE8`, Enter `#0B57D0` with white icon, text `#1F1F1F`, hint `#5F6368`. Theme follows the system unless Settings overrides it.
- Key geometry: 12 columns on Thai layers, 10 on English; key height from Settings (40–56 dp, default 46 dp), 4 dp gap between keys, 9 dp between rows, corner radius 9 dp; `?123` and Enter are pills.

## Review Focus

1. **Deleting Thai and emoji.** Delete after `ป่` must leave `ป` (one code point), but delete after `👍🏽` or `👨‍👩‍👧` must remove the whole emoji, never leave half a surrogate pair. Tested in Task 3.
2. **Combining-mark keys commit the bare mark.** Tapping the ◌้ key must commit `"\u0E49"`, not `"\u00A0\u0E49"`; a stray NBSP in Kris's messages would be invisible and break search. Tested in Task 2.
3. **No input connection.** Switching apps mid-keystroke leaves `currentInputConnection` null; key presses must be dropped silently, not crash the keyboard. Tested in Task 6.
4. **Fields where English helpers would be wrong.** Auto-capitalise and double-space-full-stop must not fire in Thai, or in email, URL, password or number fields. Tested in Task 4.
5. **Selection then Delete.** With text selected, Delete removes the selection only, not one more character. Tested in Task 3.

---

## File Structure

```
kris-keyboard/
├─ settings.gradle.kts, build.gradle.kts, gradle.properties
├─ gradle/libs.versions.toml
├─ .gitignore                         keystore/, local.properties, build/
├─ .github/workflows/build.yml        tests + signed APK (for later use)
├─ keystore/kris-keyboard.jks         git-ignored
└─ app/
   ├─ build.gradle.kts
   └─ src/
      ├─ main/
      │  ├─ AndroidManifest.xml
      │  ├─ res/xml/method.xml          IME + en_US, th_TH subtypes
      │  ├─ res/values/strings.xml
      │  └─ java/com/kris/keyboard/
      │     ├─ layout/Key.kt             KeyAction, KeySpec, KeyStyle, KeyboardLayout, LayoutId
      │     ├─ layout/Layouts.kt         every layout's rows
      │     ├─ ime/TextOutput.kt         interface the controller writes through
      │     ├─ ime/TextEdits.kt          how many chars Delete removes
      │     ├─ ime/FieldKind.kt          EditorInfo → FieldKind
      │     ├─ ime/KeyboardController.kt the state machine
      │     ├─ ime/InputConnectionOutput.kt
      │     ├─ ime/KrisImeService.kt
      │     ├─ ui/Theme.kt               KeyboardColors light/dark
      │     ├─ ui/KeyboardView.kt        rows + suggestion-strip slot
      │     ├─ ui/KeyButton.kt           tap, long-press popup, repeat, haptics
      │     └─ settings/
      │        ├─ Prefs.kt               DataStore-backed settings
      │        ├─ SecureKeyStore.kt      AES-GCM encryption of the API key
      │        └─ SettingsActivity.kt    Compose settings screen
      └─ test/java/com/kris/keyboard/    mirrors main/
```

---

### Task 1: Project scaffold, signing and an empty keyboard that installs

**Files:**
- Create: everything in the tree above outside `app/src/main/java` and `app/src/test`, plus `ime/KrisImeService.kt` as an empty `InputMethodService` and `test/.../SmokeTest.kt`

**Interfaces:**
- Produces: a building project; `./gradlew testDebugUnitTest assembleRelease` succeeds; release APK at `app/build/outputs/apk/release/app-release.apk`.

- [ ] **Step 1: Install the Android SDK into `/opt/android-sdk`**: command-line tools, `platforms;android-36`, `build-tools;36.0.0`, `platform-tools`; accept licences; write `sdk.dir` to `local.properties`.
- [ ] **Step 2: Write `SmokeTest.smokeTest()`** asserting `BuildConfig.APPLICATION_ID == "com.kris.keyboard"`.
- [ ] **Step 3: Run** `./gradlew testDebugUnitTest` — Expected: FAIL (project does not compile yet).
- [ ] **Step 4: Create the Gradle files, manifest and `method.xml`.** Manifest declares `KrisImeService` with `android.permission.BIND_INPUT_METHOD`, the `android.view.InputMethod` intent filter and `@xml/method` metadata; `SettingsActivity` as the launcher activity; permissions `RECORD_AUDIO`, `INTERNET`, `VIBRATE`. `method.xml` sets `android:settingsActivity` and two subtypes: `en_US` and `th_TH`, mode `keyboard`. `buildFeatures { compose = true; buildConfig = true }`. Release build: `isMinifyEnabled = false`, signing from `keystore/kris-keyboard.jks` with passwords read from `keystore/signing.properties`.
- [ ] **Step 5: Generate the signing key once**: `keytool -genkeypair -keystore keystore/kris-keyboard.jks -alias kris -keyalg RSA -keysize 4096 -validity 36500` with a random password written to `keystore/signing.properties`.
- [ ] **Step 6: Add `.github/workflows/build.yml`**: on push, JDK 17, `./gradlew testDebugUnitTest assembleRelease`, keystore decoded from secret `KEYSTORE_BASE64` and passwords from `KEYSTORE_PASSWORD` / `KEY_PASSWORD`, APK uploaded as a workflow artifact.
- [ ] **Step 7: Run** `./gradlew testDebugUnitTest assembleRelease` — Expected: BUILD SUCCESSFUL, signed `app-release.apk` exists (`apksigner verify` passes).
- [ ] **Step 8: Commit** `scaffold project, signing and empty input method`.

### Task 2: Key model and all layouts

**Files:**
- Create: `layout/Key.kt`, `layout/Layouts.kt`
- Test: `test/.../layout/LayoutsTest.kt`

**Interfaces:**
- Produces:
  - `sealed interface KeyAction { data class Text(val text: String); data object Shift; data object Delete; data object Enter; data object Space; data object SwitchLanguage; data object ToSymbols; data object ToLetters; data object MoreSymbols; data object Emoji; data object Mic; data object None }`
  - `enum class KeyStyle { Letter, Function, Enter, Pill, Blank }`
  - `data class KeySpec(val label: String, val action: KeyAction, val width: Float = 1f, val hint: String? = null, val longPress: List<String> = emptyList(), val style: KeyStyle = KeyStyle.Letter)`
  - `enum class LayoutId { EN, EN_SHIFT, TH, TH_SHIFT, NUMPAD, SYMBOLS }`
  - `data class KeyboardLayout(val id: LayoutId, val rows: List<List<KeySpec>>)`
  - `object Layouts { fun get(id: LayoutId): KeyboardLayout; val numpadStrip: List<KeySpec> }`

Layout contents (rows top to bottom, bottom row last). Combining marks are written `M(x)`: label `"\u00A0x"`, action `Text("x")`.

| Layout | Rows |
| --- | --- |
| TH | `Blank×3 ภ ถ M(ุ) M(ึ) ค ต จ ข ช` (hints 4 5 on ภ ถ, 6 7 8 9 0 on ค ต จ ข ช; long-press = that digit) · `ๆ ไ M(ำ) พ ะ M(ั) M(ี) ร น ย บ ล` · `ฟ ห ก ด เ M(้) M(่) า ส ว ง ฃ` · `Shift ผ ป แ อ M(ิ) M(ื) ท ม ใ ฝ Delete` · bottom row |
| TH_SHIFT | `+ ๑ ๒ ๓ ๔ ๕ ๖ ๗ ๘ ๙ ๐ -` · `M(ู) " ฎ ฑ ธ M(ํ) M(๊) ณ ฯ ญ ฐ ,` · `ฤ ฆ ฏ โ ฌ M(็) M(๋) ษ ศ ซ . ฅ` · `Shift ( ) ฉ ฮ M(ฺ) M(์) ? ฒ ฬ ฦ Delete` · bottom row |
| EN | `q–p` (hints 1–0, long-press digit) · `a–l` (row inset half a key each side) · `Shift z–m Delete` (Shift, Delete width 1.5) · bottom row |
| EN_SHIFT | EN with upper-case letters |
| NUMPAD | `+ 1 2 3 %` · `- 4 5 6 Delete` · `* 7 8 9 @` · `/ , 0 . =` · `ToLetters(กขค or ABC) MoreSymbols(#+=) Space Enter`; digits width 1.7, others 1 |
| SYMBOLS | `@ # ฿ $ % & - + ( )` · `* " ' : ; ! ? _ / \` · `MoreSymbols(123) , . ~ ^ [ ] { } Delete` · bottom row with ToLetters |

While `NUMPAD` is showing, the strip row holds the quick symbols `( ) : ; " ฿ $ & #` from the approved *Numbers · numpad* artboard (`KeyboardView` gets them via `Layouts.numpadStrip: List<KeySpec>`).

Bottom row on letter layers: `ToSymbols("?123", Pill, 1.75) Emoji(label ",", longPress [","], Function) SwitchLanguage(globe, Function) Space(label "ไทย" or "English", 4.9) Text(".", Function) Enter(Pill, 1.75)`.

- [ ] **Step 1: Write the failing tests** in `LayoutsTest`:
  - `thaiTopRowStartsWithThreeBlanks`: first three keys of `TH` row 0 have `style == Blank` and `action == None`; key 3 label is `ภ` with hint `"4"`.
  - `thaiShiftTopRowIsDigitsInOrder`: labels of `TH_SHIFT` row 0 `== listOf("+","๑","๒","๓","๔","๕","๖","๗","๘","๙","๐","-")`.
  - `thaiShiftRow2StartsWithSaraUu`: `TH_SHIFT` row 1 key 0 action `== Text("\u0E39")`.
  - `noBahtOnThaiLayers`: no key in `TH` or `TH_SHIFT` has `"฿"` in label or action.
  - `combiningMarksCommitBareMark`: every key whose label starts with `"\u00A0"` has `action == Text(label.drop(1))`.
  - `thaiRowsAreTwelveColumnsWide` and `englishRowsAreTenColumnsWide`: sum of widths (plus EN row-1 inset) of each non-bottom row is 12f / 10f.
- [ ] **Step 2: Run** `./gradlew testDebugUnitTest --tests '*LayoutsTest'` — Expected: FAIL, unresolved `Layouts`.
- [ ] **Step 3: Implement `Key.kt` and `Layouts.kt`** with the table above; layouts are built once into a `Map<LayoutId, KeyboardLayout>`.
- [ ] **Step 4: Run the tests** — Expected: PASS.
- [ ] **Step 5: Commit** `add key model and EN/TH/numpad/symbol layouts`.

### Task 3: Text output and Delete rules

**Files:**
- Create: `ime/TextOutput.kt`, `ime/TextEdits.kt`
- Test: `test/.../ime/TextEditsTest.kt`

**Interfaces:**
- Produces:
  - `interface TextOutput { fun commit(text: String); fun deleteChars(count: Int); fun deleteSelection(): Boolean; fun sendEnter(); fun textBeforeCursor(max: Int): String; fun hasSelection(): Boolean }`
  - `object TextEdits { fun charsToDelete(before: String): Int }` — 0 for empty text; if the last code point is in U+0E00–U+0E7F, its UTF-16 length (1); otherwise the UTF-16 length of the last grapheme from `java.text.BreakIterator.getCharacterInstance()`.

- [ ] **Step 1: Write the failing tests:** `charsToDelete("ป่") == 1`, `charsToDelete("abc") == 1`, `charsToDelete("hi👍🏽") == 4`, `charsToDelete("👨‍👩‍👧") == 8`, `charsToDelete("") == 0`, `charsToDelete("เก") == 1`.
- [ ] **Step 2: Run** `--tests '*TextEditsTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** `TextOutput` and `TextEdits.charsToDelete`.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `add text output interface and delete rules`.

### Task 4: Field kinds and the keyboard state machine

**Files:**
- Create: `ime/FieldKind.kt`, `ime/KeyboardController.kt`
- Test: `test/.../ime/FieldKindTest.kt`, `test/.../ime/KeyboardControllerTest.kt` (uses a `FakeTextOutput` holding a `StringBuilder` and selection range)

**Interfaces:**
- Consumes: `Layouts`, `KeyAction`, `TextOutput`, `TextEdits`.
- Produces:
  - `enum class FieldKind { TEXT, EMAIL, URL, PASSWORD, NUMBER, PHONE, PIN }` and `fun fieldKindOf(inputType: Int): FieldKind`
  - `enum class Lang { EN, TH }`; `enum class ShiftState { OFF, ONCE, LOCKED }`
  - `data class KeyboardState(val layout: LayoutId, val lang: Lang, val shift: ShiftState, val field: FieldKind)`
  - `class KeyboardController(private val out: TextOutput, private val now: () -> Long, initialLang: Lang = Lang.TH)` with `val state: StateFlow<KeyboardState>`, `fun onStartInput(field: FieldKind, startOfField: Boolean)`, `fun onKey(action: KeyAction)`.

Rules the controller implements (each has a test below):
- `NUMBER`, `PHONE`, `PIN` fields open `NUMPAD`; others open the letter layer of the current language.
- `SwitchLanguage` toggles EN ↔ TH and keeps it for the next field.
- Shift tap: OFF → ONCE; ONCE → OFF; two taps within 300 ms → LOCKED; any tap from LOCKED → OFF. ONCE returns to OFF after one `Text` key.
- Auto-capitalise (EN only, `TEXT` fields only): shift becomes ONCE at the start of the field and after `". "`, `"! "`, `"? "` or a newline.
- Double space (EN, `TEXT` only): a `Space` within 400 ms of a previous `Space` that followed a letter replaces the trailing space with `". "`.
- `Delete`: if `out.hasSelection()` call `deleteSelection()` only; else `deleteChars(TextEdits.charsToDelete(out.textBeforeCursor(16)))`.
- `ToSymbols` → `NUMPAD`; `MoreSymbols` toggles `NUMPAD` ↔ `SYMBOLS`; `ToLetters` → letter layer of the current language.

- [ ] **Step 1: Write the failing tests:**
  - `FieldKindTest`: `TYPE_CLASS_NUMBER → NUMBER`, `TYPE_CLASS_PHONE → PHONE`, `TYPE_CLASS_NUMBER or TYPE_NUMBER_VARIATION_PASSWORD → PIN`, `TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_PASSWORD → PASSWORD`, `TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_EMAIL_ADDRESS → EMAIL`, `TYPE_CLASS_TEXT or TYPE_TEXT_VARIATION_URI → URL`, `TYPE_CLASS_TEXT → TEXT`.
  - `numberFieldOpensNumpad`, `phoneFieldOpensNumpad`, `textFieldOpensThaiByDefault`.
  - `languageToggleSurvivesNextField`.
  - `shiftOnceThenLetterReturnsOff`, `doubleTapShiftLocks` (now advances 200 ms), `slowSecondShiftTapTurnsOff` (500 ms).
  - `autoCapAtFieldStartInEnglish`; `noAutoCapInThai`; `noAutoCapInEmailField`.
  - `doubleSpaceInsertsFullStop`: type `hi`, Space, Space at +200 ms → text `"hi. "`; `noDoubleSpaceFullStopInThai`; `noDoubleSpaceFullStopInUrlField`.
  - `deleteWithSelectionRemovesOnlySelection`: text `"hello"`, selection 1..3, Delete → `"hlo"`.
  - `deleteRemovesWholeEmoji`: text `"ok👍🏽"`, Delete → `"ok"`.
- [ ] **Step 2: Run** `--tests '*FieldKindTest' --tests '*KeyboardControllerTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** `fieldKindOf` and `KeyboardController`.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `add field kinds and keyboard state machine`.

### Task 5: Compose keyboard UI

**Files:**
- Create: `ui/Theme.kt`, `ui/KeyButton.kt`, `ui/KeyboardView.kt`
- Test: `test/.../ui/KeyboardViewTest.kt` (Robolectric + `createComposeRule`)

**Interfaces:**
- Consumes: `KeyboardLayout`, `KeySpec`, `KeyStyle`, `KeyboardState`.
- Produces:
  - `data class KeyboardColors(...)` with `val Dark` and `val Light` from Global Constraints; `@Composable fun keyboardColors(theme: ThemeMode): KeyboardColors`.
  - `@Composable fun KeyboardView(layout: KeyboardLayout, state: KeyboardState, colors: KeyboardColors, keyHeight: Dp, strip: @Composable () -> Unit, onKey: (KeyAction) -> Unit, onHaptic: () -> Unit)`.
  - Each key carries `Modifier.testTag("key:" + label)`.

Behaviour: key down fires `onHaptic`, key up fires `onKey`. Long-press (400 ms) on a key with `longPress` shows a popup above the key and commits the option under the finger on release. Delete repeats while held: first repeat at 400 ms, then every 60 ms, every 30 ms after 1 s. Blank keys draw nothing and do not respond. The shift key shows the filled arrow on the light-blue background when `shift != OFF`, plus an underline when `LOCKED`. In M1 the strip slot shows `Layouts.numpadStrip` on `NUMPAD` and an empty row of the same 48 dp height elsewhere.

- [ ] **Step 1: Write the failing tests:** `tapLetterSendsTextAction` (tap `key:ก` → `onKey(Text("ก"))`); `blankKeysIgnoreTaps` (tap at blank cell position → no `onKey`); `longPressShowsDigitAndCommitsIt` (long-press `key:ค` → `Text("6")`); `deleteRepeatsWhileHeld` (hold `key:Delete` 1 000 ms on the main clock → at least 10 `Delete` actions); `shiftKeyShowsOnState` (state `shift = ONCE` → node `key:Shift` has `stateDescription "on"`).
- [ ] **Step 2: Run** `--tests '*KeyboardViewTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** `Theme.kt`, `KeyButton.kt`, `KeyboardView.kt` per the approved reference UI.
- [ ] **Step 4: Run** — Expected: PASS.
- [ ] **Step 5: Commit** `add Compose keyboard UI`.

### Task 6: Input method service wiring

**Files:**
- Create: `ime/InputConnectionOutput.kt`
- Modify: `ime/KrisImeService.kt`
- Test: `test/.../ime/InputConnectionOutputTest.kt` (Robolectric, fake `InputConnection` backed by a `StringBuilder`)

**Interfaces:**
- Consumes: `TextOutput`, `KeyboardController`, `KeyboardView`, `Prefs` (key height, theme, vibrate — Task 7; until then use defaults 46 dp / system / on).
- Produces: `class InputConnectionOutput(private val ic: () -> InputConnection?, private val editorInfo: () -> EditorInfo?) : TextOutput`.

Wiring: `onCreateInputView` returns a `ComposeView` whose window tree gets a `LifecycleOwner`, `ViewModelStoreOwner` and `SavedStateRegistryOwner` owned by the service. `onStartInputView(info, restarting)` calls `controller.onStartInput(fieldKindOf(info.inputType), startOfField = textBeforeCursor(1).isEmpty())`. Haptics use `view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)` when vibrate is on. `sendEnter` performs `info.imeOptions and IME_MASK_ACTION` when it is not `IME_ACTION_NONE` and `IME_FLAG_NO_ENTER_ACTION` is not set; otherwise commits `"\n"`.

- [ ] **Step 1: Write the failing tests:** `commitWritesText`; `nullConnectionIsIgnored` (`ic = { null }`, every method returns without throwing, `textBeforeCursor` returns `""`); `enterPerformsSearchAction` (imeOptions `IME_ACTION_SEARCH` → `performEditorAction(IME_ACTION_SEARCH)`); `enterInMultiLineCommitsNewline`.
- [ ] **Step 2: Run** `--tests '*InputConnectionOutputTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** `InputConnectionOutput` and wire `KrisImeService`.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest` — Expected: all PASS.
- [ ] **Step 5: Commit** `wire controller and UI into the input method service`.

### Task 7: Settings app and encrypted API key

**Files:**
- Create: `settings/Prefs.kt`, `settings/SecureKeyStore.kt`, `settings/SettingsActivity.kt`
- Test: `test/.../settings/SecureKeyStoreTest.kt`, `test/.../settings/PrefsTest.kt`

**Interfaces:**
- Produces:
  - `enum class ThemeMode { SYSTEM, LIGHT, DARK }`
  - `class Prefs(context: Context)` exposing flows and setters for: `theme` (SYSTEM), `keyHeightDp` (46, clamped 40–56), `vibrate` (true), `nextWord` (true), `cleanUpSpeech` (true), `model` (`"gemini-3.5-transcribe"`), `vocabulary: List<String>` (empty by default since 0.8.2).
  - `interface KeyProvider { fun key(): javax.crypto.SecretKey }`; `class AndroidKeystoreProvider : KeyProvider` (alias `kris_gemini_key`, AES-256-GCM, created on first use).
  - `class SecureKeyStore(private val prefs: Prefs, private val keys: KeyProvider)` with `suspend fun save(apiKey: String)`, `suspend fun load(): String?`, `suspend fun clear()`; stores Base64 of 12-byte IV + ciphertext.

Settings screen matches the approved *Settings* artboard, with an extra top card while the keyboard is not enabled or not selected: **Enable Kris Keyboard** (opens `Settings.ACTION_INPUT_METHOD_SETTINGS`) and **Switch keyboard** (`InputMethodManager.showInputMethodPicker()`). The microphone permission is requested from this screen. The API key field is a password field with a Paste button; the key is never shown again after saving, only its last 4 characters.

- [ ] **Step 1: Write the failing tests:** `PrefsTest.defaults` (all defaults above), `PrefsTest.keyHeightIsClamped` (set 80 → 56); `SecureKeyStoreTest.roundTrip` (with a `KeyProvider` returning a fixed `SecretKeySpec`), `SecureKeyStoreTest.storedValueIsNotPlaintext`, `SecureKeyStoreTest.clearRemovesKey`.
- [ ] **Step 2: Run** `--tests '*PrefsTest' --tests '*SecureKeyStoreTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** `Prefs`, `SecureKeyStore`, `AndroidKeystoreProvider`, `SettingsActivity`; make `KrisImeService` read theme, key height and vibrate from `Prefs`.
- [ ] **Step 4: Run** `./gradlew testDebugUnitTest assembleRelease` — Expected: all PASS, signed APK built.
- [ ] **Step 5: Commit** `add settings app and encrypted API key storage`.

### Task 8: Deliver and check on Kris's phone

**Files:** none (delivery and manual check).

- [ ] **Step 1: Send** `app-release.apk` (renamed `Kris Keyboard M1.apk`) and `kris-keyboard.jks` + `signing.properties` to Kris, telling him to keep the key files somewhere safe.
- [ ] **Step 2: Kris installs and checks**, ticking each:
  - App installs; Enable and Switch keyboard buttons work on HyperOS.
  - Thai main layer matches the reference: three blank keys top-left, hints 4–0, ฃ on row 3.
  - Shift layer: `+ ๑…๙ ๐ -` on top, ◌ู first on row 2, no ฿.
  - Typing `ป่` then Delete leaves `ป`.
  - Globe switches to English; capital first letter; double space gives `. `.
  - A phone-number field opens the numpad directly.
  - Dark and light themes follow the phone.
  - Long-press Delete speeds up; key vibration feels like Gboard's.
- [ ] **Step 3: Fix** anything Kris reports, one commit per fix, and resend the APK.
