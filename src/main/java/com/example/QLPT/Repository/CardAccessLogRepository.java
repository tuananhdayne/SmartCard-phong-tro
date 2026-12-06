package com.example.QLPT.Repository;

import com.example.QLPT.Enity.CardAccessLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface CardAccessLogRepository extends JpaRepository<CardAccessLog, Long> {

    Slice<CardAccessLog> findByCardIdOrderByCreatedAtDesc(Long cardId, Pageable pageable);

    Slice<CardAccessLog> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM CardAccessLog l WHERE l.createdAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") LocalDateTime cutoff);
}
