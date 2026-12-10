package com.example.QLPT.TheThongMinh.Kiosk;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayDTO;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardGatewayService;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardWalletService;
import com.example.QLPT.Repository.SmartCardRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
public class KioskService {

    private static final HexFormat HEX = HexFormat.of();
    private static final long TAP_TTL_MS = 60_000;

    private final CardBridgeClient bridge;
    private final SmartCardRepository cardRepository;
    private final CardGatewayService gatewayService;
    private final CardWalletService walletService;
    private final com.example.QLPT.TheThongMinh.TuBuuKien.ParcelLockerService lockerService;

    // Bắt đầu từ thời điểm khởi động (ms) thay vì 0: server khởi động lại thì mã lượt quẹt vẫn lớn hơn mã cũ,
    // kiosk đang mở (đang chờ tapId > số cũ) không bị "điếc" cho tới khi mở lại màn.
    private final AtomicLong tapSeq = new AtomicLong(System.currentTimeMillis());
    private volatile long latestTapId = 0;
    private volatile String latestTapUid = null;
    private volatile long latestTapAt = 0;

    /** Java Card gọi sang khi bấm nút "QUÉT THẺ". */
    public Map<String, Object> recordTap(String rawUid) {
        if (rawUid == null || rawUid.isBlank()) {
            throw new IllegalArgumentException("Thiếu cardUid khi quét thẻ");
        }
        String uid = rawUid.trim().toUpperCase();
        long id = tapSeq.incrementAndGet();
        this.latestTapUid = uid;
        this.latestTapAt = System.currentTimeMillis();
        this.latestTapId = id;
        return Map.of("ok", true, "tapId", id, "cardUid", uid);
    }

    /** Flutter Kiosk hỏi định kỳ: nếu có lượt quẹt mới (tapId > afterTapId) sẽ trả thông tin thẻ. */
    @Transactional(readOnly = true)
    public KioskDTO.PollResponse poll(long afterTapId) {
        long id = this.latestTapId;
        String uid = this.latestTapUid;
        long at = this.latestTapAt;

        if (id == 0 || id <= afterTapId || uid == null || (System.currentTimeMillis() - at) > TAP_TTL_MS) {
            return KioskDTO.PollResponse.builder()
                    .hasTap(false)
                    .tapId(id)
                    .build();
        }

        return KioskDTO.PollResponse.builder()
                .hasTap(true)
                .tapId(id)
                .card(buildScanInfo(uid))
                .build();
    }

    /** Quẹt thủ công: hỏi trực tiếp đầu đọc đang giữ thẻ nào. */
    @Transactional(readOnly = true)
    public KioskDTO.ScanResponse scan() {
        JsonNode status = bridge.status();
        boolean present = status.path("cardPresent").asBoolean(true);
        String uid = status.path("cardUid").asText("").trim().toUpperCase();
        if (!present || uid.isEmpty()) {
            throw new IllegalArgumentException("Chưa phát hiện thẻ trên đầu đọc");
        }
        return buildScanInfo(uid);
    }

    /** Bước 2A: Nhập PIN -> giải mã AES toàn bộ thông tin, ảnh và số dư từ chip. */
    @Transactional(readOnly = true)
    public KioskDTO.ReadChipResponse readChip(KioskDTO.ReadChipRequest req) {
        if (req == null || req.getPin() == null || req.getPin().isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập mã PIN của thẻ");
        }
        SmartCard card = requireCard(req.getCardUid());
        String pin = req.getPin().trim();

        JsonNode chipData = bridge.readAll(card.getCardUid(), pin, true);
        int balance = chipData.has("balance")
                ? chipData.path("balance").asInt(0)
                : bridge.balance(card.getCardUid(), pin).path("balance").asInt(0);

        String imageBase64 = hexToCleanBase64(chipData.path("imageHex").asText(""));

        return KioskDTO.ReadChipResponse.builder()
                .cardUid(card.getCardUid())
                .holderName(card.getHolderName())
                .roomNumber(card.getRoomNumber())
                .status(card.getStatus().name())
                .expiryDate(card.getExpiryDate())
                .chipInfo(chipData.path("infoText").asText(""))
                .imageBase64(imageBase64)
                .balance(balance)
                .build();
    }

    /** Bước 2B: Nhập PIN -> mở cổng / tủ đồ / mượn trả (RSA Challenge-Response + ghi log). */
    public CardGatewayDTO.VerifyResponse access(KioskDTO.AccessRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu yêu cầu");
        SmartCard card = requireCard(req.getCardUid());
        String action = (req.getAction() == null || req.getAction().isBlank()) ? "DOOR_IN" : req.getAction();
        String device = (req.getDeviceId() == null || req.getDeviceId().isBlank()) ? "KIOSK-TERMINAL" : req.getDeviceId();
        // Tủ bưu kiện: chỉ chủ thẻ đã được chủ trọ giao tủ mới mở được (và chỉ đúng tủ đó)
        String locker = "LOCKER_OPEN".equalsIgnoreCase(action) ? lockerService.lockerOf(card) : null;
        if ("LOCKER_OPEN".equalsIgnoreCase(action) && locker == null)
            throw new IllegalArgumentException("Bạn chưa được chủ trọ giao tủ bưu kiện");
        String note = locker == null ? req.getNote()
                : "Tủ " + locker + (req.getNote() == null || req.getNote().isBlank() ? "" : " – " + req.getNote().trim());
        CardGatewayDTO.VerifyResponse r = gatewayService.swipeViaBridge(card, action, device, req.getPin(), note);
        // Như cây quẹt C# (MayQuetService): báo đúng SỐ TỦ – trước kiosk chỉ báo "tủ bưu kiện phòng 101"
        if (locker != null && Boolean.TRUE.equals(r.getGranted())) {
            r.setLockerNumber(locker);
            r.setMessage("Đã mở tủ bưu kiện số " + locker);
        }
        return r;
    }

    /** Bước 2C: Yêu cầu gửi OTP 6 số về app người thuê để giao dịch ví tại trạm. */
    @Transactional(readOnly = true)
    public CardGatewayDTO.WalletOtpResponse requestWalletOtp(KioskDTO.WalletOtpRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu yêu cầu");
        SmartCard card = requireCard(req.getCardUid());
        String type = (req.getType() == null || req.getType().isBlank()) ? "DEBIT" : req.getType();
        String source = (req.getDeviceId() == null || req.getDeviceId().isBlank())
                ? "Trạm dịch vụ Kiosk"
                : "Trạm Kiosk (" + req.getDeviceId().trim() + ")";
        return walletService.requestOtp(card, type, req.getAmount(), source);
    }

    /** Bước 2D: Xác nhận OTP + PIN -> thực thi giao dịch trên chip & đối soát biên lai MAC. */
    public CardGatewayDTO.WalletReceiptResponse executeWallet(KioskDTO.WalletExecuteRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu dữ liệu yêu cầu");
        SmartCard card = requireCard(req.getCardUid());
        String type = (req.getType() == null || req.getType().isBlank()) ? "DEBIT" : req.getType();
        String desc = (req.getDescription() == null || req.getDescription().isBlank())
                ? "Giao dịch tại trạm Kiosk"
                : req.getDescription();
        return walletService.executeViaBridge(
                card, type, req.getAmount(), req.getRequestId(), req.getOtp(), req.getPin(), desc, "KIOSK-TERMINAL");
    }

    private KioskDTO.ScanResponse buildScanInfo(String uid) {
        SmartCard card = cardRepository.findByCardUid(uid).orElse(null);
        if (card == null) {
            return KioskDTO.ScanResponse.builder()
                    .cardUid(uid)
                    .holderName("Thẻ chưa đăng ký")
                    .roomNumber("---")
                    .status("UNREGISTERED")
                    .usable(false)
                    .denyReason("Thẻ (" + uid + ") chưa được cấp cho phòng nào trong hệ thống")
                    .build();
        }
        String denyReason = gatewayService.denyReason(card);
        return KioskDTO.ScanResponse.builder()
                .cardUid(card.getCardUid())
                .holderName(card.getHolderName())
                .roomNumber(card.getRoomNumber())
                .status(card.getStatus().name())
                .usable(denyReason == null)
                .denyReason(denyReason)
                .build();
    }

    private SmartCard requireCard(String uid) {
        if (uid == null || uid.isBlank()) {
            throw new IllegalArgumentException("Thiếu mã thẻ (cardUid)");
        }
        return cardRepository.findByCardUid(uid.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Thẻ chưa được đăng ký trong hệ thống"));
    }

    private static String hexToCleanBase64(String hex) {
        if (hex == null || hex.isBlank()) return null;
        byte[] raw = HEX.parseHex(hex.trim());
        int end = raw.length;
        while (end > 0 && raw[end - 1] == 0x00) {
            end--;
        }
        if (end == 0) return null;
        return Base64.getEncoder().encodeToString(Arrays.copyOf(raw, end));
    }
}