# Root chain — Redmi Note 11 Pro+ 5G (`pissarropro`, MT6877)

English primary guide. Vietnamese: [`root-chain.vi.md`](root-chain.vi.md).

Verified result: **unlocked bootloader + Magisk 30.1 root after reboot**. This
record is specific to model `21091116UG`, Android 13 `V816.0.18.0.TKTMIXM`, kernel
`4.14.186-ge53b4d49b`, UFS `H9HQ21AFAMADAR`, slot `_a`.

> Authorized devices only. Back up before writing. Do not erase RPMB, `seccfg`,
> NV partitions, userdata, or metadata during this procedure.

## 1. Safety rules

1. Keep the patched LK in both slots. Stock LK is not a recovery step.
2. Preserve original and patched images separately; never overwrite the original.
3. Change one variable at a time and record every hash.
4. Do not flash Magisk 31.1 or a default flags-3 image on this device.
5. A successful write acknowledgement is not proof of boot; reboot and verify.
6. OTA/stock-ROM flashing can invalidate everything below. Revalidate afterward.

## 2. Exact firmware and backup set

| Image | Size | SHA-256 |
|---|---:|---|
| Stock `boot.img` | 134,217,728 B | `a70db7b7bfcde3bb6a7bacff55c2cbfe851c4b7f755b573369f8160cec0b25b3` |
| Original live `lk_a.bin` | 8,388,608 B | `2a19a0e18ad3b0ee671d1108ed288450605dca0aa350799e24cdb9a0bc6b9258` |
| Original live `lk_b.bin` | 8,388,608 B | `9eb99afb47f2c7201974c3e1e5b3585149979b610055bb335e62b19a47bdc1a8` |
| Patched `lk_a_patched.bin` | 8,388,608 B | `55ed83fe7c6c751b350275e8ba03b770fd4baa339ab88e718ec59a97a4435dae` |
| Patched `lk_b_patched.bin` | 8,388,608 B | `7209d7f47b58a177505610b6053401412c9d38dd7cfbf54f27f058d317a178ee` |

Keep stock `boot.img`, both live LK slots, both patched LK slots, `seccfg`, live
preloader backups, GPT, and `expdb` outside Git. Never commit private keys, unlock
tokens, RPMB dumps, or user data.

Stock boot header v2 uses 2048-byte pages:

| Section | Offset | Size |
|---|---:|---:|
| Kernel | `0x800` | 15,178,738 B |
| Ramdisk | `0xe7a800` | 19,689,689 B |
| DTB | `0x2142000` | 2,048 B |
| AVB footer | `0x7ffffc0` | 64 B |

Kernel SHA-256: `be7a4c7375aa27f082cdaaa4d978bdfc2319c3ff17a49df1cc0040fa0d7cf6c3`.
DTB SHA-256: `06bd612865041ad89571a957be4dd0497fabf756e3047e0cfccb9272802dddfa`.

Read-only BROM collection with an MT6877/Kamakiri-capable mtkclient:

```bat
cd D:\tools\mtkclient
python mtk.py r lk_a,lk_b lk_a.bin,lk_b.bin
python mtk.py ro 0x488000 0x2800000 expdb_live.bin --parttype=lu0
python mtk.py ro 0x289c00000 0x1000000 oops_live.bin --parttype=lu0
python mtk.py printgpt --parttype=lu0
```

`oops` and `expdb` are on UFS LU0, not LU2. On this device the sampled `oops`
partition was entirely zero; `expdb` contained the decisive LK log.

## 3. Persistent bootloader unlock

The [Jz8Root project](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock)
documents the RPMB/seccfg method blocked on MT6877 Tier 3b.
[Issue #21](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock/issues/21)
reports the separate `pissarropro` LK public-key/cert2 bypass used here. It does
not require RPMB or `seccfg` writes.

Completed sequence:

1. Dump each live LK slot; do not substitute the stock LK image.
2. Patch the unlock modulus at `0xB30D0` in the reference LK.
3. Apply the cert2 override for partition `lk`.
4. Write the patched image to both `lk_a` and `lk_b` through BROM/DA.
5. Read back and verify the image prefix; reboot.
6. In fastboot, run `oem get_token`, sign the token, then `oem unlock`.

Required state:

```text
unlocked: yes
secure: no
current-slot: a
ro.boot.flash.locked: 0
ro.boot.verifiedbootstate: orange
```

## 4. Why the default Magisk image bootloops

The patched kernel and DTB remained byte-identical to stock. The failure was in
LK before kernel handoff. `expdb` recorded:

```text
[avb] img_auth_required = 0
ERROR: Hash does not match!
ERROR: boot_a: Error verifying vbmeta image: HASH_MISMATCH
ERROR: chained vbmeta image has non-zero flags
[avb] avb_ret = 6
[avb] ret = 0
panic (caller 0x4822b21d): ASSERT at
(platform/common/boot/boot_info.c:616): g_boot_info.hdr_loaded
```

`HASH_MISMATCH` is expected after modifying boot and is tolerated on the orange
state. The blocking error is nonzero chained VBMeta flags. Magisk defaults to `3`
(`HASHTREE_DISABLED | VERIFICATION_DISABLED`), which this LK rejects.

`LK_CRASH` in `/data/vendor/aee_exp` is a reboot reason; it did not by itself prove
that LK caused the failure. The `expdb` assertion did.

## 5. Verified minimal fix

Start from the official ARM64 Magisk 30.1 patch of the stock `boot.img`. Keep the
kernel, DTB, ramdisk, descriptors, and AVB footer geometry. Change only:

```text
vbmeta.flags: 3 -> 0
```

This VBMeta has no authentication block; the Android boot-header checksum does not
cover VBMeta. Keep `original_image_size`, `vbmeta_offset`, and `vbmeta_size`.

| Image | SHA-256 | Status |
|---|---|---|
| Magisk 30.1 flags 3 | `e837212d070aad5b970a2d2b4c890b3f1835bb7630c378e99ee424958e3ff640` | Do not use |
| Magisk 30.1 flags 0 | `d447e9e54cc900a55cbae85ba9197f8a5923f88d2f298c5865fd2bf77a82b42d` | Verified |

The two files differ at exactly one byte: `0x219b07b`, `0x03 -> 0x00`.
Both are 134,217,728 bytes.

## 6. Fastboot protocol

Standard fastboot clients hang on this firmware. Use [`../tools/fastboot_usb.py`](../tools/fastboot_usb.py)
with PyUSB and a libusb/WinUSB backend:

```sh
python tools/fastboot_usb.py getvar unlocked
python tools/fastboot_usb.py flash boot_a /path/to/verified-or-stock-boot.img
python tools/fastboot_usb.py reboot
```

- USB `18d1:d00d`, interface 0, OUT `0x01`, IN `0x81`.
- Control request `0x21, 3, 0, 0, None`; Xiaomi commands use spaces.
- Drain stale replies first.
- Send `download:08000000`, write the complete image in one transfer, read
  `DATA08000000`, then send `flash:boot_a`.
- Do not chunk image transfers on this firmware.
- Require `flash:boot_a=OKAY`. A later USB error during reboot does not undo an
  acknowledged flash.

## 7. Complete setup

1. Flash the verified flags-0 Magisk 30.1 boot image to `boot_a`.
2. Boot Android and install the matching Magisk manager 30.1.
3. If Android reports a version downgrade, `adb install -r -d` is acceptable only
   as an intentional downgrade to the matching manager.
4. Open Magisk, accept additional setup, and allow the reboot.
5. Approve the first Superuser request for the shell/app.
6. Reboot again before final verification.

`Magisk environment incomplete` means the additional/direct-boot setup did not
finish. Check `/data/adb` permissions and repeat the app setup; do not run a
per-boot exploit to repair it.

## 8. Verification

```sh
adb devices -l
adb shell su -c id
adb shell su -c 'magisk -v; magisk -V'
adb shell getprop ro.boot.flash.locked
adb shell getprop ro.boot.verifiedbootstate
adb shell getprop ro.boot.slot_suffix
```

Required output:

```text
uid=0(root) gid=0(root) groups=0(root) context=u:r:magisk:s0
30.1:MAGISK:R
30100
0
orange
_a
```

This was verified after an additional reboot. The `com.ghostlock.app` controller
uses `ProcessBuilder("su", "-c", script)`; Magisk, not the app, supplies persistence.

## 9. Boot-failure recovery

ADB is normally unavailable during a bootloop. Do not issue `adb reboot bootloader`
as a recovery step.

1. Once the screen is off, hold **Volume Down only** to enter fastboot.
2. Use the raw helper, not standard fastboot:

   ```sh
   python tools/fastboot_usb.py getvar current-slot
   python tools/fastboot_usb.py flash boot_a /path/to/stock-boot.img
   python tools/fastboot_usb.py reboot
   ```

3. Do not flash stock LK or erase userdata/metadata.
4. Read `expdb` before retrying a different candidate.
5. If fastboot is inaccessible, enter BROM by holding Vol+ and Vol− while
   connecting USB, then use mtkclient to restore stock `boot_a`.

If LK regresses after OTA/stock flashing, restore the live patched LK per slot via
BROM. Never restore stock LK as part of this root recovery.

## 10. OTA and revalidation

After any OTA or stock-ROM flash:

1. Back up the new current state before modifying it.
2. Verify the firmware; old hashes and offsets may no longer apply.
3. If LK was replaced, reapply cert-bypass and unlock token.
4. Patch the new stock boot with Magisk 30.1 ARM64 and preserve VBMeta flags 0.
5. Reboot and repeat section 8.
6. Record new hashes separately; do not overwrite the original backups.

## 11. Evidence and scope

- Device logs: `expdb_live.bin`, `ZZ_INTERNAL`, `BUILD_INFO`, `getprop`, `logcat`.
- Reboot-persistent `su -c id` output and Magisk 30.1 version output.
- [Issue #21](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock/issues/21)
  and the [original unlock project](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock).
- [Magisk](https://github.com/topjohnwu/Magisk).

Hashes identify the actual images used on the reference device. Do not infer
compatibility for another device from its codename or SoC alone.
