package com.example.QLPT.TheThongMinh.NguoiThue;

import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.Config.Media.MediaStorageService;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.TheThongMinh.ChuTro.SmartCardDTO;
import com.example.QLPT.TheThongMinh.ChuTro.SmartCardMapper;
import com.example.QLPT.TheThongMinh.ChuTro.SmartCardService;
import com.example.QLPT.Repository.CardAccessLogRepository;
import com.example.QLPT.Repository.CardTransactionRepository;
import com.example.QLPT.Repository.SmartCardRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Thẻ của NGƯỜI THUÊ đang đăng nhập: xem thẻ, ảnh, lịch sử quẹt, giao dịch ví, đổi PIN. */
@Service
@RequiredArgsConstructor
public class MyCardService {

    private static final String PHOTO_URL = "/api/tenant/card/photo";
    private static final List<Enum.CardStatus> LIVE = List.of(Enum.CardStatus.ACTIVE, Enum.CardStatus.LOCKED);

    private final SmartCardRepository cardRepository;
    private final CardAccessLogRepository logRepository;
    private final CardTransactionRepository txRepository;
    private final MediaStorageService storage;
    private final CardBridgeClient bridge;
    private final com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService otpService;
    private final com.example.QLPT.TheThongMinh.PinThe.CardPinService pinService;
    private final com.example.QLPT.TheThongMinh.TuBuuKien.ParcelLockerService lockerService;

    /** null => chưa được cấp thẻ. */
    @Transactional(readOnly = true)
    public SmartCardDTO.CardDetail myCard() {
        return find().map(c -> SmartCardMapper.toDetail(c, PHOTO_URL)).orElse(null);
    }

    @Transactional(readOnly = true)
    public SmartCardService.PhotoData photo() {
        SmartCard c = require();
        return new SmartCardService.PhotoData(storage.load(c.getPhotoPath()), c.getPhotoVersion());
    }

    @Transactional(readOnly = true)
    public SmartCardDTO.PageResponse<SmartCardDTO.LogItem> logs(int page, int size) {
        SmartCard c = require();
        return SmartCardMapper.page(logRepository.findByTenantIdOrderByCreatedAtDesc(c.getTenant().getId(), pageable(page, size)),
                SmartCardMapper::toLog);
    }

    @Transactional(readOnly = true)
    public SmartCardDTO.PageResponse<SmartCardDTO.TransactionItem> transactions(int page, int size) {
        SmartCard c = require();
        return SmartCardMapper.page(txRepository.findByTenantIdOrderByCreatedAtDesc(c.getTenant().getId(), pageable(page, size)),
                SmartCardMapper::toTransaction);
    }

    /** Đổi PIN: thẻ phải đang cắm trong đầu đọc (bridge kiểm tra đúng cardUid trước khi gửi APDU). */
    public JsonNode changePin(MyCardDTO.ChangePinRequest req) {
        SmartCard c = require();
        if (req == null || req.getOldPin() == null || req.getNewPin() == null) throw new IllegalArgumentException("Thiếu PIN");
        if (!req.getNewPin().matches("\\d{4,8}")) throw new IllegalArgumentException("PIN mới phải gồm 4-8 chữ số");
        if (req.getNewPin().equals(req.getOldPin())) throw new IllegalArgumentException("PIN mới phải khác PIN cũ");
        return bridge.changePin(c.getCardUid(), req.getOldPin(), req.getNewPin());
    }

    /** Mã xác nhận giao dịch đang chờ (hiện trong app – phòng khi thông báo đẩy không tới). */
    @Transactional(readOnly = true)
    public List<com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService.OtpView> pendingOtps() {
        SmartCard c = find().orElse(null);
        if (c == null) return List.of();
        List<com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService.OtpView> out =
                new java.util.ArrayList<>(pinService.activeForTenant(c.getTenant().getId())); // mã chủ trọ đặt lại PIN
        out.addAll(otpService.activeForTenant(c.getTenant().getId()));
        return out;
    }

    /** "Không phải tôi" – hủy yêu cầu giao dịch. */
    @Transactional(readOnly = true)
    public void cancelOtp(String requestId) {
        Long tenantId = require().getTenant().getId();
        if (pinService.cancelByTenant(requestId, tenantId)) return;
        otpService.cancelByTenant(requestId, tenantId);
    }

    @Transactional(readOnly = true)
    public MyCardDTO.SettingsResponse settings() {
        SmartCard c = require();
        int f = c.getOfflineFlags() == null ? CardCrypto.OFF_DEFAULT : c.getOfflineFlags();
        return MyCardDTO.SettingsResponse.builder()
                .paymentOtpRequired(!Boolean.FALSE.equals(c.getPaymentOtpRequired()))
                .lockers(lockerService.lockersOfTenant(c.getTenant().getId()))
                .offlineGate((f & CardCrypto.OFF_GATE) != 0)
                .offlineLocker((f & CardCrypto.OFF_LOCKER) != 0)
                .offlineItems((f & CardCrypto.OFF_ITEMS) != 0)
                .offlinePay((f & CardCrypto.OFF_PAY) != 0)
                .offlinePayEffective((CardCrypto.offlineFlagsForChip(c.getOfflineFlags(), c.getPaymentOtpRequired()) & CardCrypto.OFF_PAY) != 0)
                .offlinePin((f & CardCrypto.OFF_PIN) != 0)
                .offlineInfo((f & CardCrypto.OFF_INFO) != 0)
                .chipUpToDate(c.getOfflineChipFlags() != null
                        && c.getOfflineChipFlags() == CardCrypto.offlineFlagsForChip(c.getOfflineFlags(), c.getPaymentOtpRequired()))
                .build();
    }

    /**
     * Bật/tắt OTP thanh toán + ỦY QUYỀN chức năng chạy offline. Người thuê tự quyết.
     * Cài đặt ghi xuống CHIP (lệnh có chữ ký server) lần tới thẻ cắm vào cây lúc có mạng.
     */
    @Transactional
    public MyCardDTO.SettingsResponse updateSettings(MyCardDTO.SettingsRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu cài đặt");
        for (SmartCard c : cardRepository.findByTenantIdAndStatusIn(require().getTenant().getId(), LIVE)) {
            if (req.getPaymentOtpRequired() != null) c.setPaymentOtpRequired(req.getPaymentOtpRequired());
            int f = c.getOfflineFlags() == null ? CardCrypto.OFF_DEFAULT : c.getOfflineFlags();
            f = bit(f, CardCrypto.OFF_GATE, req.getOfflineGate());
            f = bit(f, CardCrypto.OFF_LOCKER, req.getOfflineLocker());
            f = bit(f, CardCrypto.OFF_ITEMS, req.getOfflineItems());
            f = bit(f, CardCrypto.OFF_PAY, req.getOfflinePay());
            f = bit(f, CardCrypto.OFF_PIN, req.getOfflinePin());
            f = bit(f, CardCrypto.OFF_INFO, req.getOfflineInfo());
            c.setOfflineFlags(f);
            cardRepository.save(c);
        }
        return settings();
    }

    private static int bit(int flags, int bit, Boolean on) {
        if (on == null) return flags;
        return on ? flags | bit : flags & ~bit;
    }

    /** Quên PIN (thẻ của tôi đang cắm trong đầu đọc): PIN ban đầu + CCCD + ngày sinh => PIN mới. */
    public void forgotPin(MyCardDTO.ForgotPinRequest req) {
        if (req == null) throw new IllegalArgumentException("Thiếu thông tin");
        pinService.selfReset(require().getCardUid(), req.getInitialPin(), req.getIdentityNumber(), req.getDateOfBirth(), req.getNewPin());
    }

    private java.util.Optional<SmartCard> find() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return cardRepository.findFirstByTenantEmailAndStatusInOrderByCreatedAtDesc(email, LIVE);
    }

    private SmartCard require() {
        return find().orElseThrow(() -> new IllegalArgumentException("Bạn chưa được cấp thẻ thông minh"));
    }

    private static PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)));
    }
}
