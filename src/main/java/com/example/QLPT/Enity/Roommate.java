package com.example.QLPT.Enity;

import com.example.QLPT.Enity.Enum.Enum;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@EntityListeners(com.example.QLPT.security_ATBM.ChuKySo.KyDuLieuListener.class) // lưu => ký, đọc => kiểm chữ ký số
@Table(name = "roommates")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Roommate implements com.example.QLPT.security_ATBM.ChuKySo.CoChuKy {
    // ===== CHỮ KÝ SỐ RSA-2048 (chống sửa thẳng trong DB) =====
    @Column(name = "chu_ky", columnDefinition = "TEXT")
    private String chuKy;
    @Transient
    private boolean biSua; // đọc lên sai chữ ký

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contract_id", nullable = false)
    private Contract contract;

    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String fullName;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String identityNumber;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String phoneNumber;

    private LocalDate moveInDate;
    private LocalDate moveOutDate;

    @Enumerated(EnumType.STRING)
    private Enum.RoommateStatus status;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Các trường được ký số. */
    @Override
    public String noiDungKy() {
        return com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu.noi(contract == null ? null : contract.getId(), fullName, identityNumber, phoneNumber, moveInDate, moveOutDate, status);
    }
}
