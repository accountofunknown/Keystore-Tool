# Keystore Tool

[![Keystore Tool CI](https://github.com/accountofunknown/Keystore-Tool/actions/workflows/Keystore-Tool.yml/badge.svg)](https://github.com/accountofunknown/Keystore-Tool/actions/workflows/Keystore-Tool.yml)
[![Engine CI](https://github.com/accountofunknown/Keystore-Tool/actions/workflows/engine-ci.yml/badge.svg)](https://github.com/accountofunknown/Keystore-Tool/actions/workflows/engine-ci.yml)
[![License: GPL v3](https://img.shields.io/github/license/accountofunknown/Keystore-Tool?style=flat-square&color=blue)](LICENSE)
[![Latest Release](https://img.shields.io/github/v/release/accountofunknown/Keystore-Tool?include_prereleases&style=flat-square&color=006A60)](https://github.com/accountofunknown/Keystore-Tool/releases)
[![Downloads](https://img.shields.io/github/downloads/accountofunknown/Keystore-Tool/total?style=flat-square&color=4FD8C9)](https://github.com/accountofunknown/Keystore-Tool/releases)
[![Last Commit](https://img.shields.io/github/last-commit/accountofunknown/Keystore-Tool?style=flat-square)](https://github.com/accountofunknown/Keystore-Tool/commits/main)
[![Repo Size](https://img.shields.io/github/repo-size/accountofunknown/Keystore-Tool?style=flat-square)](https://github.com/accountofunknown/Keystore-Tool)
[![GitHub Stars](https://img.shields.io/github/stars/accountofunknown/Keystore-Tool?style=flat-square)](https://github.com/accountofunknown/Keystore-Tool/stargazers)

![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin 2.2](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Bouncy Castle 1.87](https://img.shields.io/badge/Bouncy%20Castle-1.87-0F1415?style=flat-square)
![Zero Permissions](https://img.shields.io/badge/Permissions-None%20(100%25%20Offline)-006A60?style=flat-square)

**Keystore Tool** (`spc.keystore.tool`) is a 100% offline Android app for generating and inspecting PKCS12 (`.p12`) app signing keystores—with zero network or storage permissions.

---

## Features

### Generate Keystores
- Creates standards-compliant **PKCS12 (`.p12`)** signing keystores backed by Bouncy Castle with modern **SHA-256 MAC** protection.
- Supports **RSA 2048, 3072, and 4096-bit** keys with `SHA384withRSA` signatures and configurable validity periods.
- Auto-generates strong passwords or validates custom passwords with a live strength hint.
- Generates ready-to-paste **Base64** secrets and **Gradle / GitHub Actions** signing snippets.

### Inspect Keystores
- Opens any `.p12` or `.pfx` keystore (created by Keystore Tool, `keytool`, or Android Studio) via Android's system file picker.
- Displays alias details, Subject/Issuer DN, validity dates, **SHA-1 / SHA-256 fingerprints**, and a **MAC security badge** (`SHA-256` vs. legacy `SHA-1`).
- Exports the public upload certificate (`.pem`), shares certificate info, or copies Base64 for CI—**private keys are never displayed**.

### Alias-Matched Exports
Every export automatically uses your sanitized key alias so backups stay organized:

| Export | Default Filename | Contents |
| --- | --- | --- |
| Keystore | `{alias}.p12` | PKCS12 signing keystore |
| ZIP Bundle | `{alias}-bundle.zip` | `.p12`, Base64 secret, cert info, and `.pem` *(password excluded by default)* |
| Password File | `{alias}-password.txt` | Standalone password backup |
| Upload Certificate | `{alias}-upload-cert.pem` | Public X.509 PEM certificate for Google Play App Signing |

---

## Security & Privacy Design

- **Zero Permissions**: Declares no `INTERNET` or storage permissions. All file access goes through Android's Storage Access Framework (SAF).
- **CI-Enforced Offline Guarantee**: Every build runs `aapt2 dump permissions` and fails immediately if `INTERNET` is ever detected.
- **No Cloud Backup Leakage**: Sets `android:allowBackup="false"` and `android:fullBackupContent="false"`.
- **In-Memory Until Saved**: Generated keys and passwords live only in memory until you explicitly save them, with a one-tap wipe action.
- **Reproducible-Friendly Builds**: Disables Google Play `dependenciesInfo` signing blocks in both APKs and bundles.

---

## Tech Stack

- **UI**: Kotlin `2.2.20`, Jetpack Compose (BOM `2025.12.00`), Material 3 Expressive (Light & Dark themes + adaptive & monochrome launcher icon)
- **Crypto Engine**: Pure Java (`spc.keystore.tool.engine`) using Bouncy Castle `1.87`, strictly compatible with **Android API 24+** and tested across **JDK 8, 11, 17, and 21**
- **Build System**: Android Gradle Plugin `8.13.0`, Gradle `8.13`, `minSdk 24`, `targetSdk 36`

---

## GitHub Actions CI/CD

### Workflows
- **`.github/workflows/Keystore-Tool.yml`** — Runs unit tests, builds a signed release APK (when signing secrets are configured) or a debug APK, verifies the APK signature with `apksigner` and zero `INTERNET` permission, uploads versioned artifacts (`KeystoreTool-v{version}-build{run}-{debug|release}-apk`), and publishes GitHub Releases automatically on `v*` tags.
- **`.github/workflows/engine-ci.yml`** — Verifies cross-JDK compatibility (`keytool`, `jarsigner`, `apksigner`, `openssl`) and runs the Android API 24 bytecode guard.

### Signed Release Secrets
Add these under **Settings → Secrets and variables → Actions** to enable signed release builds:

| Secret Name | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded `.p12` release keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias inside the `.p12` keystore |

---

## Building Locally

```bash
# Run unit tests and build a debug APK
./gradlew testDebugUnitTest assembleDebug
```

Output APKs are written to `app/build/outputs/apk/<buildType>/KeystoreTool-v<version>-build<run>-<buildType>.apk`.

---

## License

Copyright © 2026 Shashank Vishwanath Poojari.

This project is licensed under the **GNU General Public License v3.0**—see the [LICENSE](LICENSE) file for full details.
