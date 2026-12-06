package com.example.QLPT.Enity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Vật dụng dùng chung của khu trọ (thang, bơm xe, bộ dụng cụ…). Người thuê mượn / trả ở máy quẹt
 * bằng cách CHỌN trong danh sách này (không gõ tay). Số lượng còn = quantity - số lượt đang mượn.
 */
@Entity
@Table(name = "shared_items", uniqueConstraints = @UniqueConstraint(
        name = "uk_shared_item_name", columnNames = {"property_id", "name"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SharedItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false)
    private Integer quantity;

    @Builder.Default
    private Boolean active = true;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
