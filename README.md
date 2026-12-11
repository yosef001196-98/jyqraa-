# Qraa (Android)

An interactive offline-first English learning & audio-book reader for Android, built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Media3 ExoPlayer**, and **Room**.

## Features

- **Story & Chapter Library**: Organize English stories and chapters with local cover badges and per-chapter playback progress.
- **Multi-Format Importer**: Import local audio (`MP3`, `M4A`, `WAV`, `OGG`, etc.) paired with plain text (`.txt`), **PDF** documents, or **Subtitles** (`.srt`, `.vtt`, `.lrc`) with exact timestamps.
- **Synced Audio + Text Reader**:
  - Automatic sentence highlighting & smart auto-scroll ("Follow audio").
  - **Interactive Sync Mode**: Tap *Mark Sentence* in real time while listening to generate exact sentence timestamps (with Undo and `.srt` export).
  - **Sentence Repeat & Shadowing Pause**: Loop a single sentence or insert automatic 1.5s / 3s pauses after every sentence to practice speaking aloud.
  - **Pitch-Preserved Speed & Sleep Timer**: `0.5x`–`2.0x` playback with automatic Android audio-focus handling.
  - **Reading Themes**: Sky, Paper (Sepia), and Dark mode with customizable font size and Serif/Sans typography.
- **Arabic Under Every Sentence**: the sentence he reaches is translated into Egyptian Arabic by itself, a few sentences ahead of him, cached on the phone and readable offline.
- **Tap-to-Translate & Vocabulary Bank**:
  - Tap any word in a sentence for instant TTS pronunciation, phonetics, English definition, and Arabic translation (with offline cache).
  - Save words with their context sentence and export as Anki-ready `.txt`.
- **Practice Mode**: Spaced-repetition **Flashcards** and a 4-choice **Listening Quiz** built from your saved words.
- **Backup & Restore**: Export/import your entire library, synced timestamps, and saved vocabulary as `.json`.

## Download APK on Mobile via GitHub

1. Push this repository to GitHub (`main` branch).
2. GitHub Actions automatically builds and publishes **`JY-Story.apk`** to the **Releases** section (`Qraa (Latest)`).
3. Open **Releases** on your mobile browser and tap **`JY-Story.apk`** to download and install.

## Local Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
