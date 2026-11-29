# Phase 3 — CODING PLUS workspace with protected PHANTOM VAULT features

## Confirmed launch and access flow

1. CODING PLUS is the visible workspace on launch after first-run setup.
2. There is no visible button, menu item, or explanatory label for opening PHANTOM VAULT.
3. Android's official strong-biometric prompt starts automatically when the app enters its locked state.
4. After successful biometric authentication, the existing dot-and-line gesture capture appears.
5. The already-enrolled gesture is verified using the existing salted PBKDF2 verifier. The raw gesture coordinates and original pattern are not stored.
6. Successful verification opens the authenticated workspace, with CODING PLUS selected first and the original vault Home, Files, Gallery, App Manager, and Settings available in the same protected app.

The biometric prompt is not a continuous scanner. Android controls the sensor and user interaction. The app cannot silently run fingerprint recognition or secretly capture eyes/face images. Android BiometricPrompt selects a supported enrolled strong biometric and cannot guarantee a fingerprint-then-eye/face sequence on all devices.

## Preserve original vault

Keep application identity `com.phantomvault`, existing gesture engine and authentication repository, AES-256-GCM encrypted storage, Room schema, file viewers, APK manager, backup/restore, auto-lock, screenshot protection, and all existing vault screens. Do not alter existing ciphertext or silently install APKs.

## Implemented in this branch

- CODING PLUS is the first visible workspace and first selected tab after authentication.
- No visible vault-opening button or menu item.
- Official biometric prompt starts automatically while the locked workspace is displayed.
- Existing saved gesture is required after biometric success.
- Embedded Python 3.11 runtime through Chaquopy.
- Editor with file-name field, source editing, Run, clear editor, captured stdout/stderr, and console output clearing.
- Python runs off the UI thread. It executes with the app process permissions and is not a hardened sandbox.

## Remaining sub-phases

- 3B: encrypted project persistence, file tree, save/open/rename project flows.
- 3D: private internal browser and encrypted downloads.
- 3E: tests, security review, CI build and device-test checklist.

## Security and platform constraints

- Use official Android biometric prompts; no hidden camera/face capture.
- Android package installer confirmation remains visible and user-controlled.
- Clear only app-owned cache/temp/decrypted files. Flash storage wear-levelling means secure physical overwrite cannot be guaranteed.
- Do not store browser credentials/cookies in plaintext; disable WebView debugging in release and clear web state on lock.
- Python execution is not a hardened sandbox. Do not run untrusted code.
- Browser networking requires INTERNET permission and changes the app's network posture; disclose it before enabling.
- Restore only app-managed settings changed by the app; do not change unrelated system sound or device settings.

A source commit or PR is not an APK. Report build status and APK artifact separately.
