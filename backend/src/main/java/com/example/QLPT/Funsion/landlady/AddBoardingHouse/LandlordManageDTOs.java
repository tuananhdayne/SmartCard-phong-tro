package com.example.QLPT.Funsion.landlady.AddBoardingHouse;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

public class LandlordManageDTOs {

    // 1. DTO Thêm Khu trọ
    @Data
    public static class CreatePropertyDTO {
        @NotBlank @Size(max = 255)
        private String name;
        @NotBlank @Size(max = 255)
        private String address;
        @Size(max = 5000)
        private String description;
        @Size(max = 5000)
        private String rules;
        @Min(1) @Max(31)
        private Integer billingDay;
        @Min(1) @Max(31)
        private Integer paymentDeadlineDay;
    }

    // 2. DTO Thêm Phòng trọ
    @Data
    public static class CreateRoomDTO {
        @NotNull @Positive
        private Long propertyId; // Bắt buộc phải biết thêm vào khu trọ nào
        @NotBlank @Size(max = 255)
        private String roomNumber;
        @Positive @DecimalMax(value = "10000", message = "Diện tích tối đa 10.000 m²")
        private BigDecimal area;
        @Positive @Max(value = 50, message = "Tối đa 50 người/phòng")
        private Integer maxCapacity;
        @NotNull @PositiveOrZero @DecimalMax(value = "1000000000", message = "Giá tối đa 1 tỷ")
        private BigDecimal basePrice;
        @Size(max = 2000)
        private String amenities; // VD: "Điều hòa, Nóng lạnh"
    }

    // 3. DTO Thêm Người thuê (Tạo hợp đồng)
    @Data
    public static class AssignTenantDTO {
        @NotNull @Positive
        private Long roomId;          // ID của phòng trống
        @NotBlank @Email @Size(max = 255)
        private String tenantEmail;   // Email của người thuê (Họ phải đăng ký tài khoản trước)
        private LocalDate startDate;  // Ngày bắt đầu thuê
        private LocalDate endDate;    // Ngày hết hạn hợp đồng
        @PositiveOrZero @DecimalMax(value = "1000000000", message = "Giá tối đa 1 tỷ")
        private BigDecimal deposit;   // Tiền cọc

        /** Hợp đồng phải kết thúc SAU ngày bắt đầu (bỏ trống ngày bắt đầu = hôm nay). */
        @com.fasterxml.jackson.annotation.JsonIgnore
        @AssertTrue(message = "Ngày kết thúc hợp đồng phải sau ngày bắt đầu")
        public boolean isEndAfterStart() {
            LocalDate start = startDate != null ? startDate : LocalDate.now();
            return endDate == null || endDate.isAfter(start);
        }
    }
    // 4. DTO Thêm Nhiều Phòng Cùng Lúc (Theo tầng)
    @Data
    public static class CreateMultipleRoomsDTO {
        @NotNull @Positive
        private Long propertyId;
        @NotNull @Min(1) @Max(100)
        private Integer numberOfFloors; // Số lượng tầng (VD: 2)
        @NotNull @Min(1) @Max(99)
        private Integer roomsPerFloor;  // Số phòng mỗi tầng (VD: 5)

        // Các thông tin chung áp dụng cho tất cả các phòng này
        @Positive @DecimalMax(value = "10000", message = "Diện tích tối đa 10.000 m²")
        private BigDecimal area;
        @Positive @Max(value = 50, message = "Tối đa 50 người/phòng")
        private Integer maxCapacity;
        @NotNull @PositiveOrZero @DecimalMax(value = "1000000000", message = "Giá tối đa 1 tỷ")
        private BigDecimal basePrice;
        @Size(max = 2000)
        private String amenities;
    }
    @Data
    public static class UpdateRoomDTO {
        @Size(max = 255)
        private String roomNumber;
        @Positive @DecimalMax(value = "10000", message = "Diện tích tối đa 10.000 m²")
        private BigDecimal area;
        @Positive @Max(value = 50, message = "Tối đa 50 người/phòng")
        private Integer maxCapacity;
        @PositiveOrZero @DecimalMax(value = "1000000000", message = "Giá tối đa 1 tỷ")
        private BigDecimal basePrice;
        @Size(max = 2000)
        private String amenities;
        private String status; // Cho phép chủ trọ tự chỉnh trạng thái (AVAILABLE, RENTED, MAINTENANCE)
    }
}
