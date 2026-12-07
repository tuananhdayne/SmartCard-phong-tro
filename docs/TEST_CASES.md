# Test case bổ sung – SmartCard phòng trọ

Bổ sung cho test có sẵn (`javacard/.../CardSecurityTest.java` – 17 test, backend `TheThongMinh/**` – 29 test).
Mục tiêu: phủ các nhánh lỗi / biên chưa được test. **Kết quả mong đợi là theo thiết kế bảo mật**, không phải theo code hiện tại:
nếu code làm khác thì test phải FAIL và ghi lại, KHÔNG sửa test cho khớp code, KHÔNG sửa code nguồn.

Ký hiệu SW (xem `applet/Config.java`): `9000` OK · `63Cx` sai PIN còn x lần · `6700` sai độ dài · `6982` chưa đủ quyền (phiên Admin / ủy quyền PIN) · `6988` sai chữ ký / nonce ·
`6983` PIN bị khóa · `6984` thẻ bị khóa · `6A80` dữ liệu nhập sai · `6985` không thỏa điều kiện · `6986` chưa nhập PIN ·
`6A81` sai trạng thái vòng đời · `6A84` vượt dung lượng · `6A88` chưa xin nonce · `6D00` INS không hỗ trợ · `6E00` CLA không hỗ trợ.

PIN vận chuyển mặc định: `2703`. `MAX_BALANCE = 30000`. Lệnh có chữ ký server = `payload || SHA256withRSA(nonce || INS || payload)`.

---

## A. Applet trên chip (jCardSim) – file mới `javacard/applet/src/test/java/main/CardEdgeCaseTest.java`

| ID | Tiền điều kiện | Bước | Mong đợi |
|---|---|---|---|
| A01 | Thẻ trắng | Gửi APDU CLA=`0x80`, INS=`GET_STATUS` | SW `6E00` |
| A02 | Thẻ trắng | Gửi INS=`0x99` (không tồn tại) | SW `6D00` |
| A03 | Thẻ trắng | `GET_STATUS` không nhập PIN | `9000`, 4 byte: state=`BLANK`, tries=5, txCounter=0 |
| A04 | Đã cá nhân hóa | `VERIFY_PIN` với PIN 3 chữ số `"123"` | SW `6700`; sau đó `GET_TRIES` vẫn = 5 (sai độ dài **không** trừ lượt) |
| A05 | Đã cá nhân hóa | `VERIFY_PIN` với PIN 9 chữ số | SW `6700`, lượt thử vẫn = 5 |
| A06 | Đã cá nhân hóa | Sai PIN 2 lần → đúng PIN → `GET_TRIES` | Lượt thử trở về 5 (PIN đúng reset bộ đếm) |
| A07 | PIN đã xác thực | `CHANGE_PIN` với `"123"` và với `"123456789"` | Cả hai SW `6700`; PIN cũ `2703` vẫn dùng được |
| A08 | PIN đã xác thực | Chọn lại applet (deselect → select) rồi `GET_BALANCE` | SW `6986` (rút thẻ xóa trạng thái PIN) |
| A09 | Đã cá nhân hóa, PIN đã xác thực | `GET_INFO` / `GET_BALANCE` / `GET_OFFLINE` **không** nhập PIN (thẻ mới) | Đều SW `6986` |
| A10 | Đã cá nhân hóa | `CREDIT` 1000 hợp lệ, rồi gửi **lại y nguyên** APDU đó (cùng nonce + chữ ký) | Lần 1 `9000`; lần 2 SW `6A88` hoặc `6988`; số dư vẫn 1000 (chống phát lại) |
| A11 | Đã cá nhân hóa | `CREDIT` amount = 0; amount = -1 (`0xFFFF`); amount = 30001 | Đều SW `6A80`, số dư không đổi |
| A12 | Số dư 29000 | `CREDIT` 1001 (vượt MAX) | SW `6A84`, số dư vẫn 29000, txCounter không tăng |
| A13 | Số dư 29000 | `CREDIT` 1000 (chạm đúng MAX) | `9000`, số dư = 30000 |
| A14 | Số dư 500, PIN đã xác thực | `PAY_OFFLINE` 600 có chữ ký hợp lệ | SW `6985`, số dư vẫn 500 |
| A15 | Số dư 1000, PIN đã xác thực | `PAY_OFFLINE` 200 thành công, rồi `PAY_OFFLINE` 100 tiếp (không nhập PIN lại) | Lần 1 `9000`; lần 2 SW `6986` (mỗi PIN chỉ dùng 1 giao dịch) |
| A16 | Đã cá nhân hóa | `CREDIT` có chữ ký với payload 3 byte | SW `6700` |
| A17 | Đã cá nhân hóa | Sau mỗi `CREDIT` / `PAY_OFFLINE` thành công, đọc txCounter qua `GET_STATUS` | txCounter tăng đúng 1 mỗi giao dịch, khớp txCounter trong biên lai |
| A18 | Đã cá nhân hóa | `CREDIT` 1000; kiểm chữ ký biên lai bằng `cardPub`: SHA256withRSA(`nonce \|\| INS \|\| amount \|\| balance \|\| txCounter`) | Chữ ký hợp lệ; sửa 1 byte balance → chữ ký sai |
| A19 | Thẻ bị khóa bằng `LOCK_CARD` có chữ ký | `VERIFY_PIN` đúng PIN | SW `6984`; `GET_TRIES` vẫn = 5 (thẻ khóa không trừ lượt) |
| A20 | Thẻ bị khóa | `UNBLOCK_PIN` có chữ ký server → `VERIFY_PIN` | `9000`, `GET_STATUS` state=`PERSONALIZED` |
| A21 | Cờ offline **không** có bit `PAY_PIN` (0x08), số dư 1000, PIN đã xác thực | `PAY_PIN` 100 | SW `6982`, số dư không đổi |
| A22 | Cờ offline có bit `PAY_PIN`, số dư 1000, PIN đã xác thực | `PAY_PIN` 100; kiểm chữ ký biên lai (`INS_PAY_PIN \|\| amount \|\| balance \|\| txCounter`, ký kèm nonce offline 16B trong response) | `9000`, số dư 900, chữ ký thẻ hợp lệ |
| A23 | Đã cá nhân hóa | `SET_OFFLINE` có chữ ký với payload 129 byte (> `OFFLINE_MAX`) | Bị từ chối (SW khác `9000`), vùng offline cũ giữ nguyên |
| A24 | Đã cá nhân hóa | Xin nonce, xin nonce **lần nữa**, rồi gửi lệnh ký bằng nonce **cũ** | SW `6988` (chỉ nonce mới nhất có hiệu lực) |
| A25 | Đã cá nhân hóa | `VERIFY_PIN` với `"12ab"` | SW `6A80`, lượt thử vẫn 5, PIN đúng vẫn dùng được |

## B. Card Bridge HMAC – file mới `javacard/applet/src/test/java/main/BridgeHmacTest.java`

Khởi động `CardBridgeServer.start(new CardService())` trên cổng 8088 (hoặc gọi qua reflection `verifyHmac`), gửi HTTP bằng `java.net.HttpURLConnection`.
Ký bằng `CardService.sign(CardService.GATEWAY_SECRET, ts, method, path, body)`, header `X-Gateway-Timestamp`, `X-Gateway-Signature`.

| ID | Bước | Mong đợi |
|---|---|---|
| B01 | `POST /bridge/status` không có header chữ ký | HTTP 401 |
| B02 | Header đúng nhưng timestamp lệch 61 giây | HTTP 401 |
| B03 | Chữ ký đúng cho body A nhưng gửi body B | HTTP 401 |
| B04 | Request hợp lệ | HTTP 200 |
| B05 | Gửi **lại y nguyên** request B04 (cùng ts + chữ ký) trong vòng 60 giây | HTTP 401 (chống phát lại) |
| B06 | Ký bằng `KIOSK_SECRET`, gọi path ngoài danh sách cây quẹt, vd `/bridge/card/credit` | HTTP 403 |
| B07 | Không đặt `-Dbridge.host`, lấy địa chỉ bind của bridge | Là địa chỉ loopback (chỉ nghe localhost) |
| B08 | `/bridge/card/pin/verify` với PIN `"12ab"` (ký đúng) | HTTP 400, không gửi xuống chip (không mất lượt thử) |
| B09 | PIN `"123"`, `"123456789"`, thiếu PIN | HTTP 400 |
| B10 | `/bridge/card/pin/admin` với `action` = `"FOO"` | HTTP 400 (trước đây tự hiểu là UNBLOCK) |
| B11 | `CardService.hexToBytes("abc")`, `("zz")` | `IllegalArgumentException`; `"0aFF"` → 2 byte |
| B12 | Body > 64KB | HTTP 413 |
| B13 | `/bridge/card/pay-pin` amount `0`, `30001`, `"abc"` | HTTP 400 (trước đây `"abc"` → 500) |

## C. Backend `CardGatewaySigner` – file mới `backend/src/test/java/com/example/QLPT/TheThongMinh/BaoMat/CardGatewaySignerTest.java`

Unit test thuần (không Spring, không DB): `new CardGatewaySigner("<secret ≥24 ký tự>", "MAY-01=<secret khác ≥24 ký tự>")`.

| ID | Bước | Mong đợi |
|---|---|---|
| C01 | Khởi tạo với secret 23 ký tự | `IllegalStateException` |
| C02 | Khóa cây trùng khóa gateway | `IllegalStateException` |
| C03 | `sign` rồi `verify` cùng tham số | trả `null` (hợp lệ) |
| C04 | `verify` lại đúng chữ ký C03 lần 2 | trả lý do chứa "phát lại" |
| C05 | Timestamp lệch +61s và −61s | trả lý do "quá hạn" |
| C06 | Timestamp không phải số (`"abc"`) | trả lý do "Timestamp không hợp lệ" |
| C07 | Đổi method `POST`→`GET`, đổi path, đổi 1 byte body | Mỗi trường hợp trả "Sai chữ ký HMAC" |
| C08 | `method` viết thường `"post"` khi ký và `"POST"` khi verify | hợp lệ (canonical upper-case) |
| C09 | `verifyTerminal("MAY-99", ...)` | "Cây quẹt chưa được đăng ký" |
| C10 | Chữ ký tạo bằng secret gateway nhưng verify bằng `verifyTerminal("MAY-01", ...)` | "Sai chữ ký HMAC" (khóa cây tách biệt khóa gateway) |
| C11 | Body `null` và body rỗng `new byte[0]` | ký/verify chéo nhau vẫn hợp lệ (cùng hash rỗng) |

---

## Cách chạy

```bash
# Java Card (Gradle 8.10, JDK 21) – Windows: gradlew.bat :applet:test
cd javacard && ./gradlew :applet:test

# Backend (JDK 21, không cần DB) – Windows: mvnw.cmd test ...
cd backend && ./mvnw test -Dtest='CardGatewaySignerTest' -Dsurefire.failIfNoSpecifiedTests=false
```

Đã biết trước khi viết case: backend `CardWalletServiceTest.landlordCreditNeedsCorrectOtp` FAIL sẵn từ repo gốc (NPE thay vì `IllegalArgumentException`).
