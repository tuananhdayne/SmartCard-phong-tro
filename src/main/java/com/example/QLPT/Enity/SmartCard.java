package com.example.QLPT.Enity;


import com.example.QLPT.Enity.Enum.Enum;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Thẻ thông minh (Java Card) đã cấp cho người thuê.
 * - cardUid: vân tay SHA-256 của public key RSA trong chip (applet không có serial).
 * - publicKey*: khóa công khai đăng ký lúc cấp thẻ => server tự verify chữ ký ra vào, không tin bridge.
 * - photoVersion / infoVersion: tăng mỗi lần ghi lại thẻ => app dùng làm cache key ảnh.
 * - previousOwnerId / ownerChangedAt: phòng đổi chủ => app tự xóa cache ảnh chủ cũ sau 30 ngày.
 */
@Entity
@EntityListeners(com.example.QLPT.security_ATBM.ChuKySo.KyDuLieuListener.class) // lưu => ký, đọc => kiểm chữ ký số
@Table(name = "smart_cards", indexes = {
        @Index(name = "idx_smart_cards_tenant", columnList = "tenant_id"),
        @Index(name = "idx_smart_cards_room", columnList = "room_id"),
        @Index(name = "idx_smart_cards_status", columnList = "status")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SmartCard implements com.example.QLPT.security_ATBM.ChuKySo.CoChuKy {
    // ===== CHỮ KÝ SỐ RSA-2048 (chống sửa thẳng trong DB) =====
    @Column(name = "chu_ky", columnDefinition = "TEXT")
    private String chuKy;
    @Transient
    private boolean biSua; // đọc lên sai chữ ký

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String cardUid;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private User tenant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contract_id")
    private Contract contract;

    // ===== Bản sao thông tin đã ghi lên thẻ (AES trên chip, AES-256 trong DB) =====
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class)
    private String holderName;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Date.class) // Mã hóa AES-256
    private LocalDate dateOfBirth;
    private String roomNumber;
    private LocalDate issuedDate;   // Ngày đăng ký
    private LocalDate expiryDate;   // Hạn sử dụng

    // ===== Khóa công khai RSA-1024 của thẻ (hex) =====
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    @Column(columnDefinition = "TEXT", nullable = false)
    private String publicKeyModulus;
    @Convert(converter = com.example.QLPT.security_ATBM.AES_256_Data.AES_256_Data.class) // Mã hóa AES-256
    @Column(nullable = false, columnDefinition = "TEXT")
    private String publicKeyExponent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enum.CardStatus status;

    // ===== Ảnh (bản đầy đủ lưu server, bản nén <3KB nằm trên thẻ) =====
    private String photoPath;
    @Builder.Default
    private Integer photoVersion = 0;
    private LocalDateTime photoUpdatedAt;
    private LocalDateTime photoPurgedAt;
    /** SHA-256 của đúng bản ảnh nén đã ghi xuống chip: mỗi lần đọc chip server so lại để phát hiện ảnh bị thay. */
    @Column(length = 64)
    private String chipPhotoHash;

    /** true = hồ sơ người thuê đã đổi nhưng chưa ghi được xuống chip (thẻ không nằm trên đầu đọc). */
    private Boolean chipSyncPending;

    /** true = admin đã mở khóa thẻ nhưng PIN trên chip còn bị khóa: lần tới thẻ cắm vào cây, server tự gỡ khóa PIN trên chip. */
    private Boolean pinUnblockPending;

    /** SHA-256 vùng dữ liệu offline đã ghi xuống chip (đổi => ghi lại khi thẻ cắm vào cây). */
    @Column(length = 64)
    private String offlineDataHash;

    /** BCrypt của PIN NGẪU NHIÊN ban đầu (dùng làm 1 lớp xác minh khi tự đặt lại PIN). Không lưu PIN thật. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(length = 100)
    private String initialPinHash;

    /**
     * Thanh toán (trừ tiền) có cần OTP gửi về điện thoại không – người thuê tự bật/tắt trong app.
     * Bật (mặc định, null = bật): OTP + nhập lại PIN. Tắt: chỉ cần nhập lại PIN. Nạp tiền LUÔN cần OTP.
     */
    private Boolean paymentOtpRequired;

    /**
     * Chức năng người thuê ỦY QUYỀN cho thẻ chạy khi MẤT SERVER (bitmask, xem CardCrypto.OFF_*).
     * null = mặc định: mọi chức năng trừ thanh toán. Server ghi xuống chip (lệnh có chữ ký) khi thẻ cắm vào cây.
     */
    private Integer offlineFlags;

    /** Cờ ủy quyền đã ghi thật vào chip (để app báo "chip chưa cập nhật"). */
    private Integer offlineChipFlags;

    /** Số lần tự đặt lại PIN sai liên tiếp (>= 5 => khóa, phải nhờ chủ trọ). */
    private Integer pinResetFailures;

    @Builder.Default
    private Integer infoVersion = 0;

    // ===== Đổi chủ phòng =====
    private Long previousOwnerId;
    private LocalDateTime ownerChangedAt;

    private Integer lastKnownBalance;
    private LocalDateTime lastSeenAt;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Các trường được ký số. */
    @Override
    public String noiDungKy() {
        return com.example.QLPT.security_ATBM.ChuKySo.KyDuLieu.noi(cardUid, tenant == null ? null : tenant.getId(), holderName, dateOfBirth, roomNumber, issuedDate, expiryDate,
                publicKeyModulus, publicKeyExponent, status, paymentOtpRequired, offlineFlags);
    }

    /** Bị sửa => chặn luôn (khóa / thẻ dùng cho mật mã). */
    @Override
    public boolean chanKhiBiSua() {
        return true;
    }
}
