package com.example.QLPT.Repository;

import com.example.QLPT.Enity.SharedItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SharedItemRepository extends JpaRepository<SharedItem, Long> {

    List<SharedItem> findByPropertyIdAndActiveTrueOrderByNameAsc(Long propertyId);

    boolean existsByPropertyId(Long propertyId);

    List<SharedItem> findByActiveTrueOrderByNameAsc();

    java.util.Optional<SharedItem> findByPropertyIdAndNameIgnoreCase(Long propertyId, String name);

    /** Số lượt đang mượn (chưa trả) của từng vật dụng trong khu trọ: [itemId, count]. */
    @Query("select l.item.id, count(l) from ItemLoan l where l.item.property.id = :propertyId and l.returnedAt is null group by l.item.id")
    List<Object[]> countOpenLoans(@Param("propertyId") Long propertyId);
}
