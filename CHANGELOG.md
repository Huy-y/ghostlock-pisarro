# Changelog

## 1.2.0 — Rust UI and live package manager

- Rewrote the app UI in Dioxus/WASM with a thin Java WebView host and Rust JNI
  root-command execution.
- Added asynchronous terminal jobs with bounded output and a 30-second timeout;
  the command field starts empty and icon controls run commands or check root.
- Added package icons, persistent removed-package metadata, clear `ĐÃ GỠ` badges,
  and dialogs with only the applicable remove/restore action plus Close.
- Reloaded package state immediately after remove/restore and on every Apps tab
  entry, without restarting the app.
- Replaced inline package-result banners with transient floating toasts.
- Added the GhostLock vector launcher icon and removed the temporary launcher UI.
- Converted Gradle scripts to Groovy and integrated the Rust Android build.
- Verified Chrome removal and restoration on the target phone, including cached
  icons, dialog actions, and live UI refresh.

## 1.1.0 — terminal and safe app remover

- Added a searchable system-app manager with protected-package safeguards.
- Removal uses `pm uninstall --user 0`; restoration uses `pm install-existing`.
- Added a graphite-and-lime interface with larger touch targets, nested surfaces,
  press feedback, and restrained tab transitions.
- Kept terminal output bounded and commands on a background worker.
- Verified uninstall and restoration of the FM Radio system app on the target.

## 1.0.0 — clean permanent-root project

- Replaced the previous exploit/Shizuku repository with a focused Magisk root
  controller, launchers, and recovery documentation.
- Added `com.ghostlock.app`, executing commands through Magisk `su` with bounded
  output, timeout handling, and a UI-thread-only log.
- Added an English-first root-chain guide with a Vietnamese translation.
- Recorded the verified Magisk 30.1 flags-0 image and the LK failure caused by
  default flags-3 VBMeta metadata.
- Added a raw PyUSB fastboot client using complete-image downloads.
- Removed exploit sources, KernelSnitch/jhash code, Shizuku dependencies, historical
  launchers, and unrelated research artifacts.
- Standardized original code and documentation under MIT.
