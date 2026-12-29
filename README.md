# KlearJournal

[![CI](https://github.com/xanexerr/KlearJournal/actions/workflows/ci.yml/badge.svg)](https://github.com/xanexerr/KlearJournal/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-brown.svg)](LICENSE)

An offline-first Android photo journal built with Kotlin, Jetpack Compose, Room (FTS4), and a Rust crate for encrypted backups.

Designed as a companion app to [KlearGallery](https://github.com/xanexerr/KlearGallery): photos attached to a journal entry are copied and deduplicated inside app-private storage, so cleaning up your main phone gallery will not break old journal entries.

## Screenshots

<p align="center">
  <img src="docs/screenshots/timeline.png" alt="KlearJournal Timeline" width="220" />
  &nbsp;
  <img src="docs/screenshots/calendar.png" alt="KlearJournal Calendar" width="220" />
  &nbsp;
  <img src="docs/screenshots/settings.png" alt="KlearJournal Settings and Insights" width="220" />
</p>

## What it does

- **Timeline & Search**
  - Reverse-chronological feed with pinned entries, mood badges, automatic 1/2/3/4+ photo collages, `#tags`, and rotating daily writing prompts
  - "On This Day" memories from previous years
  - Local search combining SQLite FTS4 with substring matching (works for both English and Thai text without spaces) plus mood and tag filters
- **Calendar**
  - Monthly calendar grid showing photo covers and mood indicators for days with entries
  - Tap any day to read its entries or backfill a past date
- **Reader & Editor**
  - Dedicated Reader view with rendered Markdown, interactive checkboxes (`- [ ]` / `- [x]`) that persist on tap, and a swipeable full-screen photo lightbox
  - Editor with date picker, 7 moods, quick Markdown helpers (`H2`, bold, list, todo checkbox, quote), inline `#tags`, and multi-photo picker
  - Handles Android `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intents so you can share 1 or more photos directly from KlearGallery into a new entry
- **Privacy, Insights & Backups**
  - Optional Biometric / device PIN lock (`BiometricPrompt`) that locks automatically when the app goes to background
  - Writing insights: total entries, streak, saved photos, word count, 12-week activity heatmap, and mood distribution chart
  - Optional 21:00 daily writing reminder notification and a home screen shortcut widget
  - Export readable Markdown + photos as a `.zip`
  - Create and restore encrypted `.kjbak` archives (gzip + Argon2id + XChaCha20-Poly1305 implemented in Rust)

## Project structure

```text
app/                  Entry point, share-intent receiver, biometric gate, navigation
core/model/           Domain models
core/data/            Room DB (FTS4), private photo store, Markdown/encrypted backup manager
core/rust-bridge/     UniFFI Kotlin bindings for journal-core
core/ui/              Warm Material 3 theme and shared entry card
feature/timeline/     Timeline feed, On This Day, search & filters
feature/calendar/     Monthly photo calendar
feature/editor/       Entry editor, Markdown helpers, photo attachments
feature/settings/     Stats, biometric lock toggle, export & encrypted backup/restore
rust-core/            Cargo workspace (`journal-core` crate)
scripts/              Script to compile Android `.so` libs via cargo-ndk
```

## Building locally

Requirements: Android SDK (API 36), NDK, JDK 17, Rust + `cargo-ndk`.

```powershell
# 1. Build native Rust crypto libraries (arm64-v8a & x86_64)
rustup target add aarch64-linux-android x86_64-linux-android
cargo install cargo-ndk
.\scripts\build-rust.ps1

# 2. Build Android APK
.\gradlew.bat assembleDebug
```
