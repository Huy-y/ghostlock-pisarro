# GhostLock — pisarropro

GhostLock là bộ tiện ích nhỏ giúp dùng **root Magisk ổn định trên Redmi Note 11
Pro+ 5G (`pissarropro`, MT6877)**. Repo gồm terminal Android, trình gỡ app hệ thống
có kiểm soát, vài script hỗ trợ trên máy tính, và tài liệu chi tiết về cài đặt lẫn
khôi phục khi gặp lỗi.

> 🇬🇧 English version: [README.md](README.md)

## Trên máy đã test

Toàn bộ cấu hình dưới đây đã được thử trên đúng máy và firmware này. Sau khi
reboot thêm một lần, `su` vẫn hoạt động bình thường.

| | |
|---|---|
| Máy | Redmi Note 11 Pro+ 5G — `21091116UG`, `pissarropro`, MT6877 |
| Firmware | Android 13, `V816.0.18.0.TKTMIXM` |
| Kernel | `4.14.186-ge53b4d49b` |
| Bootloader | Đã mở; cả hai slot LK đều dùng bản vá cert-bypass |
| Root | Magisk 30.1 ARM64 trong `boot_a`, VBMeta flags đặt ở `0` |

```sh
adb shell su -c id
# uid=0(root) gid=0(root) groups=0(root) context=u:r:magisk:s0
```

### Hai điểm cần nhớ trước khi flash

- **Đừng dùng Magisk 31.1 trên firmware này.** Bản đã chạy được là 30.1.
- **Giữ VBMeta flags ở `0`.** Nếu để giá trị mặc định `3`, LK của máy sẽ dừng
  với thông báo `chained vbmeta image has non-zero flags`. Chỉ cần đổi trường
  này từ `3` sang `0` là boot được; kernel và DTB giữ nguyên.

Nguyên nhân, hash của các image và cách khôi phục được viết đầy đủ trong
[`docs/root-chain.md`](docs/root-chain.md).

## Dùng app

Tải APK từ
[release mới nhất](https://github.com/Huy-y/ghostlock-pisarro/releases/latest),
hoặc tự build. Cài xong thì:

1. Mở **GhostLock**.
2. Cho phép yêu cầu root khi Magisk hỏi.
3. Dùng tab **TERMINAL** để chạy lệnh, hoặc **ỨNG DỤNG** để xem các app hệ thống.

Terminal hiển thị output gộp và mã thoát. Danh sách chỉ gồm package hệ thống có
launcher và những app bạn đã gỡ trước đó. Chạm vào một dòng để xem tên package,
rồi xác nhận nếu muốn gỡ. App chạy `pm uninstall --user 0`, nên partition hệ thống
vẫn nguyên vẹn. Bấm **KHÔI PHỤC** để cài lại package bằng `pm install-existing`.

Những package thiết yếu như Cài đặt, Danh bạ, Camera, Google Play, Magisk và
GhostLock được khoá. App do bạn cài không bị gỡ ở đây; hãy gỡ trong Cài đặt của
Android. Cài lại package không khôi phục dữ liệu app.

Giao diện dùng tông graphite và lime, vùng chạm lớn, phản hồi nhấn kiểu spring và
chuyển tab nhẹ. App gọi Magisk qua `su -c`; không chạy exploit nền và không cần
khởi động lại gì sau mỗi lần boot.

Không dùng app thì vẫn chạy trực tiếp được:

```sh
adb shell su -c id
adb shell su -c 'magisk -v; magisk -V'
```

Trên Windows, có thể dùng script để kiểm tra root hoặc chạy một lệnh bất kỳ:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/root-now.ps1 -Serial <serial>
powershell -ExecutionPolicy Bypass -File scripts/root-now.ps1 -Serial <serial> -Command "id; magisk -v"
```

Lệnh ghép vẫn chạy trong cùng một phiên `su`. Nếu chỉ cần kiểm tra nhanh, dùng
`scripts/root-now.bat`.

## Tự build

Cần JDK 17 trở lên, Android SDK 36, Gradle 9.3.1 và Android Gradle Plugin 9.1.0.

```sh
cd android
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Vì sao có script fastboot riêng

Fastboot client thông thường bị treo trên firmware này. `tools/fastboot_usb.py`
giao tiếp trực tiếp qua PyUSB, gửi image một lần duy nhất và chờ máy xác nhận đã
flash.

```sh
python tools/fastboot_usb.py getvar unlocked
python tools/fastboot_usb.py flash boot_a /path/to/boot.img
python tools/fastboot_usb.py reboot
```

Script cần `pyusb` và libusb backend. Trên Windows, thiết bị fastboot cần driver
WinUSB/libusb. **Đọc phần khôi phục trong
[`docs/root-chain.md`](docs/root-chain.md#9-khôi-phục-khi-boot-lỗi) trước khi
flash** — khi máy bootloop, phải vào fastboot bằng Volume Down chứ không dùng ADB.

## Repo có gì

```text
android/    Terminal Android và trình gỡ app hệ thống (com.ghostlock.app)
docs/       Hướng dẫn root-chain Anh/Việt và tổng hợp lệnh
scripts/    Kiểm tra root và launcher cho Windows
tools/      Fastboot PyUSB
```

Chọn tài liệu theo nhu cầu:

- [`docs/root-chain.md`](docs/root-chain.md) — hướng dẫn tiếng Anh đầy đủ, từ
  backup, mở bootloader, sửa VBMeta đến khôi phục.
- [`docs/root-chain.vi.md`](docs/root-chain.vi.md) — bản tiếng Việt.
- [`docs/commands.md`](docs/commands.md) — danh sách lệnh ngắn gọn.

## Trước khi cập nhật hoặc flash lại

OTA hoặc flash ROM gốc có thể ghi đè LK và boot image đã vá. Hãy giữ backup của
các image đã chạy ổn định, và sau mỗi lần cập nhật phải reboot rồi kiểm tra lại
`su -c id` thay vì mặc định root vẫn còn. Hash trong repo thuộc về một bản firmware
cụ thể, không đảm bảo dùng cho bản khác.

## Giấy phép

Mã và tài liệu gốc trong repo dùng [giấy phép MIT](LICENSE). Repo không kèm
firmware, backup thiết bị, Magisk, mtkclient hay binary bên thứ ba nào. Xem thêm
[THIRD_PARTY.md](THIRD_PARTY.md).

Chỉ chạy trên thiết bị bạn sở hữu. Flash nhầm partition có thể làm hỏng máy, nên
nhớ backup và đọc kỹ phần khôi phục trước.
