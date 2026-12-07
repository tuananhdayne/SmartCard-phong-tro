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
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 100)
        private String holderName;
        @jakarta.validation.constraints.Size(max = 50)
        private String roomNumber;
        @jakarta.validation.constraints.Size(max = 32)
        private String status;
        private Boolean usable;
        private String denyReason;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ReadChipRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 8)
        private String pin;
    }

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class ReadChipResponse {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 100)
        private String holderName;
        @jakarta.validation.constraints.Size(max = 50)
        private String roomNumber;
        @jakarta.validation.constraints.Size(max = 32)
        private String status;
        private LocalDate expiryDate;
        private String chipInfo;
        private String imageBase64;
        private Integer balance;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AccessRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 8)
        private String pin;
        @jakarta.validation.constraints.Size(max = 32)
        private String action;   // GATE_OPEN | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN (DOOR_IN/DOOR_OUT cũ vẫn nhận)
        @jakarta.validation.constraints.Size(max = 64)
        private String deviceId; // VD: KIOSK-CONG, KIOSK-TU-DO
        @jakarta.validation.constraints.Size(max = 255)
        private String note;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletOtpRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;     // Mặc định DEBIT (thanh toán), hoặc CREDIT (nạp tiền)
        private Integer amount;
        @jakarta.validation.constraints.Size(max = 64)
        private String deviceId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletExecuteRequest {
        @jakarta.validation.constraints.Size(max = 32)
        private String cardUid;
        @jakarta.validation.constraints.Size(max = 16)
        private String type;     // Mặc định DEBIT, hoặc CREDIT
        private Integer amount;
        @jakarta.validation.constraints.Size(max = 64)
        private String requestId;
        @jakarta.validation.constraints.Size(max = 8)
        private String otp;
        @jakarta.validation.constraints.Size(max = 8)
        private String pin;
        @jakarta.validation.constraints.Size(max = 255)
        private String description;
    }
}