# Phase 3 — CODING PLUS front screen + PHANTOM VAULT

## Confirmed user flow

1. CODING PLUS is the first screen when the app launches after first-run setup.
2. The user taps **OPEN PHANTOM VAULT**.
3. Android displays its official strong-biometric prompt.
4. After biometric success, the existing Phantom Vault dot-and-line gesture capture is shown.
5. Only after the existing gesture is verified does the original Phantom Vault open.

The app does not silently capture face data. Android's BiometricPrompt chooses an enrolled supported strong biometric; Android does not let an app force a fingerprint scan followed by a separate face scan on every device. Devices without an enrolled strong biometric must enroll one in Android Settings to use this entry flow.

## Preserve original vault

Keep application identity `com.phantomvault`, existing gesture engine and authentication repository, AES-256-GCM encrypted storage, Room schema, file viewers, APK manager, backup/restore, auto-lock, screenshot protection, and all existing vault screens. Do not alter existing ciphertext or silently install APKs.

## Phase 3 feature scope

- CODING PLUS editor and project workspace as the default front screen.
- Protected vault-entry sequence described above.
- Python editor essentials, encrypted project persistence, bundled Python runtime, output console, and internal browser in later sub-phases.
- Vault session close/lock clears app-owned temporary plaintext files and sensitive in-memory editor/runtime state.
- Restore only app-managed settings changed by the app; do not change unrelated system sound or device settings.

## Security and platform constraints

- Use official Android biometric prompts; no hidden camera/face capture.
- Android package installer confirmation remains visible and user-controlled.
- Clear only app-owned cache/temp/decrypted files. Flash storage wear-levelling means secure physical overwrite cannot be guaranteed.
- Do not store browser credentials/cookies in plaintext; disable WebView debugging in release and clear web state on lock.
- Python execution is not a hardened sandbox. Do not claim it is safe for untrusted code.
- Browser networking requires INTERNET permission and changes the app's network posture; disclose it before enabling.

## Delivery sequence

- 3A: CODING PLUS front screen, biometric-then-gesture vault access, preserve original vault navigation.
- 3B: encrypted project/file persistence and editor essentials.
- 3C: bundled Python runtime and interactive output console.
- 3D: private internal browser and encrypted downloads.
- 3E: tests, security review, CI build and device-test checklist.

Each sub-phase must pass a GitHub Actions build before proceeding. A source commit or PR is not an APK; report build status and APK artifact separately.
