package com.example.QLPT.Config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * CƠ CHẾ "UPDATE" DỮ LIỆU CHO APP (HTTP ETag / 304 Not Modified)
 *
 * - Mỗi response GET của các API danh sách được gắn header ETag = hash(nội dung).
 * - App lưu ETag + dữ liệu vào database cục bộ (SQLite). Lần sau gọi lại kèm "If-None-Match: <etag>".
 * - Dữ liệu KHÔNG đổi  -> server trả 304, body rỗng (vài trăm byte) -> app khỏi tải + khỏi parse JSON.
 * - Dữ liệu ĐÃ đổi     -> server trả 200 + ETag mới -> app cập nhật database cục bộ.
 *
 * Dùng ETag "weak" (W/"...") vì Tomcat KHÔNG gzip response có ETag strong
 * (server.compression.enabled=true trong application.properties).
 *
 * Chỉ áp dụng cho API đọc JSON cỡ vừa. KHÔNG áp dụng cho ảnh/file (filter phải buffer cả body để tính hash)
 * và API thẻ / thanh toán (luôn phải lấy số liệu mới nhất).
 * Filter chạy SAU Spring Security nên request chưa xác thực vẫn bị chặn như cũ.
 */
@Configuration
public class HttpCacheConfig {

    public static final String[] ETAG_URL_PATTERNS = {
            // Chủ trọ
            "/api/landlord/properties/dashboard",
            "/api/landlord/room-services/catalog",
            "/api/landlord/room-services/room/*",   // tóm tắt hóa đơn phòng + lịch sử
            "/api/landlord/room-services/billing-status", // trạng thái hóa đơn mọi phòng (1 request)
            "/api/landlady/users",
            "/api/landlady/users/*",
            "/api/landlord/demo/feed",               // dữ liệu demo đo hiệu năng
            // Người thuê
            "/api/tenant/my-room",
            "/api/tenant/my-invoices",
            "/api/profile/me",
    };

    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> etagFilter() {
        ShallowEtagHeaderFilter filter = new ShallowEtagHeaderFilter();
        filter.setWriteWeakETag(true);

        FilterRegistrationBean<ShallowEtagHeaderFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setName("etagFilter");
        reg.addUrlPatterns(ETAG_URL_PATTERNS);
        return reg;
    }
}
