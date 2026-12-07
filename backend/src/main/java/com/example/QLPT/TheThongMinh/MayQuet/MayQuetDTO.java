package com.example.QLPT.TheThongMinh.MayQuet;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Dữ liệu máy quẹt gửi lên (mọi request đều ký HMAC). */
public class MayQuetDTO {

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class InsertRequest {
        private String cardUid;      // bỏ trống = thẻ đang nằm trên đầu đọc
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PinRequest {
        private String cardUid;
        private String pin;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AccessRequest {
        private String cardUid;
        private String pin;
        private String action;       // GATE_OPEN | LOCKER_OPEN | ITEM_BORROW | ITEM_RETURN (DOOR_IN/DOOR_OUT cũ vẫn nhận)
        private String note;         // VD: mã tủ, tên đồ mượn
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletOtpRequest {
        private String cardUid;
        private String type;         // CREDIT (nạp) | DEBIT (thanh toán)
        private Integer amount;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class WalletExecuteRequest {
        private String cardUid;
        private String type;
        private Integer amount;
        private String requestId;
        private String otp;          // mã lớp 2 do server gửi về điện thoại người thuê
        private String pin;          // PIN thẻ – chip tự kiểm
        private String description;
    }

    /** Thanh toán hóa đơn điện nước: số tiền do SERVER tính từ hóa đơn đã chốt, máy quẹt chỉ gửi mã hóa đơn. */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class InvoicePayRequest {
        private String cardUid;
        private Long invoiceId;
        private String requestId;    // bước 2
        private String otp;          // bước 2 (nếu người thuê bật OTP)
        private String pin;          // bước 2 – chip tự kiểm
    }

    /** Mượn (itemId) / trả (loanId) vật dụng: chọn trong danh mục, không gõ tay. */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ItemRequest {
        private String cardUid;
        private String pin;
        private Long itemId;
        private Long loanId;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ChangePinRequest {
        private String cardUid;
        private String oldPin;
        private String newPin;
    }

    /** Quên PIN – tự đặt lại nhiều lớp: thẻ trong đầu đọc + PIN ban đầu + CCCD + ngày sinh + PIN mới. */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class ForgotPinRequest {
        private String cardUid;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PIN, message = com.example.QLPT.Config.InputRules.PIN_MSG)
        private String initialPin;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.CCCD, message = com.example.QLPT.Config.InputRules.CCCD_MSG)
        private String identityNumber;
        @jakarta.validation.constraints.Past(message = "Ngày sinh phải là ngày trong quá khứ")
        private java.time.LocalDate dateOfBirth;
        @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PIN, message = com.example.QLPT.Config.InputRules.PIN_MSG)
        private String newPin;
    }
}
