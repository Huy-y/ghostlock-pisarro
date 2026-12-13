# Changelog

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
