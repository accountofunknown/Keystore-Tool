# Keystore Tool

[Keystore Tool CI](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Factions%2Fworkflows%2FKeystore-Tool.yml)
[Engine CI](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Factions%2Fworkflows%2Fengine-ci.yml)
[Latest Release](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Freleases)
[Downloads](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Freleases)
[Last Commit](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Fcommits%2Fmain)
[Repo Size](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool)
[GitHub Stars](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Faccountofunknown%2FKeystore-Tool%2Fstargazers)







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
