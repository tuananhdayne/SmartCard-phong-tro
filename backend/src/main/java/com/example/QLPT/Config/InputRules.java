package com.example.QLPT.Config;

/**
 * Quy tắc định dạng input dùng chung (khớp RegisterDTO) – để mọi API nhận hồ sơ / PIN kiểm giống nhau.
 * Dùng trong @Pattern(regexp = InputRules.PHONE, message = InputRules.PHONE_MSG).
 */
public final class InputRules {
    private InputRules() {}

    public static final String NAME = "^[\\p{L}\\s.'-]{1,100}$";
    public static final String NAME_MSG = "Họ tên chỉ gồm chữ cái và khoảng trắng, tối đa 100 ký tự";

    public static final String PHONE = "^0\\d{9}$";
    public static final String PHONE_MSG = "Số điện thoại phải gồm 10 chữ số và bắt đầu bằng số 0";

    public static final String CCCD = "^(\\d{9}|\\d{12})$";
    public static final String CCCD_MSG = "Số CCCD/CMND phải gồm 9 hoặc 12 chữ số";

    public static final String PIN = "^\\d{4,8}$";
    public static final String PIN_MSG = "PIN phải gồm 4-8 chữ số";

    public static final String USER_STATUS = "^(ACTIVE|INACTIVE|BLOCKED)$";
    public static final String USER_STATUS_MSG = "Trạng thái phải là ACTIVE, INACTIVE hoặc BLOCKED";

    /** Ảnh đại diện: chỉ đường dẫn nội bộ "/..." hoặc http(s) – chặn javascript:, data:… */
    public static final String URL = "^(/|https?://)[^\\s<>\"']{0,250}$";
    public static final String URL_MSG = "Đường dẫn ảnh không hợp lệ";
}
