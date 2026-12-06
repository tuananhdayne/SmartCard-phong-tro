package com.example.QLPT.TheThongMinh.KetNoiThe;

import org.springframework.stereotype.Component;

/**
 * Thẻ nào đang CẮM TRONG CÂY (đầu đọc). Số dư nằm trong chip: app chủ trọ / người thuê chỉ thấy số dư
 * khi thẻ đang ở trong cây (số dư = lần chip báo gần nhất, cập nhật mỗi khi người thuê nhập PIN / giao dịch).
 * Hỏi đầu đọc tối đa 1 lần / 1,5 giây để danh sách thẻ không gọi bridge liên tục.
 */
@Component
public class TheTrongCay {

    private static volatile TheTrongCay instance;
    private final CardBridgeClient bridge;
    private volatile String uid;
    private volatile long luc;

    public TheTrongCay(CardBridgeClient bridge) {
        this.bridge = bridge;
        instance = this;
    }

    /** UID thẻ đang trong cây (null nếu không có thẻ / không kết nối được đầu đọc). */
    public static String uid() {
        TheTrongCay t = instance;
        return t == null ? null : t.hoi();
    }

    public static boolean dangCam(String cardUid) {
        String u = uid();
        return u != null && cardUid != null && u.equalsIgnoreCase(cardUid);
    }

    private String hoi() {
        long now = System.currentTimeMillis();
        if (now - luc < 1500) return uid;
        String u = null;
        try {
            var s = bridge.status();
            if (s.path("cardPresent").asBoolean(false)) u = s.path("cardUid").asText(null);
        } catch (RuntimeException e) {
            u = null; // đầu đọc tắt => coi như không có thẻ
        }
        uid = u;
        luc = now;
        return u;
    }
}
