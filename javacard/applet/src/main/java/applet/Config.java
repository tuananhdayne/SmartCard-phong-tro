package applet;

/**
 * Hằng số dùng chung của applet. KHÔNG còn khóa bí mật cố định nào ở đây:
 *  - Khóa RSA của thẻ  : sinh ngẫu nhiên trên chip lúc cài applet (private key không bao giờ rời chip).
 *  - Khóa AES dữ liệu  : sinh ngẫu nhiên trên chip, mỗi thẻ 1 khóa riêng.
 *  - Public key server : mỗi thẻ 1 khóa riêng, server nạp vào lúc cấp thẻ (INS_SET_SERVER_KEY).
 */
public final class Config {
    private Config() { }

    // --- KÊNH BẢO MẬT (BaoMat) ---
    public static final byte INS_ADMIN_AUTH     = (byte) 0x10; // Mở phiên Admin (lệnh có chữ ký server)
    public static final byte INS_SET_SERVER_KEY = (byte) 0x60; // Nạp public key server – chỉ 1 lần khi thẻ còn trắng
    public static final byte INS_GET_STATUS     = (byte) 0x61; // Trạng thái thẻ (không cần PIN)
    public static final byte INS_GET_CHALLENGE  = (byte) 0x84; // Nonce 16B dùng 1 lần cho lệnh có chữ ký server

    // --- PIN ---
    public static final byte INS_VERIFY_PIN   = (byte) 0x20;
    public static final byte INS_CHANGE_PIN   = (byte) 0x24; // Cần PIN đã xác thực
    public static final byte INS_UNBLOCK_PIN  = (byte) 0x26; // Cần chữ ký server
    public static final byte INS_GET_TRIES    = (byte) 0x28;
    public static final byte INS_RESET_PIN    = (byte) 0x2A; // Cần chữ ký server
    public static final byte INS_LOCK_CARD    = (byte) 0x2C; // KHÓA THẺ ngay trong chip – cần chữ ký server

    // --- THÔNG TIN & ẢNH (AES-128, khóa riêng từng thẻ) ---
    public static final byte INS_UPDATE_INFO  = (byte) 0x50; // Cần phiên Admin
    public static final byte INS_GET_INFO     = (byte) 0x51; // Cần PIN
    public static final byte INS_UPDATE_IMG   = (byte) 0x52; // Cần phiên Admin
    public static final byte INS_GET_IMG      = (byte) 0x53; // Cần PIN

    // --- RA VÀO / TỦ ĐỒ / MƯỢN TRẢ (RSA) ---
    public static final byte INS_AUTH_DOOR    = (byte) 0x80; // Ký challenge – cần PIN, mỗi lần PIN chỉ ký 1 lần
    public static final byte INS_GET_PUB_MOD  = (byte) 0x81;
    public static final byte INS_GET_PUB_EXP  = (byte) 0x82;

    // --- VÍ (lệnh có chữ ký server + biên lai do thẻ ký) ---
    public static final byte INS_CREDIT       = (byte) 0x30; // Nạp: chữ ký server
    public static final byte INS_PAY_OFFLINE  = (byte) 0x32; // Trừ: PIN + chữ ký server
    public static final byte INS_GET_BALANCE  = (byte) 0x34; // Cần PIN
    /** Trả bằng PIN KHÔNG cần server (máy quẹt mất kết nối): chỉ khi server đã bật cờ "không OTP" trong vùng offline. */
    public static final byte INS_PAY_PIN      = (byte) 0x36;

    // ===== Vùng DỮ LIỆU OFFLINE (server ghi, máy quẹt đọc khi mất kết nối) =====
    public static final byte INS_SET_OFFLINE  = (byte) 0x2E; // Cần chữ ký server
    public static final byte INS_GET_OFFLINE  = (byte) 0x2F; // Cần PIN
    public static final short OFFLINE_MAX     = (short) 128;
    /**
     * Byte đầu vùng offline = các chức năng NGƯỜI THUÊ ủy quyền chạy khi mất server (server ký mới ghi được).
     * Chip tự kiểm bit THANH TOÁN; các bit khác máy quẹt đọc (sau PIN) để biết được phép làm gì.
     */
    public static final byte OFFLINE_FLAG_GATE    = (byte) 0x01;
    public static final byte OFFLINE_FLAG_LOCKER  = (byte) 0x02;
    public static final byte OFFLINE_FLAG_ITEMS   = (byte) 0x04;
    /** Chỉ bật khi người thuê cho phép VÀ đã tắt OTP thanh toán (bật OTP => bắt buộc có server). */
    public static final byte OFFLINE_FLAG_PAY_PIN = (byte) 0x08;
    public static final byte OFFLINE_FLAG_PIN     = (byte) 0x10;
    public static final byte OFFLINE_FLAG_INFO    = (byte) 0x20;

    // --- TRẠNG THÁI VÒNG ĐỜI THẺ ---
    public static final byte STATE_BLANK        = (byte) 0x01; // Mới cài, chưa có khóa server
    public static final byte STATE_PERSONALIZED = (byte) 0x02; // Đã cấp, chỉ nhận lệnh có chữ ký của server
    /** Thẻ BỊ KHÓA (server đã khóa): chip từ chối PIN => không dùng được gì, kể cả khi máy quẹt mất kết nối server.
     *  Chỉ lệnh mở khóa có chữ ký server (INS_UNBLOCK_PIN) đưa thẻ về PERSONALIZED. */
    public static final byte STATE_LOCKED       = (byte) 0x03;

    // --- MÃ LỖI RIÊNG ---
    public static final short SW_PIN_BLOCKED      = (short) 0x6983;
    // Mỗi mã chỉ mang MỘT nghĩa để bridge/server báo lỗi đúng cho người dùng:
    public static final short SW_CARD_LOCKED      = (short) 0x6984; // Thẻ đang bị khóa trong chip (ISO: dữ liệu tham chiếu không dùng được)
    public static final short SW_BAD_SIGNATURE    = (short) 0x6988; // Chữ ký server sai / nonce sai (ISO: dữ liệu bảo mật sai)
    public static final short SW_NOT_AUTHORIZED   = (short) 0x6982; // Chưa đủ quyền: chưa mở phiên Admin / chưa ủy quyền trả bằng PIN
    public static final short SW_WRONG_DATA       = (short) 0x6A80; // Dữ liệu nhập sai: PIN không phải số, số tiền ngoài khoảng, khóa sai
    public static final short SW_NO_CHALLENGE     = (short) 0x6A88; // Chưa xin nonce (hoặc nonce đã dùng)
    public static final short SW_WRONG_STATE      = (short) 0x6A81; // Sai trạng thái vòng đời (trắng / đã cấp)
    public static final short SW_PIN_REQUIRED     = (short) 0x6986; // Chưa nhập PIN
    public static final short SW_DATA_CORRUPTED   = (short) 0x6581; // Thông tin trên chip bị thay đổi (sai hash)

    // --- THÔNG SỐ KỸ THUẬT ---
    public static final byte PIN_MAX_TRIES    = (byte) 5;
    public static final byte PIN_MIN_LEN      = (byte) 4;
    public static final byte PIN_MAX_LEN      = (byte) 8;
    public static final byte HASH_LEN         = (byte) 32;
    public static final short RSA_LEN         = (short) 128;  // RSA-1024 => chữ ký 128 byte
    public static final short NONCE_LEN       = (short) 16;
    public static final short INFO_MAX_SIZE   = (short) 240;  // Vừa 1 gói Short APDU & chia hết cho 16
    public static final short IMG_MAX_SIZE    = (short) 3072;
    public static final short MAX_BALANCE     = (short) 30000;
}
