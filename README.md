# Lumias F08 Pro — Ứng dụng điều khiển quạt thông minh cho Android

<p align="center">
  <img src="https://img.shields.io/github/v/release/Thuan20Vnx/LumiasF08Pro?label=Phi%C3%AAn%20b%E1%BA%A3n&color=007AFF&style=for-the-badge" alt="Latest Release" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-34C759?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
  <img src="https://img.shields.io/github/license/Thuan20Vnx/LumiasF08Pro?label=Gi%E1%BA%A5y%20ph%C3%A9p&style=for-the-badge" alt="License" />
</p>

Ứng dụng Android native siêu nhẹ (~1.6 MB) xây dựng bằng **Kotlin + Jetpack Compose**, điều khiển trực tiếp quạt thông minh **Lumias F08 Pro** qua **Wi-Fi LAN (miIO)** tốc độ tức thì và hỗ trợ **Xiaomi Cloud** khi dùng 4G/5G bên ngoài — không cần mở Mi Home, tích hợp cảm biến nhiệt độ **Qingping BLE**, **tự học thói quen gió**, **lịch tự động nâng cao**, **giao diện Liquid Glass**, **Widget màn hình chính** và **cập nhật OTA trực tiếp trong app**.

👉 **[Tải bản cài đặt APK mới nhất tại GitHub Releases](https://github.com/Thuan20Vnx/LumiasF08Pro/releases/latest)**

---

## Tính năng nổi bật

### 1. Điều khiển quạt trực quan & 3 kiểu chỉnh cấp gió
- Mô phỏng cánh quạt vuông góc nhẹ quay theo đúng tốc độ gió thực tế.
- Chuyển đổi linh hoạt **3 kiểu chỉnh cấp gió** ngay trên màn hình Tổng quan:
  - **Thanh trượt ngang**
  - **Vòng xoay tròn**
  - **Vuốt lên / xuống** (hiển thị 1 chữ số lớn ở giữa, vuốt lên tăng / vuốt xuống giảm)
- Điều khiển nhanh **Nguồn**, **Chế độ gió**, **Đảo gió ngang**, **Đèn báo LED** và trạng thái kết nối LAN / Cloud.

### 2. Điều chỉnh gió tự động theo nhiệt độ & Tự học thói quen
- **Đọc cảm biến phòng thực tế qua Bluetooth LE:** Hỗ trợ liên kết trực tiếp **Đồng hồ nhiệt ẩm kế Qingping Bluetooth** (đọc nhiệt độ, độ ẩm, pin mà không cần qua Cloud; tùy chỉnh tần suất đọc hoặc chế độ tự động), kèm dự phòng **GPS / Thời tiết Open-Meteo** khi không dùng cảm biến BLE.
- **Chế độ Tự động thông minh (Adaptive Thermal Learning):**
  - Cho phép chọn độ nhạy cảm nhận: **Gió dịu**, **Cân bằng**, **Gió mạnh**.
  - **Tự học thói quen người dùng:** Khi bạn chỉnh lại cấp gió thủ công (trên app, widget hoặc remote), hệ thống tự ghi nhận độ lệch nhiệt độ phù hợp với thể trạng (ví dụ người chịu lạnh kém) và áp dụng cho những lần sau.
  - Có hộp thoại xác nhận khi đặt lại dữ liệu tự học và nút `(i)` xem hướng dẫn chi tiết.
- **Chế độ Tùy chỉnh ngưỡng theo khoảng nhiệt độ:** Tự định nghĩa từng khoảng nhiệt độ ↔ cấp gió mong muốn, tích hợp phát hiện & tự động xử lý xung đột khoảng, chống nhảy cấp gió liên tục với độ trễ **±0.3°C**.
- **Tự tắt quạt khi phòng mát:** Tùy chỉnh ngưỡng tự ngắt linh hoạt từ **16°C đến 30°C** (mặc định 24°C, có nút `Đặt lại` cố định vị trí).

### 3. Đếm ngược, Luân phiên & Lịch tự động thông minh
Gom gọn theo tab dễ thao tác:
- **Đếm ngược tự bật / tự tắt:** Tự động triệt tiêu xung đột với lịch hẹn giờ khi cần.
- **Bật / tắt luân phiên theo phiên:** Tự chạy rồi nghỉ theo chu kỳ phút do người dùng chọn.
- **Hẹn giờ theo đồng hồ (Lịch tự động):**
  - Cài đặt nhiều mốc giờ trong ngày để tự bật/tắt quạt, chỉnh cấp gió, bật/tắt đảo gió, hoặc **bật/tắt chế độ Tự động theo nhiệt độ**.
  - **Ưu tiên lịch thông minh:** Khi lịch tự giảm gió ban đêm kích hoạt, hệ thống không ghi đè bằng Tự động nhiệt độ và không làm sai lệch dữ liệu Tự học thói quen.
  - Hiển thị thẻ tóm tắt lịch sắp chạy ngay trên màn hình Tổng quan.

### 4. Kết nối nhanh, Ghép Wi-Fi & Quản lý nhiều quạt
- **Đăng nhập QR tài khoản Xiaomi** (hỗ trợ cả máy chủ Việt Nam `SG` và Trung Quốc `CN`) để tự động lấy DID, Token và IP LAN — hỗ trợ nút đăng xuất tài khoản.
- **Thêm quạt mới trực tiếp trong app:** Tự động quét Wi-Fi xung quanh để ghép nối quạt Lumias mới.
- **Hỗ trợ nhiều quạt cùng lúc:** Dễ dàng thêm, đổi tên theo phòng (Phòng ngủ, Phòng khách...) và chuyển đổi nhanh giữa các quạt.
- **Ưu tiên Wi-Fi LAN cục bộ** siêu nhanh, có công tắc bật/tắt **Xiaomi Cloud** để điều khiển từ xa qua 4G/5G.

### 5. Giao diện Liquid Glass, Dark Mode & Widget màn hình chính
- Hỗ trợ **Sáng / Tối / Theo hệ thống** và **5 Preset nền**: **Liquid Glass**, **Thuần trắng**, **Kính xanh**, **Bạc hà**, **Kem ấm** — đồng bộ toàn bộ thẻ, ô nút, hộp thoại và thanh điều hướng.
- Thanh tiêu đề đứng yên mờ dần khi cuộn (**Sticky Fade Header** kiểu Gemini) và thanh dock nổi mượt không giật khi chuyển tab.
- **3 kích cỡ Widget màn hình chính (`4×2`, `4×1`, `2×2`):**
  - Tối ưu kính mờ trong suốt cho **Honor MagicOS 11** (`feature_support_transparent_card`).
  - Báo trạng thái kết nối trực quan bằng màu sắc (xanh: đã kết nối, vàng: ngoại tuyến, đỏ: chưa có tài khoản).
  - Widget `4×2` hiển thị đầy đủ cấp gió, đảo gió, thời gian đếm ngược / hẹn giờ / nhiệt độ.

### 6. Chạy ngầm 24/7 tiết kiệm pin & Cập nhật OTA trong app
- **2 chế độ chạy ngầm 24/7** (khi đã cấp quyền bỏ qua tối ưu pin):
  - **Tối thiểu (tiết kiệm pin):** Chỉ kích hoạt dịch vụ nền khi đang có hẹn giờ, đếm ngược, luân phiên hoặc tự động nhiệt độ; tự tắt khi hoàn tất.
  - **Luôn bật:** Giữ kết nối và cập nhật Widget liên tục 24/7.
- **Cập nhật OTA trực tiếp trong app:** Tự động kiểm tra bản phát hành mới từ **GitHub Releases**, xem nhật ký thay đổi, tải APK kèm thanh tiến độ và mở trình cài đặt ngay trong mục **Cài đặt → Cập nhật ứng dụng (OTA)**.

---

## Cài đặt & Sử dụng nhanh

1. Tải tệp `LUMIAS-F08PRO-release.apk` mới nhất từ mục **[Releases](https://github.com/Thuan20Vnx/LumiasF08Pro/releases/latest)**.
2. Mở tệp APK trên điện thoại Android (8.0 trở lên) để cài đặt (cho phép cài từ nguồn không xác định nếu được hỏi).
3. Mở ứng dụng → vào **Cài đặt** → chọn **Quét QR tài khoản Mi** (hoặc **Thêm quạt mới** để ghép Wi-Fi trực tiếp).
4. *(Tùy chọn)* Để dùng hẹn giờ/tự động nhiệt độ ổn định khi khóa màn hình: vào **Cài đặt → Chạy ngầm 24/7 & Hệ thống** để bật **Bỏ qua tối ưu pin** và thiết lập **Khởi chạy ứng dụng (Thủ công)** trên máy Honor/Huawei/Xiaomi.

---

## Tự build từ mã nguồn

### Yêu cầu môi trường
- **JDK 17**
- **Android SDK** (`compileSdk = 37`, `minSdk = 26`, `targetSdk = 35`)
- Android Gradle Plugin & Kotlin Compose (đã cấu hình sẵn qua Gradle Wrapper)

### Các lệnh build
```bash
# Chạy kiểm thử đơn vị (Unit Tests)
./gradlew testDebugUnitTest

# Build bản Debug
./gradlew assembleDebug

# Build bản Release (cần có keystore ký ứng dụng)
./gradlew assembleRelease
```

> **Lưu ý bảo mật:** Các tệp khóa ký ứng dụng (`*.jks`, `*.keystore`) và `local.properties` đã được loại trừ trong `.gitignore` và không lưu trên repository. Nếu tự build Release, hãy tạo keystore riêng và cập nhật khối `signingConfigs` trong `app/build.gradle.kts`.

---

## Cấu trúc dự án

```text
app/src/main/java/com/lumias/f08pro/
├── MainActivity.kt               # Khởi chạy UI, điều hướng Pager & đồng bộ Theme/Status Bar
├── FanViewModel.kt               # Quản lý trạng thái quạt, lịch, nhiệt độ, tự học & OTA
├── cloud/XiaomiCloudClient.kt    # Đăng nhập QR Xiaomi & đồng bộ thiết bị Cloud (SG/CN)
├── crypto/MiioCrypto.kt          # Mã hóa / giải mã gói tin miIO AES-128-CBC + MD5
├── data/DevicePrefs.kt           # Lưu cấu hình đa quạt, preset nền, lịch, ngưỡng nhiệt & tự học
├── network/
│   ├── LumiasFanManager.kt       # Điều phối điều khiển LAN / Cloud, bộ hẹn giờ & tự học nhiệt
│   ├── MiioLanClient.kt          # Giao tiếp UDP LAN trực tiếp với quạt
│   ├── MiHomeProvisioner.kt      # Quét Wi-Fi & ghép nối quạt Lumias mới
│   ├── QingpingBleScanner.kt     # Đọc nhiệt độ/độ ẩm trực tiếp từ đồng hồ Qingping BLE
│   ├── TemperatureService.kt     # Dự phòng GPS & nhiệt độ thời tiết Open-Meteo
│   └── OtaUpdateManager.kt       # Kiểm tra GitHub Releases, tải APK & cài đặt OTA
├── protocol/LumiasProtocol.kt    # Định nghĩa thuộc tính MIoT cho quạt Lumias F08 Pro
├── service/                      # Foreground Service chạy ngầm 24/7 (Luôn bật / Tối thiểu) & BootReceiver
├── ui/
│   ├── theme/LumiasTheme.kt      # Hệ thống màu Dark/Light + 5 Preset (gồm Liquid Glass)
│   ├── components/               # StickyFadeHeader, LiquidGlassBottomBar, AnimatedFanTurbine, WindControls
│   └── screens/                  # OverviewScreen, ModesTimerScreen, SettingsScreen, QrXiaomiSheet, AddDeviceSheet
└── widget/LumiasWidgetHub.kt     # Widget màn hình chính 4×2, 4×1, 2×2 (MagicOS Liquid Glass)
```

---

## Lịch sử phiên bản

- **v1.3.0** — Thêm hành động bật/tắt Tự động theo nhiệt độ trong lịch hẹn giờ; chuyển cài đặt Qingping & GPS vào thẻ thu gọn trong Cài đặt kèm cảnh báo `(i)` và xác nhận hủy liên kết; tùy chỉnh ngưỡng tự ngắt nhiệt độ (`16°C–30°C`); tối ưu Preview lịch & độ tương phản nút badge.
- **v1.2.0** — Ra mắt preset nền **Liquid Glass**; đồng bộ màu thanh điều hướng theo đúng preset đang chọn; tinh gọn mục cập nhật OTA.
- **v1.1.0** — Tự học thói quen theo nhiệt độ, tùy chỉnh khoảng nhiệt độ chống xung đột, đồng bộ bảng màu thẻ theo nền, và tích hợp cập nhật OTA trực tiếp trong ứng dụng.

---

## Giấy phép

Dự án được phát hành theo giấy phép trong tệp [LICENSE](LICENSE).
