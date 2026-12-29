# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html). User-facing release notes in English and Traditional Chinese are kept separately in the F-Droid changelogs under `fastlane/metadata/android/`.

## [Unreleased]

## [0.2.0] - 2026-12-29

### Added

- Words spelled nearly like the input are offered below exact matches, without enabling any fuzzy rule: one merged sound (`kansia` for `kam-siā`), a Mandarin-style rime (`tensi` for `tiān-sī`), or one missing, extra, swapped or neighbouring letter (`kmasia`) per syllable. Input with a tone on every syllable is taken as spelled. A new setting on the Fuzzy matching tab turns this off; with the fuzzy options off too, only standard spellings match.
- More initials are understood: `w` for `u`, `y` for `i`, `r` for `j`, `f` for `h`/`hu`, `v` for `b`, `sh` for `s`.
- About 6,700 words and readings missing from the dictionary, many of them everyday words in Han characters such as 啉水, 佇 and 欲 (`beh`). They come from Wiktionary, and only where the Ministry of Education's dictionary has the same word with the same reading.

### Changed

- Suggestions take about a third of the time to compute (Nokia G50: 8 → 3 ms per key).
- The dictionary is stored in a compact binary form. It takes about 3.6 MB of memory instead of 12.8, and loads in two thirds of the time.

### Fixed

- Tapping a suggestion while the suggestions were changing, as when typing quickly with two thumbs, could insert another word than the one tapped.
- After typing only a letter or two, some words could never appear among the suggestions.
- One-syllable words were ranked by how many meanings they have, not by how common they are. Everyday words now come first: `k` → 去, `s` → 是, `siunn` → 想.
- Punctuation in password, web address, email and similar fields was typed in full-width form (`。` for `.`) while the output was set to Hàn-lô.
- The enter key showed an action such as Done in multi-line fields where it starts a new line.
- In slow apps, typing on right after choosing a word could break up the next word.
- Word history learned just before the keyboard was restarted could be lost, and a failed save was not retried. When the history is full, the words chosen longest ago are now dropped, whether or not they were shown since.
- The default output in the settings did not follow a change made on the keyboard.
- Some candidates were shown as empty boxes. Rare characters that the device's fonts lack, such as 𠢕 and 𥍉, are now drawn on the keyboard with a small bundled font, and private-use codes in the dictionary data, which no font can draw, are replaced by romanization (`放sak`).

## [0.1.2] - 2026-10-13

### Changed

- Settings are grouped into tabs: General (setup, language, romanization, default output), Fuzzy matching, Try it and About; the selected tab is kept across a language change.
- The About text is shown at body size and links to the source code, the license, and the dictionary sources and their licenses.
- The app name is written with tone marks, Phah Tâi-bûn Droid, in the app, README, NOTICE, privacy policy and F-Droid metadata.

## [0.1.1] - 2026-10-13

### Fixed

- The keyboard's bottom row was covered by the system's IME navigation bar (hide and switcher buttons) on Android 15+ with gesture navigation.
- The keyboard is drawn edge-to-edge on Android 14 and older too, behind a transparent navigation bar with buttons matching the theme, instead of above a black strip.
- The keyboard's own input-method switch key no longer duplicates the switcher in the system navigation bar (3-button navigation, or gesture navigation before Android 15).

## [0.1.0] - 2026-10-13

### Added

- Taigi input method accepting POJ (Pe̍h-ōe-jī) and Tâi-lô, freely mixed; both are normalized to canonical Tâi-lô, so spelling differences between the systems (`ch`/`ts`, `oa`/`ua`, `oe`/`ue`, `eng`/`ing`, `ek`/`ik`, `o͘`/`oo`, `ⁿ`/`nn`) always match.
- Tone marks filled in from the dictionary; optional tone numbers (`tai5gi2`) narrow the candidates.
- Optional fuzzy matching: `o`/`o͘`, omitted nasalization, omitted final `h`, omitted or mixed-up entering-tone codas (`p`/`t`/`k`/`h`), nasal codas `m`/`n` and `n`/`ng`, aspiration, pinyin-style voicing (`b`/`p`, `g`/`k`), and accent variants (`ue`/`e`, `i`/`u`, `iⁿ`/`eⁿ`, `j`/`l`).
- Mandarin-pinyin initials accepted in typed input: `d` → `t`, `z`/`zh` → `ts`, `c`/`q` → `tsh`, `x` → `s` (e.g. `dageho` → 逐家好 with the entering-tone and voicing rules on).
- Segmentation of unseparated input (e.g. `lihokamsia` → 你好 感謝), with piece-by-piece candidate selection.
- Output in Hàn-lô or romanization (POJ or Tâi-lô), toggled by tapping the input buffer or swiping the candidate bar up or down; already-selected pieces are re-rendered.
- Learning from the user's choices, disabled in incognito fields; conversion bypassed in password, e-mail and URL fields.
- Lexicon of 86,340 entries compiled from ChhoeTaigi datasets: 台文華文線頂辭典 (CC BY-SA 4.0) and iTaigi 華台對照典 (CC0).
- Setup and settings screen (romanization system, default output, fuzzy rules), in English and Traditional Chinese.
- Screen-reader labels for the keyboard's symbol keys (shift, delete, space, enter, layer and input-method switch), in English and Traditional Chinese.
- Per-app language, independently of the device language: English, Traditional Chinese or Taigi in the app's own settings on every supported Android version; on Android 13+ English and Traditional Chinese can also be chosen in the system's App info → Language.
- Taigi UI in Hàn-lô (`nan-Hant-TW`). Android's settings don't list `nan`, so it is chosen in the app; the keyboard follows a language change without restarting.
- GPL-3.0-or-later license, third-party `NOTICE`, and bilingual `README.md`.
- Abbreviated input with one letter per syllable (`tg` → 台語, `kms` → 感謝), ranked below fully spelled words.
- `?` wildcard for unsure letters or a whole syllable (`s?ah`, `tai-?`).
- Whole-input phrase candidates for long unseparated input (`tsuekinthinnkhitsinho` → 最近天氣真好), and words that often follow the previously selected one rank higher (word-pair data support; none bundled yet).
- Exact romanization: when every syllable has a tone number (1 and 4 included) or tone mark, the input is offered exactly as typed — first in romanization mode, right after tone-matching words in Hàn-lô mode — including syllables the dictionary lacks (`hiunnh8` → hiu̍nnh); typed `-` and `--` are kept in the output.
- Learning of word pairs from the user's own choices: a word picked after another one ranks higher the next time it follows that word, also across commits; the pairs stay on the device with the rest of the word history.
- Neutral-tone forms: a typed `--` favours neutral-tone entries and offers common suffixes (`tsiahpa--ah` → 食飽矣).
- F-Droid metadata (English and Traditional Chinese), privacy policy, and GitHub Actions CI running unit tests, lint and a debug build.

### Changed

- Fuzzy-matching labels in settings spell their examples in the chosen romanization system (POJ `ch/chh`, `aⁿ`, `koe`; Tâi-lô `ts/tsh`, `ann`, `kue`) instead of mixing both. While the index is rebuilt after a fuzzy-rule change, the keyboard shows its loading state.
- POJ output writes the vowels Tâi-lô spells `ir`/`er`/`ere` as `ṳ`/`o̤`/`o̤e` (e.g. sṳ́, ko̤e), as iTaigi's POJ does, instead of borrowing the Tâi-lô spelling; ASCII `ur`/`or`/`ore` are accepted as input. The lexicon was regenerated: 5 accent variants spelled with `or` in iTaigi are now included.
- The dictionary loads about twice as fast and with a fraction of the temporary memory (Nokia G50 release build: 713 → 336 ms; Java heap while loading 73 → 25 MB, once loaded 26 → 21 MB).
- In romanization mode, pieces selected one by one are joined by what was typed between them (`-` when typed as one run), not always by spaces.
- Romanization: Tâi-lô `ere` takes its tone mark on the second e (`erê`), `o͘ⁿ` is read as `oⁿ`, and POJ `ṳ`/`o̤` are accepted (found by cross-checking with KeSi).
- Cloud backup is disabled: settings and word history are no longer included in Google Drive backups (device-to-device transfer still works).
- Project renamed to Phah Taibun Droid to avoid a naming conflict with [rime-phah-taibun](https://github.com/soanseng/rime-phah-taibun). The application ID is now `org.ghostsinthelab.app.phahtaibundroid`; test installs under the old ID must be uninstalled separately.

[Unreleased]: https://github.com/hiroshiyui/PhahTaibunDroid/compare/0.2.0...HEAD
[0.2.0]: https://github.com/hiroshiyui/PhahTaibunDroid/compare/0.1.2...0.2.0
[0.1.2]: https://github.com/hiroshiyui/PhahTaibunDroid/compare/0.1.1...0.1.2
[0.1.1]: https://github.com/hiroshiyui/PhahTaibunDroid/compare/0.1.0...0.1.1
[0.1.0]: https://github.com/hiroshiyui/PhahTaibunDroid/releases/tag/0.1.0
