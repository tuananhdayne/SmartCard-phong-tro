package com.example.QLPT.security_ATBM.ChuKySo;

/**
 * Entity có CHỮ KÝ SỐ (RSA-2048 / SHA-256) trên các trường quan trọng – chống sửa thẳng trong database.
 * Gắn kèm @EntityListeners(KyDuLieuListener.class): lưu => tự ký, đọc => tự kiểm.
 */
public interface CoChuKy {

    /** Nội dung được ký: các trường quan trọng (giá trị THẬT, sau giải mã), ghép bằng KyDuLieu.noi(...). */
    String noiDungKy();

    String getChuKy();

    void setChuKy(String chuKy);

    /** true = đọc lên thấy chữ ký sai (dữ liệu bị sửa ngoài server). */
    boolean isBiSua();

    void setBiSua(boolean biSua);

    /** true = bị sửa thì CHẶN luôn (ném lỗi khi đọc); false = chỉ đánh dấu, nơi dùng tự chặn (VD đăng nhập). */
    default boolean chanKhiBiSua() {
        return false;
    }
}
