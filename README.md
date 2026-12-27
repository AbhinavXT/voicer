# Voicer

An Android browser that is private by default and reads web pages aloud.

- **Private, always.** Every tab is a Gecko private session. Cookies, cache and site storage stay in memory and
  are gone when the tabs close. There is no history, and screenshots are blocked.
  Storage that Gecko would back with files (IndexedDB, service workers) is off, so a few web apps may not work.
- **Remembers only what you ask it to.** "Remember this site" in the menu keeps that site's sign-in, its local
  storage, and the pages opened there and how far they were read, or only those of the three you tick. They are
  saved encrypted, with a key that Android's keystore never hands out, and are left out of backups. "Forget site" or
  "Clear everything" deletes them. The start page does not show them; the menu's "Remembered sites" does.
- **App lock.** Turned on in the menu, it asks for the phone's fingerprint, face or PIN each time Voicer is opened.
- **Your own gestures.** Draw strokes on a page, such as up then left, to change tabs, close one, reload and so on.
  Draw your own and choose what they do under "Gestures" in the menu.
- **Themes.** The same as NovelForge's: light, dark or the phone's choice with an accent colour, twelve ready-made
  palettes such as Paper, Nord and AMOLED, or your own colours. Sites with a dark look follow it.
- **Reads any page.** Tap Listen to hear it from what is on screen, or select text and choose
  "Listen from here". The sentence and word being read are marked on the page.
- **Keeps reading** while you browse other pages or lock the phone, until you stop it.
- **Google's voices**, and those of the phone's own speech engine if that is another, listed apart from the others.
- **Neural voices.** Kokoro, Kitten and Piper voices in 24 languages, each kind in its own list. They are downloaded
  under Voice settings and run on the phone. They mark the sentence being read, but not each word.
- **Offline voices by default.** Online voices send the page's text to their provider, so they are opt-in.

## Build

Needs JDK 17 or later and the Android SDK.

    ./gradlew :app:assembleDebug

makes one APK per processor type in `app/build/outputs/apk/debug`. Nearly all current phones use `arm64-v8a`.

## Test

    ./gradlew :app:testDebugUnitTest :app:lintDebug

`reader-test/test_reader.py` runs the page reader in desktop Firefox; its first lines say how.

## How it fits together

| Part | Where |
|---|---|
| Finding, marking and following text in the page | `app/src/main/assets/reader` (a bundled WebExtension) |
| Gestures: strokes and what they do | `gesture/` |
| Tabs, private sessions, link to the page script | `browser/` |
| Sentence queue, engines, media controls | `tts/` |
| Neural voices: list, downloads, synthesis | `tts/NeuralCatalog.kt`, `VoiceStore.kt`, `SherpaSynthesizer.kt` |
| Keeping Gecko off the disk | `browser/MemoryOnly.kt` |
| Themes: what can be chosen, and its colours | `ui/theme/` |
| Screens | `ui/` |

`SpeechPlayer` holds the page's whole text, so reading does not depend on the page staying open. A new voice
engine only has to implement `TtsEngine`.

Neural voices run on [Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx) and come from its GitHub releases. Each
has its own licence, in its archive or on its model page. To add one, list it in `NeuralCatalog`.

The app's font is [Atkinson Hyperlegible Next](https://github.com/googlefonts/atkinson-hyperlegible-next), under the SIL
Open Font License in `app/src/main/assets/licenses`.
