# GhostLock — pisarropro

GhostLock is a small toolkit for keeping **Magisk root usable on the Redmi Note 11
Pro+ 5G (`pissarropro`, MT6877)**. It includes an Android terminal, a safe system-app
remover, a few host-side helpers, and a detailed root and recovery write-up.

> 🇻🇳 Bản tiếng Việt: [README.vi.md](README.vi.md)

## What works on this device

The setup below has been tested on the exact phone and firmware listed here, and
root was still available after a reboot.

| | |
|---|---|
| Phone | Redmi Note 11 Pro+ 5G — `21091116UG`, `pissarropro`, MT6877 |
| Firmware | Android 13, `V816.0.18.0.TKTMIXM` |
| Kernel | `4.14.186-ge53b4d49b` |
| Bootloader | Unlocked; both LK slots use the cert-bypass patch |
| Root | Magisk 30.1 ARM64 in `boot_a`, with VBMeta flags set to `0` |

```sh
adb shell su -c id
# uid=0(root) gid=0(root) groups=0(root) context=u:r:magisk:s0
```

### Two things worth knowing before you flash anything

- **Magisk 31.1 does not work on this firmware.** Use 30.1.
- **Keep VBMeta flags at `0`.** Magisk's default `3` makes this phone's LK stop
  with `chained vbmeta image has non-zero flags`. Changing only that field from
  `3` to `0` produced a bootable image; the kernel and DTB were left untouched.

The full diagnosis, image hashes, and recovery steps are in
[`docs/root-chain.md`](docs/root-chain.md).

## Using the app

Grab the APK from the
[latest release](https://github.com/Huy-y/ghostlock-pisarro/releases/latest), or
build it yourself. Once installed:

1. Open **GhostLock**.
2. Allow the root request when Magisk asks.
3. Use **TERMINAL** to run a command, or **ỨNG DỤNG** to review installed system apps.

The terminal shows merged output and the exit code. The app list includes only
system packages with a launcher, plus anything you previously removed. Tap a row
to inspect its package name, then confirm removal. GhostLock runs
`pm uninstall --user 0`, so the system partition stays intact. Use **KHÔI PHỤC**
to bring a removed package back with `pm install-existing`.

Essential packages such as Settings, Contacts, Camera, Google Play, Magisk, and
GhostLock are locked. User-installed apps are not removed here; uninstall those
from Android Settings. App data is not restored when a package is reinstalled.

The interface uses a graphite-and-lime palette, large touch targets, spring-like
press feedback, and restrained tab transitions. It talks to Magisk through
`su -c`; there is no background exploit and nothing to restart after each boot.

You can also skip the app entirely:

```sh
adb shell su -c id
adb shell su -c 'magisk -v; magisk -V'
```

For Windows, the launcher runs either a quick identity check or a command of your
choice:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/root-now.ps1 -Serial <serial>
powershell -ExecutionPolicy Bypass -File scripts/root-now.ps1 -Serial <serial> -Command "id; magisk -v"
```

Compound commands stay inside the same `su` session. If you only need the batch
version, `scripts/root-now.bat` checks the current root identity.

## Building

You'll need JDK 17 or newer, Android SDK 36, Gradle 9.3.1, and Android Gradle
Plugin 9.1.0.

```sh
cd android
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Why there's a custom fastboot script

The normal fastboot client hangs on this firmware. `tools/fastboot_usb.py` speaks
the protocol directly over PyUSB, sends the image in one piece, and waits for the
phone to confirm the flash.

```sh
python tools/fastboot_usb.py getvar unlocked
python tools/fastboot_usb.py flash boot_a /path/to/boot.img
python tools/fastboot_usb.py reboot
```

It needs `pyusb` and a libusb backend. On Windows, the fastboot device needs a
WinUSB/libusb driver. **Read the recovery section of
[`docs/root-chain.md`](docs/root-chain.md#9-boot-failure-recovery) before flashing**
— entering fastboot on a bootlooping phone is done with Volume Down, not ADB.

## What's in the repo

```text
android/    Android terminal and system-app remover (com.ghostlock.app)
docs/       Root-chain walkthrough in English and Vietnamese, plus commands
scripts/    Root check and Windows launchers
tools/      Raw PyUSB fastboot client
```

Start here depending on what you need:

- [`docs/root-chain.md`](docs/root-chain.md) — the complete English guide, from
  backups through unlock, the VBMeta fix, and recovery.
- [`docs/root-chain.vi.md`](docs/root-chain.vi.md) — bản tiếng Việt.
- [`docs/commands.md`](docs/commands.md) — a short command reference.

## Before you update or reflash

An OTA or a stock-ROM flash can overwrite the patched LK and boot image. Keep
backups of the known-good images, and don't assume root survived until you've
rebooted and checked `su -c id` again. The hashes in this project belong to one
specific firmware build; they are not a compatibility promise for another one.

## License

The original code and documentation here are under the
[MIT license](LICENSE). Firmware, device backups, Magisk, mtkclient, and other
third-party binaries are not included. See [THIRD_PARTY.md](THIRD_PARTY.md).

Use this only on a device you own. Flashing the wrong partition can brick the
phone, so back up first and don't skip the recovery guide.
