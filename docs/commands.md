# Commands

English guide: [`root-chain.md`](root-chain.md). Vietnamese:
[`root-chain.vi.md`](root-chain.vi.md).

Set the target serial:

```sh
export SERIAL=r86tg6ztifo75htk
adb -s "$SERIAL" get-state
```

## Check root

```sh
adb -s "$SERIAL" shell su -c id
adb -s "$SERIAL" shell su -c 'magisk -v; magisk -V'
adb -s "$SERIAL" shell getprop ro.boot.flash.locked
adb -s "$SERIAL" shell getprop ro.boot.verifiedbootstate
adb -s "$SERIAL" shell getprop ro.boot.slot_suffix
```

Expected: `uid=0(root)`, `30.1:MAGISK:R`, `30100`, `0`, `orange`, `_a`.

## Run a root command

Quote one command for the device shell:

```sh
adb -s "$SERIAL" shell su -c 'id; magisk -v'
```

PowerShell launcher:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/root-now.ps1 -Serial $env:SERIAL -Command "id; magisk -v"
```

The script quotes the complete command so `magisk -v` remains inside `su`.
Success is based on the ADB exit code, not on whether output contains `uid=0`.

## Build and install the app

```sh
cd android
gradle :app:assembleDebug
adb -s "$SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$SERIAL" shell am start -n com.ghostlock.app/.MainActivity
```

Approve the Magisk Superuser prompt for GhostLock. The app runs commands through
`su -c`, drains merged stdout/stderr, limits output, and enforces a timeout.

## Raw fastboot

Enter fastboot with Volume Down once the screen is off. Do not use a standard
fastboot client on this firmware.

```sh
python tools/fastboot_usb.py getvar unlocked
python tools/fastboot_usb.py getvar current-slot
python tools/fastboot_usb.py flash boot_a /path/to/boot.img
python tools/fastboot_usb.py reboot
```

The helper sends one complete download and requires `flash:boot_a=OKAY`.
Requires PyUSB plus libusb/WinUSB for `18d1:d00d`.

## Recovery

Restore the backed-up stock boot image with the same helper:

```sh
python tools/fastboot_usb.py flash boot_a /path/to/stock-boot.img
python tools/fastboot_usb.py reboot
```

Do not flash stock LK or erase userdata/metadata. If fastboot is inaccessible,
enter BROM with Vol+ and Vol− while connecting USB and use mtkclient.
