package com.example.QLPT.Enity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * MÃ CỬA (cổng khu trọ) dùng khi máy quẹt MẤT KẾT NỐI server: cắm thẻ + PIN (chip tự kiểm) + mã cửa => mở cổng.
 * Chỉ lưu PBKDF2-SHA256 (muối riêng) – máy quẹt nhận bản băm để tự kiểm khi offline, không bao giờ nhận mã gốc.
 * version tăng mỗi lần chủ trọ đổi mã => máy quẹt thấy version khác là tải bản mới ngay.
 */
@Entity
@Table(name = "door_codes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DoorCode {
    /** Chỉ 1 dòng (id = 1): mã cổng chung của khu trọ. */
    @Id
    private Long id;

    @Column(nullable = false, length = 64)
    private String saltHex;

    @Column(nullable = false, length = 128)
    private String hashHex;

    @Column(nullable = false)
    private Integer iterations;

    /** Mã gốc, MÃ HÓA AES-256-GCM: chỉ để chủ trọ xem lại trong app. Máy quẹt KHÔNG nhận cột này (chỉ nhận bản băm). */
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class)
    @Column(columnDefinition = "TEXT")
    private String maMaHoa;

    @Column(nullable = false)
    private Long version;

    private LocalDateTime updatedAt;
    private String updatedBy;
}
