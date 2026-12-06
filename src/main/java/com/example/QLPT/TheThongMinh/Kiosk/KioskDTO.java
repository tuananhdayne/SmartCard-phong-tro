package com.example.QLPT.TheThongMinh.Kiosk;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

public class KioskDTO {

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class PollResponse {
        private Boolean hasTap;
        private Long tapId;
        private ScanResponse card;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ScanResponse {
        private String cardUid;
        private String holderName;
        private String roomNumber;
        private String status;
        private Boolean usable;
        private String denyReason;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ReadChipRequest {
        private String cardUid;
        private String pin;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ReadChipResponse {
        private String cardUid;
        private String holderName;
        private String roomNumber;
        private String status;
        private LocalDate expiryDate;
        private String chipInfo;
        private String imageBase64;
        private Integer balance;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AccessRequest {
        private String cardUid;
        private String pin;
        private String action;   // GATE_OPEN | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN (DOOR_IN/DOOR_OUT cũ vẫn nhận)
        private String deviceId; // VD: KIOSK-CONG, KIOSK-TU-DO
        private String note;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletOtpRequest {
        private String cardUid;
        private String type;     // Mặc định DEBIT (thanh toán), hoặc CREDIT (nạp tiền)
        private Integer amount;
        private String deviceId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletExecuteRequest {
        private String cardUid;
        private String type;     // Mặc định DEBIT, hoặc CREDIT
        private Integer amount;
        private String requestId;
        private String otp;
        private String pin;
        private String description;
    }
}