package com.example.QLPT.Config;

import java.util.Comparator;

/** Kỳ hóa đơn dạng "MM-yyyy": so sánh theo (năm, tháng), không theo chuỗi ("12-2025" > "01-2026" theo chuỗi). */
public final class KyHoaDon {
    private KyHoaDon() {}

    /** yyyy*100+MM; sai định dạng / null => nhỏ nhất (xếp cuối khi giảm dần). */
    public static int khoa(String ky) {
        if (ky == null) return Integer.MIN_VALUE;
        String[] p = ky.trim().split("-");
        try {
            if (p.length == 2) return Integer.parseInt(p[1]) * 100 + Integer.parseInt(p[0]);
        } catch (NumberFormatException ignored) {
            // rơi xuống dưới
        }
        return Integer.MIN_VALUE;
    }

    /** Mới nhất trước. */
    public static <T> Comparator<T> moiNhatTruoc(java.util.function.Function<T, String> ky) {
        return Comparator.comparingInt((T t) -> khoa(ky.apply(t))).reversed();
    }
}
