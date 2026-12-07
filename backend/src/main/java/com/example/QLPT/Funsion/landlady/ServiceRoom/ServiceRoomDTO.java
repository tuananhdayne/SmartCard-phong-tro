package com.example.QLPT.Funsion.landlady.ServiceRoom;

import jakarta.validation.constraints.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public class ServiceRoomDTO {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CatalogResponse {
        private Long id;
        private String name;
        private String unit;
        @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal defaultPrice;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class CreateCatalogRequest {
        @NotBlank @Size(max = 255)
        private String name;
        @NotBlank @Size(max = 255)
        private String unit;
        @NotNull @PositiveOrZero @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal defaultPrice;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RoomServiceResponse {
        private Long roomServiceId;
        private Long serviceId;
        private String serviceName;
        private String unit;
        @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal defaultPrice;
        @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal customPrice;
        private BigDecimal appliedPrice;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class RoomBillingSummary {
        private Long roomId;
        private String propertyName;
        private String roomNumber;
        private String tenantName;
        private String tenantPhone;
        private Boolean isPaidThisMonth;
        private String billingCycle;
        private BigDecimal totalAmount;

        // --- Dữ liệu chi tiết cho tháng hiện tại ---
        private Integer electricUsage;
        private BigDecimal electricTotal;
        private Integer waterUsage;
        private BigDecimal waterTotal;

        // --- MỚI: Trả về số cũ (tháng trước) để Frontend tự động điền ---
        private Integer lastElectricity;
        private Integer lastWater;

        private java.util.List<RoomServiceResponse> services;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class AssignRequest {
        @NotNull @Positive
        private Long serviceId;
        @PositiveOrZero @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal customPrice;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor
    public static class RecordUtilityRequest {
        @NotBlank @Pattern(regexp = "(0[1-9]|1[0-2])-[0-9]{4}")
        private String billingCycle;
        private LocalDate readingDate;
        private LocalDate dueDate;
        @PositiveOrZero @DecimalMax(value = "1000000000", message = "Giá tối đa 1 tỷ")
        private BigDecimal newRoomPrice;
        @PositiveOrZero @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal newElecPrice;
        @PositiveOrZero @DecimalMax(value = "100000000", message = "Đơn giá tối đa 100 triệu")
        private BigDecimal newWaterPrice;
        @NotNull @PositiveOrZero @Max(value = 99999999, message = "Chỉ số công tơ quá lớn")
        private Integer oldElectricity;
        @NotNull @PositiveOrZero @Max(value = 99999999, message = "Chỉ số công tơ quá lớn")
        private Integer newElectricity;
        @NotNull @PositiveOrZero @Max(value = 99999999, message = "Chỉ số công tơ quá lớn")
        private Integer oldWater;
        @NotNull @PositiveOrZero @Max(value = 99999999, message = "Chỉ số công tơ quá lớn")
        private Integer newWater;
        private Boolean isMeterReset;

        /** Số mới >= số cũ (trừ khi thay công tơ) – nếu không lượng dùng âm => hóa đơn âm. */
        @com.fasterxml.jackson.annotation.JsonIgnore
        @AssertTrue(message = "Chỉ số mới không được nhỏ hơn chỉ số cũ (chọn \"thay công tơ\" nếu đã thay)")
        public boolean isReadingsIncreasing() {
            if (Boolean.TRUE.equals(isMeterReset)) return true;
            return (oldElectricity == null || newElectricity == null || newElectricity >= oldElectricity)
                    && (oldWater == null || newWater == null || newWater >= oldWater);
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        @AssertTrue(message = "Hạn thanh toán không được trước ngày chốt số")
        public boolean isDueAfterReading() {
            return dueDate == null || readingDate == null || !dueDate.isBefore(readingDate);
        }
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UtilityReadingResponse {
        private String billingCycle;
        private Integer electricUsage;
        private BigDecimal electricTotal;
        private Integer waterUsage;
        private BigDecimal waterTotal;
        private BigDecimal grandTotal;
        private String meterImageUrl;
    }
    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class InvoiceHistoryResponse {
        private Long invoiceId;
        private String billingCycle;
        private LocalDate readingDate;
        private LocalDate dueDate;
        private BigDecimal totalAmount;
        private String status; // UNPAID, PAID
        private String meterImageUrl; // Ảnh bằng chứng chốt số

        // Chi tiết để hiển thị thêm nếu cần
        private Integer electricUsage;
        private Integer waterUsage;
    }
}