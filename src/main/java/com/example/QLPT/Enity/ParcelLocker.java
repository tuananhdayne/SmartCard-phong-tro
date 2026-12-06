package com.example.QLPT.Enity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Tủ bưu kiện của khu trọ. Chủ trọ đăng ký tủ (số tủ) và giao cho người thuê;
 * người thuê quẹt thẻ + PIN ở máy quẹt, bấm "Mở tủ" => mở ĐÚNG tủ của mình.
 */
@Entity
@Table(name = "parcel_lockers", uniqueConstraints = @UniqueConstraint(
        name = "uk_parcel_locker_number", columnNames = {"property_id", "locker_number"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ParcelLocker {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "property_id", nullable = false)
    private Property property;

    @Column(name = "locker_number", nullable = false, length = 10)
    private String lockerNumber;

    /** Người thuê được giao tủ (null = tủ trống). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private User tenant;

    private LocalDateTime assignedAt;

    @CreationTimestamp
    private LocalDateTime createdAt;
}
