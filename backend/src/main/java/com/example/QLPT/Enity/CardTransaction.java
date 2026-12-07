package com.example.QLPT.Enity;

import com.example.QLPT.Enity.Enum.Enum;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Giao dịch ví trên thẻ (nạp / trừ), kèm biên lai MAC do chip ký để đối soát. */
@Entity
@Table(name = "card_transactions", indexes = {
        @Index(name = "idx_card_tx_card_time", columnList = "card_id, created_at"),
        @Index(name = "idx_card_tx_tenant_time", columnList = "tenant_id, created_at")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CardTransaction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", nullable = false)
    private SmartCard card;

    private Long tenantId;

    @Enumerated(EnumType.STRING)
    @Column(length = 8)
    private Enum.CardTransactionType type;

    private Integer amount;
    private Integer balanceAfter;

    @Column(length = 512)
    private String receiptMac;   // Chữ ký RSA (hex) của chip trên biên lai (tên cột giữ nguyên cho app)
    private Boolean macValid;    // Server kiểm chữ ký bằng public key thẻ => true nếu biên lai do chính chip ký
    private Integer chipTxCounter; // Bộ đếm giao dịch trong chip (chỉ tăng) – đối soát mất / chèn giao dịch

    private String description;
    private String performedBy;  // Email người thao tác

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
