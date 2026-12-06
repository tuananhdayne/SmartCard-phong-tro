package com.example.QLPT.Repository;

import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    List<Invoice> findByContractId(Long contractId);

    List<Invoice> findByStatus(Enum.InvoiceStatus status);

    // Tìm hóa đơn theo Hợp đồng và Tháng/Năm (VD: "10-2026")
    Optional<Invoice> findByContractIdAndBillingCycle(Long contractId, String billingCycle);
    Optional<Invoice> findByPaymentCode(String paymentCode);

    // ===== Truy vấn GỘP (tránh N+1 / findAll() rồi lọc trong RAM) =====
    @Query("select i from Invoice i where i.contract.id in :contractIds and i.billingCycle = :cycle")
    List<Invoice> findByContractIdsAndBillingCycle(@Param("contractIds") Collection<Long> contractIds, @Param("cycle") String cycle);

    @Query("select i from Invoice i where i.contract.id in :contractIds and i.status = :status")
    List<Invoice> findByContractIdsAndStatus(@Param("contractIds") Collection<Long> contractIds, @Param("status") Enum.InvoiceStatus status);

    Optional<Invoice> findFirstByContractIdAndStatusOrderByIdAsc(Long contractId, Enum.InvoiceStatus status);
}
