# keystore-tool-engine

Offline replacement for `keytool -genkeypair` (RSA, self-signed, modern PKCS12) shared between the Keystore Tool Android app (`:app`) and the standalone desktop/CI test suite.

Plain Java with zero Android dependencies, strictly constrained to **Android API 24+** bytecode.

- **Key pair**: platform `KeyPairGenerator("RSA")` (Conscrypt on Android), `2048` / `3072` / `4096` bits, `SHA384withRSA` self-signed X.509 v3 certificate.
- **Certificate & PKCS12**: bundled Bouncy Castle (`bcprov`, `bcpkix`, `bcutil`) passed as an explicit `Provider` instance (never registered globally).
- **PKCS12 profile**: **PBES2 + AES-256-CBC + PBKDF2-HMAC-SHA256** (`100,000` iterations) for key and certificate bags, plus an **HmacSHA256 MAC**—matching modern JDK 17/21 `keytool` defaults.
- **Password**: user-supplied (8+ printable ASCII characters) or random 32-char hex (128-bit) from `SecureRandom`.
- **Inspector**: `KeystoreInspector.inspect(p12, password)` reads `.p12`/`.pfx` files from Keystore Tool, `keytool`, or Android Studio without exposing private keys, and reports the outer PKCS12 MAC digest (`SHA-256`, `SHA-384`, `SHA-512`, `SHA-1`, or `Unknown`).
- **Export**: `BundleWriter.writeZip(result, includePassword=false, out)` writes alias-matched filenames (`{alias}.p12`, `{alias}-upload-cert.pem`, etc.); the password file is opt-in.

## Run Locally

```bash
scripts/build-and-test.sh     # Compiles engine, runs Android API 24 guard + 24 JUnit tests
scripts/verify-compat.sh      # Verifies interoperability with keytool 8/11/17/21, jarsigner, apksigner, openssl
```

## Android Integration Notes

- `KeystoreEngine.generate()` is CPU-heavy (especially RSA-4096): always call off the main thread.
- Uses Bouncy Castle `jdk18on` artifacts with explicit R8 keep rules in `app/proguard-rules.pro`.
- Wipe secrets with `Result.wipe()` when clearing or leaving; the app pairs this with `FLAG_SECURE`, `allowBackup="false"`, zero network or storage permissions, and SAF (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`).
- The JDK lowercases PKCS12 aliases on lookup (`MyRelease` is listed as `myrelease`); lookups are case-insensitive.
