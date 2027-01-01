# Yoruna

A manga reader for Android with a glass night look, animated themes and a Rust image engine.

[Download](#download) · [Screenshots](#screenshots) · [How to use](#how-to-use) · [Comparison](#comparison) · [Features](#features) · [Help](#help)

## Download

| Phone | Download |
| --- | --- |
| Almost every phone today | [Yoruna-arm64-v8a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-arm64-v8a.apk) |
| Old 32-bit phones | [Yoruna-armeabi-v7a.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-armeabi-v7a.apk) |
| Emulators and Chromebooks | [Yoruna-x86_64.apk](https://github.com/gazahyp/Yoruna/releases/latest/download/Yoruna-x86_64.apk) |

Needs Android 8.0 or newer. The app tells you when there is a new version, and can download it by itself over Wi-Fi.

## Screenshots

| Library | Comic page | Comic dice |
| :---: | :---: | :---: |
| <img src="docs/library.jpg" width="250" alt="Library with covers and a card to continue reading"> | <img src="docs/comic.jpg" width="250" alt="Comic page that shows chapter 1 of 110 and similar comics"> | <img src="docs/dice.jpg" width="250" alt="Comic dice with a random comic and a list picked for you"> |

| Reader | More |
| :---: | :---: |
| <img src="docs/reader.jpg" width="250" alt="Reader with the floating bars open"> | <img src="docs/more.jpg" width="250" alt="More tab with bookmarks, downloads and settings"> |

The screenshots use the Galaxy theme. Covers belong to their own authors and publishers.

## How to use

1. **Install.** Download the file for your phone from the table above and open it. If Android asks, allow your browser to install apps.
2. **Add a place to read from.** Open **Browse > Extensions** and install the ones you want. You can also add a website with the **+** button in **Browse > Sources**, or [read your own files](#help).
3. **Find a comic.** Open a source in **Browse**, or search all of them at once. No idea what to read? Roll the **Comic dice** in **More > My reading**.
4. **Keep it.** Tap the heart on the comic page to put it in your library. New chapters appear in **Updates**.
5. **Read.** Tap **Start**, then tap the middle of the page to open the bars. There you find auto scroll, page bookmarks, translation and settings.
6. **Translate.** Tap the translate icon while you read. Choose the language in **More > Settings > Reader > Translate pages to**. Hold a bubble to see the original text.
7. **Read offline.** Tap the download icon on the comic page and choose the chapters.
8. **Make it yours.** Choose a theme in **More > Settings > Appearance**.

## Comparison

### Translation, before and after

| Original | Translated to Indonesian |
| :---: | :---: |
| <img src="docs/original.jpg" width="380" alt="Comic page with English text"> | <img src="docs/translated.jpg" width="380" alt="The same page with Indonesian text inside the bubbles"> |

Translated inside the app with Google (online). It is a machine translation, so some lines can be wrong or stay untranslated.

*Comic: [Pepper&Carrot](https://www.peppercarrot.com), episode 6, by David Revoy, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The text on the right was replaced by the app.*

### Yoruna and Mihon

Yoruna is built on Mihon v0.21.3. This table compares with that version.

| | Yoruna | Mihon |
| --- | :---: | :---: |
| Extensions, downloads, categories, backups | ✅ | ✅ |
| Trackers such as MyAnimeList and AniList | ✅ | ✅ |
| Reading your own files | ✅ | ✅ |
| Themes with moving scenery | ✅ | ❌ |
| Translation inside the speech bubbles | ✅ | ❌ |
| Auto scroll | ✅ | ❌ |
| Bookmarks for single pages | ✅ | ❌ |
| Comic dice and picks based on your reading | ✅ | ❌ |
| Adding a website by its address | ✅ | ❌ |
| Syncing phones through one file | ✅ | ❌ |
| Ad blocking on web pages | ✅ | ❌ |
| YouTube Music with lyrics | ✅ | ❌ |
| Official project with a large team and community | ❌ | ✅ |

Want the original, simple experience? [Mihon](https://github.com/mihonapp/mihon) is the better choice.

## Features

**Look**
- 12 themes with moving scenery: Night glass, Halloween, Snow, Ocean, Sakura, Aurora, Sunset, Galaxy, Forest, Christmas, Lava, Coffee
- Choose how many covers fit in a row (also by pinching), and their shape, corners and spacing
- Lite mode: one switch that makes the app lighter on the phone

**Reading**
- Auto scroll with adjustable speed
- Page bookmarks
- Floating reading bar with clock and battery
- The comic page and the reader show which chapter you are on and how many there are
- Night filter with its own hours, eye rest reminders and a 7-day reading chart
- Daily reading goal with a streak record
- Cut a panel out of a page and cover spoilers before you share it

**Translation**
- Comic pages translated inside the bubbles, with Google or fully on the phone
- A dictionary for names and terms, a whole chapter at once, and the original text when you hold a bubble

**Finding comics**
- Comic dice and recommendations based on what you read, with the extension that fits you best
- Similar comics above the synopsis, ordered by votes of AniList readers
- An extension list that is ready to use, and room for other lists
- Add the address of a website yourself

**Friends and reviews**
- Comic cards, reading profiles, comic lists by QR code or file, and a taste match
- Your own ratings and reviews without an account, reader reviews from MangaUpdates and AniList, and what your AniList friends read

**Data and privacy**
- Any comic can be kept secret
- Save data: smaller pages, always or only on mobile data
- Sync between phones through one file, for example in Google Drive
- Choice of DNS, a DNS speed test and your own DNS server

**Web and music**
- Full-screen web pages
- Ad blocking on web pages and YouTube Music
- YouTube Music inside the app: lyrics, repeat, volume and a sleep timer in one icon you can drag

This app does not store any comics. The extension list is made by others and can be removed in the settings. You are responsible for how you use it.

## Help

- **Adding extensions:** open **Browse > Extensions** and install the ones you want. Other lists can be added in **More > Settings > Browse > Extension stores**.
- **Adding a website:** open **Browse > Sources**, tap **+** and enter the address of the site. Not every site can be read this way.
- **A site does not open or asks for verification:** open it with the web icon in the app, finish the verification and reload. You can also try another DNS in **More > Settings > DNS**.
- **New chapter alerts are late or missing:** open **More > Settings > Lite mode and notifications**, allow notifications and let the app run in the background. There you also choose how often it checks.
- **Your own files:** put every title in its own folder, inside the `local` folder of the app's storage location. Fill the title's folder with chapter folders, CBZ, ZIP or EPUB files.
- **Moving to another source:** open **Browse > Migrate**, choose the old source, then the titles you want to move.
- **Tracking:** log in under **More > Settings > Tracking**, then add a tracker on the comic page.
- **Updating a lot at once:** updating or downloading very many titles can overload a source and get your access limited.
- **Changing phones:** make a backup in **More > Settings > Data and storage**, then restore it on the new phone.
- **Syncing phones:** on the first phone, create a sync file in **More > Settings > Data and storage** and save it in Google Drive. Open the same file on the second phone. A title you remove is also removed on the other phone, as long as every phone has Yoruna 1.9.0 or newer. Settings are not synced.
- **A site breaks because of the ad blocker:** turn it off with the shield button on that page.

Still stuck? Write in [Issues](https://github.com/gazahyp/Yoruna/issues).

## Build it yourself

You need JDK 21, the Android SDK and the NDK.

```
./gradlew assembleRelease
```

The prebuilt Rust libraries are in `jniLibs`. Their source is in the `rust` folder.

## Based on Mihon

Yoruna is made from the source code of [Mihon](https://github.com/mihonapp/mihon) v0.21.3, the successor of Tachiyomi, with changes to the name, look, themes, reader, bookmarks, websites, DNS and the Rust parts. Yoruna is not an official Mihon project and has no connection with the Mihon team. Please report Yoruna problems here, not to Mihon.

## Services and other components

- Ad blocking: [adblock-rust](https://github.com/brave/adblock-rust) by Brave (MPL-2.0), with the lists [EasyList and EasyPrivacy](https://easylist.to) (GPL-3.0 or CC BY-SA 3.0) and [ABPindo](https://github.com/ABPindo/indonesianadblockrules) (GPL-3.0 or CC BY-SA 3.0). The [AdGuard Mobile Ads](https://github.com/AdguardTeam/AdguardFilters) list (GPL-3.0) is downloaded by the app.
- Similar comics, reviews and friends: [AniList](https://anilist.co). The title of a comic (or its AniList number) is sent there when you open its page or reviews, and when you use the dice or recommendations. The friends list needs an AniList account, and the number of that account is sent too. Comics you keep secret are not sent.
- Reader ratings and reviews: [MangaUpdates](https://www.mangaupdates.com). The title of a comic is sent there when you open its reviews, without an account. Your own ratings and reviews stay on the phone and are part of your backup. If you translate a review, its text is sent to the translation service.
- QR codes: made and read on the phone with [ZXing](https://github.com/zxing/zxing) (Apache-2.0). The camera is only used while scanning.
- Lyrics: [LRCLIB](https://lrclib.net). The title and artist of a song are sent there when you open the lyrics.
- Save data: [wsrv.nl](https://wsrv.nl), which fetches the pages and makes them smaller. MangaDex uses its own smaller images.
- Translation: the text on a page is read on the phone with [Google ML Kit](https://developers.google.com/ml-kit), then sent to Google Translate. The picture itself is not sent. Choose "On the phone" in the translation settings to keep the text on the phone too. ML Kit can send usage data to Google.

## License

Copyright © 2015 Javier Tomás
Copyright © 2024 Mihon Open Source Project
Changes for Yoruna: Copyright © 2026 gazahyp

Licensed under the [Apache License 2.0](LICENSE).
