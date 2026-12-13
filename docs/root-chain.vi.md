# Root chain — Redmi Note 11 Pro+ 5G (`pissarropro`, MT6877)

Tài liệu Anh là bản chính: [`root-chain.md`](root-chain.md).

Kết quả đã xác minh: **bootloader mở + Magisk 30.1 root sau reboot**. Tài liệu
chỉ áp dụng cho model `21091116UG`, Android 13 `V816.0.18.0.TKTMIXM`, kernel
`4.14.186-ge53b4d49b`, UFS `H9HQ21AFAMADAR`, slot `_a`.

> Chỉ dùng trên thiết bị được uỷ quyền. Backup trước khi ghi. Không xoá RPMB,
> `seccfg`, các partition NV, userdata hoặc metadata trong quy trình này.

## 1. Nguyên tắc an toàn

1. Giữ LK đã patch ở cả hai slot. LK stock không phải bước khôi phục.
2. Tách image gốc và image đã patch; không ghi đè bản backup gốc.
3. Mỗi lần chỉ đổi một biến và ghi lại hash.
4. Không flash Magisk 31.1 hoặc image flags-3 mặc định trên máy này.
5. Thành công ghi flash không đồng nghĩa boot được; phải reboot và kiểm tra.
6. OTA/flash ROM gốc có thể làm mất hiệu lực các bước dưới; phải xác minh lại.

## 2. Firmware và bộ backup

| Image | Kích thước | SHA-256 |
|---|---:|---|
| `boot.img` stock | 134.217.728 B | `a70db7b7bfcde3bb6a7bacff55c2cbfe851c4b7f755b573369f8160cec0b25b3` |
| `lk_a.bin` live gốc | 8.388.608 B | `2a19a0e18ad3b0ee671d1108ed288450605dca0aa350799e24cdb9a0bc6b9258` |
| `lk_b.bin` live gốc | 8.388.608 B | `9eb99afb47f2c7201974c3e1e5b3585149979b610055bb335e62b19a47bdc1a8` |
| `lk_a_patched.bin` | 8.388.608 B | `55ed83fe7c6c751b350275e8ba03b770fd4baa339ab88e718ec59a97a4435dae` |
| `lk_b_patched.bin` | 8.388.608 B | `7209d7f47b58a177505610b6053401412c9d38dd7cfbf54f27f058d317a178ee` |

Giữ boot stock, LK live gốc từng slot, LK đã patch từng slot, `seccfg`, preloader
live, GPT và `expdb` ngoài Git. Không commit khoá riêng, token, RPMB dump hoặc dữ
liệu người dùng.

Boot header v2 dùng page 2048 byte:

| Vùng | Offset | Kích thước |
|---|---:|---:|
| Kernel | `0x800` | 15.178.738 B |
| Ramdisk | `0xe7a800` | 19.689.689 B |
| DTB | `0x2142000` | 2.048 B |
| AVB footer | `0x7ffffc0` | 64 B |

SHA-256 kernel: `be7a4c7375aa27f082cdaaa4d978bdfc2319c3ff17a49df1cc0040fa0d7cf6c3`.
SHA-256 DTB: `06bd612865041ad89571a957be4dd0497fabf756e3047e0cfccb9272802dddfa`.

Thu thập chỉ-đọc qua BROM bằng mtkclient có MT6877/Kamakiri:

```bat
cd D:\tools\mtkclient
python mtk.py r lk_a,lk_b lk_a.bin,lk_b.bin
python mtk.py ro 0x488000 0x2800000 expdb_live.bin --parttype=lu0
python mtk.py ro 0x289c00000 0x1000000 oops_live.bin --parttype=lu0
python mtk.py printgpt --parttype=lu0
```

`oops` và `expdb` nằm trên UFS LU0, không phải LU2. `oops` lấy mẫu toàn byte 0;
log quyết định nằm trong `expdb`.

## 3. Mở bootloader vĩnh viễn

[Project Jz8Root](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock)
ghi nhận đường RPMB/seccfg bị chặn trên MT6877 Tier 3b.
[Issue #21](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock/issues/21)
báo cáo riêng đường LK public-key/cert2 bypass đã dùng ở đây, không cần ghi RPMB
hoặc `seccfg`.

Các bước đã hoàn tất:

1. Dump LK live từng slot; không thay bằng LK stock.
2. Patch modulus tại `0xB30D0` của LK tham chiếu.
3. Áp dụng cert2 override cho partition `lk`.
4. Ghi image đã patch vào cả `lk_a` và `lk_b` qua BROM/DA.
5. Đọc lại, kiểm tra prefix image rồi reboot.
6. Ở fastboot: `oem get_token` → ký token → `oem unlock`.

Trạng thái bắt buộc:

```text
unlocked: yes
secure: no
current-slot: a
ro.boot.flash.locked: 0
ro.boot.verifiedbootstate: orange
```

## 4. Vì sao Magisk mặc định bootloop

Kernel và DTB của bản patch giữ nguyên từng byte so với stock. Lỗi xảy ra trong
LK trước khi chuyển sang kernel. `expdb` ghi:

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

`HASH_MISMATCH` là bình thường sau khi sửa boot và được bỏ qua ở trạng thái orange.
Lỗi chặn là chained VBMeta có cờ khác 0. Magisk mặc định đặt `3`
(`HASHTREE_DISABLED | VERIFICATION_DISABLED`), nhưng LK này từ chối.

`LK_CRASH` trong `/data/vendor/aee_exp` là lý do reboot, tự nó không chứng minh LK
gây lỗi. Assert trong `expdb` mới là bằng chứng quyết định.

## 5. Bản sửa tối thiểu đã xác minh

Bắt đầu từ bản patch Magisk 30.1 ARM64 chính thức của stock `boot.img`. Giữ kernel,
DTB, ramdisk, descriptor và hình dạng AVB footer. Chỉ đổi:

```text
vbmeta.flags: 3 -> 0
```

VBMeta này không có authentication block; checksum header boot không bao gồm
VBMeta. Giữ `original_image_size`, `vbmeta_offset`, `vbmeta_size`.

| Image | SHA-256 | Trạng thái |
|---|---|---|
| Magisk 30.1 flags 3 | `e837212d070aad5b970a2d2b4c890b3f1835bb7630c378e99ee424958e3ff640` | Không dùng |
| Magisk 30.1 flags 0 | `d447e9e54cc900a55cbae85ba9197f8a5923f88d2f298c5865fd2bf77a82b42d` | Đã xác minh |

Hai file chỉ khác đúng một byte tại `0x219b07b`: `0x03 -> 0x00`. Kích thước đều
là 134.217.728 byte.

## 6. Giao thức fastboot

Fastboot client tiêu chuẩn bị treo trên firmware này. Dùng
[`../tools/fastboot_usb.py`](../tools/fastboot_usb.py) với PyUSB và libusb/WinUSB:

```sh
python tools/fastboot_usb.py getvar unlocked
python tools/fastboot_usb.py flash boot_a /path/to/verified-or-stock-boot.img
python tools/fastboot_usb.py reboot
```

- USB `18d1:d00d`, interface 0, OUT `0x01`, IN `0x81`.
- Control request `0x21, 3, 0, 0, None`; lệnh Xiaomi dùng khoảng trắng.
- Drain response cũ trước mỗi lệnh.
- Gửi `download:08000000`, ghi toàn bộ image trong một transfer, đọc
  `DATA08000000`, rồi gửi `flash:boot_a`.
- Không chia chunk trên firmware này.
- Bắt buộc `flash:boot_a=OKAY`. Lỗi USB sau reboot không huỷ flash đã acknowledge.

## 7. Hoàn tất cài đặt

1. Flash image Magisk 30.1 flags 0 đã xác minh vào `boot_a`.
2. Boot Android và cài Magisk manager 30.1 khớp daemon.
3. Nếu Android báo downgrade, `adb install -r -d` chỉ dùng khi chủ động hạ về
   đúng manager.
4. Mở Magisk, chấp nhận thiết lập bổ sung và cho phép reboot.
5. Approve yêu cầu Superuser đầu tiên cho shell/app.
6. Reboot thêm lần nữa trước khi xác minh cuối.

`Magisk environment incomplete` nghĩa là thiết lập bổ sung/direct-boot chưa xong.
Kiểm tra quyền `/data/adb` và làm lại thiết lập trong app; không chạy exploit
per-boot để sửa trạng thái này.

## 8. Xác minh

```sh
adb devices -l
adb shell su -c id
adb shell su -c 'magisk -v; magisk -V'
adb shell getprop ro.boot.flash.locked
adb shell getprop ro.boot.verifiedbootstate
adb shell getprop ro.boot.slot_suffix
```

Output bắt buộc:

```text
uid=0(root) gid=0(root) groups=0(root) context=u:r:magisk:s0
30.1:MAGISK:R
30100
0
orange
_a
```

Đã kiểm tra sau thêm một lần reboot. App `com.ghostlock.app` dùng
`ProcessBuilder("su", "-c", script)`; Magisk cung cấp root, app chỉ là front-end.

## 9. Khôi phục khi boot lỗi

ADB thường không có khi bootloop. Không dùng `adb reboot bootloader` làm bước
khôi phục.

1. Khi màn hình đã tắt, giữ **Volume Down only** để vào fastboot.
2. Dùng raw helper, không dùng fastboot tiêu chuẩn:

   ```sh
   python tools/fastboot_usb.py getvar current-slot
   python tools/fastboot_usb.py flash boot_a /path/to/stock-boot.img
   python tools/fastboot_usb.py reboot
   ```

3. Không flash LK stock; không xoá userdata/metadata.
4. Đọc `expdb` trước khi thử candidate khác.
5. Nếu không vào được fastboot, vào BROM bằng cách giữ Vol+ và Vol− khi cắm USB,
   rồi dùng mtkclient để khôi phục stock `boot_a`.

Nếu LK bị ghi đè sau OTA/flash ROM, khôi phục LK live đã patch theo từng slot qua
BROM. Không dùng LK stock trong khôi phục root.

## 10. OTA và xác minh lại

Sau mọi OTA hoặc flash ROM gốc:

1. Backup trạng thái hiện tại trước khi sửa.
2. Kiểm tra firmware; hash và offset cũ có thể không còn áp dụng.
3. Nếu LK bị thay, áp dụng lại cert-bypass và unlock token.
4. Patch boot stock mới bằng Magisk 30.1 ARM64 và giữ VBMeta flags 0.
5. Reboot và lặp lại mục 8.
6. Ghi hash mới riêng; không ghi đè backup gốc.

## 11. Bằng chứng và phạm vi

- Log thiết bị: `expdb_live.bin`, `ZZ_INTERNAL`, `BUILD_INFO`, `getprop`, `logcat`.
- Output `su -c id` sau reboot và phiên bản Magisk 30.1.
- [Issue #21](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock/issues/21)
  và [project unlock gốc](https://github.com/Jz8Root/xiaomi-hyperos-bootloader-unlock).
- [Magisk](https://github.com/topjohnwu/Magisk).

Hash nhận diện image thực tế đã dùng trên máy tham chiếu. Không suy ra tương thích
cho máy khác chỉ từ codename hoặc SoC.
