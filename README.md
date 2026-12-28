<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Keystore Tool Icon" width="112" height="112" />
</p>

<h1 align="center">Keystore Tool</h1>

<p align="center">
  <a href="https://github.com/accountofunknown/Keystore-Tool/actions/workflows/Keystore-Tool.yml"><img src="https://github.com/accountofunknown/Keystore-Tool/actions/workflows/Keystore-Tool.yml/badge.svg" alt="Keystore Tool CI" /></a>
  <a href="https://github.com/accountofunknown/Keystore-Tool/actions/workflows/engine-ci.yml"><img src="https://github.com/accountofunknown/Keystore-Tool/actions/workflows/engine-ci.yml/badge.svg" alt="Engine CI" /></a>
  <a href="LICENSE"><img src="https://flat.badgen.net/github/license/accountofunknown/Keystore-Tool?color=blue" alt="License: GPL-3.0" /></a>
  <a href="https://github.com/accountofunknown/Keystore-Tool/releases"><img src="https://flat.badgen.net/github/release/accountofunknown/Keystore-Tool?color=006A60" alt="Latest Release" /></a>
  <a href="https://github.com/accountofunknown/Keystore-Tool/releases"><img src="https://flat.badgen.net/github/assets-dl/accountofunknown/Keystore-Tool?color=4FD8C9" alt="Downloads" /></a>
  <a href="https://github.com/accountofunknown/Keystore-Tool/commits/main"><img src="https://flat.badgen.net/github/last-commit/accountofunknown/Keystore-Tool?color=006A60" alt="Last Commit" /></a>
  <a href="https://github.com/accountofunknown/Keystore-Tool/stargazers"><img src="https://flat.badgen.net/github/stars/accountofunknown/Keystore-Tool?color=006A60" alt="GitHub Stars" /></a>
</p>

<p align="center">
  <img src="https://flat.badgen.net/badge/Android/7.0%2B%20(API%2024)/3DDC84" alt="Android 7.0+" />
  <img src="https://flat.badgen.net/badge/Kotlin/2.5/7F52FF" alt="Kotlin 2.5" />
  <img src="https://flat.badgen.net/badge/Jetpack%20Compose/Material%203/4285F4" alt="Jetpack Compose" />
  <img src="https://flat.badgen.net/badge/Bouncy%20Castle/1.87/0F1415" alt="Bouncy Castle 1.87" />
  <img src="https://flat.badgen.net/badge/Offline/100%25%20No%20Network/006A60" alt="100% Offline" />
</p>

**Keystore Tool** (`spc.keystore.tool`) is a 100% offline Android app for generating PKCS12 (`.p12`) signing keystores and inspecting keystores, APK files, and installed app signatures—with zero network or storage permissions.

## Screenshots

### Light Mode

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Generate Keystore (Light)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Key Ready & Export Bundle (Light)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Inspect Keystore (Light)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Inspect Installed App & APK Signatures (Light)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="About & Security (Light)" width="155" />
</p>

### Dark Mode

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" alt="Generate Keystore (Dark)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" alt="Key Ready & Export Bundle (Dark)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" alt="Inspect Keystore (Dark)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/9.png" alt="Inspect Installed App & APK Signatures (Dark)" width="155" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png" alt="About & Security (Dark)" width="155" />
</p>

## Features

### Generate Keystores

- Creates standards-compliant PKCS12 (`.p12`) signing keystores backed by Bouncy Castle with modern **PBES2 + AES-256-CBC + PBKDF2-HMAC-SHA256** (`100,000` iterations) encryption and **HmacSHA256** MAC protection.
- Supports **RSA 2048, 3072, and 4096-bit** keys with `SHA384withRSA` signatures and configurable validity periods.
- Auto-generates strong 128-bit random passwords or validates custom passwords (8+ printable ASCII characters) with a live strength hint.
- Generates ready-to-paste Base64 secrets and Gradle / CI signing snippets.

### Inspect Keystores, APKs & Installed Apps

- **Keystore (`.p12` / `.pfx`)**: Opens any keystore (created by Keystore Tool, `keytool`, or Android Studio) via Android's system file picker and displays alias details, Subject/Issuer DN, validity status, SHA-1 / SHA-256 fingerprints, and a MAC security badge (`SHA-256`/`SHA-384`/`SHA-512` vs. legacy `SHA-1`).
- **APK File (`.apk`)**: Inspects any `.apk` file via SAF with no password or storage permission required—detects APK Signature Schemes v1 (JAR), v2, v3, and v3.1, displays package/version/target SDK metadata, detects v3/v3.1 key rotation lineage (Current Key + Rotated ancestors), and copies SHA-256/SHA-1 fingerprints or exports `.pem`.
- **Installed App**: Browses, searches, and filters (User Apps, System, All) apps installed on-device to inspect their signing certificates, rotation lineage, and fingerprints locally.
- Exports public certificates (`.pem`), shares certificate info, or copies Base64 for CI—private keys are never displayed.

## Alias-Matched Exports

Every export—including files inside the ZIP bundle—uses your sanitized key alias so backups stay organized:

| Export | Default Filename | Contents |
| --- | --- | --- |
| Keystore | `{alias}.p12` | PKCS12 signing keystore |
| ZIP Bundle | `{alias}-bundle.zip` | `{alias}.p12`, Base64 secret, cert info, and `{alias}-upload-cert.pem` (password excluded by default) |
| Password File | `{alias}-password.txt` | Standalone password backup |
| Upload Certificate | `{alias}-upload-cert.pem` | Public X.509 PEM certificate for Google Play App Signing |

## Security & Privacy Design

- **Zero Network & Storage Permissions**: Declares no `INTERNET` or storage permissions. All file access goes through Android's Storage Access Framework (SAF); `QUERY_ALL_PACKAGES` is used strictly locally to list installed apps for on-device signature inspection.
- **Screen Capture Protection (`FLAG_SECURE`)**: Blocks screenshots, screen recording, and recents thumbnails while the app is open.
- **CI-Enforced Offline Guarantee**: Every build runs `aapt2 dump permissions` and fails immediately if `INTERNET` is ever detected.
- **No Cloud Backup Leakage**: Sets `android:allowBackup="false"`, `android:fullBackupContent="false"`, and excludes all backup/device-transfer domains.
- **In-Memory Until Saved**: Generated keys and passwords live only in memory until you explicitly save them, with a one-tap wipe action.
- **Reproducible-Friendly Builds**: Disables Google Play `dependenciesInfo` signing blocks in both APKs and bundles.

## Tech Stack

- **UI**: Kotlin `2.5.0`, Jetpack Compose (BOM `2026.11.01`), Material 3 (Light & Dark themes + circular vector launcher icon)
- **Crypto Engine**: Pure Java (`spc.keystore.tool.engine`) using Bouncy Castle `1.87`, strictly compatible with Android API 24+ and tested across JDK 8, 11, 17, and 21
- **Build System**: Android Gradle Plugin `9.5.3`, Gradle `9.9.4`, `compileSdk 37.1`, `minSdk 24`, `targetSdk 36`

## Building Locally

```bash
# Run unit tests and build a debug APK
./gradlew testDebugUnitTest assembleDebug
```

Local builds write APKs to `app/build/outputs/apk/<buildType>/app-<buildType>.apk`; CI release builds publish versioned APKs as `KeystoreTool-v<version>-build<versionCode>-<buildType>.apk`.

## License

Copyright © 2026 Shashank Poojari.

This project is licensed under the GNU General Public License v3.0—see the [LICENSE](LICENSE) file for full details.
