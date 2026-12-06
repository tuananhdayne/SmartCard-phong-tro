package com.example.QLPT.Repository;

import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SmartCardRepository extends JpaRepository<SmartCard, Long> {

    Optional<SmartCard> findByCardUid(String cardUid);

    // Slice (không COUNT(*)) + EntityGraph (tránh N+1) cho danh sách cuộn vô hạn
    @EntityGraph(attributePaths = {"tenant", "room", "room.property"})
    @Query("SELECT c FROM SmartCard c WHERE c.room.property.landlord.email = :email " +
            "AND (:status IS NULL OR c.status = :status) ORDER BY c.updatedAt DESC")
    Slice<SmartCard> findForLandlord(@Param("email") String email,
                                     @Param("status") Enum.CardStatus status,
                                     Pageable pageable);

    @EntityGraph(attributePaths = {"tenant", "room", "room.property", "room.property.landlord"})
    @Query("SELECT c FROM SmartCard c WHERE c.id = :id")
    Optional<SmartCard> findDetailById(@Param("id") Long id);

    List<SmartCard> findByRoomIdAndStatusIn(Long roomId, Collection<Enum.CardStatus> statuses);

    List<SmartCard> findByTenantIdAndStatusIn(Long tenantId, Collection<Enum.CardStatus> statuses);

    @EntityGraph(attributePaths = {"room", "room.property"})
    Optional<SmartCard> findFirstByTenantEmailAndStatusInOrderByCreatedAtDesc(String email, Collection<Enum.CardStatus> statuses);

    List<SmartCard> findByPhotoPathIsNotNullAndPhotoUpdatedAtBefore(LocalDateTime cutoff);

    /** Thẻ đang khóa / đã thu hồi – máy quẹt giữ danh sách này để chặn khi mất kết nối server. */
    List<SmartCard> findByStatusIn(Collection<Enum.CardStatus> statuses);
}
