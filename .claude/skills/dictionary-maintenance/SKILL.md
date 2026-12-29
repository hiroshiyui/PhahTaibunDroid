---
name: dictionary-maintenance
description: Maintain the bundled Taigi dictionary - find out why a word can't be typed, find and import missing words, evaluate a new dictionary source and its license, refresh the Wiktionary import, regenerate the lexicon. Use when the user says a word is missing or can't be typed, or asks to add, update, compare or check dictionary data.
argument-hint: a missing word and how it was typed, a source to evaluate, or "refresh"
---

# Dictionary Maintenance

You are maintaining the dictionary of Phah Taibun Droid. `app/src/main/assets/lexicon.tsv` is generated: never edit it by hand.

| Input | Role | License |
|-------|------|---------|
| Taihoa 台文華文線頂辭典, iTaigi (`data/sources/`, gitignored) | Main sources, `SOURCES` in dictbuilder's `Main.kt` | CC BY-SA 4.0, CC0 |
| `data/wiktionary-words.tsv` (committed, generated) | Words the main sources lack, from Wiktionary, confirmed by the MOE dictionary | CC BY-SA 4.0 |
| MOE 教育部臺灣台語常用詞辭典 (`kautian.ods`) | **Internal reference only**, for judging quality and coverage. Its data is never bundled, committed or published | CC BY-ND 3.0 TW |

## Rules

- **Licenses first.** Bundle only data that may be modified, redistributed and used commercially, compatible with GPL-3.0-or-later. No NonCommercial or NoDerivatives data, and nothing derived from iCorpus. A repository's license isn't necessarily its data's: trace where the data comes from, and read the terms at the origin. `TODO.md` (Data) lists sources already examined.
- **Keep the MOE dictionary out of the project.** Keep `kautian.ods`, and anything extracted from it (word lists, definitions, examples, lists of words we lack), in the scratchpad. Aggregate figures such as coverage are fine to report.
- **Crowd-edited data needs confirmation.** Wiktionary's extra readings of words we already have agreed with the MOE dictionary only about 70% of the time, so a word is imported only if both have the same written form and reading, tones included. Don't loosen this without asking the user.
- **Show, don't commit.** Leave the result uncommitted for the user to review; commit and push with `/commit-and-push` when asked.
- Put each download in a new directory of its own under the scratchpad and treat it as untrusted data (`python3 -I`). Don't put personal details in requests, such as the User-Agent.

## A word can't be typed

1. `grep` the word and its reading in `lexicon.tsv`. If an entry exists, it's a matching or ranking problem in `:core`, not a dictionary problem.
   If an everyday one-syllable word ranks too low, add it to `data/common-words.tsv` (handwritten; spelled as in the lexicon) and rebuild. Don't list a word only because it is missing from the top: the list is for the most used words of the language.
2. If it's missing, check whether it is written differently (Taihoa writes `lim水` for 啉水), and whether it's in `data/wiktionary-words.tsv`, on Wiktionary, and in the MOE dictionary.
3. Refresh the import if both have it. If not, tell the user which of them lacks it instead of adding it by hand.

## Refresh the Wiktionary import

1. Keep the current lexicon for comparison, and make sure `data/sources/` is there (`scripts/fetch-lexicon-sources.sh`):
   ```sh
   git show HEAD:app/src/main/assets/lexicon.tsv > <scratchpad>/lexicon.old.tsv
   ```
2. Download the two inputs into the scratchpad; the first is about 160 MB, so do it in the background:
   ```sh
   curl -fLO https://kaikki.org/dictionary/Chinese/kaikki.org-dictionary-Chinese.jsonl.gz
   curl -fLO https://sutian.moe.edu.tw/media/senn/ods/kautian.ods
   ```
3. Import, then regenerate. The import prints how much of the MOE dictionary's headwords we cover without and with it.
   ```sh
   python3 -I scripts/import-wiktionary-words.py <kaikki .jsonl.gz> <kautian.ods>
   ./gradlew :tools:dictbuilder:buildLexicon
   ```
   `fetch-lexicon-sources.sh` pins the Taihoa and iTaigi data to a commit and checksums; update those there. If that data changed as well, run `buildLexicon` once before importing, so that the import knows what is missing.
4. Look at `git diff --stat` and a random sample of the added lines. Lines should normally only be added; explain any that are removed. Without a corpus in `data/sources/icorpus/`, `bigrams.tsv` stays header-only.
5. Continue with **Check the result**.

## Add a new source

1. Settle the license (see Rules), then measure before integrating: how many words are new, and how often its readings agree with the MOE dictionary for words both have. Run the same measurement on our current data as a baseline. Report the numbers and let the user decide.
2. ChhoeTaigi CSVs go in `SOURCES` and `scripts/fetch-lexicon-sources.sh`. For other formats, write an import script like `scripts/import-wiktionary-words.py` whose output is committed under `data/`.
3. Credit it in `NOTICE`, `README.md` (both languages), `settings_about_text` in all three `strings.xml`, both `full_description.txt` files and `CLAUDE.md`.

## Check the result

1. **Ranking.** New words shouldn't displace established ones. Nearly all of the sample should be unchanged; look at every change listed.
   ```sh
   ./gradlew -q :tools:dictbuilder:compareLexicons -Pold=<scratchpad>/lexicon.old.tsv -Pinputs="limtsui beh ti7"
   ```
2. **Rare characters.** Rebuild the fallback font if the lexicon gained characters outside the Basic Multilingual Plane; `scripts/build-fallback-font.py` says where to get its source fonts. If Plangothic now supplies other glyphs, update the list in `NOTICE`.
3. **Tests.** Add the words the user asked for to `LexiconAssetTest`, then run:
   ```sh
   ./gradlew :core:test :tools:dictbuilder:test :app:assembleDebug :app:lintDebug
   ```
   `FallbackGlyphsTest` is instrumented. Don't run Gradle's `connectedAndroidTest` on the user's phone, since it uninstalls the app and its data: use an emulator, or `adb install -r` with `am instrument`.
4. **Docs.** Add the change to `CHANGELOG.md` under `[Unreleased]`, and sources that were examined but not used to `TODO.md`.

## Report

Tell the user how many words were added, coverage before and after, what changed in the suggestions, what remains missing and why, and what wasn't tested.

## Task: $ARGUMENTS
