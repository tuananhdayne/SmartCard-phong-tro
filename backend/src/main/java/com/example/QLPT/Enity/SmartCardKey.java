package com.example.QLPT.Enity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Cặp khóa RSA của SERVER dành riêng cho 1 thẻ (mỗi thẻ 1 cặp, không dùng chung).
 * - Public key: đã nạp vào chip lúc cá nhân hóa, chip dùng để kiểm lệnh của server.
 * - Private key: chỉ server giữ, lưu dạng mã hóa AES-256-GCM (khóa app.security.aes-256-key).
 * Tách bảng riêng (không nằm trong smart_cards) để:
 *   1. Khóa được lưu NGAY khi nạp vào chip (giao dịch riêng) => cấp thẻ lỗi giữa chừng vẫn cấp lại được.
 *   2. Thu hồi rồi cấp lại cùng thẻ vẫn dùng đúng cặp khóa đã nằm trong chip.
 */
@Entity
@EntityListeners(com.example.QLPT.security_ATBM.ChuKySo.KyDuLieuListener.class) // lưu => ký, đọc => kiểm chữ ký số
@Table(name = "smart_card_keys")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SmartCardKey implements com.example.QLPT.security_ATBM.ChuKySo.CoChuKy {
    // ===== CHỮ KÝ SỐ RSA-2048 (chống sửa thẳng trong DB) =====
    @Column(name = "chu_ky", columnDefinition = "TEXT")
    private String chuKy;
    @Transient
    private boolean biSua; // đọc lên sai chữ ký

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String cardUid;

    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    @Column(columnDefinition = "TEXT", nullable = false)
    private String serverPublicModulus;

    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    @Column(nullable = false, columnDefinition = "TEXT")
    private String serverPublicExponent;

    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class)
    @Column(columnDefinition = "TEXT", nullable = false)
    private String serverPrivateKey; // PKCS#8 Base64, mã hóa AES-256-GCM trong DB

    /** true khi chip đã xác nhận nhận khóa (trạng thái PERSONALIZED). */
    private Boolean installed;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    /** Các trường được ký số. */
    @Override
    public String noiDungKy() {
        return com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu.noi(cardUid, serverPublicModulus, serverPublicExponent, serverPrivateKey, installed);
    }

    /** Bị sửa => chặn luôn (khóa / thẻ dùng cho mật mã). */
    @Override
    public boolean chanKhiBiSua() {
        return true;
    }
}
