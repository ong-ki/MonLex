<p align="center">
  <img src="docs/icon.png" alt="MonLex icon" width="108" height="108" />
</p>

<h1 align="center">MonLex — Offline Mon–Burmese Dictionary</h1>

<p align="center">
  A fast, 100% offline Android dictionary for Mon and Burmese with smart script normalization and bidirectional search.
</p>

---

## Highlights

- **17,329+ Entries, 100% Offline:** Zero network permissions (`INTERNET` is never requested). All dictionary data is bundled locally in a compact compressed asset (~3.3 MB release APK).
- **Bidirectional Mon ↔ Burmese Search:** Search in either Mon or Burmese with balanced top-tier ranking—exact Mon headwords and exact Burmese definitions (including clause-level and numbered senses) surface immediately at the top.
- **Automatic `ၚ်` → `င်` Script Normalization:** Seamlessly bridges `Mon - Mon Anonta` final-nasal input (`\u105A\u103A`) to canonical Unicode Mon (`\u1004\u103A`) while preserving valid initial `ၚ` and stacked `္ၚ` (`သ္ၚိ`, `တ္ၚဲ`).
- **Calm Matte Light & Dark Themes:** Built with Jetpack Compose and Material 3, with bundled **Noto Sans Myanmar** fonts for crisp Mon and Burmese rendering on every Android device.
- **Browse, Save & Extend:** Filter by traditional 35-consonant Mon alphabet order, Mon vowels, or Part of Speech; bookmark favorites, review history, and add your own custom words locally.

## Screenshots

| Home (Dark) | Home (Light) | Search ("တိုင်းပြည်") | Word Detail |
| :---: | :---: | :---: | :---: |
| ![Home Dark](docs/screenshots/home-dark.png) | ![Home Light](docs/screenshots/home-light.png) | ![Search Burmese](docs/screenshots/search-burmese.png) | ![Word Detail](docs/screenshots/word-detail.png) |

| Filter | Settings Menu | Add Word | History |
| :---: | :---: | :---: | :---: |
| ![Filter](docs/screenshots/filter.png) | ![Settings Menu](docs/screenshots/settings-menu.png) | ![Add Word](docs/screenshots/add-word.png) | ![History](docs/screenshots/history.png) |

## Download & Install

1. Go to the **[GitHub Releases](https://github.com/ong-ki/MonLex/releases)** page and download the latest signed `app-release.apk`.
2. Open the downloaded `.apk` on your Android device (Android 7.0 / API 24 or higher).
3. If prompted, allow installing apps from your browser/file manager, then tap **Install**.

## Building from Source

```bash
# Run all unit tests
./gradlew test

# Build debug & release APKs
./gradlew assembleDebug assembleRelease
```

> **Release signing:** Place your private `keystore.properties` in the project root (ignored by Git) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`. When absent, Gradle falls back to debug signing so CI and contributors can build without private keys.

## Data Attribution

- **Base Mon–Burmese Dictionary:** Traditional Mon–Burmese lexical entries formatted in canonical Unicode Mon orthography.
- **Wiktionary Enrichment:** Additional Mon–Burmese entries imported via `scripts/import_wiktionary_mon.py` from open-source Wiktionary (`my.wiktionary.org`), licensed under [CC BY-SA](https://creativecommons.org/licenses/by-sa/4.0/).
- **Wikidata Enrichment:** Modern Mon–Burmese vocabulary (science, technology, education, society) imported via `scripts/import_wikidata_mon.py` from [Wikidata](https://www.wikidata.org/), dedicated to the public domain under [CC0](https://creativecommons.org/publicdomain/zero/1.0/).

## License

The `MonLex` Android application source code is licensed under the [MIT License](LICENSE).
