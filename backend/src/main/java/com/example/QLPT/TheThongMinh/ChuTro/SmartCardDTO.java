package com.example.QLPT.TheThongMinh.ChuTro;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class SmartCardDTO {

    // ============================ REQUEST ============================
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class IssueRequest {
        private Long roomId;           // Người thuê lấy theo hợp đồng ACTIVE của phòng
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.NAME, message = com.example.QLPT.Config.InputRules.NAME_MSG)
        private String holderName;     // Bỏ trống => lấy họ tên tài khoản
        @jakarta.validation.constraints.Past(message = "Ngày sinh phải là ngày trong quá khứ")
        private LocalDate dateOfBirth;  // Bỏ trống => lấy từ TenantProfile
        private LocalDate issuedDate;   // Bỏ trống => hôm nay
        private LocalDate expiryDate;   // Bỏ trống => ngày kết thúc hợp đồng
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class UpdateInfoRequest {
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.NAME, message = com.example.QLPT.Config.InputRules.NAME_MSG)
        private String holderName;
        @jakarta.validation.constraints.Past(message = "Ngày sinh phải là ngày trong quá khứ")
        private LocalDate dateOfBirth;
        @jakarta.validation.constraints.Future(message = "Ngày hết hạn phải ở tương lai")
        private LocalDate expiryDate;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PIN, message = com.example.QLPT.Config.InputRules.PIN_MSG)
        private String pin;            // PIN của người thuê (chip kiểm) – bắt buộc
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PinRequest {
        private String pin;
        private Boolean includeImage;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AmountRequest {
        private Integer amount;
        private String pin;            // Chỉ cần khi TRỪ tiền (chip tự kiểm); nạp chỉ cần OTP
        private String description;
        private String requestId;      // Lấy từ POST /{id}/wallet/otp
        private String otp;            // Mã 6 số người thuê nhận trên điện thoại
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletOtpRequest {
        private String type;           // CREDIT | DEBIT
        private Integer amount;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class SwipeRequest {
        private String action;
        private String deviceId;
        private String note;
        private String pin;            // Ra vào chỉ cần đúng PIN (không cần OTP)
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class StatusRequest {
        private String status;         // ACTIVE | LOCKED | REVOKED
        private String pin;            // PIN người thuê – bắt buộc khi KHÓA; mở khóa (admin) không cần
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class SlotRequest {
        private String slot;
    }

    // ============================ RESPONSE ============================
    /** Dòng trong danh sách – gọn nhẹ, đủ để app dựng cache key ảnh theo version. */
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CardItem {
        private Long id;
        private String cardUid;
        private String holderName;
        private Long tenantId;
        private Long roomId;
        private String roomNumber;
        private String propertyName;
        private String status;
        private LocalDate expiryDate;
        private Boolean expired;
        private Integer photoVersion;
        private Boolean photoAvailable;
        private String photoUrl;        // Đường dẫn tương đối, kèm ?v= để đổi version là đổi URL
        private Integer infoVersion;
        private Long previousOwnerId;
        private LocalDateTime ownerChangedAt;
        private Integer lastKnownBalance;
        /** Thẻ đang cắm trong cây (đầu đọc) – chỉ khi đó mới có số dư. */
        private Boolean inReader;
        private LocalDateTime lastSeenAt;
        private LocalDateTime updatedAt;
        private Boolean chipSyncPending;   // hồ sơ đã đổi, chip chưa được ghi lại
    }

    /** Phòng có hợp đồng hiệu lực => có thể cấp thẻ 1 chạm (mọi dữ liệu lấy từ hồ sơ người thuê). */
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class IssueCandidate {
        private Long roomId;
        private String roomNumber;
        private Long propertyId;
        private String propertyName;
        private Long tenantId;
        private String fullName;
        private String email;
        private String phoneNumber;
        private String identityNumber;  // CCCD
        private String hometown;        // quê quán
        private String lockerNumbers;   // tủ bưu kiện được giao
        private LocalDate dateOfBirth;
        private LocalDate issuedDate;
        private LocalDate expiryDate;
        private Boolean hasPhoto;
        private String photoUrl;
        private Long currentCardId;        // thẻ đang dùng của phòng (nếu có)
        private String currentCardStatus;
        private java.util.List<String> missing; // thiếu gì để cấp được (rỗng = sẵn sàng)
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PinResetConfirm {
        private String requestId;
        private String code;   // mã 6 số người thuê nhận trong app và đọc cho chủ trọ
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class SyncResult {
        private int synced;
        private int pending;
        private String message;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CardDetail {
        private CardItem card;
        private String tenantEmail;
        private LocalDate dateOfBirth;
        private LocalDate issuedDate;
        private Long contractId;
        private LocalDateTime photoUpdatedAt;
        private LocalDateTime photoPurgedAt;
        private LocalDateTime createdAt;
        /** PIN ngẫu nhiên vừa ghi xuống chip – CHỈ trả 1 lần lúc cấp thẻ, server không lưu. */
        private String initialPin;
    }

    /** Kết quả đọc trực tiếp từ chip (giải mã AES trên thẻ), so sánh với bản server. */
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class CardReadResult {
        private String cardUid;
        private String holderName;
        private String dateOfBirth;
        private String issuedDate;
        private String expiryDate;
        private String roomNumber;
        private String identityNumber;  // CCCD
        private String phoneNumber;
        private String propertyName;    // khu trọ
        private String hometown;        // quê quán
        private String lockerNumbers;   // tủ bưu kiện được giao ("A01,A02")
        private String tenantEmail;     // chỉ trả sau khi chip xác nhận PIN
        private String rawInfo;
        private String photoBase64;     // Ảnh nhỏ (<3KB) lưu trên chip
        private Integer balance;
        private Integer pinTriesRemaining;
        private Boolean matchesServer;       // thông tin + ảnh trên chip đều khớp server
        private Boolean infoMatchesServer;
        private Boolean photoMatchesServer;  // null nếu không đọc ảnh
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WalletResult {
        private Integer balance;
        private Integer amount;
        private String type;
        private Boolean macValid;
        private Long transactionId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class LogItem {
        private Long id;
        private String action;
        private Boolean granted;
        private String reason;
        private String deviceId;
        private String note;
        private LocalDateTime createdAt;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class TransactionItem {
        private Long id;
        private String type;
        private Integer amount;
        private Integer balanceAfter;
        private Boolean macValid;
        private String description;
        private LocalDateTime createdAt;
    }

    /** Phân trang kiểu Slice (không COUNT(*)) – hợp với cuộn vô hạn trên app. */
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PageResponse<T> {
        private List<T> items;
        private int page;
        private int size;
        private boolean hasNext;
    }
}
