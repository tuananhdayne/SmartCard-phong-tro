package com.example.QLPT.Repository;

import com.example.QLPT.Enity.ItemLoan;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ItemLoanRepository extends JpaRepository<ItemLoan, Long> {

    @Query("select count(l) from ItemLoan l where l.item.id = :itemId and l.returnedAt is null")
    long countOpenOf(@Param("itemId") Long itemId);

    java.util.Optional<ItemLoan> findByOfflineRef(String offlineRef);

    /** Đồ đang được mượn trong 1 khu trọ (kèm thẻ để chủ trọ biết ai mượn). */
    @Query("select l from ItemLoan l join fetch l.item i join fetch l.card where i.property.id = :propertyId and l.returnedAt is null order by l.borrowedAt")
    List<ItemLoan> findOpenOfProperty(@Param("propertyId") Long propertyId);

    /** Đồ thẻ này đang mượn (chưa trả). */
    @Query("select l from ItemLoan l join fetch l.item where l.card.id = :cardId and l.returnedAt is null order by l.borrowedAt")
    List<ItemLoan> findOpenOfCard(@Param("cardId") Long cardId);

    /** Lịch sử mượn / trả của thẻ, mới nhất trước. */
    @Query("select l from ItemLoan l join fetch l.item where l.card.id = :cardId order by l.borrowedAt desc")
    List<ItemLoan> findHistoryOfCard(@Param("cardId") Long cardId, Pageable page);
}
