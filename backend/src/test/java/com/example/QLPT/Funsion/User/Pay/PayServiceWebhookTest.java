package com.example.QLPT.Funsion.User.Pay;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Enity.User;
import com.example.QLPT.Repository.InvoiceRepository;
import com.example.QLPT.Security.KiemQuyenSoHuu;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Webhook SePay là endpoint public: phải có API Key, chỉ gạch nợ khi tiền VÀO đúng tài khoản và đủ số tiền. */
class PayServiceWebhookTest {

    private static final String ACCOUNT = "0356196602";
    private InvoiceRepository invoices;
    private com.example.QLPT.Repository.PaymentRepository payments;
    private PayService pay;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        invoices = mock(InvoiceRepository.class);
        payments = mock(com.example.QLPT.Repository.PaymentRepository.class);
        pay = new PayService(invoices, mock(KiemQuyenSoHuu.class), mock(FcmNotificationService.class), payments);
        ReflectionTestUtils.setField(pay, "accountNo", ACCOUNT);
        ReflectionTestUtils.setField(pay, "sepayWebhookApiKey", "test-sepay-key-123");

        Contract contract = new Contract();
        contract.setTenant(new User());
        invoice = new Invoice();
        invoice.setId(1L);
        invoice.setContract(contract);
        invoice.setTotalAmount(new BigDecimal("2500000"));
        invoice.setPaymentCode("HDABC123");
        invoice.setStatus(Enum.InvoiceStatus.UNPAID);
        when(invoices.findByPaymentCode("HDABC123")).thenReturn(Optional.of(invoice));
    }

    private static PayDTO.SePayWebhookRequest req(String type, String account, String amount) {
        PayDTO.SePayWebhookRequest r = new PayDTO.SePayWebhookRequest();
        r.setTransferType(type);
        r.setAccountNumber(account);
        r.setAmountIn(new BigDecimal(amount));
        r.setTransactionContent("NGUYEN VAN A HDABC123 tien phong");
        return r;
    }

    @Test
    void webhookRejectedWhenApiKeyNotConfigured() {
        ReflectionTestUtils.setField(pay, "sepayWebhookApiKey", "");
        assertFalse(pay.isAuthorizedWebhook("Apikey anything"));
        assertFalse(pay.isAuthorizedWebhook(null));
    }

    @Test
    void webhookNeedsExactApiKey() {
        assertFalse(pay.isAuthorizedWebhook(null));
        assertFalse(pay.isAuthorizedWebhook("Apikey wrong"));
        assertFalse(pay.isAuthorizedWebhook("test-sepay-key-123")); // thiếu tiền tố "Apikey "
        assertTrue(pay.isAuthorizedWebhook("Apikey test-sepay-key-123"));
    }

    @Test
    void outgoingTransferDoesNotPayInvoice() {
        pay.processSePayWebhook(req("out", ACCOUNT, "2500000"));
        verify(invoices, never()).save(any());
        assertEquals(Enum.InvoiceStatus.UNPAID, invoice.getStatus());
    }

    @Test
    void transferToOtherAccountDoesNotPayInvoice() {
        pay.processSePayWebhook(req("in", "9999999999", "2500000"));
        verify(invoices, never()).save(any());
    }

    @Test
    void underpaymentIsRecordedAsPartialThenCompletes() {
        pay.processSePayWebhook(req("in", ACCOUNT, "1000000"));
        assertEquals(Enum.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus()); // chưa đủ: không PAID
        assertEquals(0, new BigDecimal("1000000").compareTo(invoice.getPaidAmount()));
        assertEquals(0, new BigDecimal("1500000").compareTo(PayService.conLai(invoice)));
        verify(payments, times(1)).save(any()); // tiền đã nhận không mất dấu

        pay.processSePayWebhook(req("in", ACCOUNT, "1500000"));
        assertEquals(Enum.InvoiceStatus.PAID, invoice.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(PayService.conLai(invoice)));
        verify(payments, times(2)).save(any());
    }

    @Test
    void outgoingTransferRecordsNoPayment() {
        pay.processSePayWebhook(req("out", ACCOUNT, "2500000"));
        verify(payments, never()).save(any());
    }

    @Test
    void incomingFullPaymentMarksInvoicePaid() {
        pay.processSePayWebhook(req("in", ACCOUNT, "2500000"));
        verify(invoices).save(invoice);
        assertEquals(Enum.InvoiceStatus.PAID, invoice.getStatus());
    }

    @Test
    void retriedWebhookIsNotCountedTwice() {
        PayDTO.SePayWebhookRequest r = req("in", ACCOUNT, "1000000");
        r.setId(777L);
        pay.processSePayWebhook(r);
        assertEquals(Enum.InvoiceStatus.PARTIALLY_PAID, invoice.getStatus());
        when(payments.existsByTransactionId("SEPAY-777")).thenReturn(true); // đã ghi
        pay.processSePayWebhook(r);                                         // SePay gửi lại
        assertEquals(0, new BigDecimal("1000000").compareTo(invoice.getPaidAmount()));
        verify(payments, times(1)).save(any());
    }
}
