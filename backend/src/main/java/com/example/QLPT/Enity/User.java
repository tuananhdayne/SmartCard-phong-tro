package com.example.QLPT.Enity;

import com.example.QLPT.Enity.Enum.Enum;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@EntityListeners(com.example.QLPT.security_ATBM.ChuKySo.KyDuLieuListener.class) // lưu => ký, đọc => kiểm chữ ký số
@Table(name = "users")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class User implements com.example.QLPT.security_ATBM.ChuKySo.CoChuKy {
    // ===== CHỮ KÝ SỐ RSA-2048 (chống sửa thẳng trong DB) =====
    @Column(name = "chu_ky", columnDefinition = "TEXT")
    private String chuKy;
    @Transient
    private boolean biSua; // đọc lên sai chữ ký

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Email.class) // AES-256 cố định (vẫn tìm được)
    @Column(unique = true, nullable = false, columnDefinition = "TEXT")
    private String email;
    @Column(nullable = false)
    private String password;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String phoneNumber;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String fullName;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    private String identityNumber;
    private String avatarUrl;

    @Enumerated(EnumType.STRING)
    private Enum.Role role;

    @Enumerated(EnumType.STRING)
    private Enum.UserStatus status;
    // THÊM DÒNG NÀY ĐỂ LƯU TOKEN FIREBASE
    @Column(name = "fcm_token", columnDefinition = "TEXT")
    private String fcmToken;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;

    /** Các trường được ký số. */
    @Override
    public String noiDungKy() {
        return com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu.noi(
                // ký trên email ĐÃ chuẩn hóa: cột email lưu chữ thường (AES_256_Email), ký nguyên văn => đọc lại sai chữ ký
                com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Email.chuanHoa(email), password, fullName, phoneNumber, identityNumber, role, status, deletedAt);
    }
}
