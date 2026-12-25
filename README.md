# CardScan — Offline Excel Barcode & QR Data Card Scanner

CardScan is a native offline-first Android application (Kotlin + Jetpack Compose + Material 3 + CameraX + ML Kit + Room) that turns any Excel (`.xlsx`, `.xlsm`) or `.csv` / `.tsv` spreadsheet into an instant barcode and QR code lookup system with customizable data cards and label templates.

## Features

- **Offline Excel & CSV Import**: Pure-Kotlin streaming OOXML `.xlsx` and RFC-4180 `.csv`/`.tsv` parser with multi-worksheet support and indexed SQLite (Room) storage.
- **Fast Camera & Photo Scanning**: CameraX + bundled ML Kit Barcode Scanning (QR, EAN-13, EAN-8, UPC-A, Code-128, Code-39, DataMatrix, PDF417, Aztec) with Continuous and Single-Shot modes, `1x / 2x / 3x` zoom, torch toggle, repeat-scan cooldown, and gallery photo scan.
- **Manual & Handheld Scanner Input**: Sticky top lookup bar with automatic Excel numeric cleanup (`.0` stripping, scientific-notation recovery, and leading-zero fallback).
- **Card Studio (Customizable Templates)**:
  - Create, switch, and delete multiple custom card/label templates per worksheet.
  - Show/hide Excel columns, assign slot roles (`Top Banner`, `Card Title`, `Subtitle`, `Pill Tag`, `2-Col Spec`, `Full-Width Row`, `Hidden`).
  - Rename display labels, reorder fields up/down, toggle field highlights, adjust font scale (`Small` / `Medium` / `Large`), switch `Standard` / `Compact` density, toggle column labels, and pick accent colors with live preview.
- **Scan History, Count Tally & Export**: Grouped Count Tally and chronological Log views with `All / Matched / Missing` filters and export to `CSV` (with UTF-8 BOM and formula-injection neutralization), `TSV`, `JSON`, `Markdown`, or `HTML`.

## Building the APK via GitHub Actions (No Desktop IDE Required)

1. Create a new GitHub repository and push the contents of this folder.
2. GitHub Actions (`.github/workflows/android-build.yml`) runs automatically on every push to `main` and builds:
   - `CardScan-debug-apk` (ready to install immediately on Android 7.0+ / API 24+)
   - `CardScan-release-apk`
3. For signed release APKs, add these GitHub Repository Secrets:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
4. Push a version tag (e.g. `v1.0.0`) to automatically publish a GitHub Release with attached APKs.
