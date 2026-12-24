# T9 Keypad

A simple Android keyboard that works like an old Nokia phone keypad, with predictive T9 (one press per letter) and classic multi-tap. English only. It works offline and asks for no permissions. The colours follow the system light/dark setting, in the style of Samsung Keyboard.

Works on Android 10 (API 29) and later.

## Setup

1. Install `T9.apk` and open **T9 Keypad**.
2. Tap **Enable** and turn the keyboard on. Android shows its standard warning for any third-party keyboard.
3. Tap **Switch** and pick T9 Keypad.

## Layout of the keys

```
1  2  3  ⌫
4  5  6  ↵
7  8  9  ◀ ▶
*  0  #  T9 on/off
```

## Typing

**T9 mode** (default): press each key once per letter. `4663` gives *good*; press `*` for *home*, *gone*... Then `0` accepts the word and adds a space. Skip apostrophes: `3668` gives *don't*.

**Multi-tap mode**: press a key repeatedly to cycle its letters. A letter is accepted after 1 second, or when you press another key or ▶.

Holding the **T9 on/off** key (blue when on) switches between them; the choice is remembered. Password, email, web address and terminal fields always start in multi-tap.

| Key | Tap | Hold |
|---|---|---|
| 2-9 | letters | digit |
| 1 | punctuation | 1 |
| 0 | accept word + space | 0 |
| * | next word; symbols when no word is being typed | spell the word; more symbols |
| # | abc / Abc / ABC (also changes the word being typed) | 123 mode on/off |
| ⌫ | delete | keep deleting |
| ◀ ▶ | move cursor (▶ accepts the word or letter) | keep moving |
| ↵ | enter, or the app's action (send, search...) | choose another keyboard |
| T9 on/off | nothing (avoids accidental switches) | switch between T9 and multi-tap |

You can also tap a word or character in the strip above the keys to pick it.

**New words**: when T9 doesn't know a word, press `*` (or hold it at any time) and spell it with multi-tap. It is remembered once you finish it with a space, punctuation or enter. Learned words stay on the phone (cloud backup is off, and they are not part of this repo), are never taken from password fields, and can be viewed, added and deleted under **My learned words** in the app.

Number and phone fields start in 123 mode, where `*` and `#` become `.` and `-` in number fields, or `/` and `:` in date fields; in phone fields, hold 0 for `+`.

## Reporting a problem

**Copy logs** at the bottom of the app copies recent events (field types, mode switches, whether a word was learned, crashes) and the phone model to the clipboard. It never includes typed text or words.

## Building

```bash
./build.sh                                   # -> T9.apk
KEYSTORE=/path/to/debug.keystore ./build.sh
cp T9.apk /sdcard/Download/                  # then open it from a file manager
```

Same toolchain and signing key as the sibling `apk-brightness` project; see its README for the one-time setup. Bump `versionCode` in `AndroidManifest.xml` for each release.

## Layout

```
src/t9/app/
  KeypadService.java   the input method: T9, multi-tap, case, 123 mode, editing
  KeypadView.java      draws the keypad, handles touch / hold / repeat
  MultiTap.java        character tables and cycling state
  Dictionary.java      finds words by digits (binary search in words.txt)
  MainActivity.java    setup screen, help
  LearnedWordsActivity.java  view, add and delete learned words
  LearnedWords.java    stores the learned words
  AppLog.java          event log behind Copy logs
assets/words.txt       ~124,000 words, sorted by digits then frequency
tools/make_dict.py     regenerates words.txt
```

Java only, no lambdas (`dalvik-exchange` rejects them). Compiled against API 29, so only call APIs that exist there.

## Word list

`assets/words.txt` is derived from the Android Open Source Project's English keyboard dictionary (Apache License 2.0, see `assets/LICENSE-words.txt`), filtered and re-sorted. Offensive words are only offered last, on an exact match. To regenerate:

```bash
curl -fsSL 'https://android.googlesource.com/platform/packages/inputmethods/LatinIME/+/refs/heads/main/dictionaries/en_wordlist.combined.gz?format=TEXT' | base64 -d > en.gz
python3 tools/make_dict.py en.gz
```
