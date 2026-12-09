package com.example.QLPT.Funsion.User.Pay;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Repository.InvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class PayService {

    private final InvoiceRepository invoiceRepository;
    private final com.example.QLPT.Security.KiemQuyenSoHuu soHuu; // chỉ hóa đơn của chính mình

    @Value("${payment.bank-id:MB}")
    private String bankId;

    @Value("${payment.account-no:0356196602}")
    private String accountNo;

    @Value("${payment.account-name:QUACH VAN KHAI}")
    private String accountName;

    private final FcmNotificationService fcmNotificationService;
    private final com.example.QLPT.Repository.PaymentRepository paymentRepository;

    /**
     * API Key cấu hình ở SePay (Webhook → Xác thực: API Key). SePay gửi header "Authorization: Apikey <key>".
     * Để trống => TỪ CHỐI mọi webhook: endpoint này public, không có key thì ai cũng gạch nợ được hóa đơn.
     */
    @Value("${payment.sepay-webhook-api-key:}")
    private String sepayWebhookApiKey;

    /** So khớp header Authorization với API Key (thời gian hằng, không lộ độ dài khớp). */
    public boolean isAuthorizedWebhook(String authorizationHeader) {
        if (sepayWebhookApiKey == null || sepayWebhookApiKey.isBlank()) {
            log.warn("Từ chối webhook SePay: chưa cấu hình payment.sepay-webhook-api-key");
            return false;
        }
        if (authorizationHeader == null) return false;
        String expected = "Apikey " + sepayWebhookApiKey.trim();
        return java.security.MessageDigest.isEqual(
                expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                authorizationHeader.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    // 1. Tạo thông tin VietQR cho hóa đơn
    public PayDTO.VietQRResponse generateVietQR(Long invoiceId) {
        Invoice invoice = soHuu.hoaDonNguoiThue(invoiceId);

        if (invoice.getStatus() == Enum.InvoiceStatus.PAID) {
            throw new RuntimeException("Hóa đơn này đã được thanh toán!");
        }

        String transferContent = invoice.getPaymentCode();

        String qrUrl = String.format(
                "https://img.vietqr.io/image/%s-%s-compact2.png?amount=%s&addInfo=%s&accountName=%s",
                bankId,
                accountNo,
                conLai(invoice).toPlainString(),
                transferContent,
                accountName.replace(" ", "%20")
        );

        return PayDTO.VietQRResponse.builder()
                .invoiceId(invoiceId)
                .qrUrl(qrUrl)
                .bankId(bankId)
                .accountNo(accountNo)
                .accountName(accountName)
                .amount(conLai(invoice))
                .transferContent(transferContent)
                .build();
    }

    /** Số còn phải trả = tổng − đã trả (không âm). */
    static BigDecimal conLai(Invoice i) {
        BigDecimal total = i.getTotalAmount() == null ? BigDecimal.ZERO : i.getTotalAmount();
        BigDecimal paid = i.getPaidAmount() == null ? BigDecimal.ZERO : i.getPaidAmount();
        return total.subtract(paid).max(BigDecimal.ZERO);
    }

    // 2. Xử lý Webhook từ SePay khi có tiền vào
    @Transactional
    public void processSePayWebhook(PayDTO.SePayWebhookRequest request) {
        System.out.println("========== BẮT ĐẦU XỬ LÝ WEBHOOK SEPAY ==========");
        System.out.println("1. Tiền vào: " + request.getAmountIn());
        System.out.println("1. Nội dung gốc: " + request.getTransactionContent());

        log.info("Nhận Webhook từ SePay: Tiền vào = {}, Nội dung = {}", request.getAmountIn(), request.getTransactionContent());

        if (request.getTransferType() != null && !"in".equalsIgnoreCase(request.getTransferType().trim())) {
            log.info("Bỏ qua webhook SePay: giao dịch tiền RA (transferType={})", request.getTransferType());
            return;
        }
        if (request.getAccountNumber() != null && !request.getAccountNumber().trim().equals(accountNo)) {
            log.warn("Bỏ qua webhook SePay: tài khoản {} không phải tài khoản nhận tiền của hệ thống", request.getAccountNumber());
            return;
        }
        if (request.getAmountIn() == null || request.getAmountIn().compareTo(BigDecimal.ZERO) <= 0) {
            System.out.println("-> LỖI 1: Số tiền không hợp lệ (null hoặc <= 0). Hủy bỏ.");
            System.out.println("===================================================");
            return;
        }

        // Đề phòng transactionContent null gây lỗi NullPointerException
        String rawContent = request.getTransactionContent() != null ? request.getTransactionContent() : "";
        String content = rawContent.toUpperCase();
        System.out.println("2. Nội dung sau khi in hoa: " + content);

        // Đã sửa Regex: HD + đúng 6 ký tự (Chữ cái in hoa hoặc số)
        Pattern pattern = Pattern.compile("(HD[A-Z0-9]{6})");
        Matcher matcher = pattern.matcher(content);

        if (matcher.find()) {
            String paymentCode = matcher.group(1);
            System.out.println("3. THÀNH CÔNG: Đã bóc tách được mã Hóa Đơn từ nội dung -> " + paymentCode);

            Optional<Invoice> invoiceOpt = invoiceRepository.findByPaymentCode(paymentCode);

            if (invoiceOpt.isPresent()) {
                Invoice invoice = invoiceOpt.get();
                System.out.println("4. THÀNH CÔNG: Đã tìm thấy Hóa Đơn trong DB! (ID Hóa Đơn: " + invoice.getId() + ")");
                System.out.println("   + Tiền cần thanh toán (DB): " + invoice.getTotalAmount());
                System.out.println("   + Tiền khách chuyển (SePay): " + request.getAmountIn());

                // SePay gửi lại cùng giao dịch (retry) => không cộng tiền 2 lần
                String maGiaoDich = request.getId() != null ? "SEPAY-" + request.getId()
                        : request.getReferenceCode() != null ? "SEPAY-REF-" + request.getReferenceCode() : null;
                if (maGiaoDich != null && paymentRepository.existsByTransactionId(maGiaoDich)) {
                    log.info("Bỏ qua webhook SePay trùng: {}", maGiaoDich);
                    return;
                }
                // Mọi khoản tiền vào đều được ghi lại (không mất dấu) và cộng dồn vào số đã trả
                boolean daTraTruoc = invoice.getStatus() == Enum.InvoiceStatus.PAID;
                BigDecimal daTra = (invoice.getPaidAmount() == null ? BigDecimal.ZERO : invoice.getPaidAmount()).add(request.getAmountIn());
                invoice.setPaidAmount(daTra);
                java.time.LocalDateTime now = java.time.LocalDateTime.now();
                invoice.setUpdatedAt(now);
                paymentRepository.save(com.example.QLPT.Enity.Payment.builder().invoice(invoice)
                        .transactionId(maGiaoDich != null ? maGiaoDich : "SEPAY-" + now)
                        .amountPaid(request.getAmountIn()).paymentMethod("BANK_TRANSFER").paymentTime(now).createdAt(now)
                        .transferContent(rawContent.length() > 255 ? rawContent.substring(0, 255) : rawContent).build());
                int compareResult = daTra.compareTo(invoice.getTotalAmount());
                System.out.println("5. Đã trả cộng dồn: " + daTra + " (>= tổng là đủ)");

                if (daTraTruoc) {
                    invoiceRepository.save(invoice);
                    log.warn("Hóa đơn {} đã PAID nhưng nhận thêm {} – cần hoàn tiền", paymentCode, request.getAmountIn());
                } else if (compareResult >= 0) {
                    invoice.setStatus(Enum.InvoiceStatus.PAID);
                    invoiceRepository.save(invoice);
                    System.out.println("6. CHÍNH THỨC THÀNH CÔNG: Đã cập nhật trạng thái hóa đơn thành PAID!");
                    log.info("Đã thanh toán tự động thành công cho hóa đơn mã: {}", paymentCode);

                    // THÊM ĐOẠN NÀY ĐỂ BẮN THÔNG BÁO KHI SEPAY NHẬN TIỀN VÀ GẠCH NỢ TỰ ĐỘNG
                    if (invoice.getContract().getTenant().getFcmToken() != null) {
                        fcmNotificationService.sendPushNotification(
                                invoice.getContract().getTenant().getFcmToken(),
                                "Thanh toán tự động thành công",
                                "Hệ thống đã nhận được " + request.getAmountIn() + " VNĐ qua chuyển khoản. Hóa đơn kỳ " + invoice.getBillingCycle() + " đã được gạch nợ!"
                        );
                    }

                } else {
                    // Chuyển thiếu: ghi nhận phần đã trả, hóa đơn còn nợ phần còn lại (QR/thẻ lần sau chỉ thu phần còn lại)
                    invoice.setStatus(Enum.InvoiceStatus.PARTIALLY_PAID);
                    invoiceRepository.save(invoice);
                    log.warn("Khách chuyển thiếu. Cần: {}, đã trả cộng dồn: {}", invoice.getTotalAmount(), daTra);
                }
            } else {
                System.out.println("-> LỖI 3: Tìm thấy mã [" + paymentCode + "] nhưng KHÔNG có trong Database!");
                log.warn("Nhận được tiền nhưng không tìm thấy mã hóa đơn {} trong hệ thống!", paymentCode);
            }
        } else {
            System.out.println("-> LỖI 4: Regex không tìm thấy mã (HDxxxxxx) trong nội dung chuyển khoản!");
            log.warn("Không tìm thấy cú pháp hóa đơn (HD...) trong nội dung: {}", content);
        }
        System.out.println("========== KẾT THÚC XỬ LÝ WEBHOOK SEPAY ==========");
    }
}