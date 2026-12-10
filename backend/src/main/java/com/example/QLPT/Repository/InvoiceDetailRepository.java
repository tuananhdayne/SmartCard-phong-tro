package com.example.QLPT.Repository;


import com.example.QLPT.Enity.InvoiceDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface InvoiceDetailRepository extends JpaRepository<InvoiceDetail, Long> {
    List<InvoiceDetail> findByInvoiceId(Long invoiceId);

    List<InvoiceDetail> findByInvoiceIdIn(java.util.Collection<Long> invoiceIds);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from InvoiceDetail d where d.invoice.id = :invoiceId")
    void deleteByInvoiceId(@org.springframework.data.repository.query.Param("invoiceId") Long invoiceId);
}
