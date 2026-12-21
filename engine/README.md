# keystore-tool-engine

Offline replacement for `keytool -genkeypair` (RSA, self-signed, PKCS12) for an Android app.
Plain Java, no Android dependencies, so the same code runs in the desktop tests here and inside the APK.

- Key pair: platform `KeyPairGenerator("RSA")` (Conscrypt on Android), 2048/3072/4096.
- Certificate + PKCS12: Bouncy Castle (`bcprov`, `bcpkix`) passed as an explicit `Provider` instance.
- PKCS12 profile: `PKCS12-3DES-3DES` (3DES + SHA-1 MAC, 51200/102400 iterations). Readable by every JDK from 8 up.
- Password: typed (printable ASCII, 6+ chars) or random 32 hex from `SecureRandom`.
- Export: `BundleWriter.writeZip(result, includePassword=false, out)`; password file is opt-in.

## Run here
    scripts/build-and-test.sh     # 16 JUnit tests
    scripts/verify-compat.sh      # keytool 8/11/17/21, jarsigner, apksigner, openssl

## Android integration notes
- `KeystoreEngine.generate()` blocks and is CPU heavy: call it from a background coroutine, show progress.
- Use Bouncy Castle `jdk18on` artifacts (pin the version) and keep rules for them under R8.
- Wipe with `Result.wipe()` when the screen closes; use `FLAG_SECURE`; set `allowBackup="false"`; no INTERNET permission.
- Export through `ACTION_CREATE_DOCUMENT` (no storage permission). Share only `certificate_info.txt`, never key + password.
- The JDK lowercases PKCS12 aliases on lookup (`MyRelease` is listed as `myrelease`); lookups are case-insensitive.

## Not covered yet
Android's own `KeyPairGenerator`/Conscrypt, UI, and the file picker. These run only on a device/emulator.
