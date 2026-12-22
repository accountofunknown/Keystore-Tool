<p align="center">
<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Keystore Tool Icon" width="112" height="112" />
</p>

<h1 align="center">Keystore Tool</h1>

[Keystore Tool CI](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Factions%2Fworkflows%2FKeystore-Tool.yml)
[Engine CI](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Factions%2Fworkflows%2Fengine-ci.yml)
[License: GPL v3](https://www.google.com/search?q=LICENSE)


[Last Commit](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Fcommits%2Fmain)

[GitHub Stars](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Fstargazers)

**Keystore Tool** (`spc.keystore.tool`) is a 100% offline Android app for generating and inspecting PKCS12 (`.p12`) app signing keystores—with zero network or storage permissions.

## Features

### Generate Keystores

* Creates standards-compliant **PKCS12 (`.p12`)** signing keystores backed by Bouncy Castle with modern **PBES2 + AES-256-CBC + PBKDF2-HMAC-SHA256** encryption and **HmacSHA256 MAC** protection.

* Supports **RSA 2048, 3072, and 4096-bit** keys with `SHA384withRSA` signatures and configurable validity periods.

* Auto-generates strong 128-bit random passwords or validates custom passwords (8+ printable ASCII characters) with a live strength hint.

* Generates ready-to-paste **Base64** secrets and **Gradle / CI** signing snippets.

### Inspect Keystores

* Opens any `.p12` or `.pfx` keystore (created by Keystore Tool, `keytool`, or Android Studio) via Android's system file picker.

* Displays alias details, Subject/Issuer DN, validity status (Valid, Expired, or Not Yet Valid), **SHA-1 / SHA-256 fingerprints**, and a **MAC security badge** (`SHA-256`/`SHA-384`/`SHA-512` vs. legacy `SHA-1`).

* Exports the public upload certificate (`.pem`), shares certificate info, or copies Base64 for CI—**private keys are never displayed**.

### Alias-Matched Exports

Every export—including files inside the ZIP bundle—uses your sanitized key alias so backups stay organized:

| Export | Default Filename | Contents | 
| ----- | ----- | ----- | 
| Keystore | `{alias}.p12` | PKCS12 signing keystore | 
| ZIP Bundle | `{alias}-bundle.zip` | `{alias}.p12`, Base64 secret, cert info, and `{alias}-upload-cert.pem` *(password excluded by default)* | 
| Password File | `{alias}-password.txt` | Standalone password backup | 
| Upload Certificate | `{alias}-upload-cert.pem` | Public X.509 PEM certificate for Google Play App Signing | 

## Security & Privacy Design

* **Zero Permissions**: Declares no `INTERNET` or storage permissions. All file access goes through Android's Storage Access Framework (SAF).

* **Screen Capture Protection (`FLAG_SECURE`)**: Blocks screenshots, screen recording, and recents thumbnails while the app is open.

* **CI-Enforced Offline Guarantee**: Every build runs `aapt2 dump permissions` and fails immediately if `INTERNET` is ever detected.

* **No Cloud Backup Leakage**: Sets `android:allowBackup="false"`, `android:fullBackupContent="false"`, and excludes all backup/device-transfer domains.

* **In-Memory Until Saved**: Generated keys and passwords live only in memory until you explicitly save them, with a one-tap wipe action.

* **Reproducible-Friendly Builds**: Disables Google Play `dependenciesInfo` signing blocks in both APKs and bundles.

## Tech Stack

* **UI**: Kotlin `2.2.20`, Jetpack Compose (BOM `2025.12.00`), Material 3 (Light & Dark themes + circular vector launcher icon)

* **Crypto Engine**: Pure Java (`spc.keystore.tool.engine`) using Bouncy Castle `1.87`, strictly compatible with **Android API 24+** and tested across **JDK 8, 11, 17, and 21**

* **Build System**: Android Gradle Plugin `8.13.0`, Gradle `8.13`, `minSdk 24`, `targetSdk 36`

## Building Locally

```
# Run unit tests and build a debug APK
./gradlew testDebugUnitTest assembleDebug

```

Output APKs are written to `app/build/outputs/apk/<buildType>/KeystoreTool-v<version>-build<run>-<buildType>.apk`.

## License

Copyright © 2026 Shashank Poojari.

This project is licensed under the **GNU General Public License v3.0**—see the [LICENSE](https://www.google.com/search?q=LICENSE) file for full details.