# Báo cáo chạy thử, kiểm thử và review toàn hệ thống (09–10/12/2026)

Môi trường: Ubuntu, JDK 21, Postgres 17 (docker), Card Bridge jCardSim, backend Spring Boot (devtools),
Flutter 3.50.2 / Dart 3.14.2, app chạy trên **Samsung Galaxy Tab S9 (Android 16, 1600×2560)** qua
`adb reverse tcp:8080 tcp:8080` và `--dart-define=API_HOST=127.0.0.1`. Khóa lấy từ `.env`
(sinh bằng `java tools/GenSecrets.java`).

Mỗi lỗi được sửa trong **một commit riêng**, kèm test hoặc thử trên máy. Mã commit ghi ở cột cuối.

## 1. Kết quả kiểm thử tự động (lần chạy cuối)

| Bộ test | Kết quả |
|---|---|
| Backend `./mvnw test` (unit + 18 test tích hợp trên Postgres thật) | ✅ **110/110** (1 bỏ qua = E2E, tắt mặc định) |
| Java Card `./gradlew test` | ✅ **55/55** |
| Flutter `flutter analyze` | ✅ 0 lỗi (còn ~150 info/warning có sẵn: `withOpacity` deprecated, tên file…) |
| Flutter `flutter build apk --debug` | ✅ build được |
| E2E thẻ `-De2e=true` (cần DB + bridge + backend) | ⚠️ 203 bước PASS, 14 bước FAIL – xem mục 4 |

Trước đợt này, **18 test tích hợp `QlptApplicationTests` không chạy được** (đọc thô `${DB_PASSWORD}` từ
`application.properties` sau khi chuyển secret sang `.env`); số "73/73" trước đây không gồm chúng. Đã sửa (`7213daa`).

## 2. Thử trên tablet (UI + luồng)

| Luồng | Kết quả |
|---|---|
| Đăng nhập chủ trọ (tài khoản tự tạo từ `.env`) | ✅ |
| Thêm khu trọ: để trống / ngày chốt > 31 bị chặn; tỉnh → quận → phường tải từ API ngoài | ✅ (thấy lỗi địa chỉ thiếu dấu cách → sửa `ce09a11`) |
| Thêm phòng: giá > 1 tỷ bị chặn bằng câu tiếng Việt | ✅ (trước hiện tên field kỹ thuật → sửa `5254334`) |
| Chi tiết phòng (bottom sheet), Sửa phòng | ✅ |
| **Đăng ký người thuê** ("Đăng ký ngay") | ❌ nút chỉ là `TODO` → **viết màn đăng ký** `e8cf38e`; đã thử: để trống báo lỗi từng ô, chọn ảnh từ thư viện, ngày sinh, quê quán, đăng ký thành công, quay về đăng nhập với email điền sẵn |
| Đăng ký email có chữ hoa (`An.Nguyen@Gmail.com`) rồi đăng nhập | ❌→✅ trước bị khóa vĩnh viễn (sai chữ ký số) → sửa `6caae88`, đã thử lại trên máy: đăng nhập được |
| Người thuê: Phòng của tôi / Thẻ của tôi / Cá nhân | ✅ hiển thị đúng khi chưa có hợp đồng / chưa có thẻ |
| Chủ trọ: THÊM NGƯỜI vào phòng 101 | ✅ sau sửa `a6ea64d` (vòng chờ tắt đúng; tiền cọc âm bị chặn, dialog giữ dữ liệu) |
| Chủ trọ: XÓA PHÒNG | ❌→✅ trước gọi sai endpoint (405) → sửa `45b6248`, đã thử tạo P.102 rồi xóa |
| Cài đặt → Đăng xuất | ✅ |

**Chưa thử trên máy** (tablet tự khóa màn hình bằng mã PIN lúc ~01:00, không mở được từ xa): tab Dịch vụ
(chốt số, lập hóa đơn), tab Thẻ (cấp thẻ cần đầu đọc), kiosk, thanh toán QR, "Hiệu năng & Demo".
Các bản sửa UI sau thời điểm đó chỉ được kiểm bằng `flutter analyze` + build APK – **nên thử lại**:
`36bdc4e`, `078f83e`, `48ab539`, `e602816`, `b698eaf`, `6d04c99`, `9f3dfe6`, `384609b`, `d8b15c9`, `52d9d6f`.

Cài đặt tablet: `stay_on_while_plugged_in` đã trả về giá trị gốc **7**.

## 3. Lỗi tìm được và đã sửa

### Backend (review code + test)

| Mức | Lỗi | Commit |
|---|---|---|
| Cao | Email có chữ hoa: cột lưu chữ thường nhưng chữ ký số ký nguyên văn → tài khoản bị khóa ngay sau đăng ký | `6caae88` |
| Cao | Một OTP ví ký lại payload cho mỗi nonce chip mới, không giới hạn → 1 OTP nạp được N lần | `4b50b4c` |
| Cao | Đồng bộ trả offline gạch nợ **bất kỳ** hóa đơn theo `invoiceId` máy quẹt gửi | `e9d901a` |
| Cao | Gán khách đang có hợp đồng ACTIVE ở phòng khác → 2 hợp đồng ACTIVE | `689bf3e` |
| Cao | Chủ trọ cũ vẫn sửa được thông tin (ghi lên thẻ) của khách nay thuê nơi khác | `2eb5f55` |
| Cao | Dịch vụ do chủ trọ A thêm vào danh mục tự gắn vào phòng chủ trọ B (bị tính tiền) | `8703c44` |
| TB | Trạng thái BLOCKED/INACTIVE không có tác dụng (vẫn đăng nhập, token cũ vẫn dùng) | `1f40adc` |
| TB | Chuyển khoản thiếu bị bỏ qua (không lưu Payment, không PARTIALLY_PAID) | `bba51af` |
| TB | Webhook SePay gửi lại bị cộng tiền 2 lần (sau khi có cộng dồn) | `f6e60f3` |
| TB | Hóa đơn "của thẻ" lấy theo phòng, thẻ cũ của người đã trả phòng thấy/trả nợ của người mới | `57c7566` |
| TB | Hủy dịch vụ phòng → lần mở sau bị thêm lại | `8703c44` |
| TB | `RuntimeException` nghiệp vụ không được bắt → 500 | `95edada` |
| Thấp | 1 bản ghi lỗi rollback cả lô đồng bộ offline | `df56fbb` |
| Thấp | Xóa dữ liệu demo lỗi khóa ngoại (đồ dùng chung, tủ đồ) | `638f61a` |
| Thấp | Sắp xếp kỳ "MM-yyyy" theo chuỗi (12-2025 xếp trên 01-2026) | `e5dc2ee` |
| Thấp | API Property sửa số phòng không kiểm trùng | `c59b126` |
| Thấp | API lịch sử khách trả 400 body rỗng | `00f9b5f` |
| Thấp | Đăng nhập thất bại không log lý do (R5) | `2336016` |
| Thấp | Thông báo validate lộ tên field kỹ thuật | `5254334` |
| — | Cài mới không có tài khoản chủ trọ nào để đăng nhập → tự tạo từ `.env` | `fd0c0e9` |

### App Flutter

| Mức | Lỗi | Commit |
|---|---|---|
| Cao | Build Linux/macOS lỗi: import sai chữ hoa `User/Pay` | `10ca34f` |
| Cao | Không có màn đăng ký người thuê | `e8cf38e` |
| Cao | XÓA PHÒNG gọi endpoint không tồn tại (405) | `45b6248` |
| Cao | THÊM NGƯỜI: context của bottom sheet đã unmount → vòng chờ quay mãi | `a6ea64d` |
| Cao | Tab Dịch vụ: thông báo lỗi nằm dưới bottom sheet, không thấy; lưu hóa đơn không có vòng chờ (gửi 2 lần) | `d8b15c9` |
| TB | Kiosk nuốt mọi lỗi poll (server tắt, sai HMAC) – đứng chờ im lặng | `36bdc4e` |
| TB | Màn lỗi tab Nhà trọ/Dịch vụ không có "Thử lại", kẹt tới khi đăng xuất | `078f83e` |
| TB | API tỉnh/thành lỗi → không tạo được khu trọ; race khi đổi tỉnh nhanh | `48ab539` |
| TB | Đăng xuất không gỡ FCM token (máy dùng chung nhận OTP người khác); `getToken` không timeout | `52d9d6f` |
| TB | Lỗi VietQR vỡ dấu tiếng Việt, bị bọc nhầm "Không thể kết nối máy chủ" | `b698eaf` |
| TB | Người thuê không đăng xuất được khi tải hồ sơ lỗi | `6d04c99` |
| TB | `setState` sau `await` không kiểm `mounted` | `e602816` |
| Thấp | Đăng nhập ADMIN báo "thành công" rồi đứng yên | `9f3dfe6` |
| Thấp | Sửa phòng: parse giá sau khi đóng dialog (mất dữ liệu) | `384609b` |
| Thấp | Địa chỉ thiếu dấu cách | `ce09a11` |
| — | Android: Flutter 3.50 cần Gradle ≥ 9.3 → nâng Gradle 9.6 + AGP 9.2.1 | `2c690eb` |

### Test

| Việc | Commit |
|---|---|
| 18 test tích hợp chạy lại được (giải `${DB_PASSWORD}` từ `.env`), cập nhật theo quy tắc mới (quê quán bắt buộc, ảnh thật, API key webhook, PARTIALLY_PAID) | `7213daa` |
| E2E thẻ: secret từ `.env`, mã hóa email + **ký số** tài khoản seed (R2–R4), dọn đủ bảng con | `e00de17` |
| README: lệnh chạy E2E, `API_HOST`, tài khoản chủ trọ mặc định (R6) | (commit README) |

## 4. Còn lại – chưa sửa (cần quyết định thiết kế)

| # | Mức | Mô tả | Gợi ý |
|---|---|---|---|
| D1 | Cao | **Mã cửa offline là 1 dòng chung toàn hệ thống** (`DoorCodeService`, `ID = 1`): chủ trọ nào cũng xem/đổi được mã cửa của mọi khu | Mã theo khu trọ; máy quẹt phải biết mình thuộc khu nào (sửa cả `javacard` terminal) |
| D2 | TB | Danh mục dịch vụ vẫn **dùng chung** giữa các chủ trọ (thấy dịch vụ người khác tạo). Phần gây tính tiền sai đã sửa ở `8703c44` | Thêm `landlord_id` cho `services` |
| D3 | TB | Race: gán khách đồng thời / chốt hóa đơn đồng thời có thể tạo bản ghi trùng (không có unique `(room_id, status=ACTIVE)`, `(contract_id, billing_cycle)`, không `@Version`) | Thêm ràng buộc unique/partial index – cần dọn dữ liệu trùng (nếu có) trước |
| D4 | TB | Cấp lại thẻ cũ dùng lại cùng `SmartCard.id` → lịch sử quẹt/giao dịch của chủ cũ hiện cho chủ mới | Tạo dòng thẻ mới khi cấp cho người khác |
| D5 | Thấp | Chi tiết hóa đơn người thuê tính lại theo **giá hiện tại** → không khớp tổng sau khi đổi giá | Lưu đơn giá vào `invoice_details` lúc chốt |
| D6 | Thấp | 2/3 lớp xác minh "quên PIN" (CCCD, ngày sinh) là dữ liệu tài khoản tự sửa được | Khóa 2 trường này sau khi cấp thẻ, hoặc dùng OTP |
| D7 | Thấp | Trả phòng không tự thu hồi thẻ (đã chặn thẻ cũ dùng hóa đơn người mới ở `57c7566`; cổng vẫn từ chối thẻ không còn hợp đồng) | Thu hồi thẻ khi trả phòng |
| D8 | — | E2E thẻ: **14 bước còn kỳ vọng theo thiết kế cũ**, trái với thay đổi có chủ đích sau này: nạp tiền chỉ cần OTP (không cần PIN); máy quẹt không nạp tiền (chỉ chủ trọ); chủ trọ khóa thẻ không cần PIN người thuê; `ITEM_BORROW/RETURN` không còn là chức năng máy quẹt; ảnh bản đầy đủ… | Cập nhật kịch bản E2E theo thiết kế hiện tại |
| ~~D9~~ | Thấp | ~~Thông báo nhỏ trong dialog "Thêm khách" hiện dưới lớp nền mờ~~ | ✅ `8f20674` (TopToast dùng chung, hiện trên dialog) |
| D10 | TB | Kiosk Flutter vẫn có nút **Mượn / Trả Vật Dụng**: gõ tên tự do → chỉ ghi `card_access_logs` (ITEM_BORROW, note = chữ gõ), **không tạo `item_loans`**, không kiểm tra đồ có tồn tại / còn không. Màn chủ trọ lại ghi "người thuê chọn đồ trong danh sách" | Bỏ 2 nút khỏi kiosk (đúng D8) hoặc cho chọn từ danh sách `shared_items` và gọi luồng mượn thật |

## 5. Lỗi ghi nhận ở lần chạy trước (09/12)

| # | Mô tả | Trạng thái |
|---|---|---|
| R1 | `docker-compose.yml`: dấu `:` trong thông báo lỗi làm YAML hỏng | ✅ `42e8a42` |
| R2 | E2E seed ghi cột không còn tồn tại | ✅ |
| R3 | E2E seed email thô, server lưu email mã hóa | ✅ |
| R4 | E2E chèn tài khoản bằng SQL không có chữ ký số → bị khóa | ✅ `e00de17` (test ký bằng khóa ký dữ liệu của server) |
| R5 | `LoginController` nuốt exception, không log | ✅ `2336016` |
| R6 | README chưa có lệnh E2E | ✅ |

## 6. Thử trên điện thoại Oppo PKB110 (10/12, màn 1256×2760, hẹp hơn tablet)

Cách thử: `flutter run` qua USB (`adb reverse tcp:8080`), backend + Card Bridge chạy trên máy tính; lượt quẹt ở kiosk
được mô phỏng bằng script ký HMAC giống nút "QUÉT THẺ" của phần mềm đầu đọc (`POST /api/card-gateway/tap`).

**Đã chạy đúng:** đăng nhập chủ trọ / người thuê; chốt số điện nước kèm ảnh, lịch sử hóa đơn; **Thu Tiền Mặt**;
sửa khách, lịch sử khách; cấp thẻ mới qua bridge; **khóa / mở khóa thẻ**; tạo và xóa dữ liệu demo (khu thật giữ nguyên);
người thuê xem hóa đơn, mở QR VietQR (không trả thật), Thẻ của tôi; kiosk: sai PIN báo còn 4 lần, đúng PIN hiện dữ liệu
giải mã từ chip, **Vào Cổng** → "Mời vào"; kiosk báo lỗi dễ hiểu khi tắt backend.

**Lỗi tìm được và đã sửa (nhánh `fix/thu-tren-oppo`):**

| Commit | Lỗi |
|---|---|
| `61ea6d2` | Đăng nhập lại báo "Không thể kết nối máy chủ: Format…sai khóa" (cache mã hóa bằng khóa phiên cũ) |
| `0be8414`, `742af63` | Ảnh công tơ PNG/JPEG thật bị từ chối vì app gửi `application/octet-stream` |
| `e6976f5` | Dialog chốt số đóng trước khi gửi → lỗi server làm mất số đã nhập và ảnh |
| `8f20674` | Thông báo lỗi bị che sau dialog (D9) |
| `25465db`, `23df364` | Chi tiết chi phí (chủ trọ và người thuê) không cộng ra đúng tổng – thiếu dòng tiền phòng |
| `fcb863c`, `c4b50c4`, `4342c95`, `9beb2f2` | Tràn chữ / bẻ dòng giữa số trên màn hẹp (tổng tháng, mã chung, cấp thẻ, UID thẻ) |
| `6a63281`, `116b637` | Lỗi debug: trùng heroTag, ListTile ink splash |
| `248fae8` | Kiosk hiện lỗi thô "ClientConnection closed before full header" |
| `75dd9c4` | Kiosk: dữ liệu chip là chuỗi nối bằng "•" không nhãn → bảng nhãn – giá trị (góp ý của người dùng) |
| `2787659` | Thu tiền mặt không ghi `paid_amount` (khác luồng chuyển khoản / ví thẻ) |

**Chưa thử:** thanh toán thật (VietQR / ví thẻ ở kiosk), tủ bưu kiện, thu hồi thẻ (không đảo ngược được),
đầu đọc thẻ thật. Mượn đồ ở kiosk: xem D10.

Kiểm thử tự động sau các sửa: backend 112 test, 0 lỗi (1 E2E bỏ qua mặc định).
