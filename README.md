# Voicer

An Android browser that is private by default and reads web pages aloud.

- **Private, always.** Every tab is a Gecko private session. Cookies, cache and site storage stay in memory and
  are gone when the tabs close. There is no history, and screenshots are blocked.
  Storage that Gecko would back with files (IndexedDB, service workers) is off, so a few web apps may not work.
- **Remembers only what you ask it to.** "Remember this site" in the menu keeps that site's sign-in, its local
  storage, and the pages opened there and how far they were read, or only those of the three you tick. They are
  saved encrypted, with a key that Android's keystore never hands out, and are left out of backups. "Forget site" or
  "Clear everything" deletes them. The start page does not show them; "Remembered sites" under Settings does, and so does typing
  an address if you turn on "Suggest remembered sites" there.
- **App lock.** Turned on under Settings, it asks for the phone's fingerprint, face or PIN each time Voicer is opened.
- **Your own gestures.** Draw strokes on a page, such as up then left, to change tabs, close one, reload and so on.
  Draw your own and choose what they do under Settings, "Gestures".
- **Swipe between tabs.** Swipe the bar with the address, or the one with the buttons: right for the next tab, left for the
  one before. Keep going to pass several; a strip shows where lifting the finger goes.
- **Tabs as pictures.** The list of tabs shows what each page looked like. The pictures are only in memory, and go with the page.
- **Undo for tabs.** A tab closed from the list, where it can also be swiped away, or by a gesture can be had back as it was for
  a few seconds. Then it is gone for good. Closing the last tab ends the private session at once, without an undo.
- **Hold for more.** Hold the address to paste, copy or share, and the tabs button for a new tab. What is copied is looked at only
  when you paste: a link opens, and anything else is shown to you before it goes to the search engine.
  Hold Back or Forward for the pages of that tab, to go straight to one. Hold a link to open it in the background.
- **Address bar where you want it.** At the top, or above the buttons at the bottom, within reach of the thumb.
- **Suggests without asking anyone.** While you type an address, open tabs that fit are offered. Nothing you type goes to a search
  engine before you press Go.
- **Tells about the site.** Tap the lock: whether the connection is secure, how many requests to ads and trackers were stopped, and
  a way to delete what that site has stored, without closing the other tabs.
- **One place for settings**, with a search. Tips about what is easily missed are shown once; only that they were is kept.
- **Room for the page.** The bars go while you scroll down, and come back when you scroll up a little. While something is read
  aloud they stay. Pull down from the top of a page to reload it. Both can be turned off under Settings.
- **Closes tabs when you are away**, if you choose so under Settings: the private session ends once Voicer has been out of sight for 5
  minutes, 15 or an hour. Not while it reads aloud or saves something. Remembered sites and taught words stay.
- **Themes.** The same as NovelForge's: light, dark or the phone's choice with an accent colour, twelve ready-made
  palettes such as Paper, Nord and AMOLED, or your own colours. Sites with a dark look follow it.
- **Reads any page.** Tap Listen to hear it from what is on screen, or select text and choose
  "Listen from here". The sentence and word being read are marked on the page.
- **Goes on by itself.** At the end of a page it opens and reads the next page or chapter, but only through a plain
  "Next" link to the same site. Turn it off under Settings.
- **Listening queue.** "Listen later", in the menu or by holding down a link, lines up pages and files. Nothing is fetched
  before its turn, and the list is only in memory. It comes before the next page.
- **A player in full.** Tap the player, or swipe it up, to follow the text in large letters, drag the place in it, go by paragraph
  or heading, and set the speed or the sleep timer. The timer fades out, or stops at the end of the page.
- **Files and shared text.** Reads PDF, EPUB, HTML and text files, from "Open a file" or shared from other apps. They are
  read into memory and never copied.
- **Text only.** Shows a page without everything around it. "Aa" sets the size, font, line spacing and margins. Tap a sentence to go on from there.
- **Says words your way.** Teach it names and abbreviations, or have words skipped. Kept encrypted, as names can tell what
  someone reads.
- **Reads what matters.** "What is read" under Settings passes over lines of links, citation marks or code, and can read
  what a page says its pictures show. In tables with headings, "20" is read as "Price: 20".
- **Buttons your way.** Next and previous on headphones and in the notification move by sentence, paragraph or page.
- **A speed and voice for one site.** For a remembered site, turn on "Only for" that site in the voice settings while it is
  read.
- **A voice for dialogue.** In stories, another voice can read what is in quotation marks.
- **Saves audio.** Makes an M4A file of a page, on the phone, with a downloaded voice.
- **Translates on the phone.** The page's text stays there. Language data comes from Mozilla, who can see which languages,
  and it stays on the phone.
- **Blocks ads** and trackers by a list of hosts inside the app, which is never updated behind your back. It can be turned
  off for a site until Voicer is closed. Empty places where ads were may remain.
- **Encrypted DNS**, if you choose a server for it under Settings. Your network can then not read the names of the
  sites you look up, but the server can. If it cannot be reached, pages do not load, rather than asking the phone's DNS.
- **At hand.** Hold down the app's icon for a new tab, to listen to copied text, or to clear everything. The last two are
  also Quick Settings tiles. Clearing ends the private session at once, and asks before it forgets sites and words.
- **Backup.** One file, encrypted with your password, takes remembered sites, words, gestures, theme and settings to another
  phone. The app lock and downloaded voices are not in it.
- **Browser basics.** Find in page, desktop site, links shared without tracking codes, a choice of search engine or your
  own, uploads, and downloads that are saved only where you say.
- **Keeps reading** while you browse other pages or lock the phone, until you stop it.
- **Google's voices**, and those of the phone's own speech engine if that is another, listed apart from the others.
- **Neural voices.** Kokoro, Kitten and Piper voices in 24 languages, each kind in its own list. They are downloaded
  under Voice settings and run on the phone. They mark the sentence being read, but not each word.
- **Offline voices by default.** Online voices send the page's text to their provider, so they are opt-in.

## What can leave the private session

Everything else is gone when the tabs close. These stay, or leave the phone, and only because you ask:

- Remembered sites, taught words and settings, on the phone. The first two are encrypted.
- Files you save, which other apps may be able to open. Downloaded voices and language data.
- Backups, where you save them. They hold the sign-ins of remembered sites, protected only by the password you chose.
- Files you pick for a page to upload are first copied to a folder only Voicer can open. The copies are deleted when the
  last tab closes, or when Voicer next starts if Android ended it.
- What sites, the search engine, the DNS server and, if allowed, online voices are sent.

## Build

Needs JDK 17 or later and the Android SDK.

    ./gradlew :app:assembleDebug

makes one APK per processor type in `app/build/outputs/apk/debug`. Nearly all current phones use `arm64-v8a`.

## Release

1. Change `version` in `app/build.gradle.kts`, and merge that into `main`.
2. Tag it and push the tag: `git tag v0.1.0 && git push origin v0.1.0`.

`.github/workflows/release.yml` then runs the tests and puts signed APKs on a GitHub release. To try the signing without
releasing, start it by hand under Actions: the APKs are then attached to the run. It needs these secrets: `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Test

    ./gradlew :app:testDebugUnitTest :app:lintDebug

`reader-test/test_reader.py` runs the page reader in desktop Firefox; its first lines say how.

## How it fits together

| Part | Where |
|---|---|
| Finding, marking and following text in the page | `app/src/main/assets/reader` (a bundled WebExtension) |
| Gestures: strokes and what they do | `gesture/` |
| Tabs, private sessions, link to the page script, queue, downloads | `browser/` |
| Text from files | `document/` |
| Links, text and files from other apps | `OpenActivity.kt` |
| Shortcuts and tiles | `Shortcuts.kt` |
| Closing the tabs when away | `AutoClear.kt` |
| Backup, and the format of its file | `backup/` |
| Blocked hosts | `assets/reader/hosts.txt`, used by `block.js` |
| Sentence queue, engines, media controls | `tts/` |
| Neural voices: list, downloads, synthesis | `tts/NeuralCatalog.kt`, `VoiceStore.kt`, `SherpaSynthesizer.kt` |
| Keeping Gecko off the disk | `browser/MemoryOnly.kt` |
| Themes: what can be chosen, and its colours | `ui/theme/` |
| Screens | `ui/` |

`SpeechPlayer` holds the page's whole text, so reading does not depend on the page staying open. A new voice
engine only has to implement `TtsEngine`.

Neural voices run on [Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx) and come from its GitHub releases. Each
has its own licence, in its archive or on its model page. To add one, list it in `NeuralCatalog`.

The blocked hosts are from [AdAway](https://adaway.org) (CC BY 3.0) and [Steven Black](https://github.com/StevenBlack/hosts)
(MIT). E-books and PDFs are read with [jsoup](https://jsoup.org) (MIT) and
[PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache 2.0).

The app's font is [Atkinson Hyperlegible Next](https://github.com/googlefonts/atkinson-hyperlegible-next), under the SIL
Open Font License in `app/src/main/assets/licenses`.
