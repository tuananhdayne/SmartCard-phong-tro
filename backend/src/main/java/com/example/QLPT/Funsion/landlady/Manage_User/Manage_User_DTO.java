package com.example.QLPT.Funsion.landlady.Manage_User;

import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Manage_User_DTO {
    private Long id;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.NAME, message = com.example.QLPT.Config.InputRules.NAME_MSG)
    private String fullName;
    @Email @Size(max = 255)
    private String email;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.PHONE, message = com.example.QLPT.Config.InputRules.PHONE_MSG)
    private String phoneNumber;
    @Size(max = 255) @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.CCCD, message = com.example.QLPT.Config.InputRules.CCCD_MSG)
    private String identityCard;
    private String role;
    @jakarta.validation.constraints.Pattern(regexp = com.example.QLPT.Config.InputRules.USER_STATUS, message = com.example.QLPT.Config.InputRules.USER_STATUS_MSG)
    private String status;

    // ===== Thông tin thẻ thông minh cần (sửa ở đây => tự ghi lại xuống thẻ đang dùng) =====
    @Past(message = "Ngày sinh phải là ngày trong quá khứ")
    private LocalDate dateOfBirth;
    @jakarta.validation.constraints.Size(max = 100, message = "Quê quán tối đa 100 ký tự")
    private String hometown;        // quê quán (ghi lên thẻ)
    /** Chỉ gửi lên khi đổi ảnh (Base64 JPEG/PNG). Không bao giờ trả về. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    @jakarta.validation.constraints.Size(max = 11_200_000, message = "Ảnh tối đa 8MB")
    private String photoBase64;
    private Boolean hasPhoto;
    /** Kết quả ghi lại xuống thẻ sau khi cập nhật (null nếu không có thẻ). */
    private String cardSyncMessage;

    private List<RentedRoomInfo> rentedRooms;

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RentedRoomInfo {
        private Long roomId;
        private String propertyName;
        private String roomNumber;
        private BigDecimal price;
        private Boolean isPaidThisMonth;
    }

    // --- MỚI: Lớp chứa thông tin Lịch sử Khách Thuê ---
    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TenantHistory {
        private Long contractId;
        private String propertyName;
        private String roomNumber;
        private LocalDate startDate;
        private LocalDate endDate;
        private String contractStatus; // ACTIVE, EXPIRED, TERMINATED
        private BigDecimal depositAmount;

        // Tổng hợp hóa đơn trong hợp đồng này
        private int totalInvoices;
        private int unpaidInvoices;
        private BigDecimal totalPaidAmount;
        private BigDecimal totalUnpaidAmount;
    }
}