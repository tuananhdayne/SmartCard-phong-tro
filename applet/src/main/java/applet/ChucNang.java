package applet;

import javacard.framework.APDU;

/**
 * Lớp cha của mọi chức năng trên thẻ (OOP).
 * Mỗi chức năng tự nhận các lệnh INS của mình và tự kiểm tra điều kiện xác thực,
 * MainApplet chỉ việc chuyển APDU lần lượt cho từng chức năng.
 *
 *   ChucNang
 *    ├── BaoMat        : khóa RSA thẻ, public key server, nonce chống phát lại, phiên Admin
 *    ├── MaPin         : xác thực PIN (sai 5 lần khóa), đổi PIN, mở khóa/đặt lại PIN (cần chữ ký server)
 *    ├── ThongTinThue  : họ tên, ngày sinh, ngày ĐK, hạn SD, phòng, ảnh (AES khóa riêng từng thẻ)
 *    ├── RaVaoRSA      : ra vào cổng / tủ bưu kiện / mượn trả (PIN + chữ ký RSA của thẻ)
 *    └── ThanhToan     : nạp tiền / thanh toán (chữ ký server + biên lai thẻ ký)
 */
public abstract class ChucNang {

    protected final BaoMat baoMat;

    protected ChucNang(BaoMat baoMat) {
        this.baoMat = baoMat;
    }

    /** @return true nếu INS thuộc chức năng này và đã xử lý xong. */
    public abstract boolean xuLy(APDU apdu, byte ins);

    /** Hủy trạng thái tạm khi thẻ bị rút / chọn applet khác. */
    public void khiRutThe() { }
}
