package com.example.QLPT.TheThongMinh.PinThe;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Enum.Enum;
import com.example.QLPT.Enity.SmartCard;
import com.example.QLPT.Repository.SmartCardRepository;
import com.example.QLPT.Repository.TenantProfileRepository;
import com.example.QLPT.TheThongMinh.BaoMat.CardCrypto;
import com.example.QLPT.TheThongMinh.BaoMat.CardSecureChannel;
import com.example.QLPT.TheThongMinh.KetNoiThe.CardBridgeClient;
import com.example.QLPT.TheThongMinh.QuetThe_ViTien.CardOtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * QUẢN LÝ PIN THẺ.
 * <ul>
 *   <li><b>Cấp thẻ</b>: server sinh PIN ngẫu nhiên 6 số, ghi xuống chip bằng lệnh RESET_PIN có chữ ký
 *       (PIN mới nằm trong phần dữ liệu được ký). DB chỉ lưu <b>BCrypt của PIN ban đầu</b>, PIN thật hiện 1 lần.</li>
 *   <li><b>Đổi PIN</b>: người thuê nhập PIN cũ, CHIP tự kiểm (không qua đây).</li>
 *   <li><b>Quên PIN – tự reset nhiều lớp</b>: (1) thẻ thật trong đầu đọc + (2) PIN ban đầu (so BCrypt)
 *       + (3) số CCCD + (4) ngày sinh. Sai 5 lần => khóa tự reset, phải nhờ chủ trọ.</li>
 *   <li><b>Nhờ chủ trọ reset</b>: chủ trọ bấm reset => server gửi mã 6 số về app người thuê
 *       => người thuê đọc mã cho chủ trọ nhập => server sinh PIN ngẫu nhiên mới, ghi chip, cập nhật BCrypt.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CardPinService {

    public static final int MAX_SELF_RESET_FAILURES = 5;
    static final long CODE_TTL_MS = 5 * 60_000;
    static final int CODE_MAX_ATTEMPTS = 5;
    static final long RESEND_COOLDOWN_MS = 15_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SmartCardRepository cards;
    private final TenantProfileRepository profiles;
    private final CardSecureChannel secure;
    private final CardBridgeClient bridge;
    private final PasswordEncoder encoder;
    private final FcmNotificationService fcm;

    /** Mã reset đang chờ (chỉ trong RAM, 5 phút). */
    private final Map<String, ResetCode> codes = new ConcurrentHashMap<>();

    private static final class ResetCode {
        final String id;
        final Long cardId;
        final Long tenantId;
        final String roomNumber;
        final String code;
        final long createdAt = System.currentTimeMillis();
        int attempts;

        ResetCode(String id, Long cardId, Long tenantId, String roomNumber, String code) {
            this.id = id;
            this.cardId = cardId;
            this.tenantId = tenantId;
            this.roomNumber = roomNumber;
            this.code = code;
        }

        long expiresAt() { return createdAt + CODE_TTL_MS; }
    }

    // ============================ PIN NGẪU NHIÊN ============================
    /**
     * Sinh PIN ngẫu nhiên, ghi xuống chip (thẻ phải đang trong đầu đọc), lưu BCrypt làm "PIN ban đầu".
     * @return PIN thật – chỉ để hiển thị 1 lần, KHÔNG lưu.
     */
    public String assignRandomPin(SmartCard card) {
        String pin = CardCrypto.randomPin();
        writePin(card.getCardUid(), pin);
        card.setInitialPinHash(encoder.encode(pin));
        card.setPinResetFailures(0);
        return pin;
    }

    private void writePin(String uid, String pin) {
        secure.admin(uid, CardCrypto.INS_RESET_PIN, pin.getBytes(StandardCharsets.US_ASCII),
                payload -> bridge.adminPin(uid, true, payload));
    }

    // ============================ TỰ RESET NHIỀU LỚP ============================
    /** Người thuê quên PIN: thẻ trong đầu đọc + PIN ban đầu + CCCD + ngày sinh => đặt PIN mới tự chọn. */
    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void selfReset(String cardUid, String initialPin, String identityNumber, LocalDate dateOfBirth, String newPin) {
        SmartCard c = cards.findByCardUid(cardUid == null ? "" : cardUid.trim().toUpperCase())
                .orElseThrow(() -> new IllegalArgumentException("Thẻ chưa được đăng ký trong hệ thống"));
        if (c.getStatus() == Enum.CardStatus.REVOKED) throw new IllegalArgumentException("Thẻ đã bị thu hồi");
        if (newPin == null || !newPin.matches("\\d{4,8}")) throw new IllegalArgumentException("PIN mới phải gồm 4-8 chữ số");
        int failures = c.getPinResetFailures() == null ? 0 : c.getPinResetFailures();
        if (failures >= MAX_SELF_RESET_FAILURES || c.getInitialPinHash() == null) {
            throw new IllegalArgumentException("Tự đặt lại PIN đã bị khóa – hãy nhờ chủ trọ đặt lại (mã xác nhận gửi về app)");
        }

        LocalDate realDob = profiles.findByUserId(c.getTenant().getId()).map(p -> p.getDateOfBirth()).orElse(null);
        String realId = c.getTenant().getIdentityNumber();
        // Kiểm ĐỦ cả 3 lớp rồi mới báo, không lộ lớp nào sai
        boolean pinOk = initialPin != null && encoder.matches(initialPin, c.getInitialPinHash());
        boolean idOk = realId != null && identityNumber != null && constantEquals(realId.trim(), identityNumber.trim());
        boolean dobOk = realDob != null && realDob.equals(dateOfBirth);
        if (!(pinOk && idOk && dobOk)) {
            c.setPinResetFailures(failures + 1);
            cards.save(c);
            int left = MAX_SELF_RESET_FAILURES - failures - 1;
            throw new IllegalArgumentException(left > 0
                    ? "Thông tin xác minh không đúng (còn " + left + " lần)"
                    : "Sai quá " + MAX_SELF_RESET_FAILURES + " lần – tự đặt lại PIN đã bị khóa, hãy nhờ chủ trọ");
        }
        secure.exclusive(() -> { writePin(c.getCardUid(), newPin); return null; }); // chip kiểm chữ ký server rồi mới đổi
        c.setPinResetFailures(0);
        cards.save(c);
    }

    // ============================ CHỦ TRỌ RESET (mã gửi về app người thuê) ============================
    /** Bước 1: gửi mã 6 số về app người thuê. */
    public Map<String, Object> requestAdminReset(SmartCard c) {
        if (c.getStatus() == Enum.CardStatus.REVOKED) throw new IllegalArgumentException("Thẻ đã bị thu hồi");
        cleanup();
        long now = System.currentTimeMillis();
        synchronized (codes) {
            for (ResetCode old : List.copyOf(codes.values())) {
                if (!old.cardId.equals(c.getId())) continue;
                if (now - old.createdAt < RESEND_COOLDOWN_MS) {
                    throw new IllegalArgumentException("Vừa gửi mã, vui lòng đợi " + ((RESEND_COOLDOWN_MS - (now - old.createdAt) + 999) / 1000) + " giây");
                }
                codes.remove(old.id);
            }
            ResetCode r = new ResetCode(UUID.randomUUID().toString(), c.getId(), c.getTenant().getId(), c.getRoomNumber(),
                    String.format("%06d", RANDOM.nextInt(1_000_000)));
            codes.put(r.id, r);
            String token = c.getTenant().getFcmToken();
            boolean pushed = token != null && !token.isBlank();
            if (pushed) {
                String body = "Mã " + r.code + " để chủ trọ ĐẶT LẠI PIN thẻ phòng " + r.roomNumber
                        + ". Chỉ đọc mã khi bạn đang nhờ chủ trọ. Hết hạn sau 5 phút.";
                CompletableFuture.runAsync(() -> fcm.sendPushNotification(token, "Mã đặt lại PIN thẻ", body));
            }
            return Map.of("requestId", r.id, "expiresInSeconds", CODE_TTL_MS / 1000, "pushSent", pushed,
                    "holderName", String.valueOf(c.getHolderName()));
        }
    }

    /** Bước 2: chủ trọ nhập mã người thuê đọc => PIN ngẫu nhiên mới (trả 1 lần). Thẻ phải trong đầu đọc. */
    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public String confirmAdminReset(SmartCard c, String requestId, String code) {
        cleanup();
        ResetCode r = requestId == null ? null : codes.get(requestId);
        if (r == null || !r.cardId.equals(c.getId())) throw new IllegalArgumentException("Mã đã hết hạn hoặc không tồn tại, hãy gửi mã mới");
        synchronized (r) {
            if (code == null || !constantEquals(r.code, code.trim())) {
                r.attempts++;
                if (r.attempts >= CODE_MAX_ATTEMPTS) {
                    codes.remove(r.id);
                    throw new IllegalArgumentException("Sai mã quá " + CODE_MAX_ATTEMPTS + " lần, hãy gửi mã mới");
                }
                throw new IllegalArgumentException("Mã xác nhận không đúng (còn " + (CODE_MAX_ATTEMPTS - r.attempts) + " lần)");
            }
            codes.remove(r.id);
        }
        String pin = secure.exclusive(() -> assignRandomPin(c));
        cards.save(c);
        return pin;
    }

    /** Mã reset đang chờ của người thuê (hiện chung danh sách "mã xác nhận" trong app). */
    public List<CardOtpService.OtpView> activeForTenant(Long tenantId) {
        cleanup();
        long now = System.currentTimeMillis();
        List<CardOtpService.OtpView> out = new ArrayList<>();
        for (ResetCode r : codes.values()) {
            if (!r.tenantId.equals(tenantId)) continue;
            out.add(new CardOtpService.OtpView(r.id, "PIN_RESET", 0, r.code, "Chủ trọ đặt lại PIN thẻ", r.roomNumber,
                    r.expiresAt(), Math.max(0, (r.expiresAt() - now) / 1000)));
        }
        return out;
    }

    /** "Không phải tôi". @return true nếu đã hủy. */
    public boolean cancelByTenant(String requestId, Long tenantId) {
        ResetCode r = requestId == null ? null : codes.get(requestId);
        if (r == null || !r.tenantId.equals(tenantId)) return false;
        codes.remove(r.id);
        return true;
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        codes.values().removeIf(r -> now > r.expiresAt());
    }

    private static boolean constantEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
