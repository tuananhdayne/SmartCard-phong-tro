# TheThongMinh – toàn bộ phần THẺ THÔNG MINH của backend

Mọi code server liên quan đến thẻ nằm trong thư mục này. Tài liệu trình bày đầy đủ (bảng tấn công → cách chống → link tới dòng code):
[`BAO_MAT_SMARTCARD/README.md`](../../../../../../../../BAO_MAT_SMARTCARD/README.md)

```
TheThongMinh/
├── BaoMat/            LÕI BẢO MẬT
│   ├── CardCrypto            ký lệnh gửi chip (SHA256withRSA), kiểm chữ ký thẻ + biên lai chip ký
│   ├── CardKeyStore          cặp khóa RSA server RIÊNG từng thẻ (private key mã hóa AES-256-GCM trong DB)
│   ├── CardSecureChannel     quy trình 1 lệnh: xin nonce chip → ký → gửi; cá nhân hóa thẻ trắng; xếp hàng thao tác chip
│   ├── CardGatewaySigner     HMAC-SHA256 server ↔ bridge (timestamp ±60s, chống phát lại)
│   └── CardGatewayAuthFilter chặn request vào /api/card-gateway/** không có HMAC đúng
├── KetNoiThe/         CardBridgeClient – gọi xuống đầu đọc thẻ (bridge :8088)
├── ChuTro/            Chủ trọ: cấp thẻ, sửa thông tin/ảnh, đọc chip, khóa/mở PIN, thu hồi  (SmartCardService)
├── NguoiThue/         Người thuê: xem thẻ, đổi PIN, xem OTP, lịch sử giao dịch            (MyCardService)
├── QuetThe_ViTien/    Quẹt thẻ ra vào / tủ bưu kiện / mượn-trả                             (CardGatewayService)
│                      Nạp tiền / thanh toán                                               (CardWalletService)
│                      Mã OTP gửi điện thoại người thuê                                     (CardOtpService)
└── Kiosk/             Trạm đầu đọc đặt ở cổng (đọc chip, mở tủ, thanh toán bằng PIN + OTP)
```

Bảng dữ liệu (`SmartCard`, `SmartCardKey`, `CardTransaction`, `CardAccessLog`) vẫn nằm ở chỗ chung `Enity/` và `Repository/`.

Test: `src/test/java/com/example/QLPT/TheThongMinh/` (unit test ví/OTP/quẹt + `CardSystemE2ETest` toàn hệ thống).
