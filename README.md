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
3. Use the **terminal icon** to run a command, or the **grid icon** to review system apps.
4. Type a command in Terminal and tap **play**. The **shield button** runs the root check; the command field starts empty.

The terminal shows merged output, the exit code, timeouts, and truncation. Commands
run asynchronously through Rust JNI, so Magisk prompts do not block the WebView.

The package list includes system packages with a launcher plus anything you
previously removed. Tap a row to inspect its package name and icon, then confirm
removal. GhostLock runs `pm uninstall --user 0`, so the system partition stays
intact. Use **Khôi phục** to bring a removed package back with
`pm install-existing`. Installed packages show **Gỡ**; removed packages show
**Khôi phục**. Each dialog also has **Đóng**.

Removed entries keep their cached name and icon and display a **ĐÃ GỠ** badge.
The list refreshes immediately after either operation and whenever you enter the
Apps tab; no app restart is required. Reinstalling does not restore app data.

Essential packages such as Settings, Contacts, Camera, Google Play, Magisk, and
GhostLock are locked. User-installed apps are not removed here; uninstall those
from Android Settings.

The graphite-and-lime Dioxus/WASM interface uses icon tabs, lock/open-lock
status icons, large touch targets, and internal list scrolling. It talks to
Magisk through `su -c`; there is no background exploit and nothing to restart
after each boot.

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

You'll need JDK 17 or newer, Android SDK 36, NDK 27.1.12297006, Gradle 9.3.1,
Android Gradle Plugin 9.1.0, and a Rust toolchain with `aarch64-linux-android`
and `wasm32-unknown-unknown`. Install the Cargo tools `cargo-ndk` and
`wasm-bindgen-cli`.

```sh
cd rust
rustup target add aarch64-linux-android wasm32-unknown-unknown
cargo install cargo-ndk wasm-bindgen-cli
cd ../android
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Gradle invokes `rust/build-android.bat` before Android packaging. Set
`ANDROID_NDK_HOME` to override the Windows NDK path in that script. The generated
WASM assets under `android/app/src/main/assets/` and Rust `target/` are ignored.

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
android/    Thin Java WebView host, package metadata, icon cache, and JNI bridge
rust/core/  Bounded root-command execution over su -c
rust/native/ Async Rust JNI jobs for terminal commands
rust/ui/    Dioxus/WASM terminal and system-package manager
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
