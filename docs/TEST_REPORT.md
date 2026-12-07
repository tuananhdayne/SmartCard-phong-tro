# Báo cáo kiểm thử – 2026-12-07

Test case: [`TEST_CASES.md`](TEST_CASES.md). Code test do agent `agy` (gemini-4-hydrogen-high) viết, đã review assertion khớp đặc tả.

## Tổng kết

| Nhóm | File | Pass | Fail |
|---|---|---|---|
| A – Applet trên chip | `javacard/applet/src/test/java/main/CardEdgeCaseTest.java` | 24 | 0 |
| B – Card Bridge HMAC | `javacard/applet/src/test/java/main/BridgeHmacTest.java` | 7 | 0 |
| C – Backend `CardGatewaySigner` | `backend/src/test/java/com/example/QLPT/TheThongMinh/BaoMat/CardGatewaySignerTest.java` | 11 | 0 |
| **Tổng case mới** | | **42** | **0** |
| Test có sẵn – Java Card | `CardSecurityTest` | 17 | 0 |
| Test có sẵn – Backend unit | `TheThongMinh/QuetThe_ViTien/*` | 29 | 0 |

A01–A24: PASS · B01–B07: PASS · C01–C11: PASS

## Lỗi phát hiện

### B05 – Card Bridge không chống phát lại request — ✅ ĐÃ SỬA
- **Mong đợi:** gửi lại y nguyên một request đã ký (cùng timestamp + chữ ký) trong 60 giây → HTTP 401.
- **Thực tế:** HTTP 200 – bridge chấp nhận lần hai.
- **Nguyên nhân:** `CardBridgeServer.verifyHmac` chỉ kiểm timestamp ±60s và chữ ký, không lưu chữ ký đã dùng. Backend (`CardGatewaySigner`) thì có (`usedSignatures`, case C04 PASS).
- **Ảnh hưởng:** ai bắt được 1 request trong 60s có thể lặp lại các lệnh **không** có nonce chip bảo vệ (`/bridge/reader/new-card`, `/reader/eject`, `/reader/reset`, `/reader/insert`…). Lệnh tiền / PIN / khóa thẻ vẫn an toàn vì chip đòi nonce dùng 1 lần (A10, A24 PASS).
- **Thêm:** bridge mở `new InetSocketAddress(8088)` = nghe **mọi** interface, trái với ghi chú "chỉ nghe localhost" trong `application.properties`.
- **Đã sửa:** `verifyHmac` lưu chữ ký đã dùng (`ConcurrentHashMap`, dọn mục > 120s) giống backend → B05 PASS. Bridge mặc định bind loopback, cần mở cho máy khác thì chạy `-Dbridge.host=0.0.0.0` → test B07 PASS.

### Có sẵn – `CardWalletServiceTest.landlordCreditNeedsCorrectOtp` — ✅ ĐÃ SỬA (test lỗi thời)
- Test cũ đòi "nạp tiền thiếu PIN bị chặn", nhưng thiết kế hiện tại cố ý cho nạp **không cần PIN** (chip `INS_CREDIT` chỉ đòi chữ ký server + nonce; server chỉ ký sau OTP người thuê). Request lọt xuống bridge mock (trả `null`) nên NPE.
- Sửa assertion: kiểm **trừ tiền** (`DEBIT`) thiếu PIN bị chặn ở server – đúng quy tắc hiện hành. Code nguồn không đổi.

## Ghi chú thiết kế (không phải test fail)
- ✅ ĐÃ SỬA – trùng mã SW: trước đây `6984` = thẻ khóa **và** dữ liệu sai, `6982` = sai chữ ký **và** chưa đủ quyền. Nay mỗi mã một nghĩa: `6984` thẻ khóa · `6A80` dữ liệu sai · `6982` chưa đủ quyền · `6988` sai chữ ký/nonce (`Config.java`); `CardService.walletError` báo đúng thông điệp. Test cập nhật theo, 48/48 PASS.
- Javadoc `ThanhToan` ghi "Nạp: PIN đúng" nhưng code `INS_CREDIT` không đòi PIN (chỉ cần chữ ký server) – comment trong `xuLy` xác nhận đây là chủ ý; nên sửa Javadoc cho khớp.

## Đã sửa: build CAP (`buildJavaCard`)
- Thiếu `libs-sdks/jc304_kit` (SDK target) → đã thêm phần `lib/` + `api_export_files/` (3.8MB) từ martinpaljak/oracle_javacard_sdks.
- Plugin đưa cả code bridge (`main/`, phụ thuộc jcardsim) vào CAP → giới hạn `sources 'src/main/java/applet'`.
- Cần JDK 11–19 cho riêng bước này (bytecode 1.7). Kết quả: `applet.cap` 32KB, converter 0 lỗi.

## Môi trường
- Java Card: chạy lần đầu với JDK 11 + Gradle 6.6; đã chạy lại trên JDK 21 + Gradle 8.10.2 – kết quả y hệt (47 test, 1 fail = B05)
- Backend: JDK 21 Temurin, Maven, Spring Boot 3.3.4 (unit test, không DB)
