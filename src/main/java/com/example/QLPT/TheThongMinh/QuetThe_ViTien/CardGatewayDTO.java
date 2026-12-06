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
        private String cardUid;
        private String action;    // GATE_OPEN | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN (DOOR_IN/DOOR_OUT cũ vẫn nhận)
        private String deviceId;
        private String note;      // VD: mã vật dụng khi mượn/trả
        private Boolean pinVerified; // Đầu đọc đã kiểm PIN trên chip thành công
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PinFailedRequest {
        private String cardUid;
        private String action;
        private String deviceId;
        private String note;
        private Integer pinTriesRemaining;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ChallengeResponse {
        private String challengeId;
        private String challengeHex;
        private Integer expiresInSeconds;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class VerifyRequest {
        private String challengeId;
        private String signatureHex;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class VerifyResponse {
        private Boolean granted;
        private String message;
        private String action;
        private String cardUid;
        private String holderName;
        private String roomNumber;
        private Long logId;
        private Integer pinTriesRemaining;
        /** Mở tủ bưu kiện: số tủ của chủ thẻ (máy quẹt chỉ mở đúng tủ này). */
        private String lockerNumber;
    }

    // ============================ VÍ (bắt buộc OTP gửi về điện thoại) ============================
    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletOtpRequest {
        private String cardUid;
        private String type;      // CREDIT (nạp) | DEBIT (thanh toán)
        private Integer amount;
        private String deviceId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WalletOtpResponse {
        private String requestId;
        private String type;
        private Integer amount;
        private Integer expiresInSeconds;
        private String holderName;
        private String roomNumber;
        private Boolean pushSent;
        private String message;
        /** false = thanh toán không cần OTP (người thuê đã tắt), chỉ nhập lại PIN. */
        private Boolean otpRequired;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletAuthorizeRequest {
        private String requestId;
        private String cardUid;
        private String otp;
        private String cardNonceHex; // Nonce 16B máy đầu cuối vừa xin từ chip (INS 0x84)
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletAuthorizeResponse {
        private String requestId;
        private String type;
        private Integer amount;
        private String payloadHex; // amount(2) + chữ ký RSA server(128) – máy đầu cuối gửi xuống chip
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WalletReceiptRequest {
        private String requestId;
        private Integer balance;
        private String receiptMacHex;       // Tên cũ (giữ tương thích) – nay là chữ ký RSA của chip
        private String description;
        private Integer txCounter;          // Bộ đếm giao dịch chip trả về
        private String receiptSignatureHex; // Chữ ký RSA chip trên biên lai
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WalletReceiptResponse {
        private Long transactionId;
        private String type;
        private Integer amount;
        private Integer balance;
        private Boolean macValid;
        private String message;
    }
}
