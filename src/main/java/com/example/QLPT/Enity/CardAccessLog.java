package com.example.QLPT.Enity;

import com.example.QLPT.Enity.Enum.Enum;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Nhật ký quẹt thẻ: ra vào cổng, mở tủ bưu kiện, mượn/trả vật dụng chung. */
@Entity
@Table(name = "card_access_logs", indexes = {
        @Index(name = "idx_card_access_card_time", columnList = "card_id, created_at"),
        @Index(name = "idx_card_access_tenant_time", columnList = "tenant_id, created_at")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CardAccessLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", nullable = false)
    private SmartCard card;

    // Lưu thẳng tenantId để truy vấn lịch sử của người thuê không cần JOIN
    private Long tenantId;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private Enum.CardAccessAction action;

    private String deviceId;
    private Boolean granted;
    private String reason;
    private String note;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;
}
