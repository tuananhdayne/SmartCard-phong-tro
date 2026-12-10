# SmartCard phòng trọ

Hệ thống quản lý phòng trọ dùng **thẻ thông minh Java Card** (demo theo hướng thương mại): thẻ cư dân dùng để ra vào cổng, mở tủ bưu kiện, mượn/trả đồ dùng chung và làm ví thanh toán.

## Ảnh sản phẩm

Chụp trên điện thoại Android, dùng dữ liệu demo sinh từ màn "Hiệu năng & dữ liệu demo" (tên người, số điện thoại đều là dữ liệu giả).

**Chủ trọ**

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/chu-tro-nha-tro.png" width="200" alt="Nhà trọ: sơ đồ phòng theo khu"><br><sub>Nhà trọ: sơ đồ phòng theo khu</sub></td>
    <td align="center" width="25%"><img src="docs/images/chu-tro-dich-vu-phong.png" width="200" alt="Dịch vụ phòng, chốt số & lập hóa đơn"><br><sub>Dịch vụ phòng, chốt số & lập hóa đơn</sub></td>
    <td align="center" width="25%"><img src="docs/images/chu-tro-khach-thue.png" width="200" alt="Khách thuê và trạng thái đóng tiền"><br><sub>Khách thuê và trạng thái đóng tiền</sub></td>
    <td align="center" width="25%"><img src="docs/images/chu-tro-the.png" width="200" alt="Quản lý thẻ cư dân"><br><sub>Quản lý thẻ cư dân</sub></td>
  </tr>
</table>

**Người thuê, trạm quẹt thẻ**

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/nguoi-thue-phong.png" width="200" alt="Phòng của tôi"><br><sub>Phòng của tôi</sub></td>
    <td align="center" width="25%"><img src="docs/images/nguoi-thue-hoa-don.png" width="200" alt="Hóa đơn chi tiết, thanh toán VietQR"><br><sub>Hóa đơn chi tiết, thanh toán VietQR</sub></td>
    <td align="center" width="25%"><img src="docs/images/nguoi-thue-the.png" width="200" alt="Thẻ của tôi: OTP, chế độ mất mạng"><br><sub>Thẻ của tôi: OTP, chế độ mất mạng</sub></td>
    <td align="center" width="25%"><img src="docs/images/kiosk-cho-the.png" width="200" alt="Trạm quẹt thẻ (kiosk)"><br><sub>Trạm quẹt thẻ (kiosk)</sub></td>
  </tr>
</table>

<details>
<summary>Thêm: đăng nhập, công cụ dữ liệu demo / đo hiệu năng</summary>

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/dang-nhap.png" width="200" alt="Đăng nhập"><br><sub>Đăng nhập</sub></td>
    <td align="center" width="25%"><img src="docs/images/chu-tro-demo.png" width="200" alt="Sinh dữ liệu demo, bật/tắt tối ưu"><br><sub>Sinh dữ liệu demo, bật/tắt tối ưu</sub></td>
  </tr>
</table>

</details>

## Cấu trúc

| Thư mục | Thành phần | Công nghệ |
|---|---|---|
| [`javacard/`](javacard) | Applet trên chip + Card Bridge (đầu đọc, cổng 8088) | Java Card 3.1, jCardSim, Gradle |
| [`backend/`](backend) | Server nghiệp vụ + bảo mật thẻ (cổng 8080) | Spring Boot, PostgreSQL, JWT, FCM |
| [`mobile/`](mobile) | App cho chủ trọ và người thuê | Flutter |
| [`terminal/`](terminal) | Cây quẹt thẻ giả lập đặt ở cổng | C# WinForms (.NET 8, Windows) |

```
App Flutter ──REST/JWT──► Backend :8080 ◄── Cây quẹt thẻ (C#)
                              │ HMAC-SHA256
                              ▼
                       Card Bridge :8088 ──APDU──► Applet (jCardSim / thẻ thật)
```

## Cài đặt (Windows & Linux)

Chỉ cần **một JDK 21** cho cả Java Card lẫn backend (Gradle 8.10 / Maven wrapper tự tải về lần đầu).

| Cần | Dùng cho | Ghi chú |
|---|---|---|
| JDK 21 (Temurin) | `javacard/`, `backend/` | đặt `JAVA_HOME` trỏ tới JDK 21 |
| Docker (Desktop trên Windows) **hoặc** PostgreSQL 16+ | database | `docker compose up -d` dùng `docker-compose.yml` ở gốc |
| Flutter SDK | `mobile/` | chỉ khi chạy app |
| .NET 8 SDK | `terminal/` | **chỉ Windows** (WinForms) – trên Linux dùng `runTerminal` thay thế |

## Thứ tự chạy

| Bước | Linux / macOS | Windows (PowerShell / cmd) |
|---|---|---|
| 0. Sinh khóa (1 lần) | `java tools/GenSecrets.java` | `java tools/GenSecrets.java` |
| 1. Database | `docker compose up -d` | `docker compose up -d` |
| 2. Card Bridge :8088 | `cd javacard && ./gradlew :applet:runBridge` | `cd javacard` → `gradlew.bat :applet:runBridge` |
| 2'. Bridge + giao diện đầu đọc | `./gradlew :applet:runTerminal` | `gradlew.bat :applet:runTerminal` |
| 3. Backend :8080 | `cd backend && ./mvnw spring-boot:run` | `cd backend` → `mvnw.cmd spring-boot:run` |
| 4. App | `cd mobile && flutter run -d chrome --dart-define-from-file=dart_defines.json` | như Linux (hoặc `-d windows`) |
| 5. Cây quẹt thẻ | dùng `runTerminal` ở bước 2' | `cd terminal` → `dotnet run --project MayQuetThe` |

- Bridge chỉ nghe localhost. Cây quẹt chạy trên **máy khác** (vd. Windows gọi sang Linux): `./gradlew :applet:runBridge -Dbridge.host=0.0.0.0` và sửa `BridgeUrl` trong `terminal/MayQuetThe/mayquet.json`.
- **Khóa bí mật không nằm trong repo.** Bước 0 sinh ngẫu nhiên vào `.env` (gốc repo) và phát cho từng phần: backend + docker + Card Bridge đọc `.env`, app đọc `mobile/dart_defines.json`, cây quẹt đọc `terminal/MayQuetThe/mayquet.json`. Cả 3 file đều trong `.gitignore`; mẫu: [`.env.example`](.env.example). Biến môi trường cùng tên ghi đè `.env` (dùng khi deploy).
- Chạy lại `java tools/GenSecrets.java` không đổi khóa đã có (chỉ ghi lại 2 file dẫn xuất). `--force` sinh khóa mới => phải xóa DB (`docker compose down -v`) và phát lại thẻ, vì dữ liệu cũ mã hóa bằng `AES_256_KEY` cũ.
- Gạch nợ tự động qua SePay: đặt API Key ở SePay (Webhook → Xác thực → API Key) và cùng giá trị vào biến môi trường `PAYMENT_SEPAY_WEBHOOK_API_KEY`. Chưa đặt thì webhook bị từ chối (401).
- Backend log `LỖI KẾT NỐI FIREBASE` là bình thường (repo không kèm `firebase-service-account.json`) – chỉ mất thông báo đẩy.
- App trên điện thoại thật: thêm `--dart-define=API_HOST=<IP LAN của máy chạy backend>` khi `flutter run`/`flutter build`. Cắm cáp USB thì dùng `adb reverse tcp:8080 tcp:8080` và `API_HOST=127.0.0.1`.
- Tài khoản chủ trọ đầu tiên: backend tự tạo khi DB chưa có chủ trọ nào, từ `LANDLORD_EMAIL` / `LANDLORD_PASSWORD` trong `.env` (bước 0 in ra màn hình). Người thuê tự đăng ký trong app ("Đăng ký ngay") hoặc do chủ trọ tạo ở tab Người dùng.

## Build CAP để nạp vào thẻ thật

```bash
cd javacard && ./gradlew :applet:buildJavaCard     # Windows: gradlew.bat :applet:buildJavaCard
# => applet/build/javacard/applet.cap   (JC 3.0.4, AID applet 01FFFF0405060708090102)
```
Riêng bước này cần **JDK 11–19** (vd. JDK 17): CAP target JavaCard 3.0.4 đòi bytecode Java 7, JDK 20+ không còn sinh được.
Các bước khác (test, bridge) vẫn chạy bằng JDK 21.

## Kiểm thử

```bash
cd javacard && ./gradlew :applet:test        # Windows: gradlew.bat :applet:test
cd backend  && ./mvnw test                   # Windows: mvnw.cmd test  (test tích hợp cần DB: bước 0 + 1)
```
Test E2E thẻ (tắt mặc định) cần DB + Card Bridge (bước 2) + backend (bước 3) đang chạy:
```bash
cd backend && ./mvnw test -Dtest=CardSystemE2ETest -De2e=true
```
Test tự tạo và tự dọn dữ liệu `[E2E-TEST]` / `*@e2e.test`. Kết quả chạy gần nhất: [`docs/RUN_TEST_REPORT.md`](docs/RUN_TEST_REPORT.md).
Test case và kết quả: [`docs/TEST_CASES.md`](docs/TEST_CASES.md), [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md).

## Lưu ý

Các khóa từng commit trong lịch sử git (trước khi chuyển sang `.env`) đã bị thay, không còn giá trị. `mobile/android/app/google-services.json` / `firebase_options.dart` là cấu hình Firebase phía client (luôn được nhúng vào app) – nên giới hạn API key theo package/SHA-1 trong Google Cloud Console.

## Nguồn gốc

Gộp từ 4 repo (giữ nguyên lịch sử commit bằng `git subtree`):
[JavaCard](https://github.com/njshikata/CV_QuachVanKhai_JavaCard) ·
[Backend](https://github.com/njshikata/QuachVanKhai_Backend_Java_SpringBoot_CV) ·
[Frontend](https://github.com/njshikata/QuachVanKhai_Fonend_Flutter_CV) ·
[Cây giả lập](https://github.com/njshikata/CV_QuachVanKhai_GiaLapCayCamThe)
