# Keystore Tool

Offline Android signing keystore generator and inspector (`spc.keystore.tool`). Zero permissions (`INTERNET` blocked by CI).

## Features
- Generate PKCS12 (`.p12`) release signing keystores with modern SHA-256 MAC and RSA 2048/3072/4096-bit keys.
- Inspect existing `.p12`/`.pfx` keystores, verify expiry, fingerprints, and MAC algorithm.
- Export alias-named files (`{alias}.p12`, `{alias}-bundle.zip`, `{alias}-password.txt`, `{alias}-upload-cert.pem`).
- Material 3 Expressive Light & Dark UI with 100% offline processing.

## GitHub Actions CI/CD
- `.github/workflows/Keystore-Tool.yml` — auto-unpacks `Keystore-Tool.zip` (when present), runs unit tests, builds signed release APK (when secrets are set) or debug APK, verifies signature & zero `INTERNET` permission, and publishes GitHub Releases on `v*` tags.
- `.github/workflows/engine-ci.yml` — cross-JDK 8/11/17/21 compatibility tests for the signing engine.
