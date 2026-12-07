package com.example.QLPT.Security;

public class EndpointConstants {

    // ==========================================
    // 1. PUBLIC ENDPOINTS (Truy cập tự do)
    // ==========================================
    public static final String[] PUBLIC_ENDPOINTS = {
            "/api/auth/**",
            "/api/public/**",
            "/images/**",
            "/api/pay/sepay-webhook",
            "/uploads/**",
            "/error",
            "/api/landlord/demo/img/**",
    };

    // ==========================================
    // 2. ADMIN ENDPOINTS (Chỉ Quản trị viên)
    // ==========================================
    public static final String[] ADMIN_ENDPOINTS = {
            "/api/admin/**"
    };

    // ==========================================
    // 3. LANDLORD ENDPOINTS (Chỉ Chủ trọ)
    // ==========================================
    public static final String[] LANDLORD_ENDPOINTS = {
            "/api/landlord/**",
            "/api/landlady/**"
    };

    // ==========================================
    // 4. TENANT ENDPOINTS (Chỉ Người thuê)
    // ==========================================
    public static final String[] TENANT_ENDPOINTS = {
            "/api/tenant/**",
            "/api/profile/**",
            "/api/pay/vietqr/**"
    };

    // ==========================================
    // 5. CARD GATEWAY (Card Bridge / đầu đọc thẻ – xác thực HMAC, không dùng JWT)
    // ==========================================
    /** Máy kiosk: xác thực HMAC khóa riêng của máy (CardGatewayAuthFilter), không dùng JWT người dùng. */
    public static final String[] KIOSK_ENDPOINTS = {
            "/api/kiosk/**"
    };

    public static final String[] CARD_GATEWAY_ENDPOINTS = {
            "/api/card-gateway/**"
    };
}