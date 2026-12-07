package com.example.QLPT.TheThongMinh.NguoiThue;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request riêng của người thuê; response dùng lại SmartCardDTO (CardDetail / LogItem / TransactionItem / PageResponse). */
public class MyCardDTO {

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ChangePinRequest {
        @jakarta.validation.constraints.Size(max = 8)
        private String oldPin;
        @jakarta.validation.constraints.Size(max = 8)
        private String newPin;
    }

    /** Quên PIN – tự đặt lại nhiều lớp: thẻ trong đầu đọc + PIN ban đầu + CCCD + ngày sinh + PIN mới. */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ForgotPinRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid; // bỏ trống = thẻ của tôi
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PIN, message = com.example.QLPT.Config.InputRules.PIN_MSG)
        private String initialPin;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.CCCD, message = com.example.QLPT.Config.InputRules.CCCD_MSG)
        private String identityNumber;
        @jakarta.validation.constraints.Past(message = "Ngày sinh phải là ngày trong quá khứ")
        private java.time.LocalDate dateOfBirth;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PIN, message = com.example.QLPT.Config.InputRules.PIN_MSG)
        private String newPin;
    }

    /**
     * Cài đặt thẻ của người thuê (gửi field nào đổi field đó, null = giữ nguyên):
     *  - bật/tắt OTP khi thanh toán (nạp tiền luôn cần OTP, và chỉ làm ở bên chủ trọ)
     *  - ỦY QUYỀN từng chức năng chạy được khi server mất kết nối (offlineXxx)
     */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class SettingsRequest {
        private Boolean paymentOtpRequired;
        private Boolean offlineGate;
        private Boolean offlineLocker;
        private Boolean offlineItems;
        private Boolean offlinePay;
        private Boolean offlinePin;
        private Boolean offlineInfo;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @lombok.Builder
    public static class SettingsResponse {
        private Boolean paymentOtpRequired;
        private java.util.List<String> lockers;   // tủ bưu kiện được giao
        private Boolean offlineGate;
        private Boolean offlineLocker;
        private Boolean offlineItems;
        private Boolean offlinePay;               // người thuê cho phép
        private Boolean offlinePayEffective;      // thực sự chạy được offline (= cho phép VÀ đã tắt OTP)
        private Boolean offlinePin;
        private Boolean offlineInfo;
        private Boolean chipUpToDate;             // chip đã nhận cài đặt mới chưa (chưa => cắm thẻ vào cây lúc có mạng)
    }
}
