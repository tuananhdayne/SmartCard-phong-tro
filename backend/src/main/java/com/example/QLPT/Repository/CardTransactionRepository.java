package com.example.QLPT.Repository;

import com.example.QLPT.Enity.CardTransaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CardTransactionRepository extends JpaRepository<CardTransaction, Long> {

    Slice<CardTransaction> findByCardIdOrderByCreatedAtDesc(Long cardId, Pageable pageable);

    Slice<CardTransaction> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);

    /** Biên lai chip đã ghi chưa (bộ đếm giao dịch của chip chỉ tăng) – chống gửi trùng giao dịch offline. */
    boolean existsByCardIdAndChipTxCounter(Long cardId, Integer chipTxCounter);
}
