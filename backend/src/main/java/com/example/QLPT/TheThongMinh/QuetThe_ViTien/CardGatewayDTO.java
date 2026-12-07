package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** JSON PHẲNG (không lồng) vì bridge dùng parser tối giản không phụ thuộc thư viện. */
public class CardGatewayDTO {

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ChallengeRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 32)
        private String action;    // GATE_OPEN | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN (DOOR_IN/DOOR_OUT cũ vẫn nhận)
        @jakarta.validation.constraints.Size(max = 64)
        private String deviceId;
        @jakarta.validation.constraints.Size(max = 255)
        private String note;      // VD: mã vật dụng khi mượn/trả
        private Boolean pinVerified; // Đầu đọc đã kiểm PIN trên chip thành công
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PinFailedRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 32)
        private String action;
        @jakarta.validation.constraints.Size(max = 64)
        private String deviceId;
        @jakarta.validation.constraints.Size(max = 255)
        private String note;
        private Integer pinTriesRemaining;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ChallengeResponse {
        @jakarta.validation.constraints.Size(max = 64)
        private String challengeId;
        @jakarta.validation.constraints.Size(max = 128)
        private String challengeHex;
        private Integer expiresInSeconds;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class VerifyRequest {
        @jakarta.validation.constraints.Size(max = 64)
        private String challengeId;
        @jakarta.validation.constraints.Size(max = 1024)
        private String signatureHex;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class VerifyResponse {
        private Boolean granted;
        @jakarta.validation.constraints.Size(max = 500)
        private String message;
        @jakarta.validation.constraints.Size(max = 32)
        private String action;
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 100)
        private String holderName;
        @jakarta.validation.constraints.Size(max = 50)
        private String roomNumber;
        private Long logId;
        private Integer pinTriesRemaining;
        /** Mở tủ bưu kiện: số tủ của chủ thẻ (máy quẹt chỉ mở đúng tủ này). */
        @jakarta.validation.constraints.Size(max = 20)
        private String lockerNumber;
    }

    // ============================ VÍ (bắt buộc OTP gửi về điện thoại) ============================
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletOtpRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;      // CREDIT (nạp) | DEBIT (thanh toán)
        private Integer amount;
        @jakarta.validation.constraints.Size(max = 64)
        private String deviceId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WalletOtpResponse {
        @jakarta.validation.constraints.Size(max = 64)
        private String requestId;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;
        private Integer amount;
        private Integer expiresInSeconds;
        @jakarta.validation.constraints.Size(max = 100)
        private String holderName;
        @jakarta.validation.constraints.Size(max = 50)
        private String roomNumber;
        private Boolean pushSent;
        @jakarta.validation.constraints.Size(max = 500)
        private String message;
        /** false = thanh toán không cần OTP (người thuê đã tắt), chỉ nhập lại PIN. */
        private Boolean otpRequired;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletAuthorizeRequest {
        @jakarta.validation.constraints.Size(max = 64)
        private String requestId;
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 8)
        private String otp;
        @jakarta.validation.constraints.Size(max = 64)
        private String cardNonceHex; // Nonce 16B máy đầu cuối vừa xin từ chip (INS 0x84)
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletAuthorizeResponse {
        @jakarta.validation.constraints.Size(max = 64)
        private String requestId;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;
        private Integer amount;
        @jakarta.validation.constraints.Size(max = 1024)
        private String payloadHex; // amount(2) + chữ ký RSA server(128) – máy đầu cuối gửi xuống chip
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletReceiptRequest {
        @jakarta.validation.constraints.Size(max = 64)
        private String requestId;
        private Integer balance;
        @jakarta.validation.constraints.Size(max = 1024)
        private String receiptMacHex;       // Tên cũ (giữ tương thích) – nay là chữ ký RSA của chip
        @jakarta.validation.constraints.Size(max = 255)
        private String description;
        private Integer txCounter;          // Bộ đếm giao dịch chip trả về
        @jakarta.validation.constraints.Size(max = 1024)
        private String receiptSignatureHex; // Chữ ký RSA chip trên biên lai
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WalletReceiptResponse {
        private Long transactionId;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;
        private Integer amount;
        private Integer balance;
        private Boolean macValid;
        @jakarta.validation.constraints.Size(max = 500)
        private String message;
    }
}
