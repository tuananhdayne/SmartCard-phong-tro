package com.example.QLPT.TheThongMinh.TuBuuKien;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class ParcelLockerDTO {

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LockerItem {
        private Long id;
        private Long propertyId;
        @jakarta.validation.constraints.Size(max = 255)
        private String propertyName;
        @jakarta.validation.constraints.Size(max = 20)
        private String lockerNumber;
        private Long tenantId;
        private String tenantName;
        private LocalDateTime assignedAt;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class CreateRequest {
        private Long propertyId;
        @jakarta.validation.constraints.Size(max = 20)
        private String lockerNumber;
        private Long tenantId;   // có thể bỏ trống, giao sau
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class AssignRequest {
        private Long tenantId;   // null = thu hồi tủ
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class TenantOption {
        private Long tenantId;
        @jakarta.validation.constraints.Size(max = 100)
        private String fullName;
        @jakarta.validation.constraints.Size(max = 50)
        private String roomNumber;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PropertyOption {
        private Long propertyId;
        @jakarta.validation.constraints.Size(max = 255)
        private String propertyName;
        private List<TenantOption> tenants;
    }

    /** Cho màn giả lập ở máy quẹt – không chứa thông tin cá nhân. */
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LockerSlot {
        @jakarta.validation.constraints.Size(max = 255)
        private String propertyName;
        @jakarta.validation.constraints.Size(max = 20)
        private String lockerNumber;
        private Boolean occupied;
    }
}
