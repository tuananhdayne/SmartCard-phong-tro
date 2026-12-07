# SmartCard phòng trọ

Hệ thống quản lý phòng trọ dùng **thẻ thông minh Java Card** (demo theo hướng thương mại): thẻ cư dân dùng để ra vào cổng, mở tủ bưu kiện, mượn/trả đồ dùng chung và làm ví thanh toán.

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
| 1. Database | `docker compose up -d` | `docker compose up -d` |
| 2. Card Bridge :8088 | `cd javacard && ./gradlew :applet:runBridge` | `cd javacard` → `gradlew.bat :applet:runBridge` |
| 2'. Bridge + giao diện đầu đọc | `./gradlew :applet:runTerminal` | `gradlew.bat :applet:runTerminal` |
| 3. Backend :8080 | `cd backend && ./mvnw spring-boot:run` | `cd backend` → `mvnw.cmd spring-boot:run` |
| 4. App | `cd mobile && flutter run -d chrome` (hoặc `-d linux`) | `flutter run -d chrome` (hoặc `-d windows`) |
| 5. Cây quẹt thẻ | dùng `runTerminal` ở bước 2' | `cd terminal` → `dotnet run --project MayQuetThe` |

- Bridge chỉ nghe localhost. Cây quẹt chạy trên **máy khác** (vd. Windows gọi sang Linux): `./gradlew :applet:runBridge -Dbridge.host=0.0.0.0` và sửa `BridgeUrl` trong `terminal/MayQuetThe/mayquet.json`.
- Mật khẩu Postgres khác `sagari`: đặt biến môi trường `SPRING_DATASOURCE_PASSWORD` trước khi chạy backend.
- Màn "Quẹt thẻ" (kiosk) trong app ký HMAC bằng khóa máy `KIOSK-APP-01` (khai báo trong `app.card.terminal-secrets`). Máy thật: thêm khóa mới vào đó và build app với `--dart-define=KIOSK_ID=... --dart-define=KIOSK_SECRET=...`.
- Gạch nợ tự động qua SePay: đặt API Key ở SePay (Webhook → Xác thực → API Key) và cùng giá trị vào biến môi trường `PAYMENT_SEPAY_WEBHOOK_API_KEY`. Chưa đặt thì webhook bị từ chối (401).
- Backend log `LỖI KẾT NỐI FIREBASE` là bình thường (repo không kèm `firebase-service-account.json`) – chỉ mất thông báo đẩy.
- App trên điện thoại thật: sửa `physicalDeviceIP` trong `mobile/lib/Source/api/API_total.dart` thành IP LAN của máy chạy backend.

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
cd backend  && ./mvnw test                   # Windows: mvnw.cmd test  (test E2E cần DB)
```
Test case và kết quả: [`docs/TEST_CASES.md`](docs/TEST_CASES.md), [`docs/TEST_REPORT.md`](docs/TEST_REPORT.md).

## Lưu ý

Các khóa/secret trong repo (JWT, RSA, AES, HMAC trong `application.properties`, `mayquet.json`, `backend/keys/`) chỉ dùng cho demo. Triển khai thật phải sinh khóa mới và nạp qua biến môi trường.

## Nguồn gốc

Gộp từ 4 repo (giữ nguyên lịch sử commit bằng `git subtree`):
[JavaCard](https://github.com/njshikata/CV_QuachVanKhai_JavaCard) ·
[Backend](https://github.com/njshikata/QuachVanKhai_Backend_Java_SpringBoot_CV) ·
[Frontend](https://github.com/njshikata/QuachVanKhai_Fonend_Flutter_CV) ·
[Cây giả lập](https://github.com/njshikata/CV_QuachVanKhai_GiaLapCayCamThe)
