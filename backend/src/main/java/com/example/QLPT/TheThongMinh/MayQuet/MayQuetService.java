package com.example.QLPT.TheThongMinh.MayQuet;

import com.example.QLPT.Enity.Contract;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.Invoice;
import com.example.QLPT.Enity.ItemLoan;
import com.example.QLPT.Enity.Payment;
import com.example.QLPT.Enity.SharedItem;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.ContractRepository;
import com.example.QLPT.Repository.InvoiceRepository;
import com.example.QLPT.Repository.ItemLoanRepository;
import com.example.QLPT.Repository.PaymentRepository;
import com.example.QLPT.Repository.SharedItemRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeException;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardWalletService;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import com.example.QLPT.TheThongMinh.Kiosk.KioskDTO;
import com.example.QLPT.TheThongMinh.Kiosk.KioskService;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayDTO;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MÁY QUẸT THẺ (máy chủ trung gian giữa người dùng và server).
 * Máy quẹt là THIẾT BỊ TIN CẬY: mọi request ký HMAC (CardGatewayAuthFilter), không dùng JWT người dùng.
 * Quy trình: cho thẻ vào -> nhập PIN (chip tự kiểm) -> chọn chức năng.
 *  - Ra/vào, tủ bưu kiện, mượn/trả: PIN + chữ ký RSA của chip trên challenge của server.
 *  - Nạp tiền / thanh toán: PIN (chip) + OTP lớp 2 do server gửi về điện thoại người thuê
 *    + lệnh có chữ ký server trên nonce mới của chip; số dư nằm trong chip, chip tự cộng/trừ.
 */
@Service
@RequiredArgsConstructor
public class MayQuetService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MayQuetService.class);

    /** Mở cổng (gộp vào/ra) · mở tủ bưu kiện của chính mình. Mượn / trả đồ đi qua /items/borrow|return (chọn từ danh mục). */
    static final Set<String> ACTIONS = Set.of("GATE_OPEN", "LOCKER_OPEN");

    private final CardBridgeClient bridge;
    private final SmartCardRepository cardRepository;
    private final KioskService kiosk;
    private final CardGatewayService gateway;
    private final com.example.QLPT.TheThongMinh.PinThe.CardPinService pinService;
    private final com.example.QLPT.TheThongMinh.TuBuuKien.ParcelLockerService lockerService;
    private final CardSecureChannel secure;
    private final CardWalletService walletService;
    private final ContractRepository contractRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final SharedItemRepository itemRepository;
    private final ItemLoanRepository loanRepository;
    private final com.example.QLPT.TheThongMinh.MaCua.DoorCodeService doorCode;
    private final com.example.QLPT.Repository.CardAccessLogRepository accessLogRepository;
    private final com.example.QLPT.TheThongMinh.DoDung.SharedItemService sharedItems;
    private final com.example.QLPT.Repository.CardTransactionRepository cardTxRepository;
    private final CardCrypto crypto;

    /** Đơn vị tiền trên chip: 1 = 1.000đ (số dư chip tối đa 30.000 = 30 triệu). */
    static final int DON_VI = 1000;
    /** Hóa đơn chưa thanh toán xong. */
    private static final Set<Enum.InvoiceStatus> CHUA_TRA = Set.of(
            Enum.InvoiceStatus.UNPAID, Enum.InvoiceStatus.PARTIALLY_PAID, Enum.InvoiceStatus.OVERDUE);

    /** Các thẻ đang có trong khay đầu đọc (giả lập nhiều thẻ) + chủ thẻ theo hệ thống. */
    @Transactional(readOnly = true)
    public Map<String, Object> cardsInReader() {
        JsonNode s = bridge.slots();
        List<Map<String, Object>> list = new ArrayList<>();
        for (JsonNode slot : s.path("slots")) {
            Map<String, Object> m = info(slot.path("cardUid").asText());
            m.put("chipState", slot.path("state").asText(""));
            list.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("active", s.path("active").asText(null));
        out.put("cards", list);
        return out;
    }

    /**
     * Máy quẹt dò đầu đọc (gọi liên tục ~1 giây/lần): có thẻ cắm không, thẻ của ai, lượt cắm thứ mấy.
     * insertSeq đổi = vừa cắm / rút thẻ => máy quẹt mở phiên mới hoặc kết thúc phiên cũ.
     */
    @Transactional
    public Map<String, Object> reader() {
        JsonNode s = bridge.status();
        boolean present = s.path("cardPresent").asBoolean(false) && !s.path("cardUid").asText("").isBlank();
        if (present && dongBoKhoa(s.path("cardUid").asText(), s.path("cardState").asText(""))) {
            s = bridge.status(); // vừa ghi khóa / mở khóa xuống chip => đọc lại trạng thái chip
        }
        Map<String, Object> m = present ? info(s.path("cardUid").asText()) : new LinkedHashMap<>();
        // Trước khi nhập PIN, cây CHỈ hiện dữ liệu của THẺ (mã thẻ + trạng thái chip). Họ tên / phòng nằm
        // mã hóa trong chip, nhập đúng PIN mới đọc ra – không lấy từ database của server.
        m.remove("holderName");
        m.remove("roomNumber");
        m.remove("propertyName");
        m.put("cardPresent", present);
        m.put("insertSeq", s.path("insertSeq").asLong(0));
        m.put("doorCodeVersion", doorCode.version()); // đổi => máy quẹt tải mã cửa mới ngay
        // Dãy tủ đổi (chủ trọ thêm / xóa / giao tủ trong app) => số này đổi => cây tải lại sơ đồ tủ ngay
        m.put("lockerVersion", lockerService.layout().toString().hashCode());
        if (present) {
            m.put("chipState", s.path("cardState").asText(""));
            if (Boolean.TRUE.equals(m.get("registered"))) {
                m.put("pinTriesRemaining", bridge.cardStatus((String) m.get("cardUid")).path("pinTriesRemaining").asInt());
            }
        }
        return m;
    }

    /**
     * Trạm quẹt trong app (/api/kiosk) gọi sau khi người thuê nhập đúng PIN: đồng bộ khóa + ủy quyền offline
     * xuống chip giống máy quẹt C# (reader()). Trước đây chỉ máy quẹt C# làm việc này => demo chỉ dùng tablet thì
     * app người thuê báo "Chip chưa nhận cài đặt mới" mãi. Lỗi (đầu đọc bận, thẻ vừa rút) bỏ qua, lần sau thử lại.
     */
    @Transactional
    public void dongBoChip(String cardUid) {
        try {
            JsonNode s = bridge.status();
            String uid = s.path("cardUid").asText("");
            if (!s.path("cardPresent").asBoolean(false) || cardUid == null || !uid.equalsIgnoreCase(cardUid.trim())) return;
            dongBoKhoa(uid, s.path("cardState").asText(""));
        } catch (RuntimeException e) {
            // không chặn thao tác của người thuê
            log.warn("Đồng bộ chip {} chưa xong: {}", cardUid, e.toString());
        }
    }

    /**
     * ĐỒNG BỘ KHÓA SERVER -> CHIP mỗi khi thẻ nằm trong cây lúc có server (server là bên quyết định):
     *  - Server LOCKED / REVOKED mà chip chưa khóa => ghi KHÓA vào chip (lệnh ký bởi server). Từ đó kể cả khi
     *    máy quẹt mất kết nối server, chip vẫn từ chối PIN => cây không cho dùng thẻ.
     *  - Server ACTIVE (admin đã mở khóa) mà chip đang khóa / khóa PIN => gỡ khóa trên chip.
     *  - Chip khóa PIN (nhập sai hết lượt) mà server còn ACTIVE => khóa thẻ trên server + trong chip.
     * @return true nếu đã ghi xuống chip.
     */
    private boolean dongBoKhoa(String uid, String chipState) {
        SmartCard c = cardRepository.findByCardUid(uid.toUpperCase()).orElse(null);
        if (c == null || "BLANK".equals(chipState)) return false;
        String u = c.getCardUid();
        boolean chipKhoa = "LOCKED".equals(chipState);
        try {
            if (c.getStatus() != Enum.CardStatus.ACTIVE) {
                if (chipKhoa) return false;
                secure.admin(u, CardCrypto.INS_LOCK_CARD, payload -> bridge.lockCard(u, payload));
                return true;
            }
            if (Boolean.TRUE.equals(c.getPinUnblockPending()) || chipKhoa) {
                secure.admin(u, CardCrypto.INS_UNBLOCK_PIN, payload -> bridge.adminPin(u, false, payload));
                c.setPinUnblockPending(false);
                return true;
            }
            if (bridge.cardStatus(u).path("pinTriesRemaining").asInt(1) == 0) {
                c.setStatus(Enum.CardStatus.LOCKED);
                secure.admin(u, CardCrypto.INS_LOCK_CARD, payload -> bridge.lockCard(u, payload));
                return true;
            }
            return dongBoOffline(c);
        } catch (RuntimeException e) {
            // đầu đọc bận / thẻ vừa rút: lần dò sau thử lại
            log.warn("Đồng bộ chip {} chưa xong: {}", uid, e.toString());
        }
        return false;
    }

    /** Thẻ bị chip khóa PIN (nhập sai hết lượt) => khóa luôn trên server, chỉ admin mở. */
    private void khoaThe(String uid) {
        cardRepository.findByCardUid(uid == null ? "" : uid.trim().toUpperCase()).ifPresent(c -> {
            if (c.getStatus() == Enum.CardStatus.ACTIVE) {
                c.setStatus(Enum.CardStatus.LOCKED);
                cardRepository.save(c);
            }
        });
    }

    /** Sơ đồ tủ bưu kiện cho màn giả lập (không có tên người thuê). */
    public Object lockerLayout() {
        return Map.of("items", lockerService.layout());
    }

    /** Máy đẩy thẻ ra (người dùng bấm Rút thẻ / hết phiên / thẻ bị khóa). */
    public Map<String, Object> eject() {
        JsonNode r = bridge.ejectCard();
        return Map.of("ok", true, "insertSeq", r.path("insertSeq").asLong(0));
    }

    /**
     * Nhận thẻ đang nằm trong khe đầu đọc của máy. Máy KHÔNG tự lấy thẻ: thẻ cứng do người dùng cắm vào.
     * Gửi kèm cardUid thì phải đúng thẻ đang trong khe.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> insert(String cardUid) {
        String uid = bridge.status().path("cardUid").asText("");
        if (uid.isBlank()) throw new IllegalArgumentException("Chưa có thẻ nào trong khe đầu đọc – hãy cắm thẻ vào máy");
        if (cardUid != null && !cardUid.isBlank() && !cardUid.trim().equalsIgnoreCase(uid)) {
            throw new IllegalArgumentException("Thẻ trong khe là " + uid + ", không phải " + cardUid.trim().toUpperCase());
        }
        Map<String, Object> m = info(uid);
        if (!Boolean.TRUE.equals(m.get("registered"))) throw new IllegalArgumentException("Thẻ " + uid + " chưa được cấp trong hệ thống");
        m.put("pinTriesRemaining", bridge.cardStatus(uid).path("pinTriesRemaining").asInt());
        return m;
    }

    /** Nhập PIN: chip kiểm PIN rồi mới giải mã thông tin + ảnh + số dư (sai PIN => bridge trả số lần còn lại). */
    public KioskDTO.ReadChipResponse login(MayQuetDTO.PinRequest req) {
        requirePin(req == null ? null : req.getPin());
        SmartCard c = require(req.getCardUid());
        if (c.getStatus() == Enum.CardStatus.LOCKED) throw new IllegalArgumentException("Thẻ đang bị khóa – liên hệ admin để mở khóa");
        try {
            KioskDTO.ReadChipResponse r = kiosk.readChip(new KioskDTO.ReadChipRequest(req.getCardUid(), req.getPin().trim()));
            if (r.getBalance() != null) { // số dư chip vừa báo (app chỉ hiện khi thẻ còn trong cây)
                c.setLastKnownBalance(r.getBalance());
                cardRepository.save(c);
            }
            return r;
        } catch (CardBridgeException e) {
            if (e.getPinTriesRemaining() != null && e.getPinTriesRemaining() == 0) khoaThe(req.getCardUid());
            throw e;
        }
    }

    // ============================ THANH TOÁN HÓA ĐƠN ĐIỆN NƯỚC ============================
    /**
     * Hóa đơn chủ trọ ĐÃ CHỐT (chốt số điện nước => server tạo hóa đơn kỳ đó) mà phòng của thẻ chưa trả.
     * Số tiền trừ trên chip = tổng hóa đơn quy ra đơn vị 1.000đ (làm tròn lên).
     */
    @Transactional(readOnly = true)
    public Map<String, Object> invoices(String cardUid) {
        SmartCard c = require(cardUid);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Invoice i : hoaDonChuaTra(c)) list.add(hoaDon(i));
        return Map.of("items", list);
    }

    /** Bước 1: chọn hóa đơn => server tự tính số tiền, tạo yêu cầu thanh toán (OTP nếu người thuê bật). */
    @Transactional(readOnly = true)
    public CardGatewayDTO.WalletOtpResponse invoiceOtp(MayQuetDTO.InvoicePayRequest req, String terminalId) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        SmartCard c = require(req.getCardUid());
        Invoice inv = hoaDonCuaThe(c, req.getInvoiceId());
        return walletService.requestOtp(c, "DEBIT", soTienChip(inv),
                "Máy quẹt " + terminalId + " – hóa đơn kỳ " + inv.getBillingCycle());
    }

    /** Bước 2: đúng PIN (chip) + OTP => chip trừ số dư và ký biên lai => gạch nợ hóa đơn + lưu Payment. */
    @Transactional
    public Map<String, Object> invoicePay(MayQuetDTO.InvoicePayRequest req, String terminalId) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        requirePin(req.getPin());
        String otp = req.getOtp() == null ? "" : req.getOtp().trim();
        if (!otp.isEmpty() && !otp.matches("\\d{6}")) throw new IllegalArgumentException("Mã xác nhận (OTP) gồm 6 chữ số");
        SmartCard c = require(req.getCardUid());
        Invoice inv = hoaDonCuaThe(c, req.getInvoiceId());
        int amount = soTienChip(inv);
        CardGatewayDTO.WalletReceiptResponse r = walletService.executeViaBridge(c, "DEBIT", amount, req.getRequestId(), otp,
                req.getPin().trim(), "Thanh toán hóa đơn điện nước kỳ " + inv.getBillingCycle() + " (HĐ #" + inv.getId() + ")",
                "Máy quẹt " + terminalId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("invoiceId", inv.getId());
        out.put("billingCycle", inv.getBillingCycle());
        out.put("amount", amount);
        out.put("balance", r.getBalance());
        if (!Boolean.TRUE.equals(r.getMacValid())) {
            // Chip đã trừ nhưng chữ ký biên lai sai: giữ nguyên giao dịch đã ghi để đối soát, KHÔNG gạch nợ
            out.put("paid", false);
            out.put("message", "Biên lai từ chip không hợp lệ – hóa đơn CHƯA được gạch nợ, liên hệ chủ trọ đối soát");
            return out;
        }
        LocalDateTime now = LocalDateTime.now();
        BigDecimal thuLanNay = conLai(inv);
        inv.setPaidAmount(inv.getTotalAmount());
        inv.setStatus(Enum.InvoiceStatus.PAID);
        inv.setUpdatedAt(now);
        invoiceRepository.save(inv);
        paymentRepository.save(Payment.builder()
                .invoice(inv).transactionId("CARD-" + r.getTransactionId()).amountPaid(thuLanNay)
                .paymentMethod("SMART_CARD").paymentTime(now).createdAt(now)
                .transferContent("Thẻ " + c.getCardUid() + " – máy quẹt " + terminalId).build());
        out.put("paid", true);
        out.put("message", "Đã thanh toán hóa đơn kỳ " + inv.getBillingCycle());
        return out;
    }

    private List<Invoice> hoaDonChuaTra(SmartCard c) {
        Contract ct = hopDong(c);
        if (ct == null) return List.of();
        return invoiceRepository.findByContractId(ct.getId()).stream()
                .filter(i -> i.getStatus() != null && CHUA_TRA.contains(i.getStatus()) && i.getDeletedAt() == null)
                .sorted(java.util.Comparator.comparing(Invoice::getId))
                .toList();
    }

    private Invoice hoaDonCuaThe(SmartCard c, Long invoiceId) {
        if (invoiceId == null) throw new IllegalArgumentException("Chưa chọn hóa đơn");
        return hoaDonChuaTra(c).stream().filter(i -> i.getId().equals(invoiceId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Hóa đơn không còn chờ thanh toán (đã trả hoặc không thuộc phòng của thẻ)"));
    }

    /** Hợp đồng ACTIVE của phòng – chỉ khi người giữ thẻ CHÍNH LÀ người thuê của hợp đồng đó. */
    private Contract hopDong(SmartCard c) {
        if (c.getRoom() == null) return null;
        Contract hd = contractRepository.findByRoomIdAndStatus(c.getRoom().getId(), Enum.ContractStatus.ACTIVE).orElse(null);
        // Thẻ của người đã trả phòng (chưa thu hồi) không được thấy / ghi xuống chip / trả hóa đơn của người thuê mới
        return laNguoiThue(hd, c) ? hd : null;
    }

    static boolean laNguoiThue(Contract hd, SmartCard c) {
        return hd != null && hd.getTenant() != null && c.getTenant() != null
                && java.util.Objects.equals(hd.getTenant().getId(), c.getTenant().getId());
    }

    private static BigDecimal conLai(Invoice i) {
        BigDecimal total = i.getTotalAmount() == null ? BigDecimal.ZERO : i.getTotalAmount();
        return i.getPaidAmount() == null ? total : total.subtract(i.getPaidAmount()).max(BigDecimal.ZERO);
    }

    private static int soTienChip(Invoice i) {
        BigDecimal total = conLai(i); // chỉ thu phần CÒN LẠI (hóa đơn có thể đã chuyển khoản một phần)
        int units = total.divide(BigDecimal.valueOf(DON_VI), 0, RoundingMode.CEILING).intValueExact();
        if (units <= 0) throw new IllegalArgumentException("Hóa đơn không có số tiền");
        if (units > CardCrypto.MAX_AMOUNT) throw new IllegalArgumentException("Hóa đơn vượt hạn mức ví trên thẻ (30 triệu)");
        return units;
    }

    private static Map<String, Object> hoaDon(Invoice i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("invoiceId", i.getId());
        m.put("billingCycle", i.getBillingCycle());
        m.put("totalAmount", i.getTotalAmount());
        try {
            m.put("chipAmount", soTienChip(i));
        } catch (IllegalArgumentException e) {
            m.put("chipAmount", null);
            m.put("note", e.getMessage());
        }
        m.put("dueDate", i.getDueDate() == null ? null : i.getDueDate().toString());
        m.put("status", i.getStatus().name());
        m.put("paymentCode", i.getPaymentCode());
        return m;
    }

    // ============================ MƯỢN / TRẢ VẬT DỤNG CHUNG ============================
    /** Danh mục vật dụng của khu trọ (số còn lại) + đồ thẻ đang mượn + lịch sử gần đây. */
    @Transactional
    public Map<String, Object> items(String cardUid) {
        SmartCard c = require(cardUid);
        var property = c.getRoom().getProperty();
        sharedItems.ensureDefaults(property);
        Map<Long, Long> dangMuon = new java.util.HashMap<>();
        for (Object[] row : itemRepository.countOpenLoans(property.getId())) dangMuon.put((Long) row[0], (Long) row[1]);
        List<Map<String, Object>> items = new ArrayList<>();
        for (SharedItem it : itemRepository.findByPropertyIdAndActiveTrueOrderByNameAsc(property.getId())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("itemId", it.getId());
            m.put("name", it.getName());
            m.put("quantity", it.getQuantity());
            m.put("available", Math.max(0, it.getQuantity() - dangMuon.getOrDefault(it.getId(), 0L)));
            items.add(m);
        }
        List<Map<String, Object>> open = new ArrayList<>();
        for (ItemLoan l : loanRepository.findOpenOfCard(c.getId())) open.add(luotMuon(l));
        List<Map<String, Object>> history = new ArrayList<>();
        for (ItemLoan l : loanRepository.findHistoryOfCard(c.getId(), PageRequest.of(0, 20))) history.add(luotMuon(l));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        out.put("borrowed", open);
        out.put("history", history);
        return out;
    }

    /** Mượn: chọn vật dụng trong danh mục => PIN + chip ký RSA (như mở cổng) => ghi lượt mượn. */
    @Transactional
    public Map<String, Object> borrow(MayQuetDTO.ItemRequest req, String terminalId) {
        if (req == null || req.getItemId() == null) throw new IllegalArgumentException("Chưa chọn vật dụng");
        requirePin(req.getPin());
        SmartCard c = require(req.getCardUid());
        SharedItem it = itemRepository.findById(req.getItemId())
                .filter(x -> Boolean.TRUE.equals(x.getActive()) && x.getProperty().getId().equals(c.getRoom().getProperty().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Vật dụng không có trong khu trọ của thẻ"));
        if (loanRepository.countOpenOf(it.getId()) >= it.getQuantity()) {
            throw new IllegalArgumentException("\"" + it.getName() + "\" đã được mượn hết");
        }
        CardGatewayDTO.VerifyResponse v = kiosk.access(new KioskDTO.AccessRequest(c.getCardUid(), req.getPin().trim(),
                "ITEM_BORROW", terminalId, "Mượn: " + it.getName()));
        Map<String, Object> out = ketQua(v, it.getName());
        if (Boolean.TRUE.equals(v.getGranted())) {
            ItemLoan l = loanRepository.save(ItemLoan.builder().item(it).card(c).tenantId(c.getTenant().getId())
                    .borrowedAt(LocalDateTime.now()).borrowDevice(terminalId).build());
            out.put("loanId", l.getId());
            out.put("message", "Đã mượn " + it.getName());
        }
        return out;
    }

    /** Trả: chọn trong danh sách đồ CHÍNH thẻ này đang mượn => PIN + chip ký => đóng lượt mượn. */
    @Transactional
    public Map<String, Object> giveBack(MayQuetDTO.ItemRequest req, String terminalId) {
        if (req == null || req.getLoanId() == null) throw new IllegalArgumentException("Chưa chọn đồ cần trả");
        requirePin(req.getPin());
        SmartCard c = require(req.getCardUid());
        ItemLoan l = loanRepository.findOpenOfCard(c.getId()).stream().filter(x -> x.getId().equals(req.getLoanId())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Thẻ này không mượn món đồ đó (hoặc đã trả)"));
        String ten = l.getItem().getName();
        CardGatewayDTO.VerifyResponse v = kiosk.access(new KioskDTO.AccessRequest(c.getCardUid(), req.getPin().trim(),
                "ITEM_RETURN", terminalId, "Trả: " + ten));
        Map<String, Object> out = ketQua(v, ten);
        if (Boolean.TRUE.equals(v.getGranted())) {
            l.setReturnedAt(LocalDateTime.now());
            l.setReturnDevice(terminalId);
            loanRepository.save(l);
            out.put("message", "Đã trả " + ten);
        }
        return out;
    }

    private static Map<String, Object> ketQua(CardGatewayDTO.VerifyResponse v, String ten) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("granted", Boolean.TRUE.equals(v.getGranted()));
        out.put("itemName", ten);
        out.put("message", v.getMessage());
        return out;
    }

    private static final DateTimeFormatter GIO = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private static Map<String, Object> luotMuon(ItemLoan l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("loanId", l.getId());
        m.put("itemName", l.getItem().getName());
        m.put("borrowedAt", l.getBorrowedAt().format(GIO));
        m.put("returnedAt", l.getReturnedAt() == null ? null : l.getReturnedAt().format(GIO));
        return m;
    }

    public CardGatewayDTO.VerifyResponse access(MayQuetDTO.AccessRequest req, String terminalId) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        requirePin(req.getPin());
        String action = req.getAction() == null ? "" : req.getAction().trim().toUpperCase();
        if (!ACTIONS.contains(action)) throw new IllegalArgumentException("Chức năng không hợp lệ: " + req.getAction());
        String note = req.getNote();
        String locker = null;
        if ("LOCKER_OPEN".equals(action)) {
            // Chỉ mở ĐÚNG tủ chủ trọ đã giao cho chủ thẻ (trong khu trọ của thẻ)
            locker = lockerService.lockerOf(require(req.getCardUid()));
            if (locker == null) throw new IllegalArgumentException("Bạn chưa được chủ trọ giao tủ bưu kiện");
            note = "Tủ " + locker + (note == null || note.isBlank() ? "" : " – " + note.trim());
        }
        CardGatewayDTO.VerifyResponse r = kiosk.access(new KioskDTO.AccessRequest(req.getCardUid(), req.getPin().trim(), action, terminalId, note));
        if (locker != null && Boolean.TRUE.equals(r.getGranted())) {
            r.setLockerNumber(locker);
            r.setMessage("Đã mở tủ bưu kiện số " + locker);
        }
        return r;
    }

    /** Bước 1 nạp/thanh toán: server sinh OTP (mã lớp 2) gửi về điện thoại người thuê. */
    public CardGatewayDTO.WalletOtpResponse walletOtp(MayQuetDTO.WalletOtpRequest req, String terminalId) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        if ("CREDIT".equalsIgnoreCase(String.valueOf(req.getType()).trim())) {
            throw new IllegalArgumentException("Nạp tiền vào thẻ chỉ làm ở bên admin (chủ trọ), máy quẹt không nạp");
        }
        return kiosk.requestWalletOtp(new KioskDTO.WalletOtpRequest(req.getCardUid(), type(req.getType()), req.getAmount(), terminalId));
    }

    /** Bước 2: đúng OTP (server) + đúng PIN (chip) => chip mới cộng/trừ số dư và ký biên lai. */
    public CardGatewayDTO.WalletReceiptResponse walletExecute(MayQuetDTO.WalletExecuteRequest req, String terminalId) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu");
        requirePin(req.getPin());
        String otp = req.getOtp() == null ? "" : req.getOtp().trim();
        // OTP bắt buộc với nạp tiền; thanh toán thì tùy cài đặt người thuê (server kiểm theo yêu cầu đã tạo)
        if (!otp.isEmpty() && !otp.matches("\\d{6}")) throw new IllegalArgumentException("Mã xác nhận (OTP) gồm 6 chữ số");
        String type = type(req.getType());
        if ("CREDIT".equals(type)) throw new IllegalArgumentException("Nạp tiền vào thẻ chỉ làm ở bên admin (chủ trọ), máy quẹt không nạp");
        String desc = req.getDescription() == null || req.getDescription().isBlank()
                ? ("CREDIT".equals(type) ? "Nạp tiền" : "Thanh toán") + " tại máy quẹt " + terminalId
                : req.getDescription().trim();
        return kiosk.executeWallet(new KioskDTO.WalletExecuteRequest(req.getCardUid(), type, req.getAmount(),
                req.getRequestId(), otp, req.getPin().trim(), desc));
    }

    /** Đổi PIN: chip tự kiểm PIN cũ (sai cũng bị trừ lượt), PIN mới 4-8 chữ số. */
    public JsonNode changePin(MayQuetDTO.ChangePinRequest req) {
        if (req == null || req.getOldPin() == null || req.getNewPin() == null) throw new IllegalArgumentException("Thiếu PIN");
        if (!req.getNewPin().matches("\\d{4,8}")) throw new IllegalArgumentException("PIN mới phải gồm 4-8 chữ số");
        if (req.getNewPin().equals(req.getOldPin())) throw new IllegalArgumentException("PIN mới phải khác PIN cũ");
        SmartCard c = require(req.getCardUid());
        String deny = gateway.denyReason(c);
        if (deny != null) throw new IllegalArgumentException(deny);
        return bridge.changePin(c.getCardUid(), req.getOldPin(), req.getNewPin());
    }

    /** Quên PIN tại máy quẹt: thẻ phải đang cắm + đủ 3 lớp xác minh. Chip kiểm chữ ký server rồi mới đổi PIN. */
    public Map<String, Object> forgotPin(MayQuetDTO.ForgotPinRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu thông tin");
        SmartCard c = require(req.getCardUid());
        pinService.selfReset(c.getCardUid(), req.getInitialPin(), req.getIdentityNumber(), req.getDateOfBirth(), req.getNewPin());
        return Map.of("message", "Đã đặt lại PIN thẻ. Hãy dùng PIN mới");
    }

    // ============================ ỦY QUYỀN OFFLINE TRONG CHIP ============================
    /**
     * Vùng offline ghi vào chip (≤128 byte, chỉ server ghi được – lệnh có chữ ký):
     *   cờ ủy quyền(1: CardCrypto.OFF_*) || độ dài số tủ(1) || số tủ (ASCII)
     *   || số hóa đơn(1) || [mã HĐ(4) || số tiền ×1.000đ(2) || độ dài kỳ(1) || kỳ (ASCII)]…
     * Ghi lại mỗi khi nội dung đổi (người thuê đổi ủy quyền / OTP, được giao tủ, có hóa đơn mới / vừa trả).
     */
    private boolean dongBoOffline(SmartCard c) {
        int flags = CardCrypto.offlineFlagsForChip(c.getOfflineFlags(), c.getPaymentOtpRequired());
        byte[] data = duLieuOffline(c, flags);
        String hash = java.util.HexFormat.of().formatHex(sha256(data));
        if (hash.equals(c.getOfflineDataHash())) return false;
        String u = c.getCardUid();
        secure.admin(u, CardCrypto.INS_SET_OFFLINE, data, payload -> bridge.setOffline(u, payload));
        c.setOfflineDataHash(hash);
        c.setOfflineChipFlags(flags);
        return true;
    }

    private byte[] duLieuOffline(SmartCard c, int flags) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        o.write(flags);
        String tu = (flags & CardCrypto.OFF_LOCKER) == 0 ? null : lockerService.lockerOf(c);
        byte[] t = tu == null ? new byte[0] : tu.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        int lt = Math.min(t.length, 10);
        o.write(lt);
        o.write(t, 0, lt);
        List<byte[]> hd = new ArrayList<>();
        if ((flags & CardCrypto.OFF_PAY) != 0) {
            int con = CardCrypto.OFFLINE_MAX - o.size() - 1;
            for (Invoice i : hoaDonChuaTra(c)) {
                int soTien;
                try {
                    soTien = soTienChip(i);
                } catch (IllegalArgumentException e) {
                    continue; // vượt hạn mức chip – chỉ trả online
                }
                byte[] ky = String.valueOf(i.getBillingCycle()).getBytes(java.nio.charset.StandardCharsets.US_ASCII);
                int kl = Math.min(ky.length, 12);
                byte[] r = new byte[7 + kl];
                long id = i.getId();
                r[0] = (byte) (id >> 24); r[1] = (byte) (id >> 16); r[2] = (byte) (id >> 8); r[3] = (byte) id;
                r[4] = (byte) (soTien >> 8); r[5] = (byte) soTien;
                r[6] = (byte) kl;
                System.arraycopy(ky, 0, r, 7, kl);
                if (r.length > con) break;
                con -= r.length;
                hd.add(r);
            }
        }
        o.write(hd.size());
        for (byte[] r : hd) o.write(r, 0, r.length);
        return o.toByteArray();
    }

    private static byte[] sha256(byte[] d) {
        try {
            return java.security.MessageDigest.getInstance("SHA-256").digest(d);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ============================ ĐỒNG BỘ VIỆC LÀM LÚC OFFLINE ============================
    /**
     * Máy quẹt có mạng lại => gửi những gì đã làm lúc mất server (theo đúng thứ tự), chỉ các chức năng người thuê ủy quyền:
     *  GATE (PIN + mã cửa) · LOCKER (PIN, số tủ trong chip) · BORROW / RETURN (PIN)
     *  · PAY (trả hóa đơn bằng PIN: biên lai chip ký – server KIỂM CHỮ KÝ rồi mới gạch nợ).
     * Gửi lại nhiều lần không sao: biên lai theo bộ đếm chip, mượn theo offlineRef.
     */
    @Transactional
    public Map<String, Object> syncOffline(List<Map<String, Object>> items, String terminalId) {
        int ok = 0;
        List<String> canhBao = new ArrayList<>();
        for (Map<String, Object> it : items == null ? List.<Map<String, Object>>of() : items) {
            String type = str(it.get("type")).toUpperCase();
            String at = str(it.get("at"));
            SmartCard c = cardRepository.findByCardUid(str(it.get("cardUid")).toUpperCase()).orElse(null);
            if (c == null) continue;
            // Cả lô là 1 transaction: 1 bản ghi ném lỗi => rollback MỌI bản ghi (kể cả giao dịch đã trừ tiền trên chip).
            // Thẻ đã thu hồi (không còn người giữ) => NPE ở tenantId: bỏ qua + cảnh báo.
            if (c.getTenant() == null) {
                canhBao.add("Bỏ qua bản ghi offline " + type + " của thẻ " + c.getCardUid() + ": thẻ không còn gán người thuê");
                continue;
            }
            switch (type) {
                case "GATE" -> {
                    logOffline(c, Enum.CardAccessAction.GATE_OPEN, terminalId, "PIN chip + mã cửa", at);
                    ok++;
                }
                case "LOCKER" -> {
                    logOffline(c, Enum.CardAccessAction.LOCKER_OPEN, terminalId, "PIN chip – tủ " + str(it.get("locker")), at);
                    ok++;
                }
                case "BORROW" -> {
                    String ref = str(it.get("offlineRef"));
                    if (ref.isEmpty() || loanRepository.findByOfflineRef(ref).isPresent()) continue;
                    SharedItem item = itemRepository.findById(num(it.get("itemId"))).orElse(null);
                    // Cùng điều kiện với mượn online: vật dụng còn dùng và thuộc khu trọ của thẻ
                    if (item == null || !Boolean.TRUE.equals(item.getActive()) || c.getRoom() == null
                            || !item.getProperty().getId().equals(c.getRoom().getProperty().getId())) {
                        canhBao.add("Bỏ qua lượt mượn offline " + ref + ": vật dụng không thuộc khu trọ của thẻ " + c.getCardUid());
                        continue;
                    }
                    // Đồ đã bị lấy thật khi mất mạng => vẫn ghi nhận, nhưng báo chủ trọ nếu vượt số lượng
                    if (loanRepository.countOpenOf(item.getId()) >= item.getQuantity()) {
                        canhBao.add("\"" + item.getName() + "\" bị mượn vượt số lượng khi offline (thẻ " + c.getCardUid() + ")");
                    }
                    loanRepository.save(ItemLoan.builder().item(item).card(c).tenantId(c.getTenant().getId())
                            .borrowedAt(thoiDiem(at)).borrowDevice(terminalId + " (offline)").offlineRef(ref).build());
                    logOffline(c, Enum.CardAccessAction.ITEM_BORROW, terminalId, "Mượn: " + item.getName(), at);
                    ok++;
                }
                case "RETURN" -> {
                    String ref = str(it.get("offlineRef"));
                    ItemLoan l = !ref.isEmpty() ? loanRepository.findByOfflineRef(ref).orElse(null)
                            : loanRepository.findById(num(it.get("loanId"))).orElse(null);
                    if (l == null || l.getReturnedAt() != null || !l.getCard().getId().equals(c.getId())) continue;
                    l.setReturnedAt(thoiDiem(at));
                    l.setReturnDevice(terminalId + " (offline)");
                    logOffline(c, Enum.CardAccessAction.ITEM_RETURN, terminalId, "Trả: " + l.getItem().getName(), at);
                    ok++;
                }
                case "PAY" -> {
                    String loi = ghiThanhToanOffline(c, it, terminalId, at);
                    if (loi != null) canhBao.add(loi);
                    ok++;
                }
                default -> { }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", ok);
        out.put("warnings", canhBao);
        return out;
    }

    /** Biên lai trả bằng PIN: kiểm chữ ký chip => ghi giao dịch => gạch nợ đúng hóa đơn (nếu còn nợ và đúng số tiền). */
    private String ghiThanhToanOffline(SmartCard c, Map<String, Object> it, String terminalId, String at) {
        long amountL = num(it.get("amount")), balanceL = num(it.get("balance")), counterL = num(it.get("txCounter"));
        // Thiếu trường / sai kiểu => num() trả -1: không ghi giao dịch rác (số âm) vào sổ
        if (amountL < 1 || amountL > com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService.MAX_AMOUNT || balanceL < 0 || balanceL > com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService.MAX_AMOUNT
                || counterL < 0 || counterL > 0xFFFF) {
            return "Biên lai trả offline của thẻ " + c.getCardUid() + " thiếu/sai số liệu – bỏ qua";
        }
        int amount = (int) amountL, balance = (int) balanceL, counter = (int) counterL;
        if (cardTxRepository.existsByCardIdAndChipTxCounter(c.getId(), counter)) return null; // đã ghi rồi
        boolean hopLe = crypto.verifyReceipt(c.getPublicKeyModulus(), c.getPublicKeyExponent(), str(it.get("nonceHex")),
                CardCrypto.INS_PAY_PIN, amount, balance, counter, str(it.get("receiptSignatureHex")));
        Long invoiceId = num(it.get("invoiceId"));
        Invoice inv = invoiceRepository.findById(invoiceId).orElse(null);
        String moTa = "Trả hóa đơn OFFLINE bằng PIN" + (inv == null ? "" : " kỳ " + inv.getBillingCycle()) + " (HĐ #" + invoiceId + ") lúc " + at;
        var tx = cardTxRepository.save(com.example.QLPT.Enity.CardTransaction.builder()
                .card(c).tenantId(c.getTenant().getId()).type(Enum.CardTransactionType.DEBIT).amount(amount).balanceAfter(balance)
                .receiptMac(str(it.get("receiptSignatureHex"))).macValid(hopLe).chipTxCounter(counter)
                .description(moTa.length() > 255 ? moTa.substring(0, 255) : moTa)
                .performedBy("Máy quẹt " + terminalId + " (offline)").build());
        if (!hopLe) return "Biên lai HĐ #" + invoiceId + " của thẻ " + c.getCardUid() + " có chữ ký chip SAI – không gạch nợ";
        c.setLastKnownBalance(balance);
        if (inv == null || inv.getStatus() == null || !CHUA_TRA.contains(inv.getStatus())) { // Set.of ném NPE với null
            return "HĐ #" + invoiceId + " đã được trả trước đó – thẻ " + c.getCardUid() + " bị trừ " + amount * 1000L + "đ, cần hoàn tiền";
        }
        // invoiceId do máy quẹt gửi và KHÔNG nằm trong chữ ký chip => phải là hóa đơn của chính người giữ thẻ,
        // nếu không biên lai thẻ A gạch được nợ phòng khác.
        if (!hoaDonCuaChuThe(inv, c)) {
            return "HĐ #" + invoiceId + " không thuộc người giữ thẻ " + c.getCardUid() + " – không gạch nợ, thẻ bị trừ " + amount * 1000L + "đ, cần hoàn tiền";
        }
        int canThu;
        try {
            canThu = soTienChip(inv);
        } catch (IllegalArgumentException e) { // hóa đơn 0đ / vượt hạn mức ví: không làm hỏng cả lô
            return "HĐ #" + invoiceId + ": " + e.getMessage() + " – không gạch nợ, thẻ bị trừ " + amount * 1000L + "đ, cần đối soát";
        }
        if (canThu != amount) return "HĐ #" + invoiceId + " số tiền không khớp – không gạch nợ";
        LocalDateTime now = LocalDateTime.now();
        BigDecimal thuLanNay = conLai(inv);
        inv.setPaidAmount(inv.getTotalAmount());
        inv.setStatus(Enum.InvoiceStatus.PAID);
        inv.setUpdatedAt(now);
        paymentRepository.save(Payment.builder().invoice(inv).transactionId("CARD-" + tx.getId()).amountPaid(thuLanNay)
                .paymentMethod("SMART_CARD_OFFLINE").paymentTime(thoiDiem(at)).createdAt(now)
                .transferContent("Thẻ " + c.getCardUid() + " – máy quẹt " + terminalId + " (offline, PIN)").build());
        return null;
    }

    static boolean hoaDonCuaChuThe(Invoice inv, SmartCard c) {
        return inv.getContract() != null && inv.getContract().getTenant() != null && c.getTenant() != null
                && java.util.Objects.equals(inv.getContract().getTenant().getId(), c.getTenant().getId());
    }

    private void logOffline(SmartCard c, Enum.CardAccessAction action, String terminalId, String note, String at) {
        accessLogRepository.save(com.example.QLPT.Enity.CardAccessLog.builder()
                .card(c).tenantId(c.getTenant().getId()).action(action).deviceId(terminalId).granted(true)
                .reason("OFFLINE (server mất kết nối) – " + note)
                .note("Lúc " + (at.length() > 40 ? at.substring(0, 40) : at)).build());
    }

    private static LocalDateTime thoiDiem(String at) {
        try {
            return LocalDateTime.parse(at, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static long num(Object o) {
        if (o instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(str(o));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ============================ helpers ============================
    private Map<String, Object> info(String uid) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("cardUid", uid);
        SmartCard c = uid == null ? null : cardRepository.findByCardUid(uid.toUpperCase()).orElse(null);
        m.put("registered", c != null);
        if (c != null) {
            m.put("holderName", c.getHolderName());
            m.put("roomNumber", c.getRoomNumber());
            m.put("propertyName", c.getRoom() != null && c.getRoom().getProperty() != null ? c.getRoom().getProperty().getName() : null);
            m.put("status", c.getStatus().name());
            m.put("expiryDate", c.getExpiryDate() == null ? null : c.getExpiryDate().toString());
            String deny = gateway.denyReason(c);
            m.put("usable", deny == null);
            if (deny != null) m.put("denyReason", deny);
        }
        return m;
    }

    private SmartCard require(String uid) {
        if (uid == null || uid.isBlank()) throw new IllegalArgumentException("Thiếu mã thẻ");
        return cardRepository.findByCardUid(uid.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Thẻ chưa được đăng ký trong hệ thống"));
    }

    private static void requirePin(String pin) {
        if (pin == null || !pin.trim().matches("\\d{4,8}")) throw new IllegalArgumentException("PIN gồm 4-8 chữ số");
    }

    private static String type(String t) {
        String s = t == null ? "" : t.trim().toUpperCase();
        if (!s.equals("CREDIT") && !s.equals("DEBIT")) throw new IllegalArgumentException("Loại giao dịch phải là CREDIT (nạp) hoặc DEBIT (thanh toán)");
        return s;
    }
}
