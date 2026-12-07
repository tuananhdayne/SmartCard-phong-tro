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

## Thứ tự chạy

1. PostgreSQL, tạo database `qlpt_db`
2. Bridge: `cd javacard && ./gradlew :applet:runBridge`
3. Backend: `cd backend && ./mvnw spring-boot:run`
4. App: `cd mobile && flutter run`
5. Cây quẹt (Windows): `cd terminal && dotnet run --project MayQuetThe`

## Lưu ý

Các khóa/secret trong repo (JWT, RSA, AES, HMAC trong `application.properties`, `mayquet.json`, `backend/keys/`) chỉ dùng cho demo. Triển khai thật phải sinh khóa mới và nạp qua biến môi trường.

## Nguồn gốc

Gộp từ 4 repo (giữ nguyên lịch sử commit bằng `git subtree`):
[JavaCard](https://github.com/njshikata/CV_QuachVanKhai_JavaCard) ·
[Backend](https://github.com/njshikata/QuachVanKhai_Backend_Java_SpringBoot_CV) ·
[Frontend](https://github.com/njshikata/QuachVanKhai_Fonend_Flutter_CV) ·
[Cây giả lập](https://github.com/njshikata/CV_QuachVanKhai_GiaLapCayCamThe)
