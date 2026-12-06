package com.example.QLPT.Enity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** LỊCH SỬ MƯỢN / TRẢ vật dụng chung: 1 dòng = 1 lượt mượn (returnedAt = null => đang mượn). */
@Entity
@Table(name = "item_loans", indexes = {
        @Index(name = "idx_item_loans_card", columnList = "card_id"),
        @Index(name = "idx_item_loans_item", columnList = "item_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ItemLoan {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private SharedItem item;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_id", nullable = false)
    private SmartCard card;

    private Long tenantId;

    @Column(nullable = false)
    private LocalDateTime borrowedAt;
    private String borrowDevice;

    /** Mã do máy quẹt sinh khi mượn lúc OFFLINE (để lượt trả offline tham chiếu tới). */
    @Column(length = 40, unique = true)
    private String offlineRef;

    private LocalDateTime returnedAt;
    private String returnDevice;
}
