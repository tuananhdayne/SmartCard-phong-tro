package com.example.QLPT.Repository;

import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface ContractRepository extends JpaRepository<Contract, Long> {
    List<Contract> findByTenantId(Long tenantId);
    Optional<Contract> findByRoomIdAndStatus(Long roomId, Enum.ContractStatus status);
    List<Contract> findByTenantIdAndStatus(Long tenantId, Enum.ContractStatus status);

    // ===== Truy vấn GỘP: 1 câu SQL thay vì 1 câu cho mỗi phòng / mỗi người =====
    @Query("select c from Contract c join fetch c.room r join fetch c.tenant where r.property.id in :propertyIds and c.status = :status")
    List<Contract> findByPropertyIdsAndStatus(@Param("propertyIds") Collection<Long> propertyIds, @Param("status") Enum.ContractStatus status);

    @Query("select c from Contract c join fetch c.room r left join fetch r.property where c.status = :status")
    List<Contract> findAllByStatusFetchRoom(@Param("status") Enum.ContractStatus status);
}
