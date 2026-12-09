package com.example.QLPT.TheThongMinh.QuetThe_ViTien;

import com.example.QLPT.Config.Firebase.FcmNotificationService;
import com.example.QLPT.Enity.Enum.Enum;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MÃ XÁC NHẬN (OTP) CHO GIAO DỊCH TIỀN TRÊN THẺ (nạp tiền / thanh toán).
 *
 *  - Mã 6 số ngẫu nhiên (SecureRandom), gửi về điện thoại người thuê qua FCM và hiện trong app (tab Thẻ)
 *    -> kể cả khi push lỗi, người thuê vẫn xem được mã trong app.
 *  - Gắn chặt với: thẻ + loại giao dịch + số tiền. Đổi số tiền => mã cũ vô hiệu.
 *  - Hết hạn sau 5 phút, sai 5 lần => hủy, dùng 1 lần, mỗi thẻ chỉ có 1 yêu cầu đang chờ (yêu cầu mới thay yêu cầu cũ).
 *  - Chống spam push: cùng 1 thẻ phải cách nhau ít nhất 15 giây.
 *  - Người thuê có thể bấm "Không phải tôi" để hủy yêu cầu.
 *
 * Ra vào / tủ đồ / mượn trả KHÔNG cần OTP (chỉ cần PIN) để vẫn dùng được khi điện thoại hết pin.
 * Lưu trong RAM (1 server) – đủ cho mô hình nhà trọ; muốn chạy nhiều server thì chuyển sang Redis.
 */
@Service
@RequiredArgsConstructor
public class CardOtpService {

    public static final long OTP_TTL_MS = 5 * 60_000;
    public static final long AUTHORIZED_TTL_MS = 10 * 60_000; // Sau khi nhập đúng OTP, máy đầu cuối có 10 phút để ghi chip
    public static final int MAX_ATTEMPTS = 5;
    public static final long RESEND_COOLDOWN_MS = 15_000;
    public static final int MIN_AMOUNT = 1;
    public static final int MAX_AMOUNT = 30_000;              // Giới hạn số dư trên chip

    private static final SecureRandom RANDOM = new SecureRandom();

    private final FcmNotificationService fcm;

    public enum State { PENDING, IN_USE, AUTHORIZED }

    /** 1 yêu cầu OTP. Mọi thay đổi trạng thái đều synchronized trên chính object này. */
    /** Số lần ký lại tối đa khi chip đổi nonce (rút thẻ / nhập lại PIN) cho cùng 1 mã OTP. */
    static final int MAX_RESIGNS = 2;

    public static final class OtpRequest {
        private final String id;
        private final Long cardId;
        private final Long tenantId;
        private final String cardUid;
        private final String roomNumber;
        private final Enum.CardTransactionType type;
        private final int amount;
        private final String code;
        private final String source;
        private final long createdAt;
        /** false = người thuê đã tắt OTP cho thanh toán: không gửi mã, chỉ cần PIN (chip kiểm). */
        private final boolean otpRequired;
        private int attempts;
        private State state = State.PENDING;
        private long authorizedAt;
        private boolean receiptPhase;
        private String payloadHex;
        private String nonceHex;     // nonce chip của payload đã ký (máy đầu cuối)
        private int resigns;         // số lần ký lại cho nonce mới

        OtpRequest(String id, Long cardId, Long tenantId, String cardUid, String roomNumber,
                   Enum.CardTransactionType type, int amount, String code, String source, long createdAt,
                   boolean otpRequired) {
            this.id = id;
            this.cardId = cardId;
            this.tenantId = tenantId;
            this.cardUid = cardUid;
            this.roomNumber = roomNumber;
            this.type = type;
            this.amount = amount;
            this.code = code;
            this.source = source;
            this.createdAt = createdAt;
            this.otpRequired = otpRequired;
        }

        public String id() { return id; }
        public Long cardId() { return cardId; }
        public Long tenantId() { return tenantId; }
        public String cardUid() { return cardUid; }
        public Enum.CardTransactionType type() { return type; }
        public int amount() { return amount; }
        public String source() { return source; }
        public boolean otpRequired() { return otpRequired; }
        public synchronized State state() { return state; }
        public synchronized String payloadHex() { return payloadHex; }
        public synchronized String nonceHex() { return nonceHex; }
        synchronized boolean inReceiptPhase() { return receiptPhase; }
        String code() { return code; }

        synchronized long expiresAt() {
            return state == State.AUTHORIZED || receiptPhase ? authorizedAt + AUTHORIZED_TTL_MS : createdAt + OTP_TTL_MS;
        }
    }

    /** Dữ liệu hiển thị trong app người thuê. */
    public record OtpView(String requestId, String type, int amount, String code, String source,
                          String roomNumber, long expiresAt, long secondsLeft) { }

    private final Map<String, OtpRequest> requests = new ConcurrentHashMap<>();

    // ============================ TẠO ============================
    public OtpRequest create(Long cardId, Long tenantId, String cardUid, String roomNumber, String fcmToken,
                             Enum.CardTransactionType type, Integer amount, String source) {
        return create(cardId, tenantId, cardUid, roomNumber, fcmToken, type, amount, source, true);
    }

    /**
     * otpRequired = false (chỉ cho THANH TOÁN khi người thuê tắt OTP): vẫn tạo yêu cầu gắn chặt thẻ/loại/số tiền,
     * dùng 1 lần, hết hạn 5 phút – nhưng không sinh/gửi mã; bước thực hiện chỉ cần PIN đúng (chip kiểm).
     */
    public OtpRequest create(Long cardId, Long tenantId, String cardUid, String roomNumber, String fcmToken,
                             Enum.CardTransactionType type, Integer amount, String source, boolean otpRequired) {
        if (!otpRequired && type == Enum.CardTransactionType.CREDIT) throw new IllegalArgumentException("Nạp tiền luôn cần mã OTP");
        validateAmount(amount);
        if (type == null) throw new IllegalArgumentException("Thiếu loại giao dịch (CREDIT/DEBIT)");
        cleanup();
        long now = System.currentTimeMillis();

        synchronized (this) {
            // Mỗi thẻ 1 yêu cầu đang chờ; chống bấm "gửi mã" liên tục
            for (OtpRequest old : List.copyOf(requests.values())) {
                if (!old.cardId.equals(cardId)) continue;
                if (otpRequired && old.otpRequired && old.state() == State.PENDING && now - old.createdAt < RESEND_COOLDOWN_MS) {
                    long wait = (RESEND_COOLDOWN_MS - (now - old.createdAt) + 999) / 1000;
                    throw new IllegalArgumentException("Vừa gửi mã cho thẻ này, vui lòng đợi " + wait + " giây");
                }
                if (old.state() != State.IN_USE) requests.remove(old.id);
            }
            String code = otpRequired ? String.format("%06d", RANDOM.nextInt(1_000_000)) : "";
            OtpRequest r = new OtpRequest(UUID.randomUUID().toString(), cardId, tenantId, cardUid, roomNumber,
                    type, amount, code, source == null ? "Máy đầu cuối" : source, now, otpRequired);
            requests.put(r.id, r);
            if (otpRequired) push(fcmToken, r);
            return r;
        }
    }

    // ============================ XÁC NHẬN ============================
    /**
     * Kiểm tra mã và GIỮ yêu cầu (IN_USE) trong lúc server ra lệnh cho chip.
     * Thành công => complete(); chip lỗi (VD sai PIN) => release() để thử lại mà không cần mã mới.
     */
    public OtpRequest lock(String requestId, Long cardId, Enum.CardTransactionType type, Integer amount, String otp) {
        OtpRequest r = find(requestId);
        synchronized (r) {
            checkBinding(r, cardId, type, amount);
            if (r.state != State.PENDING) throw new IllegalArgumentException("Yêu cầu đang được xử lý, vui lòng đợi");
            checkCode(r, otp);
            r.state = State.IN_USE;
            return r;
        }
    }

    public void release(OtpRequest r) {
        synchronized (r) {
            if (r.state == State.IN_USE && !r.receiptPhase) r.state = State.PENDING;
        }
    }

    public void complete(OtpRequest r) {
        requests.remove(r.id);
    }

    /**
     * Máy đầu cuối: nhập đúng mã => nhận payload đã ký (theo nonce chip) để tự ghi chip (PIN không rời máy đầu cuối).
     * Gọi lại với cùng mã + cùng nonce => trả lại đúng payload cũ; nonce mới => ký lại.
     */
    public OtpRequest authorize(String requestId, String cardUid, String otp, String nonceHex,
                                java.util.function.BiFunction<Enum.CardTransactionType, Integer, String> payloadFactory) {
        OtpRequest r = find(requestId);
        synchronized (r) {
            if (cardUid == null || !r.cardUid.equalsIgnoreCase(cardUid.trim())) {
                throw new IllegalArgumentException("Thẻ trong đầu đọc không phải thẻ đã yêu cầu mã");
            }
            if (r.state == State.IN_USE) throw new IllegalArgumentException("Yêu cầu đang được xử lý, vui lòng đợi");
            checkCode(r, otp);
            boolean newNonce = r.state == State.AUTHORIZED && !java.util.Objects.equals(r.nonceHex, nonceHex);
            if (newNonce && r.resigns >= MAX_RESIGNS) {
                // Mỗi nonce mới = 1 lệnh ghi chip hợp lệ. Không giới hạn => 1 OTP nạp được N lần (biên lai chỉ ghi 1 lần).
                throw new IllegalArgumentException("Đã ký lại quá số lần cho phép – hãy tạo yêu cầu mã OTP mới");
            }
            if (newNonce) r.resigns++;
            if (r.state == State.PENDING || newNonce) {
                // Chip đổi nonce (VD rút thẻ, nhập lại PIN) => ký lại cho nonce mới; nonce cũ đã vô hiệu trên chip
                r.payloadHex = payloadFactory.apply(r.type, r.amount);
                r.nonceHex = nonceHex;
                if (r.state == State.PENDING) r.authorizedAt = System.currentTimeMillis();
                r.state = State.AUTHORIZED;
            }
            return r;
        }
    }

    /**
     * Máy đầu cuối báo kết quả ghi chip. Chỉ nhận cho yêu cầu đã AUTHORIZED.
     * Giữ yêu cầu (IN_USE) trong lúc ghi DB: thành công => complete(), lỗi => restoreAuthorized() để gửi lại biên lai.
     */
    public OtpRequest takeAuthorized(String requestId) {
        OtpRequest r = find(requestId);
        synchronized (r) {
            if (r.state != State.AUTHORIZED) throw new IllegalArgumentException("Giao dịch chưa được xác nhận bằng mã OTP");
            r.state = State.IN_USE;
            r.receiptPhase = true;
            return r;
        }
    }

    public void restoreAuthorized(OtpRequest r) {
        synchronized (r) {
            if (r.state == State.IN_USE && r.receiptPhase) {
                r.state = State.AUTHORIZED;
                r.receiptPhase = false;
            }
        }
    }

    // ============================ NGƯỜI THUÊ ============================
    public List<OtpView> activeForTenant(Long tenantId) {
        cleanup();
        long now = System.currentTimeMillis();
        List<OtpView> out = new ArrayList<>();
        for (OtpRequest r : requests.values()) {
            if (!r.tenantId.equals(tenantId) || !r.otpRequired || r.state() == State.AUTHORIZED || r.inReceiptPhase()) continue;
            long exp = r.expiresAt();
            out.add(new OtpView(r.id, r.type.name(), r.amount, r.code, r.source, r.roomNumber, exp,
                    Math.max(0, (exp - now) / 1000)));
        }
        out.sort(Comparator.comparingLong(OtpView::expiresAt).reversed());
        return out;
    }

    /** "Không phải tôi": người thuê hủy yêu cầu. */
    public void cancelByTenant(String requestId, Long tenantId) {
        OtpRequest r = requests.get(requestId);
        if (r == null || !r.tenantId.equals(tenantId)) throw new IllegalArgumentException("Không tìm thấy yêu cầu");
        synchronized (r) {
            if (r.state == State.IN_USE) throw new IllegalArgumentException("Giao dịch đang được xử lý");
            requests.remove(r.id);
        }
    }

    // ============================ helpers ============================
    public static void validateAmount(Integer amount) {
        if (amount == null) throw new IllegalArgumentException("Thiếu số tiền");
        if (amount < MIN_AMOUNT || amount > MAX_AMOUNT) {
            throw new IllegalArgumentException("Số tiền phải từ " + MIN_AMOUNT + " đến " + MAX_AMOUNT);
        }
    }

    public static Enum.CardTransactionType parseType(String type) {
        try {
            return Enum.CardTransactionType.valueOf(type == null ? "" : type.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Loại giao dịch phải là CREDIT (nạp) hoặc DEBIT (thanh toán)");
        }
    }

    public static String label(Enum.CardTransactionType type) {
        return type == Enum.CardTransactionType.CREDIT ? "nạp tiền" : "thanh toán";
    }

    int pendingCount() {
        return requests.size();
    }

    private OtpRequest find(String requestId) {
        cleanup();
        OtpRequest r = requestId == null ? null : requests.get(requestId);
        if (r == null) throw new IllegalArgumentException("Mã xác nhận không tồn tại hoặc đã hết hạn, hãy yêu cầu mã mới");
        return r;
    }

    private static void checkBinding(OtpRequest r, Long cardId, Enum.CardTransactionType type, Integer amount) {
        if (!r.cardId.equals(cardId) || r.type != type || amount == null || r.amount != amount) {
            throw new IllegalArgumentException("Mã xác nhận không khớp với giao dịch (thẻ / loại / số tiền)");
        }
    }

    /** Gọi trong synchronized(r). Sai quá 5 lần => hủy yêu cầu. */
    private void checkCode(OtpRequest r, String otp) {
        if (System.currentTimeMillis() > r.expiresAt()) {
            requests.remove(r.id);
            throw new IllegalArgumentException("Mã xác nhận đã hết hạn, hãy yêu cầu mã mới");
        }
        if (!r.otpRequired) return; // người thuê tắt OTP thanh toán: chỉ cần PIN (chip kiểm ở bước sau)
        String given = otp == null ? "" : otp.trim();
        boolean ok = MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), r.code.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            r.attempts++;
            int left = MAX_ATTEMPTS - r.attempts;
            if (left <= 0) {
                requests.remove(r.id);
                throw new IllegalArgumentException("Sai mã xác nhận quá " + MAX_ATTEMPTS + " lần, yêu cầu đã bị hủy");
            }
            throw new IllegalArgumentException("Sai mã xác nhận (còn " + left + " lần)");
        }
    }

    private void cleanup() {
        long now = System.currentTimeMillis();
        requests.values().removeIf(r -> r.state() != State.IN_USE && now > r.expiresAt());
    }

    private void push(String token, OtpRequest r) {
        if (token == null || token.isBlank()) return;
        String body = "Mã " + r.code + " để " + label(r.type) + " " + r.amount + " bằng thẻ phòng " + r.roomNumber
                + " tại " + r.source + ". Hết hạn sau 5 phút. KHÔNG chia sẻ mã này.";
        // Gửi nền: FCM chậm/lỗi không làm treo máy đầu cuối
        CompletableFuture.runAsync(() -> fcm.sendPushNotification(token, "Mã xác nhận giao dịch thẻ", body));
    }
}
