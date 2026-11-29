# Phase 3 — Phantom Vault + Private Coding Workspace

## Non-negotiable preservation rule

Phantom Vault remains the host application. Do not replace its launcher, gesture-password setup/login, biometric second factor, encrypted vault, encrypted metadata, file viewer, APK manager, backup/restore, auto-lock, screenshot protection, or existing navigation. Do not copy the vault into CODING PLUS or create a second app identity.

## Product direction

Add a private developer workspace inside Phantom Vault. It is unavailable before the existing vault session is unlocked and it must be closed when the vault locks. Coding projects and editor documents should be stored through an encrypted project-storage layer backed by the existing vault encryption; do not leave source files, editor autosaves, terminal history, or browser downloads in ordinary shared storage.

## Phase 3 feature scope

1. Private Python IDE — polished editor, line numbers, syntax highlighting, indentation, bracket matching, multi-tab editing, project/file tree, search/replace, autosave to encrypted storage, and editor settings.
2. Embedded Python runtime — bundled interpreter, run/stop controls, stdout/stderr console, execution status, and clear runtime errors. Do not execute code on the UI thread. An embedded interpreter is not a hardened sandbox for untrusted code.
3. Private internal browser — in-app WebView, address/search bar, back/forward/reload, progress, tabs/bookmarks, safe browsing controls, and download handling. Browser downloads enter encrypted vault storage by default. No external browser handoff unless the user explicitly chooses it.
4. Vault integration — IDE projects, snippets, scripts, and browser downloads use the existing encrypted vault data model and lock lifecycle. Locking the vault closes the developer workspace and clears sensitive in-memory editor/runtime state.
5. Navigation and concealment — workspace entry is not shown on the locked screen. It is available only after existing vault authentication succeeds, with a discreet entry point rather than a new public launcher or separate app.
6. Verification — unit tests for project storage/editor logic, build in GitHub Actions, then device testing for runtime, browser, lock/timeout behavior, and encrypted persistence.

## Architecture constraints

- Keep package/application identity com.phantomvault and preserve existing application data compatibility.
- Keep existing Room schema and vault encryption format compatible; use a versioned encrypted project format or dedicated encrypted file records rather than altering existing ciphertext in place.
- Browser networking requires Android INTERNET permission and changes the current offline-only security posture. Make that trade-off explicit in UI/security notes.
- Use Android system prompts for biometrics and package installation; never claim silent biometric capture.
- Do not store browser passwords/cookies in plaintext. Disable WebView debugging in release builds and clear web state when the private session locks.
- Do not claim execution is sandboxed. Add runtime limits and clear stop/cancel controls where supported.

## Delivery sequence

- 3A: Add hidden, post-unlock workspace navigation and editor shell without disturbing vault flows.
- 3B: Add encrypted project/file persistence and editor essentials.
- 3C: Integrate bundled Python runtime and interactive output console.
- 3D: Add private internal browser and encrypted downloads.
- 3E: Add tests, security review notes, CI build, and device-test checklist.

Each sub-phase must build before proceeding. The existing vault remains usable throughout.