# Phantom Vault (Android)

Offline encrypted file vault with a custom gesture + fingerprint login, private media viewer and an APK manager.
Kotlin · Jetpack Compose · Material 3 · Room · Android Keystore · AES-256-GCM · minSdk 26 · target/compileSdk 35.

> **Build status:** this source was written and syntax-checked, but it has **not** been compiled by Gradle yet
> (the authoring environment could not reach Google's Maven / Android SDK servers). The first GitHub Actions run
> is the first real compile. If it reports errors, send me the log and I will fix them.

## Get the APK with GitHub Actions (no Android Studio needed)
1. Create a free account at github.com and click **New repository** (any name, Private is fine, leave it empty).
2. Upload this project. Choose ONE method:
   * **Git (recommended, keeps the hidden `.github` folder and `gradlew` permissions):**
     ```
     cd PhantomVault
     git init
     git add .
     git commit -m "Phantom Vault"
     git branch -M main
     git remote add origin https://github.com/<you>/<repo>.git
     git push -u origin main
     ```
   * **Browser:** on the empty repo page click *uploading an existing file*, drag in the *contents* of the folder, commit.
     If `.github/workflows/build-apk.yml` did not upload (hidden folders are often skipped), click *Add file → Create new file*,
     type `.github/workflows/build-apk.yml` as the name, paste the workflow from this project and commit.
3. Open the **Actions** tab. The *Build Phantom Vault APK* workflow starts automatically on every push
   (or press **Run workflow**). It takes about 5–10 minutes the first time.
4. When the run has a green check, open it and scroll to **Artifacts**, then download **PhantomVault-debug-apk**.
   Unzip it to get `app-debug.apk`.
5. Copy the APK to your phone, open it, and allow "Install unknown apps" for your file manager/browser when asked.
   (The debug APK is signed with a debug key, which is fine for personal use.)

If the run is red, open the failed step, copy the error text, and send it to me.

## Build locally
* **Android Studio** (Koala or newer, JDK 17): *File → Open* the folder, wait for Gradle sync, then
  *Build → Build APK(s)*. Output: `app/build/outputs/apk/debug/app-debug.apk`.
* **Terminal:** `./gradlew assembleDebug` (needs JDK 17 and the Android SDK; set `ANDROID_HOME`).

## Release build
`./gradlew assembleRelease` produces an **unsigned** APK unless you provide a keystore through environment variables:
`PV_KEYSTORE_FILE`, `PV_KEYSTORE_PASSWORD`, `PV_KEY_ALIAS`, `PV_KEY_PASSWORD`.
Create one with `keytool -genkey -v -keystore release.jks -alias phantom -keyalg RSA -keysize 4096 -validity 10000`.
Never commit the keystore.

## How it works
| Area | Implementation |
|---|---|
| Gesture password | Touch surface → symbolic tokens (`LINE_E`, `TAP`, `FAST_TAP`, `LONG`, `PAUSE`, `CURVE_CW`, multi-finger `M…`). Only a salted PBKDF2-HMAC-SHA256 verifier (wrapped by the Keystore) is stored. 5 free attempts, then 30 s doubling to 1 h. Minimum 4 steps, ≥2 kinds. |
| Second factor | Android `BiometricPrompt` (strong biometrics). Fallback and recovery: backup passphrase. Forgot gesture → passphrase → new gesture (+ fingerprint). |
| Encryption | Per-file random AES-256 key wrapped by a non-exportable Keystore AES-256-GCM key. Content streamed in 64 KiB GCM chunks with last-chunk flag (truncation/reorder detected). Names, MIME types, APK metadata encrypted in Room. |
| Files | Import via Storage Access Framework, folders, rename, move, delete, search, sort, sizes, storage usage, export decrypted copy (explicit). Optional "delete original after import". |
| Viewer | Photos (EXIF-aware, zoom), video (VideoView), audio (MediaPlayer), PDF (PdfRenderer), TXT and DOCX (decrypted in memory). Temp plaintext only for video/audio/PDF/APK, deleted on close, lock, app start. |
| APP MANAGER | APK import with package/version/icon parse, SHA-256 integrity check, signature/minSdk/downgrade/cert-mismatch validation, install through Android's `PackageInstaller` session (system confirmation always shown), result detection, temp APK removed, installed-apps list with launch and app-settings shortcuts. |
| Locking | On background, manual, configurable idle timeout (15 s – 10 min). `FLAG_SECURE`. No logging. Excluded from Android backup. |
| Backup | `.pvbackup` file encrypted with a password you choose (PBKDF2 210k + AES-GCM). Restores onto a new device/reinstall and re-encrypts under that device's Keystore key. |

## Known limits
* Apps are installed by Android, they do not run inside Phantom Vault. Split APK bundles (`.apks`, `.xapk`) are rejected.
* Keystore keys are not bound to biometrics cryptographically; the biometric check is an app-level gate (always the system prompt).
* Uninstalling the app or clearing its data deletes the vault. Make a backup first.
* Large videos are decrypted to a private temporary file before playback.

## CODING PLUS workspace (Phase 3)

The Phase 3 branch adds a CODING PLUS editor with an embedded Python 3.11 runtime and an output console. The locked workspace automatically invokes Android's official biometric prompt and then checks the already-enrolled gesture verifier. No visible vault-opening button is displayed. The biometric prompt is OS-controlled and is not a continuous or silent sensor scan. Python code runs in the app process and is not a hardened sandbox; run only code you trust. Encrypted project persistence and the private browser are not included in this phase yet.
