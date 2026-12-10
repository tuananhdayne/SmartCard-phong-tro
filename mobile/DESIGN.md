# Quy ước giao diện – app Quản lý phòng trọ

File này giữ cho giao diện nhất quán khi nhiều người (hoặc AI) cùng sửa. Trước khi thêm màu, nút hay
khung thông báo mới, xem ở đây có sẵn chưa.

## Ba "khuôn mặt", ba màu chính

| Phần | Màu chính | Dùng cho |
|---|---|---|
| App chủ trọ | `Colors.blueAccent` (theme seed trong `main.dart`) | AppBar, nút chính, icon nhấn mạnh |
| App người thuê | `Colors.green` | AppBar, nút chính |
| Kiosk (trạm quẹt thẻ) | nền `#0F172A`, mặt `#1E293B` | màn hình tối cho máy đặt ở cổng |

Không đem màu của "khuôn mặt" này sang cái khác: màn thẻ phía chủ trọ dùng xanh dương, không dùng xanh lá.
Riêng hình **tấm thẻ cư dân** (`ResidentCardView`) giữ xanh lá ở mọi nơi vì nó là hình tấm thẻ thật.

## Màu theo ý nghĩa (dùng chung)

| Ý nghĩa | Màu | Ví dụ |
|---|---|---|
| Thành công / đã trả | xanh lá `green` | "Đã thanh toán đủ", toast lưu thành công |
| Cảnh báo, cần làm gì đó | cam `orange` / `deepOrange` | thẻ đang khóa, chưa đặt mã chung |
| Lỗi, hành động phá hủy | đỏ `red` | lỗi mạng, nút "Gỡ", "Thu hồi" |
| Thông tin trung tính | `blueGrey.shade50` nền, chữ `grey.shade700` | giải thích "ai làm gì" |

- Cam **không** dùng cho thông tin bình thường – người dùng sẽ tưởng có sự cố.
- Đỏ **không** dùng cho trạng thái "chưa cấu hình"; đó là cảnh báo (cam).
- Mỗi màn chỉ **một** nút đặc nổi bật (hành động chính). Các nút còn lại: viền, chữ, hoặc nền tối ở kiosk.

## Chữ

- Viết thường kiểu câu: "Chốt số & lập hóa đơn", không "Chốt Số & Ra Bill", không VIẾT HOA cả nhãn.
  Ngoại lệ: chữ "THẺ CƯ DÂN" in trên hình tấm thẻ.
- Không trộn tiếng Anh khi có từ Việt ("hóa đơn", không "bill").
- Không emoji trong tiêu đề mục; dùng `Icon` màu `blueGrey`.
- Nút nói đúng việc sẽ xảy ra: "Gỡ dịch vụ" / "Giữ lại", không "Xóa" / "Hủy" khi "Hủy" còn là tên việc bị xóa.
- Lỗi nói chuyện gì xảy ra **và** cần làm gì: "Kiểm tra máy chủ đã bật và điện thoại cùng mạng".
- Ngày hiển thị `dd/MM/yyyy`; tiền `3.945.000 đ`.
- Đoạn giải thích dài hơn 2 dòng → tách thành dòng có nhãn hoặc bỏ bớt.

## Bố cục

- Màn hẹp nhất cần chạy tốt: điện thoại 360 dp (Oppo PKB110 đã thử). Kiểm tra mọi màn mới ở đó.
- Số tiền, mã số (UID, CCCD) **không được bẻ dòng giữa số**: dùng `FittedBox(fit: BoxFit.scaleDown)` hoặc dành dòng riêng.
- Dòng danh sách có hành động phụ (sửa / xóa): gom vào menu `⋮`, đừng xếp 2–3 icon cạnh số tiền.
- Dữ liệu dạng "trường: giá trị" → bảng 2 cột (nhãn xám, giá trị đậm), không nối bằng "•".
- Thông báo (toast) dùng `TopToast` – hiện trên cả dialog.
- Chuyển động: chỉ dùng `widgets/Motion.dart` (TabFade, StepSwitcher, ResultFlash) và chỉ để cho thấy điều vừa thay đổi sau thao tác; không hiệu ứng tự chạy để trang trí.
- `ListTile` trong khung màu: bọc `Material`, không `Container(color:)` (mất hiệu ứng chạm).

## Kiểm tra trước khi bàn giao một màn

1. Chạy trên máy 360 dp, chữ hệ thống cỡ lớn: không tràn, không chữ dọc từng từ.
2. Đủ 3 trạng thái: đang tải, lỗi (có nút thử lại), rỗng (nói cần làm gì).
3. Chỉ một nút nổi bật; màu theo bảng trên.
4. Đọc to mọi chữ trên màn: có chữ nào người thuê / chủ trọ không hiểu không?
